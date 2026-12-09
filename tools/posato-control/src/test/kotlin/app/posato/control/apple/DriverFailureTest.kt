package app.posato.control.apple

import app.posato.control.core.ErrorCode
import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DriverFailureTest {
    @Test
    fun `an automation mode timeout asks the owner to unlock the device`() {
        val log =
            """
            Testing started
            PosatoDriverUITests-Runner (1861) encountered an error (The test runner failed to initialize for UI testing. (Underlying Error: Timed out while enabling automation mode.))
            ** TEST EXECUTE FAILED **
            """.trimIndent()

        val failure = driverLogFailure(log)

        assertEquals(ErrorCode.DEVICE_AUTOMATION_LOCKED, failure?.code)
    }

    @Test
    fun `an ordinary failing log keeps the generic driver failure`() {
        assertNull(driverLogFailure("Testing failed:\n\tSome assertion\n** TEST EXECUTE FAILED **"))
    }

    @Test
    fun `a timeout before any test began says the phone may wait for its XCTest passcode, without claiming it`() {
        val log =
            """
            Writing result bundle at path:
            2026-01-01 10:00:00.000000+0100 PosatoDriverUITests-Runner[1:2] [Default] Running tests...
            """.trimIndent()

        val failure = driverTimeoutFailure(log, Duration.ofSeconds(120))

        assertNotEquals(ErrorCode.DEVICE_AUTOMATION_LOCKED, failure.code)
        assertTrue(failure.hint.orEmpty().contains("may wait for its XCTest passcode"), failure.hint)
    }

    @Test
    fun `a timeout inside a running test does not blame the passcode`() {
        val log =
            """
            2026-01-01 10:00:00.000000+0100 PosatoDriverUITests-Runner[1:2] [Default] Running tests...
            Test Case '-[PosatoDriverUITests.DriverTests testRunScenario]' started.
            """.trimIndent()

        val failure = driverTimeoutFailure(log, Duration.ofSeconds(120))

        assertFalse(failure.hint.orEmpty().contains("passcode"), failure.hint)
    }
}
