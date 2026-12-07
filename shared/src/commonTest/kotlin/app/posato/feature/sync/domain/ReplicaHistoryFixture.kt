package app.posato.feature.sync.domain

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlCursor
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlPreparedStatement
import app.posato.core.database.PosatoDatabase
import app.posato.feature.schedules.domain.ScheduleDate
import app.posato.feature.sync.FakeSyncCryptoProvider
import app.posato.feature.sync.data.SqlSyncReplicaStore
import app.posato.feature.sync.data.SyncReplicaSnapshot
import app.posato.feature.sync.data.SyncStoreResult
import app.posato.feature.sync.testContext
import app.posato.feature.sync.testIdentifier
import app.posato.feature.sync.testOperation
import app.posato.feature.targets.data.createLocalPolicyTestDatabase
import app.posato.feature.targets.domain.ExactDomain
import kotlinx.coroutines.Dispatchers
import kotlin.random.Random
import kotlin.test.assertIs

/**
 * A SQL replica holding a long history shaped like years of use: many sessions and occurrence facts, and website
 * changes over a bounded set of domains. It counts every query that reads the replica's row tables.
 */
internal class ReplicaHistoryFixture(
    name: String,
    private val provider: FakeSyncCryptoProvider = FakeSyncCryptoProvider(random = Random(RANDOM_SEED)),
) {
    private val database = createLocalPolicyTestDatabase(name)
    private val driver = database.openDriver()
    var rowTableQueries = 0
        private set
    private val counting = object : SqlDriver by driver {
        override fun <R> executeQuery(
            identifier: Int?,
            sql: String,
            mapper: (SqlCursor) -> QueryResult<R>,
            parameters: Int,
            binders: (SqlPreparedStatement.() -> Unit)?,
        ): QueryResult<R> {
            if (ROW_TABLES.any(sql::contains)) rowTableQueries += 1
            return driver.executeQuery(identifier, sql, mapper, parameters, binders)
        }
    }
    val store = SqlSyncReplicaStore(PosatoDatabase(counting), Dispatchers.Default, provider)
    private var nextId = FIRST_ID

    /** Commits [count] operations of one author (its registration first) in large remote pages. */
    suspend fun seed(count: Int) {
        var snapshot = assertIs<SyncStoreResult.Success<SyncReplicaSnapshot>>(store.open(testContext)).value
        val operations = List(count) { index -> historyOperation(index) }
        operations.chunked(SEED_CHUNK).forEach { chunk ->
            val accepted = chunk.map { operation -> storedAcceptedBundle(provider, operation) }
            val clock = advanceRemoteClock(snapshot.clockState, chunk)
            snapshot = assertIs<SyncStoreResult.Success<SyncReplicaSnapshot>>(
                store.commitRemotePage(snapshot, accepted, emptyList(), emptySet(), clock, null),
            ).value
        }
    }

    suspend fun openWriter(): SyncWriter {
        val core = SyncOperationCore(store, provider, SyncWallClock { WALL_CLOCK })
        return assertIs<OpenSyncWriterResult.Success>(core.open(testContext, transportKey())).writer
    }

    /** A remote page of [size] operations by a new author, its registration first. */
    fun remotePage(size: Int): List<ByteArray> {
        val author = nextId++
        return List(size) { index ->
            val payload = if (index == 0) SyncOperationPayload.AuthorRegister else historyPayload(nextId)
            remoteBundle(provider, testOperation(nextId++, index + 1L, payload, author = author, physical = WALL_CLOCK - 1)).copyBytes()
        }
    }

    fun resetCount() {
        rowTableQueries = 0
    }

    fun close() {
        driver.close()
        database.delete()
    }

    private fun historyOperation(index: Int): SyncOperation {
        val payload = if (index == 0) SyncOperationPayload.AuthorRegister else historyPayload(index)
        return testOperation(nextId++, index + 1L, payload, author = HISTORY_AUTHOR, physical = index + 1L)
    }

    private fun historyPayload(index: Int): SyncOperationPayload {
        val session = SessionId(testIdentifier(SESSION_BASE + index))
        val occurrence = ScheduleOccurrenceRef(
            ScheduleSyncId(testIdentifier(SCHEDULE_ID)),
            ScheduleDate.ofEpochDay(FIRST_DAY + index),
        )
        return when (index % 5) {
            0 -> SyncOperationPayload.SessionStart(session, index * MINUTE, index * MINUTE + HOUR)
            1 -> SyncOperationPayload.SessionEnd(SessionId(testIdentifier(SESSION_BASE + index - 1)))
            2 -> SyncOperationPayload.ScheduleSkip(occurrence)
            3 -> SyncOperationPayload.DomainPresent(domain(index))
            else -> SyncOperationPayload.DomainAbsent(domain(index - 1))
        }
    }

    private fun domain(index: Int): ExactDomain {
        return checkNotNull(ExactDomain.restore("site${index % DOMAINS}.example"))
    }

    companion object {
        const val WALL_CLOCK: Long = 1_000_000_000_000L
        private const val FIRST_ID = 1_000
        private const val RANDOM_SEED = 7
        private const val HISTORY_AUTHOR = 10
        private const val SESSION_BASE = 5_000_000
        private const val SCHEDULE_ID = 700
        private const val DOMAINS = 50
        private const val FIRST_DAY = 20_000L
        private const val SEED_CHUNK = 500
        private const val MINUTE = 60_000L
        private const val HOUR = 3_600_000L
        private val ROW_TABLES = listOf("sync_accepted_bundle", "sync_staged_bundle", "sync_pending_bundle", "sync_terminal_expiry")
    }
}
