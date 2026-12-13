package app.posato.feature.sync.domain

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlPreparedStatement
import app.posato.core.database.PosatoDatabase
import app.posato.feature.sync.FakeSyncCryptoProvider
import app.posato.feature.sync.bootstrap.DayKeyedProvider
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
import app.posato.feature.sync.data.ReplicaBaseCodec
import app.posato.feature.sync.data.SealCheckpointResult
import app.posato.feature.sync.data.SqlSyncReplicaStore
import app.posato.feature.sync.data.SyncReplicaSnapshot
import app.posato.feature.sync.data.SyncReplicaStore
import app.posato.feature.sync.data.SyncStoreResult
import app.posato.feature.sync.testContext
import app.posato.feature.sync.testIdentifier
import app.posato.feature.sync.testOperation
import app.posato.feature.targets.data.createLocalPolicyTestDatabase
import app.posato.feature.targets.domain.DailyLimit
import app.posato.feature.targets.domain.ExactDomain
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Local compaction (bounded join phase 3) deletes accepted rows and keeps their effect as one authenticated base.
 * Devices cannot produce years of history, crash a transaction at a chosen statement, or tamper with a database on
 * demand, and a wrong cut shows only in rare histories, so these properties are pinned here: after compaction and a
 * reopen the replica evaluates like a full replay of everything it ever accepted, at every instant an evaluation may
 * run at, also after late operations; a stop inside the transaction keeps the old replica; a changed base fails the
 * open.
 */
class ReplicaCompactionTest {
    // The fake's own HMAC reads only the first 32 bytes of a message; the base MAC must cover all of them.
    private val provider = DayKeyedProvider(FakeSyncCryptoProvider())

    @Test
    fun `given random histories when compacted and reopened then every evaluation from H minus 24 h matches a full replay`() = runTest {
        repeat(RANDOM_HISTORIES) { seed ->
            val random = Random(seed)
            val history = PruningHistory(random)
            // The wall clock is sometimes behind the greatest clock, so `N` comes from either.
            val wall = history.operations.maxOf { operation -> operation.clock.physicalMillis } + random.nextLong(-2 * DAY_MILLIS, 2 * DAY_MILLIS)
            val store = FakeSyncReplicaStore(snapshot())
            val writer = open(store, wall)
            deliver(writer, history.operations, random)
            val keep = listOf(0L, 2 * DAY_MILLIS, 8 * DAY_MILLIS).random(random)

            val outcome = writer.checkpoints.compactReplica(CompactionPolicy(keepRecentMillis = keep, minimumRows = 1))
            val reopened = open(store, wall)
            val horizon = checkNotNull(store.current.base).horizonMillis

            val newest = minOf(wall, history.operations.maxOf { operation -> operation.clock.physicalMillis })

            assertEquals(CompactionOutcome.COMPACTED, outcome, "seed $seed")
            assertTrue(store.current.acceptedBundles.size < history.operations.size, "seed $seed rows")
            assertSameEvaluations("seed $seed", SyncReducer.reduce(history.operations), reopened.projection(), horizon, random, newest)
            assertEquals(writer.projection(), reopened.projection(), "seed $seed writer")

            val late = history.late(reopened.projection(), horizon)
            deliver(reopened, late, random)
            val all = history.operations + late
            assertSameEvaluations("seed $seed late", SyncReducer.reduce(all), reopened.projection(), horizon, random, newest)

            assertEquals(CompactionOutcome.COMPACTED, reopened.checkpoints.compactReplica(CompactionPolicy(keepRecentMillis = 0, minimumRows = 1)))
            val again = open(store, wall)
            val laterHorizon = checkNotNull(store.current.base).horizonMillis
            val laterNewest = minOf(wall, all.maxOf { operation -> operation.clock.physicalMillis })
            assertSameEvaluations("seed $seed again", SyncReducer.reduce(all), again.projection(), laterHorizon, random, laterNewest)
        }
    }

