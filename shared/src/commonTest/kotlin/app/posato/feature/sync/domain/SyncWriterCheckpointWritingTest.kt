package app.posato.feature.sync.domain

import app.posato.feature.sync.FakeSyncCryptoProvider
import app.posato.feature.sync.data.OpaqueTransportProgress
import app.posato.feature.sync.testContext
import app.posato.feature.sync.testIdentifier
import app.posato.feature.sync.testOperation
import app.posato.feature.targets.domain.ExactDomain
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull

/**
 * What a written checkpoint carries must pass every reader check and rebuild the writer's state, or the day's head
 * name is spent on a checkpoint nobody can use (phase 2b review R1, R3, R6). Retirement and a fast clock cannot be
 * staged on demand on devices, so they are checked here.
 */
class SyncWriterCheckpointWritingTest {
    private val provider = FakeSyncCryptoProvider()
    private val others = listOf(testOperation(1, 1, SyncOperationPayload.AuthorRegister)) +
        (2..4).map { sequence -> testOperation(sequence, sequence.toLong(), present("site-$sequence.example")) }
    private val ownEarlier = listOf(
        testOperation(20, 1, SyncOperationPayload.AuthorRegister, author = OWN_EARLIER),
        testOperation(21, 2, present("own.example"), author = OWN_EARLIER),
    )
    private val heldAuthor = listOf(
        testOperation(30, 1, SyncOperationPayload.AuthorRegister, author = HELD),
        testOperation(31, 3, present("held.example"), author = HELD),
    )

    @Test
    fun `given own earlier incarnations when a written checkpoint is sealed then only a covered one retires and a joiner rebuilds the state`() =
        runTest {
            val writer = consumedWriter(others + ownEarlier + heldAuthor, wall = NOW)
            val own = setOf(AuthorId(testIdentifier(OWN_EARLIER)), AuthorId(testIdentifier(HELD)), AuthorId(testIdentifier(UNKNOWN)))

            val sealed = assertIs<CheckpointSealResult.Sealed>(writer.checkpoints.sealCheckpoint(writer.revision, own))
            val joinerStore = FakeSyncReplicaStore(snapshot())
            val joiner = join(sealed, wall = NOW, joinerStore)

            assertEquals(1, sealed.retired)
            assertEquals(3, sealed.authors)
            assertEquals(writer.projection(), joiner.projection())
            // The writer's operations the checkpoint covers arrive in the feed after it: covered duplicates, no change.
            joiner.acceptRemotePage((others + ownEarlier + heldAuthor).map { operation -> remoteBundle(provider, operation).copyBytes() }, LATER)
            assertEquals(writer.projection(), joiner.projection())
            // Every open checks the merged chunks again against the stored state.
            joiner.close()
            assertEquals(writer.projection(), open(joinerStore, NOW).projection())
        }

    @Test
    fun `given an author whose clock runs days ahead when a written checkpoint is sealed then its horizon is the writer's clock and a joiner opens it`() =
        runTest {
            val fast = listOf(testOperation(40, 1, SyncOperationPayload.AuthorRegister, author = FAST, physical = NOW + TEN_DAYS))
            val writer = consumedWriter(others + fast, wall = NOW)

            val sealed = assertIs<CheckpointSealResult.Sealed>(writer.checkpoints.sealCheckpoint(writer.revision, emptySet()))

            assertEquals(NOW, sealed.horizonMillis)
            assertEquals(writer.projection(), join(sealed, wall = NOW).projection())
        }

    /** A writer that received [remote] with a token, authored once, and published it. */
    private suspend fun consumedWriter(
        remote: List<SyncOperation>,
        wall: Long,
    ): SyncWriter {
        val writer = open(FakeSyncReplicaStore(snapshot()), wall)
        writer.acceptRemotePage(remote.map { operation -> remoteBundle(provider, operation).copyBytes() }, TOKEN)
        writer.mutate(LocalSyncMutation.EnablePauseSets)
        writer.pendingBundles.forEach { bundle -> writer.acknowledgePublication(bundle) }
        return writer
    }

    /** A new replica that opens [sealed] with every reader check and merges it. */
    private suspend fun join(
        sealed: CheckpointSealResult.Sealed,
        wall: Long,
        store: FakeSyncReplicaStore = FakeSyncReplicaStore(snapshot()),
    ): SyncWriter {
        val joiner = open(store, wall)
        val headBytes = sealed.chunks.last().bundle.copyBytes()
        val head = assertNotNull(joiner.checkpoints.readCheckpointHead(headBytes))
        val chunks = listOf(headBytes) + sealed.chunks.dropLast(1).map { chunk -> chunk.bundle.copyBytes() }
        val opened = assertNotNull(joiner.checkpoints.openCheckpoint(head, chunks))
        assertIs<CheckpointMergeResult.Merged>(joiner.checkpoints.mergeCheckpoint(opened))
        return joiner
    }

    private suspend fun open(
        store: FakeSyncReplicaStore,
        wall: Long,
    ): SyncWriter {
        val opened = SyncOperationCore(store, provider, SyncWallClock { wall }).open(testContext, transportKey())
        return assertIs<OpenSyncWriterResult.Success>(opened).writer
    }

    private fun present(website: String): SyncOperationPayload {
        return SyncOperationPayload.DomainPresent(checkNotNull(ExactDomain.restore(website)))
    }

    private companion object {
        const val NOW = 1_800_000_000_000L
        const val TEN_DAYS = 10 * 86_400_000L
        const val OWN_EARLIER = 3
        const val HELD = 4
        const val UNKNOWN = 77
        const val FAST = 5
        val TOKEN = checkNotNull(OpaqueTransportProgress.fromBytes(byteArrayOf(4, 5, 6)))
        val LATER = checkNotNull(OpaqueTransportProgress.fromBytes(byteArrayOf(7, 8, 9)))
    }
}
