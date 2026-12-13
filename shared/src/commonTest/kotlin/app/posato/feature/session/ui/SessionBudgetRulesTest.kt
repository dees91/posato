package app.posato.feature.session.ui

import app.posato.feature.enforcement.BudgetStatus
import app.posato.feature.enforcement.WebsiteBudget
import app.posato.feature.enforcement.nextBudgetChange
import app.posato.feature.targets.domain.DailyLimit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * What Session offers for a budgeted website while a manual session and a scheduled pause may both run (TARGETS-015).
 * A wrong answer offers a length the writer refuses, hides the rest below five minutes, asks for a window with a larger
 * limit than another running part allows, or offers one a part without a limit keeps blocked. The mock-up's rows are not
 * reachable through E2E for two concurrent parts with different limits within one run's budget.
 */
class SessionBudgetRulesTest {
    private val quarter = checkNotNull(DailyLimit.of(15))
    private val half = checkNotNull(DailyLimit.of(30))

    @Test
    fun `given 12 minutes left when choices are read then 5 and 10 are offered and 15 is disabled`() {
        val choices = budgetChoices(12)

        assertEquals(listOf(BudgetLength(5, true), BudgetLength(10, true), BudgetLength(15, false)), choices.lengths)
        assertNull(choices.rest)
    }

    @Test
    fun `given 3 minutes left when choices are read then only the rest is offered`() {
        val choices = budgetChoices(3)

        assertEquals(emptyList(), choices.lengths)
        assertEquals(3, choices.rest)
    }

    @Test
    fun `given exactly 5 minutes left when choices are read then 5 is offered and no rest`() {
        val choices = budgetChoices(5)

        assertEquals(listOf(BudgetLength(5, true), BudgetLength(10, false), BudgetLength(15, false)), choices.lengths)
        assertNull(choices.rest)
    }

    @Test
    fun `given a manual session and a schedule that budget a website differently when combined then the smaller limit and minutes apply`() {
        val manual = listOf(WebsiteBudget(NEWS, NEWS, half, BudgetStatus.MinutesLeft(20)))
        val scheduled = listOf(WebsiteBudget(NEWS, NEWS, quarter, BudgetStatus.MinutesLeft(5)))

        val combined = combinedBudgets(manual, setOf(NEWS), scheduled, setOf(NEWS))

        assertEquals(listOf(WebsiteBudget(NEWS, NEWS, quarter, BudgetStatus.MinutesLeft(5))), combined)
    }

    @Test
    fun `given a schedule that holds the website's www form without a limit when combined then no window can be asked for`() {
        val manual = listOf(WebsiteBudget(NEWS, NEWS, half, BudgetStatus.MinutesLeft(20)))

        val combined = combinedBudgets(manual, setOf(NEWS), emptyList(), setOf("www.$NEWS"))

        assertEquals(listOf(WebsiteBudget(NEWS, NEWS, half, BudgetStatus.CannotOpenNow(20), askable = false)), combined)
    }

    @Test
    fun `given one part that cannot open and another with minutes when combined then it cannot open now`() {
        val manual = listOf(WebsiteBudget(NEWS, NEWS, half, BudgetStatus.MinutesLeft(20)))
        val scheduled = listOf(WebsiteBudget(NEWS, NEWS, half, BudgetStatus.CannotOpenNow(20)))

        val combined = combinedBudgets(manual, setOf(NEWS), scheduled, setOf(NEWS))

        assertEquals(listOf(WebsiteBudget(NEWS, NEWS, half, BudgetStatus.CannotOpenNow(20))), combined)
    }

    @Test
    fun `given a subdomain with minutes when another part holds its parent without a limit then no window can be asked for in either direction`() {
        val mobile = "m.$NEWS"
        val budgeted = listOf(WebsiteBudget(mobile, mobile, half, BudgetStatus.MinutesLeft(20)))
        val blocked = listOf(WebsiteBudget(mobile, mobile, half, BudgetStatus.CannotOpenNow(20), askable = false))

        assertEquals(blocked, combinedBudgets(budgeted, setOf(mobile), emptyList(), setOf(NEWS)))
        assertEquals(blocked, combinedBudgets(emptyList(), setOf(NEWS), budgeted, setOf(mobile)))
    }

