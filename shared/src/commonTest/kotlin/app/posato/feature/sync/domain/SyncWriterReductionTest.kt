package app.posato.feature.sync.domain

import app.posato.feature.sync.FakeSyncCryptoProvider
import app.posato.feature.sync.testContext
import app.posato.feature.sync.testOperation
import app.posato.feature.targets.domain.ExactDomain
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * The writer keeps its reduction in step with every checkpoint it adopts, including one it learns only by
 * reconciling a cancelled or ambiguous commit (bounded-join phase 1, `AC-01`). A reduction that missed such a commit
 * would show a stale projection and then reject or misapply the next page.
 */
class SyncWriterReductionTest {
    private val provider = FakeSyncCryptoProvider()

    @Test
    fun `given a remote page committed before a cancellation when reconciled then it and the next page match a full reduction`() = runTest {
        var cancelled = false
        val store = FakeSyncReplicaStore(
            initial = acceptedSnapshot(provider, listOf(testOperation(1, 1, SyncOperationPayload.AuthorRegister))),
            afterRemoteCommit = {
                if (!cancelled) {
                    cancelled = true
                    throw CancellationException("Synthetic cancellation after the remote commit")
                }
            },
        )
        val writer = open(store)

        assertFailsWith<CancellationException> {
            writer.acceptRemote(present(2, 2, "first.example"), RemoteTransportReceipt(null, false))
        }
        assertEquals(fullReduction(store), writer.projection())

        assertIs<RemoteAcceptanceResult.Accepted>(writer.acceptRemote(present(3, 3, "second.example"), RemoteTransportReceipt(null, false)))
        assertEquals(fullReduction(store), writer.projection())
        assertEquals(2, writer.projection().pauseSetDomains(PauseSetId.FIRST).size)
    }

    @Test
    fun `given an ambiguous local commit that was durable when reconciled then the projection matches a full reduction`() = runTest {
        val store = FakeSyncReplicaStore(snapshot(), localCommitMode = LocalCommitMode.AMBIGUOUS_EXACT)
        val writer = open(store)

        assertIs<LocalMutationResult.Success>(writer.mutate(LocalSyncMutation.PresentDomain(domain("ambiguous.example"), PauseSetId.FIRST)))

        assertEquals(fullReduction(store), writer.projection())
        assertEquals(listOf(domain("ambiguous.example")), writer.projection().pauseSetDomains(PauseSetId.FIRST))
    }

    @Test
    fun `given a local commit durable before a cancellation when reconciled then the frozen writer shows that commit`() = runTest {
        val store = FakeSyncReplicaStore(
            snapshot(),
            afterLocalCommit = { throw CancellationException("Synthetic cancellation after the local commit") },
        )
        val writer = open(store)

        assertFailsWith<CancellationException> {
            writer.mutate(LocalSyncMutation.PresentDomain(domain("cancelled.example"), PauseSetId.FIRST))
        }

        assertTrue(store.current.acceptedBundles.isNotEmpty())
        assertEquals(fullReduction(store), writer.projection())
    }

    private suspend fun open(store: FakeSyncReplicaStore): SyncWriter {
        return assertIs<OpenSyncWriterResult.Success>(
            SyncOperationCore(store, provider, SyncWallClock { 100 }).open(testContext, transportKey()),
        ).writer
    }

    private fun present(
        id: Int,
        sequence: Long,
        website: String,
    ): ByteArray {
        return remoteBundle(provider, testOperation(id, sequence, SyncOperationPayload.DomainPresent(domain(website)))).copyBytes()
    }

    private fun domain(website: String): ExactDomain {
        return checkNotNull(ExactDomain.restore(website))
    }

    private fun fullReduction(store: FakeSyncReplicaStore): SyncProjection {
        return SyncReducer.reduce(store.current.acceptedBundles.values.map { stored -> stored.operation })
    }
}
