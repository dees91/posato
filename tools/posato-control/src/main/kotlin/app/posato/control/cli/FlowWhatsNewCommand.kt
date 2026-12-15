package app.posato.control.cli

import app.posato.control.core.ControlException
import app.posato.control.core.ErrorCode
import app.posato.control.model.Actions
import app.posato.control.model.Query
import app.posato.control.model.States
import app.posato.control.model.Step
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.types.choice
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/**
 * The "What's new" sheet that Posato shows once after an update (`HELP-003`). With `--expect shown` it waits for
 * the sheet, keeps a screenshot, reports the features it offers, and presses **Continue**; with `--expect absent`
 * it fails if the sheet appears once Session is ready. Run it first after installing a newer version over a set-up
 * Posato, because the sheet covers the screen that every other flow starts from.
 */
class FlowWhatsNewCommand : ControlCommand("whats-new", "Check the What's new sheet after an update and close it, or check that none shows.") {
    private val expect by option("--expect", help = "shown (the default) or absent.").choice(SHOWN, ABSENT).default(SHOWN)

    override fun execute(session: Session): JsonElement {
        val backend = session.backend()
        // Continue is a control, so its id reaches the Mac's accessibility tree, which the title's does not.
        val sheet = Query(id = "whats_new_continue")
        if (expect == ABSENT) {
            FlowSteps.run(
                backend,
                listOf(
                    FlowSteps.waitFor(Query(id = "session_title")),
                    // The sheet waits for the bundled help, which is read once at launch, so it gets a moment to appear.
                    FlowSteps.sleep(SETTLE_SECONDS),
                    FlowSteps.waitFor(sheet, States.ABSENT, timeoutSeconds = PROBE_SECONDS),
                    FlowSteps.screenshot("whats-new-absent"),
                ),
            )
            return buildJsonObject { put("shown", false) }
        }
        FlowSteps.run(backend, listOf(FlowSteps.waitFor(sheet, timeoutSeconds = APPEAR_SECONDS), FlowSteps.screenshot("whats-new")))
        // The id is the identifier on iOS and Android and the description on a verification desktop.
        val features = FlowSteps.nodes(backend).flatMap { node -> listOfNotNull(node.id, node.label) }.filter { it.startsWith(FEATURE_PREFIX) }
        if (features.isEmpty()) throw ControlException(ErrorCode.ELEMENT_NOT_FOUND, "What's new shows no feature button.")
        val proceed = FlowControls.byId("whats_new_continue")
        FlowSteps.run(
            backend,
            listOf(
                Step(action = Actions.SCROLL_TO, query = proceed),
                FlowSteps.tap(proceed),
                FlowSteps.waitFor(sheet, States.ABSENT),
                FlowSteps.screenshot("whats-new-closed"),
            ),
        )
        return buildJsonObject {
            put("shown", true)
            putJsonArray("features") { features.distinct().forEach { add(JsonPrimitive(it.removePrefix(FEATURE_PREFIX))) } }
        }
    }

    private companion object {
        const val SHOWN = "shown"
        const val ABSENT = "absent"
        const val FEATURE_PREFIX = "whats_new_feature_"
        const val APPEAR_SECONDS = 30.0
        const val PROBE_SECONDS = 3.0
        const val SETTLE_SECONDS = 3.0
    }
}
