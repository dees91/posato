package app.posato.control.cli

import app.posato.control.backend.Backend
import app.posato.control.model.FailurePolicy
import app.posato.control.model.LaunchConfiguration
import app.posato.control.model.Query
import app.posato.control.model.Scenario

/**
 * Session's iCloud row on the test iPhone for `flow icloud`. The iPhone lists only what is on screen, and on a compact
 * one the row and its buttons sit below the tab bar, so each is scrolled to before it is read or pressed. The row
 * starts collapsed after every launch (`RELEASE-012`), and tapping an open row closes it, so the row is tapped only
 * when none of its buttons can be reached.
 */
internal class PhoneICloudRow(
    private val backend: Backend,
) {
    fun expand() {
        FlowSteps.run(
            backend,
            listOf(
                FlowControls.buttonId("action_back_to_pause_sets", optional = true, timeoutSeconds = BACK_SECONDS),
                FlowControls.buttonId("session_title"),
            ),
        )
        if (revealButtons()) return
        val row = Query(textContains = ROW, role = FlowSteps.ROLE_BUTTON)
        FlowSteps.run(backend, listOf(FlowSteps.reveal(row), FlowSteps.tap(row), FlowSteps.sleep(OPEN_SECONDS)))
        revealButtons()
    }

    /** The row's labels, read once one of its buttons is on screen. */
    fun read(): ICloudRow.Labels {
        revealButtons()
        return ICloudRow.read(backend)
    }

    /**
     * Scrolls until one of the row's buttons is on screen; false when none can be reached, as in a closed row. A
     * button counts by its id once reached, since a running sync relabels Sync with iCloud as Syncing.
     */
    private fun revealButtons(): Boolean {
        if (FlowSteps.labels(backend).any { it in BUTTONS.keys }) return true
        return BUTTONS.values.any { id ->
            val reveal = FlowSteps.reveal(FlowControls.byId(id)).copy(timeoutSeconds = REVEAL_SECONDS)
            val scenario = Scenario(
                launch = LaunchConfiguration(terminateExisting = false),
                steps = listOf(reveal),
                // A miss is an expected answer here, so it keeps no failure capture.
                onFailure = FailurePolicy(screenshot = false, snapshot = false),
            )
            backend.runScenario(scenario).steps.firstOrNull()?.ok == true
        }
    }

    private companion object {
        const val ROW = "iCloud,"
        const val BACK_SECONDS = 2.0
        const val OPEN_SECONDS = 2.0
        const val REVEAL_SECONDS = 4.0

        /** The row's buttons by label, with the control ids they are scrolled to by. */
        val BUTTONS = mapOf(
            ICloudRow.REMOVE_WORKSPACE to "sync_remove_workspace",
            ICloudRow.SYNC_WITH_ICLOUD to "action_sync_with_icloud",
            "Check again" to "action_check_again",
        )
    }
}
