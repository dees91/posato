package app.posato.control.scenario

import app.posato.control.core.ControlException
import app.posato.control.core.ErrorCode
import app.posato.control.model.Actions
import app.posato.control.model.Query
import app.posato.control.model.RunResult
import app.posato.control.model.Scenario
import app.posato.control.model.SnapshotNode
import app.posato.control.model.States
import app.posato.control.model.Step
import app.posato.control.model.StepError
import app.posato.control.model.StepResult
import java.nio.file.Path

interface NativeActions {
    fun prepareInteraction() {}

    fun scrollTo(
        query: Query,
        timeoutMs: Long
    ) {
        throw ControlException(ErrorCode.UNSUPPORTED_ON_TARGET, "This native driver does not implement scrolling.")
    }

    /** Opens a URL through the system, as a link from a message or a camera scan arrives. */
    fun openUrl(url: String) {
        throw ControlException(ErrorCode.UNSUPPORTED_ON_TARGET, "This target opens no URLs in a scenario; on Linux Posato takes a pasted link.")
    }

    fun snapshot(maxDepth: Int?): SnapshotNode

    fun tap(node: SnapshotNode)

    fun type(
        node: SnapshotNode,
        text: String,
        clear: Boolean,
        submit: Boolean
    )

    fun press(
        key: String,
        modifiers: List<String>
    )

    fun screenshot(name: String): Path

    fun writeSnapshot(
        name: String,
        node: SnapshotNode
    ): Path

    fun relaunch()

    fun terminate()
}

private const val SETTLE_INTERVAL_MS = 500L
private const val POLL_INTERVAL_MS = 250L
private const val MILLIS_PER_SECOND = 1000.0

class ScenarioRunner(
    private val actions: NativeActions,
    private val relativize: (Path) -> String,
) {
    fun run(scenario: Scenario): RunResult {
        val results = mutableListOf<StepResult>()
        scenario.steps.forEachIndexed { index, step ->
            val result = execute(index, step, scenario)
            results.add(result)
            if (!result.ok && !scenario.continueOnFailure) return RunResult(false, results, result.error)
        }
        return RunResult(results.all { it.ok }, results, null)
    }

    private fun execute(
        index: Int,
        step: Step,
        scenario: Scenario
    ): StepResult {
        val started = System.nanoTime()
        val artifacts = mutableListOf<String>()
        val error = try {
            perform(index, step, scenario, artifacts)
            null
        } catch (exception: ControlException) {
            if (step.optional && (exception.code in OPTIONAL_MISSES || step.isAbsentSystemSurface(exception))) {
                null
            } else {
                captureFailure(index, scenario, artifacts)
                StepError(exception.code.name, exception.message ?: exception.code.name)
            }
        }
        val durationMs = (System.nanoTime() - started) / NANOS_PER_MILLI
        return StepResult(index, step.name, step.action, error == null, durationMs, artifacts, error)
    }

    private fun perform(
        index: Int,
        step: Step,
        scenario: Scenario,
        artifacts: MutableList<String>
    ) {
        when (step.action) {
            Actions.SCREENSHOT -> artifacts.add(relativize(actions.screenshot(artifactName(index, step, "screenshot"))))
            Actions.SNAPSHOT -> artifacts.add(relativize(snapshotArtifact(index, step)))
            Actions.SLEEP -> Thread.sleep(((step.seconds ?: 0.0) * MILLIS_PER_SECOND).toLong())
            Actions.TERMINATE -> actions.terminate()
            Actions.RELAUNCH -> actions.relaunch()
            else -> interact(step, scenario)
        }
    }

    private fun interact(
        step: Step,
        scenario: Scenario
    ) {
        val timeoutMs = ((step.timeoutSeconds ?: scenario.defaults.timeoutSeconds) * MILLIS_PER_SECOND).toLong()
        refuseIosSystemStep(step)
        if (step.action in setOf(Actions.TYPE, Actions.PRESS, Actions.SCROLL_TO)) {
            actions.prepareInteraction()
        }
        when (step.action) {
            Actions.WAIT_FOR -> waitFor(step, timeoutMs)
            Actions.PRECONDITION -> waitFor(step, timeoutMs)
            Actions.TAP -> tapTimes(actions, locate(step), step)
            Actions.TYPE -> actions.type(locate(step), requireField(step.text, "type needs text"), step.clear, step.submit)
            Actions.PRESS -> actions.press(requireField(step.key, "press needs a key"), step.modifiers)
            Actions.ASSERT -> assertState(step)
            Actions.SCROLL_TO -> actions.scrollTo(step.query ?: throw invalid("scrollTo needs a query"), timeoutMs)
            Actions.OPEN_URL -> actions.openUrl(requireField(step.url, "openURL needs a url"))
            else -> throw invalid("Unknown action '${step.action}'.")
        }
    }

    private fun snapshotArtifact(
        index: Int,
        step: Step
    ): Path {
        val root = actions.snapshot(step.maxDepth)
        val node = step.query?.let { query -> QueryMatcher.require(root, query) } ?: root
        return actions.writeSnapshot(artifactName(index, step, "snapshot"), node)
    }

    private fun waitFor(
        step: Step,
        timeoutMs: Long
    ) {
        val state = step.state ?: throw invalid("waitFor needs a state")
        val deadline = System.currentTimeMillis() + timeoutMs
        var previous: SnapshotNode? = null
        // A tree with no addressable window may be transient while the application starts, so polling
        // tolerates it and only reports the named failure when the deadline passes without a window.
        val poll = PollState()
        while (poll.failure == null && System.currentTimeMillis() < deadline) {
            val root = pollTree(poll)
            if (root == null) {
                Thread.sleep(POLL_INTERVAL_MS)
                continue
            }
            val satisfied = if (state == States.SETTLED) {
                (previous == root).also { previous = root }
            } else {
                stateHolds(root, state, step.query)
            }
            if (satisfied) return
            Thread.sleep(if (state == States.SETTLED) SETTLE_INTERVAL_MS else POLL_INTERVAL_MS)
        }
        throw poll.failure ?: poll.windowError ?: missed(step, timeoutMs)
    }

    /**
     * Reads one polling snapshot. A tree with no addressable window may be transient while the
     * application starts, so it is recorded for the deadline instead of failing the poll; any
     * other failure stops polling immediately.
     */
    private fun pollTree(poll: PollState): SnapshotNode? = try {
        actions.snapshot(null).also { poll.windowError = null }
    } catch (error: ControlException) {
        if (error.code == ErrorCode.DESKTOP_WINDOW_UNAVAILABLE) {
            poll.windowError = error
            null
        } else {
            poll.failure = error
            null
        }
    }

    private class PollState {
        var failure: ControlException? = null
        var windowError: ControlException? = null
    }

    private fun assertState(step: Step) {
        val state = step.state ?: throw invalid("assert needs a state")
        if (!stateHolds(actions.snapshot(null), state, step.query)) {
            throw ControlException(ErrorCode.ASSERTION_FAILED, "Expected $state for ${step.query?.describe().orEmpty()}.")
        }
    }

    private fun stateHolds(
        root: SnapshotNode,
        state: String,
        query: Query?
    ): Boolean {
        val node = query?.let { QueryMatcher.find(root, it) }
        return when (state) {
            States.EXISTS -> node != null
            States.ABSENT -> node == null
            States.ENABLED -> node?.enabled == true
            States.DISABLED -> node?.enabled == false
            else -> throw invalid("Unknown state '$state'.")
        }
    }

    private fun locate(step: Step): SnapshotNode {
        val query = step.query ?: throw invalid("${step.action} needs a query")
        return QueryMatcher.require(actions.snapshot(null), query)
    }

    private fun captureFailure(
        index: Int,
        scenario: Scenario,
        artifacts: MutableList<String>
    ) {
        if (scenario.onFailure.screenshot) {
            runCatchingControl { artifacts.add(relativize(actions.screenshot("failure-$index-screenshot"))) }
        }
        if (scenario.onFailure.snapshot) {
            runCatchingControl { artifacts.add(relativize(actions.writeSnapshot("failure-$index-snapshot", actions.snapshot(null)))) }
        }
    }

    private companion object {
        const val NANOS_PER_MILLI = 1_000_000L
    }
}

