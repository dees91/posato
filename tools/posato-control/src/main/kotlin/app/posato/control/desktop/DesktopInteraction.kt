package app.posato.control.desktop

import app.posato.control.backend.Interaction
import app.posato.control.backend.LaunchOptions
import app.posato.control.backend.Lifecycle
import app.posato.control.core.ControlException
import app.posato.control.core.ControlJson
import app.posato.control.core.ErrorCode
import app.posato.control.core.RunContext
import app.posato.control.core.RunStateStore
import app.posato.control.model.Query
import app.posato.control.model.Roles
import app.posato.control.model.RunResult
import app.posato.control.model.Scenario
import app.posato.control.model.SnapshotNode
import app.posato.control.scenario.NativeActions
import app.posato.control.scenario.QueryMatcher
import app.posato.control.scenario.ScenarioRunner
import java.nio.file.Files
import java.nio.file.Path

/**
 * Rejects a tree with no addressable window before any query runs against it,
 * so an empty tree reads as a named failure instead of an empty success. A
 * query for a single element of a healthy tree still resolves normally.
 */
internal fun requireAddressableWindow(full: SnapshotNode): SnapshotNode {
    if (full.children.none { it.role == Roles.WINDOW }) {
        throw ControlException(
            ErrorCode.DESKTOP_WINDOW_UNAVAILABLE,
            "The desktop application answered but exposes no accessibility window. " +
                "Relaunch it through `posato-control launch -t desktop` and take a new snapshot.",
            "Confirm the window is visible and Accessibility access is granted, then take a new snapshot. " +
                "If it persists, report the staged signing mode with the snapshot.",
        )
    }
    return full
}

class DesktopInteraction(
    private val context: RunContext,
    private val bridge: AxBridge,
    private val processes: DesktopProcesses,
    private val stateStore: RunStateStore,
    private val lifecycle: Lifecycle,
    private val evidence: DesktopEvidence,
    private val processSelector: String? = null,
) : Interaction {
    override fun snapshot(
        root: Query?,
        maxDepth: Int?
    ): SnapshotNode {
        val full = requireAddressableWindow(bridge.snapshot(runningPid(), maxDepth))
        return root?.let { QueryMatcher.require(full, it) } ?: full
    }

    override fun runScenario(scenario: Scenario): RunResult {
        val running = processes.isTracked(stateStore.load().desktop)
        if (!scenario.launch.skip && (scenario.launch.terminateExisting || !running)) {
            lifecycle.launch(
                LaunchOptions(fresh = scenario.launch.fresh, arguments = scenario.launch.arguments, environment = scenario.launch.environment),
            )
        }
        return ScenarioRunner(DesktopActions(scenario), context.layout::relativize).run(scenario)
    }

    override fun typeFocused(
        text: String,
        clear: Boolean,
        submit: Boolean
    ) {
        bridge.typeFocused(runningPid(), text, clear, submit)
    }

    override fun awaitWindow(
        timeoutSeconds: Double,
        present: Boolean
    ) {
        WindowWait.await(
            timeoutSeconds = timeoutSeconds,
            describe = processSelector ?: "the desktop application",
            state = if (present) WindowState.PRESENT else WindowState.ABSENT,
        ) { bridge.windows(runningPid()).isNotEmpty() }
    }

    private fun runningPid(): Long = processes.resolveTarget(processSelector, stateStore.load().desktop) { bridge.windows(it).isNotEmpty() }

    private inner class DesktopActions(
        private val scenario: Scenario
    ) : NativeActions {
        override fun prepareInteraction() {
            bridge.windowActions.activate(runningPid())
        }

        override fun scrollTo(
            query: Query,
            timeoutMs: Long
        ) {
            DesktopScroller(
                snapshot = { snapshot(null) },
                scroll = { node, forward -> bridge.windowActions.scroll(runningPid(), requirePath(node), forward) },
            ).scrollTo(query, timeoutMs)
        }

        override fun snapshot(maxDepth: Int?): SnapshotNode = requireAddressableWindow(bridge.snapshot(runningPid(), maxDepth))

        override fun tap(node: SnapshotNode) {
            bridge.press(runningPid(), requirePath(node))
        }

        override fun type(
            node: SnapshotNode,
            text: String,
            clear: Boolean,
            submit: Boolean
        ) {
            bridge.type(runningPid(), requirePath(node), text, clear, submit)
        }

        override fun press(
            key: String,
            modifiers: List<String>
        ) {
            bridge.key(runningPid(), key, modifiers, sessionFallback = processSelector != null)
        }

        override fun screenshot(name: String): Path = evidence.screenshot(name, null)

        override fun writeSnapshot(
            name: String,
            node: SnapshotNode
        ): Path {
            val destination = context.artifactPath("snapshots", "$name.json")
            Files.writeString(destination, ControlJson.pretty.encodeToString(SnapshotNode.serializer(), node))
            return context.recordArtifact(destination)
        }

        override fun relaunch() {
            lifecycle.launch(LaunchOptions(arguments = scenario.launch.arguments, environment = scenario.launch.environment))
        }

        override fun terminate() {
            lifecycle.terminate()
        }

        private fun requirePath(node: SnapshotNode): String = node.path
            ?: throw ControlException(ErrorCode.ELEMENT_NOT_FOUND, "The matched element has no accessibility path.")
    }
}
