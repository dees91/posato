package app.posato.feature.sync.domain

import app.posato.feature.sync.FakeSyncCryptoProvider
import app.posato.feature.sync.testContext
import app.posato.feature.sync.testIdentifier
import app.posato.feature.targets.domain.DailyLimit
import app.posato.feature.targets.domain.ExactDomain
import app.posato.feature.targets.domain.WebsiteWindow
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/**
 * Writer validation for kinds 23-25 (ADR 0006 TARGETS-015 amendment, **Writers**): a limit only for a website present
 * in a live set; a window named by the identifier the caller chose, never twice; a close only for a window open on the
 * writer's clock.
 */
class SyncWriterBudgetTest {
    private val news = checkNotNull(ExactDomain.restore("news.example"))
    private val half = checkNotNull(DailyLimit.of(30))
    private var now = START

    private suspend fun openWriter(store: FakeSyncReplicaStore): SyncWriter {
        return assertIs<OpenSyncWriterResult.Success>(
            SyncOperationCore(store, FakeSyncCryptoProvider(), SyncWallClock { now }).open(testContext, transportKey()),
        ).writer
    }

    private fun open(
        id: Int,
        length: Int = 5,
        date: Int = DAY,
        start: Long = START,
    ): LocalSyncMutation {
        return LocalSyncMutation.OpenBudgetWindow(testIdentifier(id), news, start, date, length, half)
    }

    @Test
    fun `given a present website with a rule when a limit is set and cleared then the register follows and both are authored`() = runTest {
        val writer = openWriter(FakeSyncReplicaStore(snapshot()))
        assertIs<LocalMutationResult.Success>(writer.mutate(LocalSyncMutation.PresentDomain(news, PauseSetId.FIRST)))
        assertIs<LocalMutationResult.Success>(writer.mutate(LocalSyncMutation.SetDomainWindow(news, PauseSetId.FIRST, WebsiteWindow.ALL.first())))

        val set = assertIs<LocalMutationResult.Success>(writer.mutate(LocalSyncMutation.SetDomainBudget(news, PauseSetId.FIRST, half)))
        assertEquals(mapOf(news to half), set.projection.pauseSets.single().budgets)
        assertEquals(emptyMap(), set.projection.pauseSets.single().windows)

        val cleared = assertIs<LocalMutationResult.Success>(writer.mutate(LocalSyncMutation.SetDomainBudget(news, PauseSetId.FIRST, null)))
        assertEquals(emptyMap(), cleared.projection.pauseSets.single().budgets)
    }

    @Test
    fun `given a website that is absent or a set that is not live when a limit is set then the writer refuses it`() = runTest {
        val unknownSet = checkNotNull(PauseSetId.of(testIdentifier(81)))
        listOf(
            LocalSyncMutation.SetDomainBudget(news, PauseSetId.FIRST, half),
            LocalSyncMutation.SetDomainBudget(news, unknownSet, half),
        ).forEach { invalid ->
            val store = FakeSyncReplicaStore(snapshot())
            val writer = openWriter(store)
            val before = store.current

            assertEquals(LocalMutationFailure.INVALID_MUTATION, assertIs<LocalMutationResult.Failure>(writer.mutate(invalid)).reason)
            assertEquals(before, store.current)
        }
    }

    @Test
    fun `given a window asked for with a chosen identifier when authored then the operation carries that identifier and opens`() = runTest {
        val store = FakeSyncReplicaStore(snapshot())
        val writer = openWriter(store)

        val opened = assertIs<LocalMutationResult.Success>(writer.mutate(open(500)))

        val window = opened.projection.budgetWindows.single()
        assertEquals(testIdentifier(500), window.id)
        assertEquals(true, window.isOpenAt(START))
        assertEquals(BundleId(testIdentifier(500)), store.current.acceptedBundles.keys.single { it == BundleId(testIdentifier(500)) })
    }

    @Test
    fun `given a held identifier or a window the format refuses when a window is asked for then the writer refuses it`() = runTest {
        val store = FakeSyncReplicaStore(snapshot())
        val writer = openWriter(store)
        assertIs<LocalMutationResult.Success>(writer.mutate(open(500)))
        val before = store.current

        listOf(open(500), open(501, length = 16), open(502, date = DAY + 2), open(503, length = 0)).forEach { invalid ->
            assertEquals(LocalMutationFailure.INVALID_MUTATION, assertIs<LocalMutationResult.Failure>(writer.mutate(invalid)).reason)
        }
        assertEquals(before, store.current)
    }

    @Test
    fun `given an open an ended and an unknown window when closed then only the open one is authored`() = runTest {
        val writer = openWriter(FakeSyncReplicaStore(snapshot()))
        assertIs<LocalMutationResult.Success>(writer.mutate(open(500, length = 15)))
        assertIs<LocalMutationResult.Success>(writer.mutate(open(501, length = 1)))
        now = START + 2 * MINUTE

        listOf(501, 999).forEach { id ->
            val refused = writer.mutate(LocalSyncMutation.CloseBudgetWindow(BundleId(testIdentifier(id))))
            assertEquals(LocalMutationFailure.INVALID_MUTATION, assertIs<LocalMutationResult.Failure>(refused).reason, "window $id")
        }
        val closed = assertIs<LocalMutationResult.Success>(writer.mutate(LocalSyncMutation.CloseBudgetWindow(BundleId(testIdentifier(500)))))

        assertEquals(listOf(true, false), closed.projection.budgetWindows.map { it.closed })
    }

    private companion object {
        const val DAY: Int = 20_833
        const val MINUTE: Long = 60_000L
        const val START: Long = DAY * 86_400_000L + 11 * 3_600_000L
    }
}