    @Test
    fun `given a compacted replica when its dropped operations arrive again then they are covered and nothing is stored`() = runTest {
        val store = FakeSyncReplicaStore(snapshot())
        val writer = open(store, NOW)
        val history = history(40)
        deliver(writer, history, Random(1))
        writer.checkpoints.compactReplica(EVERYTHING)
        val before = store.current

        val redelivered = writer.acceptRemotePage(history.map { operation -> remoteBundle(provider, operation).copyBytes() }, TOKEN)
        val storedAfterRedelivery = store.current.acceptedBundles
        val next = testOperation(900, history.size + 1L, present("next.example"), physical = NOW)
        val continued = writer.acceptRemotePage(listOf(remoteBundle(provider, next).copyBytes()), null)

        assertEquals(List(history.size) { RemoteStepKind.DUPLICATE }, assertIs<RemotePageResult.Accepted>(redelivered).kinds)
        assertEquals(before.acceptedBundles, storedAfterRedelivery)
        assertEquals(listOf(RemoteStepKind.ACCEPTED), assertIs<RemotePageResult.Accepted>(continued).kinds)
        assertEquals(SyncReducer.reduce(history + next).pauseSets, open(store, NOW).projection().pauseSets)
    }

    @Test
    fun `given rows of the last days and pending bundles when compacting then only older applied rows are dropped`() = runTest {
        val store = FakeSyncReplicaStore(snapshot())
        val writer = open(store, NOW)
        val old = history(30, physical = NOW - 20 * DAY_MILLIS)
        val recent = (1..5).map { index ->
            testOperation(800 + index, old.size + index.toLong(), present("recent-$index.example"), physical = NOW - DAY_MILLIS)
        }
        deliver(writer, old + recent, Random(2))

        val outcome = writer.checkpoints.compactReplica(CompactionPolicy(keepRecentMillis = 8 * DAY_MILLIS, minimumRows = 1))

        assertEquals(CompactionOutcome.COMPACTED, outcome)
        assertEquals(recent.map(SyncOperation::operationId).toSet(), store.current.acceptedBundles.keys)

        writer.mutate(LocalSyncMutation.EnablePauseSets)
        assertEquals(CompactionOutcome.NOT_READY, writer.checkpoints.compactReplica(EVERYTHING))
    }

    @Test
    fun `given fewer droppable rows than the minimum when compacting then nothing changes`() = runTest {
        val store = FakeSyncReplicaStore(snapshot())
        val writer = open(store, NOW)
        deliver(writer, history(10), Random(3))
        val before = store.current

        assertEquals(CompactionOutcome.NOT_DUE, writer.checkpoints.compactReplica(CompactionPolicy(keepRecentMillis = 0, minimumRows = 200)))
        assertEquals(before, store.current)
    }

    @Test
    fun `given a banked expiry of a session the compaction prunes when reopened then the open succeeds`() = runTest {
        val store = FakeSyncReplicaStore(snapshot())
        val writer = open(store, NOW)
        val register = testOperation(1, 1, SyncOperationPayload.AuthorRegister, physical = NOW - 61 * DAY_MILLIS)
        val starts = (1..4).map { index ->
            val start = NOW - (60 - index) * DAY_MILLIS
            testOperation(100 + index, index + 1L, SyncOperationPayload.SessionStart(session(index), start, start + HOUR_MILLIS), physical = start)
        }
        val latest = testOperation(200, starts.size + 2L, present("latest.example"), physical = NOW - HOUR_MILLIS)
        deliver(writer, listOf(register) + starts + latest, Random(4))
        assertTrue(writer.markTerminalExpiry(session(1)))

        assertEquals(CompactionOutcome.COMPACTED, writer.checkpoints.compactReplica(EVERYTHING))

        assertTrue(store.current.terminalExpiryFacts.isEmpty())
        assertEquals(setOf(session(3), session(4)), open(store, NOW).projection().eligibleSessionStarts.map { it.sessionId }.toSet())
    }

