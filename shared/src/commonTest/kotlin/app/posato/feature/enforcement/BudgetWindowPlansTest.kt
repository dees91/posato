package app.posato.feature.enforcement

import app.posato.feature.schedules.domain.OffsetScheduleZone
import app.posato.feature.sync.testIdentifier
import app.posato.feature.targets.domain.BudgetWindow
import app.posato.feature.targets.domain.DailyLimit
import app.posato.feature.targets.domain.WebsiteWindow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Open segments of budget windows in the per-website plans (ADR 0004 TARGETS-015 amendment). A wrong answer opens a
 * website outside its window, keeps it open after a close, lets another part's block lapse, or overflows the cap so
 * that the helper ignores the plan.
 */
class BudgetWindowPlansTest {
    private val zone = OffsetScheduleZone { 0L }
    private val half = checkNotNull(DailyLimit.of(30))
    private val hourly = checkNotNull(WebsiteWindow.of(60, 5))

    private fun window(
        id: Int,
        startMinute: Int,
        length: Int = 5,
        key: String = NEWS,
        admitted: Boolean = true,
        closed: Boolean = false,
    ): BudgetWindow {
        return BudgetWindow(testIdentifier(id), key, NOW + startMinute * MINUTE, DATE, length, 120, admitted, closed)
    }

    private fun budgeted(
        end: Long = NOW + 600 * MINUTE,
        held: Set<String> = setOf(NEWS),
    ): WindowPart {
        return WindowPart(end, held, emptyMap(), held.associateWith { half })
    }

    @Test
    fun `given an admitted open window when planned then the website is open from its start to its end and blocked around it`() {
        val plans = windowPlans(listOf(NEWS), listOf(budgeted()), listOf(window(1, startMinute = 10)), NOW)

        val plan = plans.single()
        assertEquals(listOf(NOW + 10 * MINUTE, NOW + 15 * MINUTE), plan.segments.map { it.untilEpochMillis })
        assertFalse(plan.isOpenAt(NOW + 10 * MINUTE - 1, zone))
        assertTrue(plan.isOpenAt(NOW + 10 * MINUTE, zone))
        assertTrue(plan.isOpenAt(NOW + 15 * MINUTE - 1, zone))
        assertFalse(plan.isOpenAt(NOW + 15 * MINUTE, zone))
        assertTrue(plan.isValid(NOW + 600 * MINUTE))
        assertEquals(NOW + 10 * MINUTE, plan.nextBoundary(NOW, zone))
        assertEquals(WindowStatus.OpenUntil(NOW + 15 * MINUTE), plan.status(NOW + 11 * MINUTE, zone))
    }

    @Test
    fun `given windows ignored closed ended of another key or an entry without a limit when planned then nothing opens`() {
        val windows = listOf(
            window(1, startMinute = 0, admitted = false),
            window(2, startMinute = 0, closed = true),
            window(3, startMinute = -20),
            window(4, startMinute = 0, key = "other.example"),
        )
        assertEquals(emptyList(), windowPlans(listOf(NEWS), listOf(budgeted()), windows, NOW))

        val unbudgeted = WindowPart(NOW + 600 * MINUTE, setOf(NEWS), emptyMap(), emptyMap())
        assertEquals(emptyList(), windowPlans(listOf(NEWS), listOf(unbudgeted), listOf(window(5, startMinute = 0)), NOW))
    }

    @Test
    fun `given a window outlasting its part when planned then it ends with the part`() {
        val plan = windowPlans(listOf(NEWS), listOf(budgeted(end = NOW + 3 * MINUTE)), listOf(window(1, startMinute = 0)), NOW).single()

        assertEquals(NOW + 3 * MINUTE, plan.segments.last().untilEpochMillis)
        assertTrue(plan.isValid(NOW + 3 * MINUTE))
    }

    @Test
    fun `given the www form listed and a window on its key when planned then both stored forms open`() {
        val www = "www.$NEWS"
        val plans = windowPlans(listOf(NEWS, www), listOf(budgeted(held = setOf(NEWS, www))), listOf(window(1, startMinute = 0)), NOW)

        assertEquals(listOf(NEWS, www), plans.map { it.domain }.sorted())
        plans.forEach { plan -> assertTrue(plan.isOpenAt(NOW + MINUTE, zone), plan.domain) }
    }

    @Test
    fun `given a second covering part that blocks or has a rule when planned then blocked wins and a rule narrows the window`() {
        val window = listOf(window(1, startMinute = 0, length = 15))
        val blocking = WindowPart(NOW + 600 * MINUTE, setOf(NEWS), emptyMap(), emptyMap())
        assertEquals(emptyList(), windowPlans(listOf(NEWS), listOf(budgeted(), blocking), window, NOW))

        val ruled = WindowPart(NOW + 600 * MINUTE, setOf(NEWS), mapOf(NEWS to hourly), emptyMap())
        val plan = windowPlans(listOf(NEWS), listOf(budgeted(), ruled), window, NOW).single()
        assertEquals(hourly, plan.segments.first().rule())
        assertEquals(NOW + 15 * MINUTE, plan.segments.first().untilEpochMillis)
        assertEquals(1, plan.segments.size)
    }

    @Test
    fun `given more open intervals than the cap when planned then touching ones merge and only the earliest eight are sent`() {
        val touching = listOf(window(1, startMinute = 0), window(2, startMinute = 5))
        val apart = (0 until 9).map { index -> window(10 + index, startMinute = 20 + index * 20) }

        val plan = windowPlans(listOf(NEWS), listOf(budgeted()), touching + apart, NOW).single()

        val openIntervals = plan.segments.count { segment -> segment.isOpen() }
        assertEquals(MAX_OPEN_INTERVALS, openIntervals)
        assertEquals(NOW + 10 * MINUTE, plan.segments.first().untilEpochMillis)
        assertTrue(plan.isOpenAt(NOW + (20 + 6 * 20) * MINUTE, zone))
        assertFalse(plan.isOpenAt(NOW + (20 + 7 * 20) * MINUTE, zone))
    }

    @Test
    fun `given plans of 38 and 39 segments when validated then the cap of the amendment holds`() {
        val segments = (1..39).map { index -> WindowSegment(NOW + index * MINUTE, if (index % 2 == 0) 1 else 0, if (index % 2 == 0) 1 else 0) }

        assertTrue(DomainWindowPlan(NEWS, segments.take(38)).isValid(NOW + 40 * MINUTE))
        assertFalse(DomainWindowPlan(NEWS, segments).isValid(NOW + 40 * MINUTE))
        assertFalse(DomainWindowPlan(NEWS, listOf(WindowSegment(NOW + MINUTE, 1, 2))).isValid(NOW + 40 * MINUTE))
    }

    @Test
    fun `given websites without limits or windows when planned with no budget input then the plans are those of TARGETS-013`() {
        val part = WindowPart(NOW + 600 * MINUTE, setOf(NEWS), mapOf(NEWS to hourly))

        assertEquals(windowPlans(listOf(NEWS), listOf(part)), windowPlans(listOf(NEWS), listOf(part), emptyList(), NOW))
        assertNull(windowPlans(listOf(NEWS), listOf(budgeted()), emptyList(), NOW).firstOrNull())
    }

    private companion object {
        const val NEWS: String = "news.example"
        const val MINUTE: Long = 60_000L
        const val DATE: Int = 20_833
        const val NOW: Long = DATE * 86_400_000L + 9 * 3_600_000L
    }
}
