package app.posato.control.cli

import app.posato.control.core.ControlException
import app.posato.control.core.ErrorCode
import app.posato.control.core.Target
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/**
 * `flow folder link --clear` removes the linked workspace and deletes a folder before the Android picker reads
 * `--path`, so a path the picker would refuse must be refused first, while nothing has changed yet.
 */
class FolderClearingTest {
    @Test
    fun `an Android path the picker cannot open is refused before anything changes`() {
        listOf(
            "/sdcard",
            "/sdcard/",
            "/storage/emulated/0",
            "/data/local/tmp/PosatoSync",
            "/sdcard/.",
            "/sdcard/Download/..",
            "/sdcard/../local/PosatoSync",
        ).forEach { path ->
            val refused = assertFailsWith<ControlException>(path) { FolderClearing.requireSupported(Target.ANDROID, path) }
            assertEquals(ErrorCode.USAGE, refused.code, path)
        }
    }

    @Test
    fun `an Android folder on shared storage is accepted`() {
        FolderClearing.requireSupported(Target.ANDROID, "/sdcard/PosatoSync")
        FolderClearing.requireSupported(Target.ANDROID, "/storage/emulated/0/Sync/Posato")
    }
}