    @Test
    fun `given a compaction whose commit lands but is cancelled when the writer goes on then it adopts the compacted replica`() = runTest {
        var cancel = false
        val store = FakeSyncReplicaStore(snapshot(), afterRemoteCommit = { if (cancel) throw CancellationException("Synthetic stop") })
        val writer = open(store, NOW)
        val history = history(30)
        deliver(writer, history, Random(10))

        cancel = true
        assertFailsWith<CancellationException> { writer.checkpoints.compactReplica(EVERYTHING) }
        cancel = false
        val mutated = writer.mutate(LocalSyncMutation.EnablePauseSets)

        assertNotNull(store.current.base)
        assertIs<LocalMutationResult.Success>(mutated)
        assertEquals(SyncReducer.reduce(history).pauseSets, open(store, NOW).projection().pauseSets)
    }

    @Test
    fun `given a compacted replica with nothing more to drop when compacting again then nothing changes`() = runTest {
        val store = FakeSyncReplicaStore(snapshot())
        val writer = open(store, NOW)
        deliver(writer, history(30), Random(11))
        writer.checkpoints.compactReplica(EVERYTHING)
        val before = store.current

        assertEquals(CompactionOutcome.NOT_DUE, writer.checkpoints.compactReplica(EVERYTHING))
        assertEquals(before, store.current)
    }

    @Test
    fun `given a joiner whose checkpoint retired an author named by its entries when it compacts then it reopens`() = runTest {
        val store = FakeSyncReplicaStore(snapshot())
        val writer = open(store, NOW)
        val retiredAuthor = 20
        val retiredHistory = listOf(
            testOperation(500, 1, SyncOperationPayload.AuthorRegister, author = retiredAuthor, physical = NOW - 20 * DAY_MILLIS),
            testOperation(501, 2, present("retired.example"), author = retiredAuthor, physical = NOW - 20 * DAY_MILLIS + 1),
        )
        val covered = history(10)
        val checkpoint = checkpointOf(covered + retiredHistory, retired = AuthorId(testIdentifier(retiredAuthor)))
        assertIs<CheckpointMergeResult.Merged>(writer.checkpoints.mergeCheckpoint(checkpoint))
        val later = (1..10).map { index ->
            testOperation(600 + index, covered.size + index.toLong(), present("after-$index.example"), physical = NOW - 9 * DAY_MILLIS)
        }
        deliver(writer, later, Random(12))

        assertEquals(CompactionOutcome.COMPACTED, writer.checkpoints.compactReplica(EVERYTHING))
        assertEquals(SyncReducer.reduce(covered + retiredHistory + later).pauseSets, open(store, NOW).projection().pauseSets)
    }

    @Test
    fun `given a compacted replica whose token expired when it merges a newer checkpoint then it reopens with both`() = runTest {
        val store = FakeSyncReplicaStore(snapshot())
        val writer = open(store, NOW)
        val history = history(30)
        deliver(writer, history, Random(13))
        writer.checkpoints.compactReplica(EVERYTHING)
        val newer = (1..5).map { index ->
            testOperation(400 + index, history.size + index.toLong(), present("newer-$index.example"), physical = NOW - DAY_MILLIS)
        }

        assertIs<CheckpointMergeResult.Merged>(writer.checkpoints.mergeCheckpoint(checkpointOf(history + newer)))
        assertEquals(SyncReducer.reduce(history + newer).pauseSets, open(store, NOW).projection().pauseSets)
    }

