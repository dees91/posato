package app.posato.feature.sync.domain

import app.posato.feature.sync.testIdentifier
import app.posato.feature.sync.testOperation
import app.posato.feature.targets.domain.DailyLimit
import app.posato.feature.targets.domain.ExactDomain
import app.posato.feature.targets.domain.WebsiteWindow
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Kinds 23-25 in the full and the incremental reduction (ADR 0006 TARGETS-015 amendment): the combined 22/23
 * register, admission, and closes. Every expectation comes from the amendment's text; each case runs through
 * [SyncReducer] and through [ReplicaReduction] in both arrival orders.
 */
class SyncReducerBudgetTest {
    private val register = testOperation(1, 1, SyncOperationPayload.AuthorRegister)
    private val workSet = checkNotNull(PauseSetId.of(testIdentifier(80)))
    private val news = checkNotNull(ExactDomain.restore("news.example"))
    private val wwwNews = checkNotNull(ExactDomain.restore("www.news.example"))
    private val hourly = checkNotNull(WebsiteWindow.of(60, 5))
    private val half = checkNotNull(DailyLimit.of(30))
    private val quarter = checkNotNull(DailyLimit.of(15))

    private fun ops(vararg payloads: SyncOperationPayload): List<SyncOperation> {
        return listOf(register) +
            payloads.mapIndexed { index, payload -> testOperation(index + 2, index.toLong() + 2, payload, physical = CLOCK + index) }
    }

    private fun reductions(operations: List<SyncOperation>): List<SyncProjection> {
        return listOf(operations, operations.reversed()).flatMap { order ->
            val incremental = ReplicaReduction().also { reduction -> order.forEach(reduction::apply) }
            listOf(SyncReducer.reduce(order), incremental.projection())
        }
    }

    private fun SyncProjection.set(): SynchronizedPauseSet {
        return pauseSets.single { set -> set.setId == workSet }
    }

    private fun open(
        length: Int,
        applied: DailyLimit = half,
        domain: ExactDomain = news,
        date: Int = DAY,
    ): SyncOperationPayload {
        return SyncOperationPayload.BudgetWindowOpen(domain, START, date, length, applied)
    }

    private fun SyncProjection.admission(): List<Boolean> {
        return budgetWindows.map(app.posato.feature.targets.domain.BudgetWindow::admitted)
    }

    @Test
    fun `given a rule then a limit when reduced in any order then the website projects only the limit`() {
        val operations = ops(
            SyncOperationPayload.PauseSetPut(workSet, "Work"),
            SyncOperationPayload.DomainPresent(news, workSet),
            SyncOperationPayload.SetDomainWindow(workSet, news, hourly),
            SyncOperationPayload.SetDomainBudget(workSet, news, half),
        )

        reductions(operations).forEach { projection ->
            assertEquals(mapOf(news to half), projection.set().budgets)
            assertEquals(emptyMap(), projection.set().windows)
            assertEquals(setOf(news), projection.set().ruledDomains)
        }
    }

    @Test
    fun `given a limit then a later rule from a device that knows no limits when reduced then the rule replaces the limit`() {
        val operations = ops(
            SyncOperationPayload.PauseSetPut(workSet, "Work"),
            SyncOperationPayload.DomainPresent(news, workSet),
            SyncOperationPayload.SetDomainBudget(workSet, news, half),
            SyncOperationPayload.SetDomainWindow(workSet, news, hourly),
        )

        reductions(operations).forEach { projection ->
            assertEquals(mapOf(news to hourly), projection.set().windows)
            assertEquals(emptyMap(), projection.set().budgets)
        }
    }

    @Test
    fun `given a limit then a none of either kind when reduced then the website projects nothing`() {
        listOf(SyncOperationPayload.SetDomainWindow(workSet, news, null), SyncOperationPayload.SetDomainBudget(workSet, news, null)).forEach { none ->
            val operations = ops(
                SyncOperationPayload.PauseSetPut(workSet, "Work"),
                SyncOperationPayload.DomainPresent(news, workSet),
                SyncOperationPayload.SetDomainBudget(workSet, news, half),
                none,
            )

            reductions(operations).forEach { projection ->
                assertEquals(emptyMap(), projection.set().budgets)
                assertEquals(emptyMap(), projection.set().windows)
            }
        }
    }

    @Test
    fun `given a limit ordered before a removal of its website when the website is added again then it has no limit`() {
        val operations = ops(
            SyncOperationPayload.PauseSetPut(workSet, "Work"),
            SyncOperationPayload.DomainPresent(news, workSet),
            SyncOperationPayload.SetDomainBudget(workSet, news, half),
            SyncOperationPayload.DomainAbsent(news, workSet),
            SyncOperationPayload.DomainPresent(news, workSet),
        )

        reductions(operations).forEach { projection ->
            assertEquals(emptyMap(), projection.set().budgets)
            assertEquals(setOf(news), projection.set().ruledDomains)
        }
    }

