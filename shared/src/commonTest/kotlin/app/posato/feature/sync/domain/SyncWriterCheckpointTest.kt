package app.posato.feature.sync.domain

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlPreparedStatement
import app.posato.core.database.PosatoDatabase
import app.posato.feature.sync.FakeSyncCryptoProvider
import app.posato.feature.sync.data.CHECKPOINT_HIGHEST_KIND
import app.posato.feature.sync.data.CheckpointBundle
import app.posato.feature.sync.data.CheckpointChunk
import app.posato.feature.sync.data.CheckpointCodec
import app.posato.feature.sync.data.CheckpointState
import app.posato.feature.sync.data.ImmutableBytes
import app.posato.feature.sync.data.OpaqueTransportProgress
import app.posato.feature.sync.data.OpenCheckpointResult
import app.posato.feature.sync.data.OpenedCheckpoint
import app.posato.feature.sync.data.ReadCheckpointHeadResult
import app.posato.feature.sync.data.SealCheckpointResult
import app.posato.feature.sync.data.SqlSyncReplicaStore
import app.posato.feature.sync.data.SyncReplicaSnapshot
import app.posato.feature.sync.data.SyncStoreResult
import app.posato.feature.sync.testContext
import app.posato.feature.sync.testIdentifier
import app.posato.feature.sync.testOperation
import app.posato.feature.targets.data.createLocalPolicyTestDatabase
import app.posato.feature.targets.domain.ExactDomain
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * A merge is the one commit that changes a replica without an operation, so these tests pin what a later page or a
 * reopen relies on and no device run can produce on demand: key conflicts, staged authors the merge makes known,
 * covered redeliveries, carried bundles, and the stored form surviving a reopen (ADR 0006 checkpoint amendment,
 * "Merge" and "Covered operations").
 */
class SyncWriterCheckpointTest {
    private val provider = FakeSyncCryptoProvider()
    private val otherKey = checkNotNull(PublicSigningKey.fromBytes(ByteArray(SyncFormatLimits.PUBLIC_KEY_BYTES) { 8 }))
    private val otherProvider = FakeSyncCryptoProvider(otherKey)
    private val history = listOf(testOperation(1, 1, SyncOperationPayload.AuthorRegister)) +
        (2..6).map { sequence -> testOperation(sequence, sequence.toLong(), present("site-$sequence.example")) }

    @Test
    fun `given a new replica when a checkpoint is merged and the writer reopened then both show the full state and the token`() = runTest {
        val store = FakeSyncReplicaStore(snapshot())

        val merged = open(store).checkpoints.mergeCheckpoint(checkpointOf(history))
        val reopened = open(store)

        assertIs<CheckpointMergeResult.Merged>(merged)
        assertEquals(SyncReducer.reduce(history), reopened.projection())
        assertEquals(TOKEN, reopened.transportProgress)
        assertTrue(store.current.acceptedBundles.isEmpty())
    }

    @Test
    fun `given a merged checkpoint when its operations arrive again then the same key is skipped and another key conflicts`() = runTest {
        val store = FakeSyncReplicaStore(snapshot())
        val writer = open(store)
        writer.checkpoints.mergeCheckpoint(checkpointOf(history))

        val redelivered = writer.acceptRemotePage(history.map { operation -> remoteBundle(provider, operation).copyBytes() }, null)
        val forgedOperation = history[2].copy(publicSigningKey = otherKey, operationId = BundleId(testIdentifier(90)))
        val forged = writer.acceptRemotePage(listOf(remoteBundle(otherProvider, forgedOperation).copyBytes()), null)

        assertEquals(List(history.size) { RemoteStepKind.DUPLICATE }, assertIs<RemotePageResult.Accepted>(redelivered).kinds)
        assertEquals(RemoteAcceptanceFailure.SEQUENCE_CONFLICT, assertIs<RemotePageResult.Failure>(forged).reason)
        assertTrue(store.current.acceptedBundles.isEmpty())
    }

    @Test
    fun `given a replica holding an author with another key when a checkpoint names it then nothing is merged`() = runTest {
        val store = FakeSyncReplicaStore(acceptedSnapshot(otherProvider, listOf(history[0].copy(publicSigningKey = otherKey))))
        val before = store.current

        val result = open(store).checkpoints.mergeCheckpoint(checkpointOf(history))

        assertEquals(RemoteAcceptanceFailure.SEQUENCE_CONFLICT, assertIs<CheckpointMergeResult.Rejected>(result).reason)
        assertEquals(before, store.current)
    }