    @Test
    fun `given a banked expiry of a pruned session that a merged checkpoint still holds when compacted then the open succeeds`() = runTest {
        val store = FakeSyncReplicaStore(snapshot())
        val writer = open(store, NOW)
        val register = testOperation(1, 1, SyncOperationPayload.AuthorRegister, physical = NOW - 61 * DAY_MILLIS)
        val starts = (1..4).map { index ->
            val start = NOW - (60 - index) * DAY_MILLIS
            testOperation(100 + index, index + 1L, SyncOperationPayload.SessionStart(session(index), start, start + HOUR_MILLIS), physical = start)
        }
        assertIs<CheckpointMergeResult.Merged>(writer.checkpoints.mergeCheckpoint(checkpointOf(listOf(register) + starts)))
        val latest = testOperation(200, starts.size + 2L, present("latest.example"), physical = NOW - HOUR_MILLIS)
        deliver(writer, listOf(latest), Random(14))
        assertTrue(writer.markTerminalExpiry(session(1)))

        assertEquals(CompactionOutcome.COMPACTED, writer.checkpoints.compactReplica(EVERYTHING))

        assertEquals(setOf(session(1)), store.current.terminalExpiryFacts)
        assertIs<OpenSyncWriterResult.Success>(SyncOperationCore(store, provider, SyncWallClock { NOW }).open(testContext, transportKey()))
    }

    @Test
    fun `given windows of old and recent dates when compacted then the base keeps none dated before the UTC day of N minus 2`() = runTest {
        val store = FakeSyncReplicaStore(snapshot())
        val writer = open(store, NOW)
        val newestDay = (NOW.floorDiv(DAY_MILLIS)).toInt()
        val windows = listOf(newestDay - 3, newestDay - 2, newestDay).mapIndexed { index, date ->
            val start = date * DAY_MILLIS - HOUR_MILLIS
            val open = SyncOperationPayload.BudgetWindowOpen(domain(0), start, date, 5, checkNotNull(DailyLimit.of(30)))
            testOperation(800 + index, 42L + index, open, physical = start + HOUR_MILLIS)
        }
        deliver(writer, history(40) + windows, Random(3))

        assertEquals(CompactionOutcome.COMPACTED, writer.checkpoints.compactReplica(EVERYTHING))
        val dates = checkNotNull(store.current.base).state.entries.mapNotNull { entry ->
            (entry.payload as? SyncOperationPayload.BudgetWindowOpen)?.date
        }

        assertEquals(listOf(newestDay - 2, newestDay), dates.sorted())
        assertEquals(listOf(newestDay - 2, newestDay), open(store, NOW).projection().budgetWindows.map { it.date })
    }

    @Test
    fun `given a base sealed by a release whose highest kind is 22 when the writer opens after the upgrade then it opens`() = runTest {
        val store = FakeSyncReplicaStore(snapshot())
        deliver(open(store, NOW), history(40), Random(6))
        open(store, NOW).checkpoints.compactReplica(EVERYTHING)
        val base = checkNotNull(store.current.base)
        val codec = ReplicaBaseCodec(provider)
        val older = codec.seal(testContext, transportKey(), base.horizonMillis, base.clock, base.state.copy(highestKind = 22))
        val unknownKind = base.state.copy(highestKind = CHECKPOINT_HIGHEST_KIND + 1)
        val newer = codec.seal(testContext, transportKey(), base.horizonMillis, base.clock, unknownKind)

        assertNull(newer)
        val upgraded = FakeSyncReplicaStore(store.current.copy(base = checkNotNull(older)))
        val opened = SyncOperationCore(upgraded, provider, SyncWallClock { NOW }).open(testContext, transportKey())
        assertEquals(SyncReducer.reduce(history(40)).pauseSets, assertIs<OpenSyncWriterResult.Success>(opened).writer.projection().pauseSets)
    }