    @Test
    fun `given a limit for a website absent from the set when reduced then nothing projects`() {
        val operations = ops(SyncOperationPayload.PauseSetPut(workSet, "Work"), SyncOperationPayload.SetDomainBudget(workSet, news, half))

        reductions(operations).forEach { projection -> assertEquals(emptyMap(), projection.set().budgets) }
    }

    @Test
    fun `given windows of one key and date when reduced then each is admitted while all earlier lengths with ignored ones fit its limit`() {
        val operations = ops(open(15), open(10), open(10), open(5), open(1, applied = checkNotNull(DailyLimit.of(60))))

        reductions(operations).forEach { projection ->
            assertEquals(listOf(true, true, false, false, true), projection.admission())
        }
    }

    @Test
    fun `given the www form and another date when reduced then the www form shares the key and the other date counts apart`() {
        val operations = ops(open(15, quarter), open(5, quarter, domain = wwwNews), open(15, quarter, date = DAY + 1))

        reductions(operations).forEach { projection ->
            assertEquals(listOf(true, false, true), projection.admission())
            assertEquals(listOf("news.example", "news.example", "news.example"), projection.budgetWindows.map { it.key })
        }
    }

    @Test
    fun `given a smaller applied limit on a later window when reduced then it is checked against its own limit`() {
        val operations = ops(open(15, checkNotNull(DailyLimit.of(60))), open(5, quarter))

        reductions(operations).forEach { projection -> assertEquals(listOf(true, false), projection.admission()) }
    }

    @Test
    fun `given an earlier window that arrives late when applied incrementally then a later window turns from admitted to ignored`() {
        val earlier = testOperation(2, 2, open(15, quarter), author = 10, physical = CLOCK)
        val later = testOperation(3, 2, open(10, quarter), author = 11, physical = CLOCK + 1)
        val laterRegister = testOperation(4, 1, SyncOperationPayload.AuthorRegister, author = 11)
        val reduction = ReplicaReduction()
        listOf(laterRegister, later, register).forEach(reduction::apply)

        assertEquals(listOf(true), reduction.projection().admission())

        reduction.apply(earlier)

        assertEquals(listOf(true, false), reduction.projection().admission())
        assertEquals(SyncReducer.reduce(listOf(register, laterRegister, earlier, later)), reduction.projection())
    }

    @Test
    fun `given a close ordered before its window or arriving before it when reduced then the window is closed`() {
        val window = testOperation(5, 3, open(15), physical = CLOCK + 10)
        val close = testOperation(6, 2, SyncOperationPayload.BudgetWindowClose(window.operationId), physical = CLOCK)
        val reduction = ReplicaReduction()
        listOf(register, close).forEach(reduction::apply)

        assertEquals(emptyList(), reduction.projection().budgetWindows)

        reduction.apply(window)

        assertEquals(listOf(true), reduction.projection().budgetWindows.map { it.closed })
        assertEquals(SyncReducer.reduce(listOf(register, close, window)), reduction.projection())
    }

    @Test
    fun `given a close naming a window nobody holds when reduced then nothing changes`() {
        val operations = ops(open(15), SyncOperationPayload.BudgetWindowClose(BundleId(testIdentifier(999))))

        reductions(operations).forEach { projection -> assertEquals(listOf(false), projection.budgetWindows.map { it.closed }) }
    }

    @Test
    fun `given a checkpoint of windows with an ignored one and a waiting close when merged elsewhere then admission and closes are the same`() {
        val operations = ops(open(15, quarter), open(10, quarter), SyncOperationPayload.BudgetWindowClose(BundleId(testIdentifier(999))))
        val writer = ReplicaReduction().also { reduction -> operations.forEach(reduction::apply) }
        val joiner = ReplicaReduction()

        joiner.merge(writer.checkpointExport.exportAuthors(), writer.checkpointExport.exportEntries())
        val waiting = testOperation(999, 5, open(5, quarter), physical = CLOCK + 20)

        assertEquals(writer.projection(), joiner.projection())
        listOf(writer, joiner).forEach { reduction -> reduction.apply(waiting) }
        assertEquals(listOf(true, false, false), joiner.projection().admission())
        assertEquals(listOf(false, false, true), joiner.projection().budgetWindows.map { it.closed })
        assertEquals(writer.projection(), joiner.projection())
    }

    private companion object {
        const val DAY: Int = 20_833
        const val START: Long = DAY * 86_400_000L + 11 * 3_600_000L
        const val CLOCK: Long = START + 1_000L
    }
}
