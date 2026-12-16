package app.posato.control.cli

import app.posato.control.core.ControlJson
import app.posato.control.model.SnapshotNode
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * `flow icloud` and `flow folder --clear` press Remove workspace, which a folder workspace and an iCloud one share, so
 * each must know the workspace's mode before it accepts an outcome or removes anything. The trees are cut down from the
 * QUALITY-030 runs: a folder workspace on the iPhone, an iCloud one on a Mac, and the iPhone's removal alert, which
 * hides the row. Reading the shared buttons alone took the folder tree for a linked iCloud workspace.
 */
class SyncRowTest {
    @Test
    fun `a folder workspace reads as folder although it offers the iCloud row's buttons`() {
        val tree = snapshot("sync-row-folder-iphone.json")
        assertEquals(SyncRow.Mode.FOLDER, SyncRow.mode(tree))
    }

    @Test
    fun `an iCloud workspace reads as iCloud`() {
        assertEquals(SyncRow.Mode.ICLOUD, SyncRow.mode(snapshot("sync-row-icloud-mac.json")))
    }

    @Test
    fun `an alert that hides the row reads as unknown, not as a folder`() {
        assertEquals(SyncRow.Mode.UNKNOWN, SyncRow.mode(snapshot("sync-row-alert-iphone.json")))
    }

    private fun snapshot(name: String): SnapshotNode = ControlJson.lenient.decodeFromString(
        SnapshotNode.serializer(),
        checkNotNull(javaClass.getResource("/snapshots/$name")).readText(),
    )
}