    @Test
    fun `given a base changed outside the store when the writer opens then it fails closed`() = runTest {
        val store = FakeSyncReplicaStore(snapshot())
        deliver(open(store, NOW), history(40), Random(5))
        open(store, NOW).checkpoints.compactReplica(EVERYTHING)
        val base = checkNotNull(store.current.base)
        val changed = listOf(
            base.copy(state = base.state.copy(entries = base.state.entries.drop(1))),
            base.copy(horizonMillis = base.horizonMillis - 1),
            base.copy(clock = checkNotNull(base.clock.successor())),
            base.copy(mac = ImmutableBytes(ByteArray(32))),
        )

        changed.forEach { altered ->
            val tampered = FakeSyncReplicaStore(store.current.copy(base = altered))
            assertIs<OpenSyncWriterResult.Failure>(SyncOperationCore(tampered, provider, SyncWallClock { NOW }).open(testContext, transportKey()))
        }
        val otherKey = checkNotNull(TransportKey.fromBytes(ByteArray(SyncFormatLimits.TRANSPORT_KEY_BYTES) { 9 }))
        assertIs<OpenSyncWriterResult.Failure>(SyncOperationCore(store, provider, SyncWallClock { NOW }).open(testContext, otherKey))
    }

    @Test
    fun `given a joiner from a checkpoint when it compacts then its stored checkpoint is still opened and checked`() = runTest {
        val store = FakeSyncReplicaStore(snapshot())
        val writer = open(store, NOW)
        val covered = history(20)
        assertIs<CheckpointMergeResult.Merged>(writer.checkpoints.mergeCheckpoint(checkpointOf(covered)))
        val later = (1..20).map { index ->
            testOperation(700 + index, covered.size + index.toLong(), present("later-$index.example"), physical = NOW - 9 * DAY_MILLIS)
        }
        deliver(writer, later, Random(6))

        assertEquals(CompactionOutcome.COMPACTED, writer.checkpoints.compactReplica(EVERYTHING))
        assertEquals(SyncReducer.reduce(covered + later).pauseSets, open(store, NOW).projection().pauseSets)

        val merged = store.current.checkpoints.single()
        val altered = merged.copy(state = merged.state.copy(entries = merged.state.entries.drop(1)))
        val tampered = FakeSyncReplicaStore(store.current.copy(checkpoints = store.current.checkpoints.replacingAt(0, altered)))
        assertIs<OpenSyncWriterResult.Failure>(SyncOperationCore(tampered, provider, SyncWallClock { NOW }).open(testContext, transportKey()))
    }

    @Test
    fun `given a compacted replica that authored when it seals then a joiner of that checkpoint shows the same state`() = runTest {
        val store = FakeSyncReplicaStore(snapshot())
        val writer = open(store, NOW)
        deliver(writer, history(40), Random(7))
        writer.checkpoints.compactReplica(EVERYTHING)
        writer.mutate(LocalSyncMutation.EnablePauseSets)
        writer.pendingBundles.forEach { bundle -> writer.acknowledgePublication(bundle) }

        val sealed = assertIs<CheckpointSealResult.Sealed>(writer.checkpoints.sealCheckpoint(writer.revision))
        val joined = open(FakeSyncReplicaStore(snapshot()), NOW)
        val head = checkNotNull(joined.checkpoints.readCheckpointHead(sealed.chunks.last().bundle.copyBytes()))
        val chunks = listOf(sealed.chunks.last().bundle.copyBytes()) + sealed.chunks.dropLast(1).map { chunk -> chunk.bundle.copyBytes() }

        assertIs<CheckpointMergeResult.Merged>(joined.checkpoints.mergeCheckpoint(checkNotNull(joined.checkpoints.openCheckpoint(head, chunks))))
        assertEquals(writer.projection(), joined.projection())
    }

    @Test
    fun `given more than 2048 present domains when compacted then the capacity outcome and the sets stay`() = runTest {
        val store = FakeSyncReplicaStore(snapshot())
        val writer = open(store, NOW)
        val domains = (1..2_100).map { index ->
            testOperation(10_000 + index, index + 1L, present("cap-$index.example"), physical = NOW - 20 * DAY_MILLIS + index)
        }
        val history = listOf(testOperation(1, 1, SyncOperationPayload.AuthorRegister, physical = NOW - 21 * DAY_MILLIS)) + domains
        history.chunked(PAGE).forEach { page -> writer.acceptRemotePage(page.map { remoteBundle(provider, it).copyBytes() }, TOKEN) }
        val before = writer.projection()

        assertEquals(CompactionOutcome.COMPACTED, writer.checkpoints.compactReplica(EVERYTHING))
        val after = open(store, NOW).projection()

        assertTrue(before.domainCapacityRefused)
        assertEquals(SyncReducer.reduce(history), before)
        assertEquals(before, after)
    }

