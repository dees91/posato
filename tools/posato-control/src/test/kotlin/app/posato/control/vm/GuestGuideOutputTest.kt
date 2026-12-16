package app.posato.control.vm

import app.posato.control.core.ControlException
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

/**
 * What a relayed `guide capture` delivers on the host. A run that delivers nothing, or an image of an earlier run, still
 * reports success, so a capture in a clone does not expose either (#295).
 */
class GuestGuideOutputTest {
    @Test
    fun `given an artifacts directory when relaying then the host keeps it and the guest never sees it`() {
        val expected = listOf("guide", "capture", "-t", "desktop") to Path.of("/host/evidence")

        assertEquals(expected, artifactsOnHost(listOf("guide", "capture", "--artifacts", "/host/evidence", "-t", "desktop")))
        assertEquals(expected, artifactsOnHost(listOf("guide", "capture", "--artifacts=/host/evidence", "-t", "desktop")))
    }

    @Test
    fun `given an artifacts option without a directory when relaying then the command is refused`() {
        assertFailsWith<ControlException> { artifactsOnHost(listOf("snapshot", "-t", "desktop", "--artifacts")) }
    }

    @Test
    fun `given a reused run id when copying then an earlier run's image does not replace a newer file`() {
        val run = createTempDirectory("guest-run")
        val out = createTempDirectory("guide-out")
        write(run.resolve("guide-screenshots/en/daily-limit/mac/set.png"), "stale")
        write(run.resolve("guide-screenshots/pl/daily-limit/mac/set.png"), "stale")
        val current = write(run.resolve("guide-screenshots/en/daily-limit/mac/row-menu.png"), "current")
        val capture = write(run.resolve("screenshots/guide-en-row-menu.png"), "raw")
        write(out.resolve("en/daily-limit/mac/set.png"), "newer")

        copyGuideScreenshots(run, out, listOf(capture.toString(), current.toString()))

        assertEquals("current", Files.readString(out.resolve("en/daily-limit/mac/row-menu.png")))
        assertEquals("newer", Files.readString(out.resolve("en/daily-limit/mac/set.png")))
        assertFalse(Files.exists(out.resolve("pl")))
    }

    private fun write(
        file: Path,
        text: String,
    ): Path {
        Files.createDirectories(file.parent)
        return Files.writeString(file, text)
    }
}
