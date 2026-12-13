package app.posato.feature.sync.bootstrap

import app.posato.core.database.PosatoDatabase
import app.posato.feature.sync.domain.PauseSetId
import app.posato.feature.sync.domain.SyncOperation
import app.posato.feature.sync.domain.SyncOperationPayload
import app.posato.feature.sync.domain.SyncProjection
import app.posato.feature.sync.domain.SyncReducer
import app.posato.feature.sync.testContext
import app.posato.feature.sync.testIdentifier
import app.posato.feature.sync.testOperation
import app.posato.feature.targets.data.LocalPolicyResult
import app.posato.feature.targets.data.LocalTargetPolicyState
import app.posato.feature.targets.data.SqlLocalTargetPolicyStore
import app.posato.feature.targets.data.createLocalPolicyTestDatabase
import app.posato.feature.targets.data.pauseSetIntents
import app.posato.feature.targets.domain.DailyLimit
import app.posato.feature.targets.domain.ExactDomain
import app.posato.feature.targets.domain.LocalPauseSet
import app.posato.feature.targets.domain.PauseSets
import app.posato.feature.targets.domain.PolicySyncWrite
import app.posato.feature.targets.domain.SequencedPolicyIntent
import app.posato.feature.targets.domain.StoredPolicyIntent
import app.posato.feature.targets.domain.WebsiteWindow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Daily limits between this device and the workspace (ADR 0006 TARGETS-015 amendment). Failure modes: switching a
 * website between a rule and a limit authors the other kind's none after it, which clears the new choice through
 * the shared register; a limit is lost in storage; a received limit never reaches this device; or a local limit
 * overwrites the workspace's register at first link.
 */
class PolicyReconcilerBudgetTest {
    private val work = checkNotNull(PauseSetId.of(testIdentifier(80)))
    private val workspaceId = testContext.workspaceId.value.copyBytes()
    private val news = domain("news")
    private val mail = domain("mail")
    private val hourly = checkNotNull(WebsiteWindow.of(60, 5))
    private val half = checkNotNull(DailyLimit.of(30))
    private val hour = checkNotNull(DailyLimit.of(60))

    @Test
    fun `given a website switched between a rule and a limit when diffed then only the new choice is authored`() {
        val ruled = sets(LocalPauseSet(work, "Work", listOf(mail, news), windows = mapOf(news to hourly), budgets = mapOf(mail to half)))
        val switched = sets(LocalPauseSet(work, "Work", listOf(mail, news), windows = mapOf(mail to hourly), budgets = mapOf(news to hour)))
        val cleared = sets(LocalPauseSet(work, "Work", listOf(mail, news), windows = mapOf(news to hourly)))

        assertEquals(
            listOf(StoredPolicyIntent.SetWindow(mail, work, hourly), StoredPolicyIntent.SetBudget(news, work, hour)),
            pauseSetIntents(ruled, switched),
        )
        assertEquals(listOf<StoredPolicyIntent>(StoredPolicyIntent.SetBudget(mail, work, null)), pauseSetIntents(ruled, cleared))
        assertEquals(
            listOf<StoredPolicyIntent>(StoredPolicyIntent.RemoveDomain(mail, work)),
            pauseSetIntents(ruled, sets(LocalPauseSet(work, "Work", listOf(news), windows = mapOf(news to hourly)))),
        )
    }

    @Test
    fun `given limits and rules saved when read back then each stays with its set and website and a limit replaces a rule`() = runTest {
        withStore("budget-store.db") { store ->
            store.replaceLocal(
                LocalPauseSet(PauseSetId.FIRST, null, listOf(news)),
                LocalPauseSet(work, "Work", listOf(mail, news), budgets = mapOf(news to half)),
            )
            val replaced = checkNotNull(store.local().sets.withWindow(work, mail, hourly)?.withBudget(work, mail, hour))
            assertIs<LocalPolicyResult.Success<LocalTargetPolicyState>>(store.replaceSets(store.local().revision, replaced))

            val read = store.local().sets.sets
            assertEquals(mapOf(news to half, mail to hour), read.single { it.id == work }.budgets)
            assertEquals(emptyMap(), read.single { it.id == work }.windows)
            assertEquals(emptyMap(), read.single { it.id == PauseSetId.FIRST }.budgets)
        }
    }