    @Test
    fun `given a stop inside the compaction transaction on the SQL replica when reopened then the replica is unchanged`() = runTest {
        listOf("DELETE FROM sync_accepted_bundle", "INSERT INTO sync_replica_base").forEach { statement ->
            withSqlReplica("compaction-stop.db", stopAt = statement) { store, stop ->
                val writer = openOn(store, NOW)
                deliver(writer, history(40), Random(8))
                val before = assertIs<SyncStoreResult.Success<SyncReplicaSnapshot>>(store.read(testContext)).value
                val projection = writer.projection()

                stop.armed = true
                assertFailsWith<CancellationException> { writer.checkpoints.compactReplica(EVERYTHING) }
                stop.armed = false
                writer.close()
                val reopened = openOn(store, NOW)

                val stored = assertIs<SyncStoreResult.Success<SyncReplicaSnapshot>>(store.read(testContext)).value
                assertEquals(before.acceptedBundles.keys, stored.acceptedBundles.keys)
                assertEquals(null, stored.base)
                assertEquals(projection, reopened.projection())
            }
        }
    }

    @Test
    fun `given a SQL replica when compacted then a reopen reads the base and the remaining rows and the store survives a restart`() = runTest {
        withSqlReplica("compaction-reopen.db") { store, _ ->
            val writer = openOn(store, NOW)
            val history = history(60)
            deliver(writer, history, Random(9))

            assertEquals(CompactionOutcome.COMPACTED, writer.checkpoints.compactReplica(EVERYTHING))
            writer.close()
            val reopened = openOn(store, NOW)
            val stored = assertIs<SyncStoreResult.Success<SyncReplicaSnapshot>>(store.read(testContext)).value

            assertTrue(stored.acceptedBundles.isEmpty())
            assertNotNull(stored.base)
            assertEquals(SyncReducer.reduce(history).pauseSets, reopened.projection().pauseSets)
        }
    }

    /** A checkpoint of [operations], sealed and opened as a joiner would, signed by their author 10. */
    private fun checkpointOf(
        operations: List<SyncOperation>,
        retired: AuthorId? = null,
    ): OpenedCheckpoint {
        val reduction = ReplicaReduction()
        operations.forEach(reduction::apply)
        val authors = reduction.checkpointExport.exportAuthors().filter { operation -> operation.authorId != retired }
        val entries = reduction.checkpointExport.exportEntries()
        val state = CheckpointState(
            highestKind = CHECKPOINT_HIGHEST_KIND,
            greatestClock = (entries.mapNotNull { entry -> entry.order?.clock } + authors.map(SyncOperation::clock)).max(),
            authors = authors.map { operation -> CheckpointBundle(remoteBundle(provider, operation), operation) },
            retired = listOfNotNull(retired),
            entries = entries,
            carried = emptyList(),
            optional = emptyList(),
            token = ImmutableBytes(TOKEN.copyBytes()),
        )
        val codec = CheckpointCodec(DayKeyedProvider(FakeSyncCryptoProvider(random = Random(operations.size))))
        val sealed = codec.seal(
            state,
            state.greatestClock.physicalMillis,
            AuthorId(testIdentifier(10)),
            checkNotNull(provider.createSigningKey()),
            transportKey(),
            testContext,
            testIdentifier(30 + operations.size),
        )
        val chunks = assertIs<SealCheckpointResult.Success>(sealed).chunks
        val head = assertIs<ReadCheckpointHeadResult.Success>(codec.readHead(chunks.last().bundle, testContext, transportKey())).head
        val ordered = listOf(chunks.last().bundle) + chunks.dropLast(1).map(CheckpointChunk::bundle)
        return assertIs<OpenCheckpointResult.Success>(codec.open(head, ordered, testContext, transportKey(), NOW)).checkpoint
    }

