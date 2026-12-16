package app.posato.control.cli

import app.posato.control.backend.Backend
import app.posato.control.core.ControlException
import app.posato.control.core.ErrorCode
import app.posato.control.model.SnapshotNode

/**
 * Session's sync row, found by its id. A folder workspace and an iCloud one share Sync now and Remove workspace, so
 * only the row's title tells them apart: "iCloud" on an Apple host before a folder is chosen, "Folder sync" after and
 * on every other host. A tree without the row, such as the iPhone's removal alert, reads as unknown.
 */
internal object SyncRow {
    enum class Mode { ICLOUD, FOLDER, UNKNOWN }

    fun mode(tree: SnapshotNode): Mode {
        var row: SnapshotNode? = null
        tree.walk { node -> if (row == null && node.id == FolderSection.SYNC_ROW_ID) row = node }
        val titles = mutableListOf<String>()
        row?.walk { node -> node.label?.let(titles::add) }
        return titles.firstNotNullOfOrNull { title ->
            when {
                title.startsWith(FOLDER_TITLE) -> Mode.FOLDER
                title.startsWith(ICLOUD_TITLE) -> Mode.ICLOUD
                else -> null
            }
        } ?: Mode.UNKNOWN
    }

    /** The mode on screen; the iPhone and Android list only what is visible, so the row is scrolled to when missing. */
    fun read(backend: Backend): Mode {
        mode(backend.snapshot(null, null)).takeIf { it != Mode.UNKNOWN }?.let { return it }
        val row = FlowControls.byId(FolderSection.SYNC_ROW_ID)
        FlowSteps.run(backend, listOf(FlowSteps.reveal(row).copy(optional = true, timeoutSeconds = REVEAL_SECONDS)))
        return mode(backend.snapshot(null, null))
    }

    /** Refuses anything but [expected], before an outcome is accepted or Remove workspace is pressed. */
    fun require(
        backend: Backend,
        expected: Mode,
    ) {
        val mode = read(backend)
        if (mode != expected) throw refusal(mode)
    }

    private fun refusal(mode: Mode): ControlException = when (mode) {
        Mode.FOLDER -> ControlException(
            ErrorCode.PRECONDITION_NOT_MET,
            "This device syncs through a folder, not iCloud: its sync row reads Folder sync; nothing was changed.",
            "A folder once chosen keeps the row in folder mode after `flow folder remove`; use a device that has never " +
                "chosen one, such as a new clone.",
        )

        Mode.ICLOUD -> ControlException(
            ErrorCode.REFUSED_WITHOUT_CONFIRMATION,
            "This device is linked to an iCloud workspace, which `flow folder` does not remove; nothing was changed.",
            "Run `flow icloud remove` first.",
        )

        Mode.UNKNOWN -> ControlException(
            ErrorCode.ELEMENT_NOT_FOUND,
            "Session's sync row could not be read, so the workspace's mode is unknown; nothing was changed.",
            "Close any open dialog and rerun.",
        )
    }

    private const val FOLDER_TITLE = "Folder sync"
    private const val ICLOUD_TITLE = "iCloud"
    private const val REVEAL_SECONDS = 8.0
}