private fun runCatchingControl(block: () -> Unit) {
    try {
        block()
    } catch (_: ControlException) {
        // Failure evidence is best-effort; the original step error is what matters.
    }
}

private fun artifactName(
    index: Int,
    step: Step,
    kind: String
): String = "$kind-$index-" + (step.name ?: kind)

/**
 * The error for a wait that ran out. A `precondition` is a `waitFor` whose miss means the app is not in the state the
 * scenario starts from, such as data an earlier run left behind, rather than a regression; its text names the remedy.
 */
private fun missed(
    step: Step,
    timeoutMs: Long
): ControlException = if (step.action == Actions.PRECONDITION) {
    ControlException(
        ErrorCode.PRECONDITION_NOT_MET,
        "The app is not in the state this scenario starts from: expected ${step.state} ${step.query?.describe().orEmpty()}." +
            step.text?.let { " $it" }.orEmpty(),
    )
} else {
    ControlException(ErrorCode.WAIT_TIMEOUT, "Timed out after $timeoutMs ms waiting for ${step.state} ${step.query?.describe().orEmpty()}.")
}

private fun invalid(message: String): ControlException = ControlException(ErrorCode.SCENARIO_INVALID, message)

/**
 * SpringBoard queries, app switching, rotation, and typed secrets exist only in the XCUITest driver; other targets open
 * URLs themselves.
 */
private fun refuseIosSystemStep(step: Step) {
    if (step.query?.isSystemScope == true || step.action in Actions.iosOnly - Actions.OPEN_URL) {
        throw ControlException(ErrorCode.UNSUPPORTED_ON_TARGET, "${step.action} with iOS system surfaces runs only in the iOS driver.")
    }
}

/**
 * An iOS system step (a SpringBoard query, the passcode keypad) outside the iOS driver addresses a surface this target
 * never shows, so an optional one is a miss: a fixture shared by the Mac and the iPhone, such as
 * first-install-skip.json, answers the iPhone's Screen Time sheets.
 */
private fun Step.isAbsentSystemSurface(exception: ControlException): Boolean {
    val systemStep = query?.isSystemScope == true || action in Actions.iosOnly - Actions.OPEN_URL
    return exception.code == ErrorCode.UNSUPPORTED_ON_TARGET && systemStep
}

/** Misses an optional step tolerates: the element it addresses only appears on some paths, such as a Face ID retry. */
private val OPTIONAL_MISSES: Set<ErrorCode> = setOf(ErrorCode.ELEMENT_NOT_FOUND, ErrorCode.WAIT_TIMEOUT)

private fun requireField(
    value: String?,
    message: String
): String = value ?: throw invalid(message)

/** A repeated tap (a drawn wheel's arrow) locates once; the element stays where it is between taps. */
private fun tapTimes(
    actions: NativeActions,
    node: SnapshotNode,
    step: Step,
) {
    repeat(step.repeat.coerceAtLeast(1)) { index ->
        if (index > 0) Thread.sleep(((step.seconds ?: 0.0) * MILLIS_PER_SECOND).toLong())
        actions.tap(node)
    }
}
