package app.posato.feature.enforcement

import app.posato.feature.sync.testIdentifier
import app.posato.feature.targets.domain.BudgetWindow
import app.posato.feature.targets.domain.DailyLimit
import app.posato.feature.targets.domain.WebsiteWindow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * What Session and the Mac page say about a budgeted website, and the window a press may ask for (TARGETS-015,
 * ADR 0006 amendment **Writers**). A wrong answer offers a window that would stay blocked, spends minutes that are
 * not left, or hides that a limit is used up.
 */
class BudgetStatusTest {
    private val quarter = checkNotNull(DailyLimit.of(15))
    private val half = checkNotNull(DailyLimit.of(30))
    private val hour = checkNotNull(DailyLimit.of(60))

    private fun part(
        limits: Map<String, DailyLimit> = mapOf(NEWS to half),
        rules: Map<String, WebsiteWindow> = emptyMap(),
        held: Set<String> = limits.keys + rules.keys,
    ): WindowPart {
        return WindowPart(NOW + 600 * MINUTE, held, rules, limits)
    }

    private fun window(
        id: Int,
        startMinute: Int,
        length: Int,
        date: Int = DATE,
        admitted: Boolean = true,
        closed: Boolean = false,
    ): BudgetWindow {
        return BudgetWindow(testIdentifier(id), NEWS, NOW + startMinute * MINUTE, date, length, 30, admitted, closed)
    }

    private fun statusOf(
        parts: List<WindowPart>,
        windows: List<BudgetWindow> = emptyList(),
        breakRunning: Boolean = false,
    ): WebsiteBudget? {
        return websiteBudgets(parts, windows, NOW, DATE, breakRunning).singleOrNull()
    }

    @Test
    fun `given windows of the date with ignored and closed ones and one of another date when read then every window of the date counts`() {
        val windows = listOf(
            window(1, startMinute = -60, length = 10),
            window(2, startMinute = -50, length = 15, admitted = false),
            window(3, startMinute = -40, length = 5, closed = true),
            window(4, startMinute = -1_500, length = 15, date = DATE - 1),
        )

        val budget = checkNotNull(statusOf(listOf(part(limits = mapOf(NEWS to hour))), windows))

        assertEquals(hour, budget.limit)
        assertEquals(BudgetStatus.MinutesLeft(30), budget.status)
    }

    @Test
    fun `given an open window when read then it is open since its start until its end with the minutes left`() {
        val budget = checkNotNull(statusOf(listOf(part()), listOf(window(1, startMinute = -2, length = 10))))

        assertEquals(BudgetStatus.OpenUntil(NOW + 8 * MINUTE, 20, NOW - 2 * MINUTE), budget.status)
    }

    @Test
    fun `given the whole limit spent when read then it is used up`() {
        val windows = listOf(window(1, startMinute = -60, length = 15), window(2, startMinute = -30, length = 15))

        assertEquals(BudgetStatus.UsedUp, checkNotNull(statusOf(listOf(part()), windows)).status)
    }

    @Test
    fun `given a break or a part without a limit or a part with a rule when read then no window can open now`() {
        val blocking = part(limits = emptyMap(), held = setOf(NEWS))
        val ruled = part(limits = emptyMap(), rules = mapOf(NEWS to WebsiteWindow.ALL.first()))

        assertEquals(BudgetStatus.CannotOpenNow(30), checkNotNull(statusOf(listOf(part()), breakRunning = true)).status)
        assertEquals(BudgetStatus.CannotOpenNow(30), checkNotNull(statusOf(listOf(part(), blocking))).status)
        assertEquals(BudgetStatus.CannotOpenNow(30), checkNotNull(statusOf(listOf(part(), ruled))).status)
    }

    /** TARGETS-014: a parent entry covers its subdomains, so one without a limit keeps a budgeted subdomain blocked. */
    @Test
    fun `given a parent entry without a limit beside a budgeted subdomain when read then no window can open for the subdomain`() {
        val sameSet = part(limits = mapOf("m.$NEWS" to half), held = setOf(NEWS, "m.$NEWS"))
        val otherSet = part(limits = emptyMap(), held = setOf(NEWS))

        listOf(listOf(sameSet), listOf(part(limits = mapOf("m.$NEWS" to half)), otherSet)).forEach { parts ->
            val budget = checkNotNull(statusOf(parts))
            assertEquals("m.$NEWS", budget.key)
            assertEquals(BudgetStatus.CannotOpenNow(30), budget.status)
            assertNull(budget.pageMinutes)
        }
    }

    /** ADR 0004 TARGETS-015 amendment: the minutes reach the page only while a window could be asked for. */
    @Test
    fun `given the limit spent while another part keeps the website blocked when read then the page says nothing`() {
        val blocking = part(limits = emptyMap(), held = setOf(NEWS))
        val spent = listOf(window(1, startMinute = -60, length = 15), window(2, startMinute = -30, length = 15))

        assertNull(checkNotNull(statusOf(listOf(part(), blocking), spent)).pageMinutes)
        assertNull(checkNotNull(statusOf(listOf(part()), spent, breakRunning = true)).pageMinutes)
        assertEquals(0, checkNotNull(statusOf(listOf(part()), spent)).pageMinutes)
    }

    @Test
    fun `given a website held with its www form when the page minutes are composed then every held entry of the key carries them`() {
        val both = part(limits = mapOf(NEWS to half, "www.$NEWS" to half), held = setOf(NEWS, "www.$NEWS", "other.example"))
        val budgets = websiteBudgets(listOf(both), listOf(window(1, startMinute = -60, length = 10)), NOW, DATE, breakRunning = false)

        assertEquals(
            mapOf(NEWS to 20, "www.$NEWS" to 20),
            pageMinutes(listOf(NEWS, "www.$NEWS", "other.example"), budgets),
        )
    }

    @Test
    fun `given two parts that budget the website differently when read then the smallest limit applies`() {
        val budget = checkNotNull(statusOf(listOf(part(), part(limits = mapOf(NEWS to quarter)))))

        assertEquals(quarter, budget.limit)
        assertEquals(BudgetStatus.MinutesLeft(15), budget.status)
    }

    @Test
    fun `given a website listed with its www form when read then one budget row covers the key`() {
        val both = part(limits = mapOf(NEWS to half, "www.$NEWS" to half))

        assertEquals(listOf(NEWS), websiteBudgets(listOf(both), emptyList(), NOW, DATE, breakRunning = false).map { it.domain })
    }

    @Test
    fun `given the minutes left when a length is asked then it fits and the rest is offered only below fifteen and never as zero`() {
        assertEquals(10, budgetWindowLength(asked = 10, minutesLeft = 30))
        assertNull(budgetWindowLength(asked = 15, minutesLeft = 12))
        assertEquals(12, budgetWindowLength(asked = null, minutesLeft = 12))
        assertEquals(3, budgetWindowLength(asked = null, minutesLeft = 3))
        assertNull(budgetWindowLength(asked = null, minutesLeft = 30))
        assertNull(budgetWindowLength(asked = null, minutesLeft = 0))
        assertNull(budgetWindowLength(asked = 7, minutesLeft = 30))
    }

    private companion object {
        const val NEWS: String = "news.example"
        const val MINUTE: Long = 60_000L
        const val DATE: Int = 20_833
        const val NOW: Long = DATE * 86_400_000L + 9 * 3_600_000L
    }
}