    @Test
    fun `given a limit received for a live set when applied then this device keeps it and a queued edit wins over it`() = runTest {
        withStore("budget-apply.db") { store ->
            store.replaceLocal(LocalPauseSet(work, "Work", listOf(mail, news), windows = mapOf(news to hourly)))
            val projection = reduce(
                SyncOperationPayload.PauseSetPut(work, "Work"),
                SyncOperationPayload.DomainPresent(mail, work),
                SyncOperationPayload.DomainPresent(news, work),
                SyncOperationPayload.SetDomainWindow(work, news, hourly),
                SyncOperationPayload.SetDomainBudget(work, news, half),
                SyncOperationPayload.SetDomainBudget(work, mail, half),
            )
            assertIs<LocalPolicyResult.Success<Unit>>(
                store.recordIntents(PolicySyncWrite(workspaceId, listOf(StoredPolicyIntent.SetBudget(mail, work, null)))),
            )

            PolicyReconciler(store).apply(projection, null)

            val local = store.local().sets.sets.single { it.id == work }
            assertEquals(mapOf(news to half), local.budgets)
            assertEquals(emptyMap(), local.windows)
        }
    }

    @Test
    fun `given local limits at first link when seeded then only websites the workspace never ruled or limited publish theirs`() = runTest {
        withStore("budget-seed.db") { store ->
            store.replaceLocal(
                LocalPauseSet(
                    work,
                    "Work",
                    listOf(domain("fresh"), mail, news),
                    budgets = mapOf(
                        news to half,
                        mail to half,
                        domain("fresh") to hour,
                    ),
                ),
            )
            val projection = reduce(
                SyncOperationPayload.PauseSetPut(work, "Work"),
                SyncOperationPayload.DomainPresent(mail, work),
                SyncOperationPayload.DomainPresent(news, work),
                SyncOperationPayload.SetDomainWindow(work, mail, hourly),
                SyncOperationPayload.SetDomainBudget(work, news, null),
            )

            assertIs<LocalPolicyResult.Success<Unit>>(PolicyReconciler(store).seedLocalExtras(workspaceId, projection))

            val pending = store.pending()
            assertEquals(listOf(StoredPolicyIntent.SetBudget(domain("fresh"), work, hour)), pending.filterIsInstance<StoredPolicyIntent.SetBudget>())
            assertTrue(
                pending.indexOf(StoredPolicyIntent.PresentDomain(domain("fresh"), work)) <
                    pending.indexOf(StoredPolicyIntent.SetBudget(domain("fresh"), work, hour)),
            )
        }
    }

    private fun domain(label: String): ExactDomain {
        return checkNotNull(ExactDomain.restore("$label.example"))
    }

    private fun sets(vararg sets: LocalPauseSet): PauseSets {
        return checkNotNull(PauseSets.of(sets.toList(), null))
    }

    private fun reduce(vararg payloads: SyncOperationPayload): SyncProjection {
        val register = testOperation(1, 1, SyncOperationPayload.AuthorRegister)
        val operations: List<SyncOperation> = listOf(register) +
            payloads.mapIndexed { index, payload -> testOperation(index + 2, index.toLong() + 2, payload) }
        return SyncReducer.reduce(operations)
    }

    private suspend fun SqlLocalTargetPolicyStore.replaceLocal(vararg sets: LocalPauseSet) {
        val revision = local().revision
        assertIs<LocalPolicyResult.Success<LocalTargetPolicyState>>(replaceSets(revision, checkNotNull(PauseSets.of(sets.toList(), null))))
    }

    private suspend fun SqlLocalTargetPolicyStore.local(): LocalTargetPolicyState {
        return assertIs<LocalPolicyResult.Success<LocalTargetPolicyState>>(read()).value
    }

    private suspend fun SqlLocalTargetPolicyStore.pending(): List<StoredPolicyIntent> {
        return assertIs<LocalPolicyResult.Success<List<SequencedPolicyIntent>>>(readIntents()).value.map(SequencedPolicyIntent::intent)
    }

    private suspend fun withStore(
        name: String,
        block: suspend (SqlLocalTargetPolicyStore) -> Unit,
    ) {
        val testDatabase = createLocalPolicyTestDatabase(name)
        val driver = testDatabase.openDriver()
        try {
            block(SqlLocalTargetPolicyStore(PosatoDatabase(driver), Dispatchers.Default))
        } finally {
            driver.close()
            testDatabase.delete()
        }
    }
}
