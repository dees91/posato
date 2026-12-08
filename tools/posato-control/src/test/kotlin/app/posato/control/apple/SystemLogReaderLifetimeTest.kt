package app.posato.control.apple

import app.posato.control.core.TrackedProcess
import java.nio.file.Path
import java.time.Duration
import java.time.Instant
import java.util.concurrent.TimeUnit
import kotlin.io.path.createTempDirectory
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The system log reader runs detached and outlives the command that started it, so nothing in posato-control's own
 * process can end it. On 2026-12-07 one ran for seven hours after its run under a host load of 99-156 because the
 * state that named it no longer did. E2E cannot show these guards: the phone run that leaks needs a state lost
 * between commands, and a failure would surface hours later as host load. These tests run real processes shaped like
 * the reader (a Perl stand-in with pymobiledevice3's arguments) and only ever stop the ones they started.
 */
class SystemLogReaderLifetimeTest {
    private val started = mutableListOf<Process>()

    private val temporary = mutableListOf<Path>()

    @AfterTest
    fun stopStandIns() {
        started.forEach { process -> process.destroyForcibly() }
        temporary.forEach { directory -> directory.toFile().deleteRecursively() }
    }

    private fun start(command: List<String>): Process = ProcessBuilder(command).start().also { started.add(it) }

    /** A process whose arguments match the reader posato-control starts: `syslog live ... -e <filter>`. */
    private fun standInReader(): Process = start(
        listOf("/usr/bin/perl", "-e", "sleep 60", "syslog", "live", "--udid", "0000-TEST", "--format", "text") +
            listOf("-e", systemLogFilter(listOf("Posato"))),
    )

    @Test
    fun `given a settled reader no checkout names when reaping then only it is stopped`() {
        val stray = standInReader()
        val named = standInReader()
        val unrelated = start(listOf("/usr/bin/perl", "-e", "sleep 60", "syslog", "live"))
        val candidates = sequenceOf(stray, named, unrelated).map { it.toHandle() }

        val strays = strayReaders(candidates, named = setOf(named.pid()), startedBefore = Instant.now().plusSeconds(1))
        strays.forEach(TrackedProcess::stop)

        assertEquals(listOf(stray.pid()), strays.map { it.pid() })
        assertTrue(stray.waitFor(10, TimeUnit.SECONDS), "the stray reader still runs")
        assertTrue(named.isAlive, "the reader a checkout names was stopped")
        assertTrue(unrelated.isAlive, "a process that is not a reader was stopped")
    }

    @Test
    fun `given a reader younger than the settling time when reaping then it is left to its launch`() {
        val young = standInReader()

        assertTrue(strayReaders(sequenceOf(young.toHandle()), named = emptySet(), startedBefore = Instant.now().minusSeconds(60)).isEmpty())
    }

    @Test
    fun `given a reader nothing stops when its lifetime passes then it ends by itself`() {
        val directory = createTempDirectory("posato-system-log").also { temporary.add(it) }
        val pidFile = directory.resolve("pid")
        val reader = directory.resolve("pymobiledevice3").also { script ->
            script.writeText("#!/usr/bin/perl\nopen(my \$out, '>', '$pidFile'); print \$out \$\$; close(\$out); sleep 60;\n")
            script.toFile().setExecutable(true)
        }

        val process = start(systemLogReaderCommand(reader, "0000-TEST", systemLogFilter(listOf("Posato")), Duration.ofSeconds(1)))

        assertTrue(process.waitFor(15, TimeUnit.SECONDS), "the reader outlived its lifetime")
        assertFalse(process.isAlive)
        // `terminate` finds the reader by the pid launch saved, so the reader must keep the pid it started with.
        assertEquals(process.pid().toString(), pidFile.readText())
    }
}
