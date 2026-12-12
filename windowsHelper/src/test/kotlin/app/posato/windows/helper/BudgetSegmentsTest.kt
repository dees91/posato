package app.posato.windows.helper

import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * Open segments of a budget window (TARGETS-015, ADR 0010 and ADR 0004 amendments): the pair 1/1 opens a host for
 * the whole segment whatever the wall clock, the plan cap grows to 38 segments, and the grammar's bound follows it.
 * A helper that read 1/1 as an invalid rule would keep the website blocked through the window; one that kept the old
 * cap would ignore a schedule-heavy plan with windows and block it too.
 */
class BudgetSegmentsTest {
    private val utc = ZoneId.of("UTC")
    private val hosts = listOf("example.com", "example.org")

    @Test
    fun `given an open segment when the clock is anywhere inside it then the host is open and blocked on both sides`() {
        // Blocked until 10:10, open (a 7-minute budget window) to 10:17, then blocked to the request's end.
        val plans = listOf(HostWindowPlan("example.com", listOf(segment(AT_1010, 0), segment(AT_1017, 1), segment(AT_1100, 0))))

        fun blocked(at: Long) = WindowPlans.blockedNow(hosts, plans, AT_1100, at, utc)

        assertEquals(hosts, blocked(AT_1010 - 1))
        assertEquals(listOf("example.org"), blocked(AT_1010))
        assertEquals(listOf("example.org"), blocked(AT_1010 + 3 * MINUTE + 17))
        assertEquals(listOf("example.org"), blocked(AT_1017 - 1))
        assertEquals(hosts, blocked(AT_1017))
    }

    @Test
    fun `given an open segment in an apply line when parsed and saved then it round trips`() {
        val line = "apply\ts\t$AT_1100\texample.com,example.org\t\texample.com=$AT_1010:0:0;$AT_1017:1:1;$AT_1100:0:0"
        val apply = assertIs<HelperRequest.Apply>(HelperRequest.parse(line))

        assertEquals(listOf(segment(AT_1010, 0), segment(AT_1017, 1), segment(AT_1100, 0)), apply.windows.single().segments)
        assertEquals(apply, HelperRequest.parse(HelperState(apply, null).encode().lines().first()))
    }

    @Test
    fun `given plans of 38 and 39 segments when evaluated in an open segment then only the capped one opens`() {
        val within = (1..37).map { index -> segment(AT_1000 + index, 0) } + segment(AT_1100, 1)
        val over = (1..38).map { index -> segment(AT_1000 + index, 0) } + segment(AT_1100, 1)
        val plans = listOf(HostWindowPlan("example.com", within), HostWindowPlan("example.org", over))

        assertEquals(listOf("example.org"), WindowPlans.blockedNow(hosts, plans, AT_1100, AT_1030, utc))
    }

    @Test
    fun `given segment counts around the grammar bound when parsed then 76 parse and 77 refuse the request`() {
        fun line(count: Int) = "apply\ts\t$AT_1100\texample.com\t\texample.com=" + (1..count).joinToString(";") { "${AT_1000 + it}:1:1" }

        assertNotNull(HelperRequest.parse(line(76)))
        assertNull(HelperRequest.parse(line(77)))
    }

    private fun segment(
        until: Long,
        code: Int,
    ) = WindowSegment(until, code, code)

    private companion object {
        const val MINUTE = 60_000L

        /** 2026-11-01 10:00 UTC and the instants after it. */
        const val AT_1000 = 1_793_613_600_000L
        const val AT_1010 = AT_1000 + 10 * MINUTE
        const val AT_1017 = AT_1000 + 17 * MINUTE
        const val AT_1030 = AT_1000 + 30 * MINUTE
        const val AT_1100 = AT_1000 + 60 * MINUTE
    }
}