    @Test
    fun `given staged bundles of an author the checkpoint makes known when merged then the same key is promoted and another purged`() = runTest {
        val store = FakeSyncReplicaStore(snapshot())
        val writer = open(store)
        val next = testOperation(8, 8, present("next.example"))
        val forged = testOperation(9, 9, present("forged.example")).copy(publicSigningKey = otherKey)
        writer.acceptRemotePage(listOf(remoteBundle(provider, next).copyBytes(), remoteBundle(otherProvider, forged).copyBytes()), null)
        val gap = testOperation(7, 7, present("gap.example"))

        writer.checkpoints.mergeCheckpoint(checkpointOf(history, carried = listOf(gap)))

        assertEquals(SyncReducer.reduce(history + gap + next), writer.projection())
        assertTrue(store.current.stagedBundles.isEmpty())
        assertEquals(setOf(gap.operationId, next.operationId), store.current.acceptedBundles.keys)
    }

    @Test
    fun `given a held operation at a sequence a checkpoint covers with another operation when merged then it is rejected and nothing changes`() =
        runTest {
            val store = FakeSyncReplicaStore(snapshot())
            val writer = open(store)
            writer.checkpoints.mergeCheckpoint(checkpointOf(history.take(3)))
            val held = testOperation(50, 5, present("held.example"))
            writer.acceptRemotePage(listOf(remoteBundle(provider, held).copyBytes()), null)
            val before = store.current

            val result = writer.checkpoints.mergeCheckpoint(checkpointOf(history.take(5), id = 31))

            assertIs<CheckpointMergeResult.Rejected>(result)
            assertEquals(before, store.current)
            assertTrue(writer.isActive)
        }

    @Test
    fun `given a checkpoint already merged when merged again then it is rejected and nothing changes`() = runTest {
        val store = FakeSyncReplicaStore(snapshot())
        val writer = open(store)
        val checkpoint = checkpointOf(history)
        writer.checkpoints.mergeCheckpoint(checkpoint)
        val before = store.current

        assertIs<CheckpointMergeResult.Rejected>(writer.checkpoints.mergeCheckpoint(checkpoint))
        assertEquals(before, store.current)
        assertTrue(writer.isActive)
    }

    @Test
    fun `given a consumed replica that authored when it seals then a new replica that merges the checkpoint shows the same state`() = runTest {
        val store = FakeSyncReplicaStore(snapshot())
        val writer = open(store)
        val remote = history + testOperation(9, 2, present("held.example"), author = 2, physical = 9)
        writer.acceptRemotePage(remote.map { operation -> remoteBundle(provider, operation).copyBytes() }, TOKEN)
        writer.mutate(LocalSyncMutation.EnablePauseSets)
        writer.pendingBundles.forEach { bundle -> writer.acknowledgePublication(bundle) }

        val sealed = assertIs<CheckpointSealResult.Sealed>(writer.checkpoints.sealCheckpoint(writer.revision))
        val joined = open(FakeSyncReplicaStore(snapshot()))
        val head = checkNotNull(joined.checkpoints.readCheckpointHead(sealed.chunks.last().bundle.copyBytes()))
        val chunks = listOf(sealed.chunks.last().bundle.copyBytes()) + sealed.chunks.dropLast(1).map { chunk -> chunk.bundle.copyBytes() }
        val opened = joined.checkpoints.openCheckpoint(head, chunks)

        assertIs<CheckpointMergeResult.Merged>(joined.checkpoints.mergeCheckpoint(checkNotNull(opened)))
        assertEquals(writer.projection(), joined.projection())
        assertEquals(TOKEN, joined.transportProgress)
        assertTrue(sealed.headName in joined.checkpoints.checkpointHeadNames())
    }

    @Test
    fun `given pending bundles a later revision or no authoring in this process when sealing then it is refused`() = runTest {
        val store = FakeSyncReplicaStore(snapshot())
        val writer = open(store)
        writer.acceptRemotePage(history.map { operation -> remoteBundle(provider, operation).copyBytes() }, TOKEN)
        assertEquals(CheckpointSealResult.Refused, writer.checkpoints.sealCheckpoint(writer.revision))
        writer.mutate(LocalSyncMutation.EnablePauseSets)
        assertEquals(CheckpointSealResult.Refused, writer.checkpoints.sealCheckpoint(writer.revision))
        val revision = writer.revision
        writer.pendingBundles.forEach { bundle -> writer.acknowledgePublication(bundle) }

        assertEquals(CheckpointSealResult.Refused, writer.checkpoints.sealCheckpoint(revision))
        assertIs<CheckpointSealResult.Sealed>(writer.checkpoints.sealCheckpoint(writer.revision))
    }

