package app.posato.control.model

import app.posato.control.core.ControlException
import app.posato.control.core.ErrorCode
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/**
 * A clock move outside the development profile's validity stops the iOS driver from launching, so the phone could not
 * be returned to automatic time. Both entry points, the `clock` command and a scenario `clock` step, must refuse such a
 * move against the host's clock before the driver runs; a device run cannot show the refusal without risking the phone.
 */
class ClockReachTest {
    private val now = LocalDateTime.of(2026, 12, 6, 21, 0)

    @Test
    fun `given network or a time within a week when checking then the request passes`() {
        assertEquals("network", ClockReach.request("network", now))
        assertEquals("2026-12-12T20:59", ClockReach.request("2026-12-12T20:59", now))
        assertEquals("2026-11-30T21:01", ClockReach.request("2026-11-30T21:01", now))
    }

    @Test
    fun `given a time a week or more away when checking then the request is refused`() {
        assertEquals(ErrorCode.USAGE, assertFailsWith<ControlException> { ClockReach.request("2027-01-02T08:15", now) }.code)
        assertEquals(ErrorCode.USAGE, assertFailsWith<ControlException> { ClockReach.request("2026-11-29T21:00", now) }.code)
    }

    @Test
    fun `given a scenario with a far clock step when checking then the scenario is refused`() {
        val scenario = Scenario(steps = listOf(Step(action = Actions.CLOCK, text = "2027-02-01T00:00")))
        assertEquals(ErrorCode.USAGE, assertFailsWith<ControlException> { ClockReach.requireWithinReach(scenario, now) }.code)
    }

    @Test
    fun `given malformed text when checking then the request is refused`() {
        assertEquals(ErrorCode.USAGE, assertFailsWith<ControlException> { ClockReach.request("tomorrow", now) }.code)
    }
}
