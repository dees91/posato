package app.posato.control.cli

import app.posato.control.backend.Backend
import app.posato.control.core.Target
import app.posato.control.model.Query

/**
 * Session's sync row and the folder section it opens. The row starts collapsed; it reads "iCloud" on an Apple host
 * before a folder is chosen and "Folder sync" after. Android and iOS read only what is on screen, so a control below
 * it is scrolled to before the section is judged; the Mac and Linux read the whole page and find it at once.
 */
internal class FolderSection(
    private val backend: Backend,
) {
    /** Whether the section shows [label]. */
    fun shows(label: String): Boolean {
        FlowSteps.run(backend, listOf(FlowSteps.reveal(button(label)).copy(optional = true, timeoutSeconds = REVEAL_SECONDS)))
        return label in FlowSteps.labels(backend)
    }

    /**
     * The labels an outcome is read from. Android and iOS list only what is on screen, so when none of [reveal] is on
     * screen, the first of them that the section shows is scrolled to first.
     */
    fun outcomeLabels(reveal: List<String>): List<String> {
        val onScreen = FlowSteps.labels(backend)
        // A control already on screen is read as it is: scrolling to look for the others would carry it away.
        if (backend.target !in VISIBLE_ONLY || reveal.any { it in onScreen }) return onScreen
        reveal.firstOrNull { label ->
            val query = button(label)
            FlowSteps.run(backend, listOf(FlowSteps.reveal(query).copy(optional = true, timeoutSeconds = OUTCOME_REVEAL_SECONDS)))
            label in FlowSteps.labels(backend)
        }
        return FlowSteps.labels(backend)
    }

    /** Opens the section; a tap that turns out to have closed an open section the screen did not show is undone. */
    fun expand() {
        FlowSteps.run(
            backend,
            listOf(
                FlowControls.buttonId("action_back_to_pause_sets", optional = true, timeoutSeconds = 2.0),
                FlowControls.buttonId("session_title"),
            ),
        )
        if (open()) return
        val row = FlowControls.byId(SYNC_ROW_ID)
        FlowSteps.run(backend, listOf(FlowSteps.reveal(row), FlowSteps.tap(row), FlowSteps.sleep(FlowFolderCommand.DIALOG_SECONDS)))
        if (!open()) FlowSteps.run(backend, listOf(FlowSteps.reveal(row), FlowSteps.tap(row), FlowSteps.sleep(FlowFolderCommand.DIALOG_SECONDS)))
    }

    /** Whether the section is open: one of its controls shows, after scrolling to it on a target that lists only the screen. */
    private fun open(): Boolean {
        if (FlowSteps.labels(backend).any { it in FlowFolderCommand.ACTIONS }) return true
        if (backend.target !in VISIBLE_ONLY) return false
        return outcomeLabels(FlowFolderCommand.ACTIONS.toList()).any { it in FlowFolderCommand.ACTIONS }
    }

    /**
     * `flow folder` removes only a folder workspace; an iCloud one goes through `flow icloud remove` and its fixture
     * guard. The row's title must say Folder sync: a row that cannot be read, as behind the iPhone's alert, refuses too.
     */
    fun requireFolderWorkspace() = SyncRow.require(backend, SyncRow.Mode.FOLDER)

    /** Whether a workspace is linked here, which must then be a folder one: an iCloud or unreadable row refuses. */
    fun folderWorkspaceLinked(): Boolean {
        if (!shows(FlowFolderCommand.REMOVE_WORKSPACE)) return false
        requireFolderWorkspace()
        return true
    }

    private fun button(text: String): Query = FlowFolderCommand.control(text)

    internal companion object {
        /** The row's id; its title, "iCloud" or "Folder sync", depends on the host and the workspace. */
        const val SYNC_ROW_ID = "session_sync_row"
        private const val REVEAL_SECONDS = 8.0
        private const val OUTCOME_REVEAL_SECONDS = 3.0
        private val VISIBLE_ONLY = setOf(Target.ANDROID, Target.SIMULATOR, Target.DEVICE)
    }
}
