package app.posato.control.core

import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertTrue

class SubprocessTimeoutTest {
    @Test
    fun `a command that outlives its timeout keeps what it printed when asked to`() {
        val subprocess = Subprocess({}, Duration.ofSeconds(30))

        val output = subprocess.run(
            listOf("/bin/sh", "-c", "echo started; sleep 30"),
            timeout = Duration.ofSeconds(1),
            keepOutputOnTimeout = true,
        )

        assertTrue(output.timedOut)
        assertTrue(output.stdout.contains("started"), output.stdout)
    }
}