    @Test
    fun `given a stop inside the merge commit on the SQL replica when reopened then neither state nor token was kept`() = runTest {
        val database = createLocalPolicyTestDatabase("checkpoint-merge-stop.db")
        val driver = database.openDriver()
        var stopping = true
        val stopped = object : SqlDriver by driver {
            override fun execute(
                identifier: Int?,
                sql: String,
                parameters: Int,
                binders: (SqlPreparedStatement.() -> Unit)?,
            ): QueryResult<Long> {
                if (stopping && sql.contains("INSERT INTO sync_replica_checkpoint")) throw CancellationException("Synthetic process stop")
                return driver.execute(identifier, sql, parameters, binders)
            }
        }
        val sql = SqlSyncReplicaStore(PosatoDatabase(stopped), StandardTestDispatcher(testScheduler), provider)
        val core = SyncOperationCore(sql, provider, SyncWallClock { NOW })
        try {
            val writer = assertIs<OpenSyncWriterResult.Success>(core.open(testContext, transportKey())).writer
            assertFailsWith<CancellationException> { writer.checkpoints.mergeCheckpoint(checkpointOf(history)) }
            stopping = false
            writer.close()

            val reopened = assertIs<OpenSyncWriterResult.Success>(core.open(testContext, transportKey())).writer
            val stored = assertIs<SyncStoreResult.Success<SyncReplicaSnapshot>>(sql.read(testContext)).value

            assertTrue(stored.checkpoints.isEmpty())
            assertEquals(null, stored.transportProgress)
            assertEquals(SyncReducer.reduce(emptyList()), reopened.projection())
        } finally {
            driver.close()
            database.delete()
        }
    }

    @Test
    fun `given a stored checkpoint whose state differs from its chunks when the writer opens then it fails closed`() = runTest {
        val store = FakeSyncReplicaStore(snapshot())
        open(store).checkpoints.mergeCheckpoint(checkpointOf(history))
        val merged = store.current.checkpoints.single()
        val altered = merged.copy(state = merged.state.copy(entries = merged.state.entries.drop(1)))
        val tampered = FakeSyncReplicaStore(store.current.copy(checkpoints = persistentListOf(altered)))

        val result = SyncOperationCore(tampered, provider, SyncWallClock { NOW }).open(testContext, transportKey())

        assertIs<OpenSyncWriterResult.Failure>(result)
    }

    private suspend fun open(store: FakeSyncReplicaStore): SyncWriter {
        val opened = SyncOperationCore(store, provider, SyncWallClock { NOW }).open(testContext, transportKey())
        return assertIs<OpenSyncWriterResult.Success>(opened).writer
    }

    private fun checkpointOf(
        operations: List<SyncOperation>,
        carried: List<SyncOperation> = emptyList(),
        id: Int = 30,
    ): OpenedCheckpoint {
        val writer = ReplicaReduction()
        operations.forEach(writer::apply)
        val state = CheckpointState(
            highestKind = CHECKPOINT_HIGHEST_KIND,
            greatestClock = (operations + carried).maxOf(SyncOperation::clock),
            authors = writer.checkpointExport.exportAuthors().map(::bundleOf),
            retired = emptyList(),
            entries = writer.checkpointExport.exportEntries(),
            carried = carried.map(::bundleOf),
            optional = emptyList(),
            token = ImmutableBytes(TOKEN.copyBytes()),
        )
        val codec = CheckpointCodec(FakeSyncCryptoProvider(random = Random(id)))
        val signingKey = checkNotNull(provider.createSigningKey())
        val sealed = codec.seal(
            state,
            state.greatestClock.physicalMillis,
            AuthorId(testIdentifier(10)),
            signingKey,
            transportKey(),
            testContext,
            testIdentifier(id),
        )
        val chunks = assertIs<SealCheckpointResult.Success>(sealed).chunks
        val head = assertIs<ReadCheckpointHeadResult.Success>(codec.readHead(chunks.last().bundle, testContext, transportKey())).head
        val ordered = listOf(chunks.last().bundle) + chunks.dropLast(1).map(CheckpointChunk::bundle)
        return assertIs<OpenCheckpointResult.Success>(codec.open(head, ordered, testContext, transportKey(), NOW)).checkpoint
    }

    private fun bundleOf(operation: SyncOperation): CheckpointBundle {
        return CheckpointBundle(remoteBundle(provider, operation), operation)
    }

    private fun present(website: String): SyncOperationPayload {
        return SyncOperationPayload.DomainPresent(checkNotNull(ExactDomain.restore(website)))
    }

    private companion object {
        const val NOW = 100L
        val TOKEN = checkNotNull(OpaqueTransportProgress.fromBytes(byteArrayOf(4, 5, 6)))
    }
}