    @Test
    fun `given a subdomain with minutes when the other part's budgeted parent cannot open then no window can be asked for in either direction`() {
        val mobile = "m.$NEWS"
        val child = listOf(WebsiteBudget(mobile, mobile, half, BudgetStatus.MinutesLeft(20)))
        val open = WebsiteBudget(NEWS, NEWS, half, BudgetStatus.MinutesLeft(30))
        // Two schedules hold the parent, one without a limit; and the one schedule that limits it is on a break.
        val parents = listOf(open.copy(status = BudgetStatus.CannotOpenNow(30), askable = false), open.blocked())

        parents.forEach { parent ->
            val scheduledParent = combinedBudgets(child, setOf(mobile), listOf(parent), setOf(NEWS))
            val manualParent = combinedBudgets(listOf(parent), setOf(NEWS), child, setOf(mobile))

            assertEquals(BudgetStatus.CannotOpenNow(20), scheduledParent.single { it.key == mobile }.status)
            assertEquals(BudgetStatus.CannotOpenNow(20), manualParent.single { it.key == mobile }.status)
        }
        assertEquals(BudgetStatus.MinutesLeft(20), combinedBudgets(child, setOf(mobile), listOf(open), setOf(NEWS)).first().status)
    }

    @Test
    fun `given a website both parts budget when one part cannot open it then the merged budget gives the page no minutes`() {
        val spent = WebsiteBudget(NEWS, NEWS, half, BudgetStatus.UsedUp)
        val blocked = spent.copy(askable = false)

        assertNull(combinedBudgets(listOf(spent), setOf(NEWS), listOf(blocked), setOf(NEWS)).single().pageMinutes)
        assertNull(combinedBudgets(listOf(blocked), setOf(NEWS), listOf(spent), setOf(NEWS)).single().pageMinutes)
    }

    @Test
    fun `given websites only one part holds when combined then each keeps its own status`() {
        val manual = listOf(WebsiteBudget(NEWS, NEWS, half, BudgetStatus.UsedUp))
        val scheduled = listOf(WebsiteBudget(VIDEO, VIDEO, quarter, BudgetStatus.OpenUntil(NOW + MINUTE, 5, NOW - MINUTE)))

        val combined = combinedBudgets(manual, setOf(NEWS), scheduled, setOf(VIDEO))

        assertEquals(manual + scheduled, combined)
    }

    @Test
    fun `given an open window ending before midnight when the next change is read then it is the window's end`() {
        val budgets = listOf(
            WebsiteBudget(NEWS, NEWS, half, BudgetStatus.OpenUntil(NOW + 4 * MINUTE, 10, NOW - MINUTE)),
            WebsiteBudget(VIDEO, VIDEO, half, BudgetStatus.MinutesLeft(30)),
        )

        assertEquals(NOW + 4 * MINUTE, nextBudgetChange(budgets, NOW, NOW + 60 * MINUTE))
    }

    @Test
    fun `given budgets with no open window when the next change is read then it is midnight`() {
        val budgets = listOf(WebsiteBudget(NEWS, NEWS, half, BudgetStatus.UsedUp))

        assertEquals(NOW + 60 * MINUTE, nextBudgetChange(budgets, NOW, NOW + 60 * MINUTE))
    }

    @Test
    fun `given no budgeted website when the next change is read then nothing needs a refresh`() {
        assertNull(nextBudgetChange(emptyList(), NOW, NOW + 60 * MINUTE))
    }

    private companion object {
        const val NEWS = "news.example"
        const val VIDEO = "video.example"
        const val NOW = 1_790_000_000_000L
        const val MINUTE = 60_000L
    }
}
