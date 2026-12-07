package app.posato.feature.sync.domain

import app.posato.feature.targets.domain.ExactDomain
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/**
 * A local edit and an incoming page must not read the replica's history once the writer is open (bounded-join
 * phase 1, `AC-02`): their cost may not grow with the age of the workspace.
 */
class SyncWriterHistoryCostTest {
    @Test
    fun `given a long history when a local edit and a remote page commit then no query reads the replica rows`() = runTest {
        val fixture = ReplicaHistoryFixture("history-cost.db")
        try {
            fixture.seed(HISTORY)
            val writer = fixture.openWriter()
            val domain = checkNotNull(ExactDomain.restore("edited.example"))

            fixture.resetCount()
            assertIs<LocalMutationResult.Success>(writer.mutate(LocalSyncMutation.PresentDomain(domain, PauseSetId.FIRST)))
            assertIs<LocalMutationResult.Success>(writer.mutate(LocalSyncMutation.RemoveDomain(domain, PauseSetId.FIRST)))
            assertEquals(0, fixture.rowTableQueries, "local edits")

            assertIs<RemotePageResult.Accepted>(writer.acceptRemotePage(fixture.remotePage(PAGE), null))
            assertEquals(0, fixture.rowTableQueries, "remote page")
            writer.close()
        } finally {
            fixture.close()
        }
    }

    private companion object {
        const val HISTORY = 2_000
        const val PAGE = 100
    }
}