    private suspend fun open(
        store: FakeSyncReplicaStore,
        wall: Long,
    ): SyncWriter {
        return openOn(store, wall)
    }

    private suspend fun openOn(
        store: SyncReplicaStore,
        wall: Long,
    ): SyncWriter {
        val opened = SyncOperationCore(store, provider, SyncWallClock { wall }).open(testContext, transportKey())
        return assertIs<OpenSyncWriterResult.Success>(opened).writer
    }

    /** Registrations first, then every other operation shuffled over pages, so authors meet gaps and late fills. */
    private suspend fun deliver(
        writer: SyncWriter,
        operations: List<SyncOperation>,
        random: Random,
    ) {
        val (registrations, rest) = operations.partition { operation -> operation.authorSequence == 1L }
        (registrations + rest.shuffled(random)).chunked(PAGE).forEach { page ->
            val result = writer.acceptRemotePage(page.map { operation -> remoteBundle(provider, operation).copyBytes() }, TOKEN)
            assertIs<RemotePageResult.Accepted>(result)
        }
    }

    /** One author's registration and [count] website changes over a small pool, all at [physical]. */
    private fun history(
        count: Int,
        physical: Long = NOW - 20 * DAY_MILLIS,
    ): List<SyncOperation> {
        return listOf(testOperation(1, 1, SyncOperationPayload.AuthorRegister, physical = physical)) +
            (1..count).map { index ->
                val payload = if (index % 3 == 0) {
                    SyncOperationPayload.DomainAbsent(domain(index % 7))
                } else {
                    SyncOperationPayload.DomainPresent(domain(index % 7))
                }
                testOperation(100 + index, index + 1L, payload, physical = physical + index)
            }
    }

    private suspend fun TestScope.withSqlReplica(
        name: String,
        stopAt: String? = null,
        block: suspend (SqlSyncReplicaStore, StopSwitch) -> Unit,
    ) {
        val database = createLocalPolicyTestDatabase(name)
        val driver = database.openDriver()
        val stop = StopSwitch()
        val stopping = object : SqlDriver by driver {
            override fun execute(
                identifier: Int?,
                sql: String,
                parameters: Int,
                binders: (SqlPreparedStatement.() -> Unit)?,
            ): QueryResult<Long> {
                if (stop.armed && stopAt != null && sql.contains(stopAt)) throw CancellationException("Synthetic process stop")
                return driver.execute(identifier, sql, parameters, binders)
            }
        }
        try {
            block(SqlSyncReplicaStore(PosatoDatabase(stopping), StandardTestDispatcher(testScheduler), provider), stop)
        } finally {
            driver.close()
            database.delete()
        }
    }

    private class StopSwitch {
        var armed = false
    }

    private fun present(website: String): SyncOperationPayload {
        return SyncOperationPayload.DomainPresent(checkNotNull(ExactDomain.restore(website)))
    }

    private fun domain(index: Int): ExactDomain {
        return checkNotNull(ExactDomain.restore("pool-$index.example"))
    }

    private fun session(index: Int): SessionId {
        return SessionId(testIdentifier(SESSION_BASE + index))
    }

    private companion object {
        const val RANDOM_HISTORIES = 120
        const val PAGE = 100
        const val SESSION_BASE = 60_000
        const val HOUR_MILLIS = 3_600_000L
        const val DAY_MILLIS = 24 * HOUR_MILLIS
        val NOW = DAY_ONE + 60 * DAY_MILLIS
        val EVERYTHING = CompactionPolicy(keepRecentMillis = 0, minimumRows = 1)
        val TOKEN = checkNotNull(OpaqueTransportProgress.fromBytes(byteArrayOf(4, 5, 6)))
    }
}
