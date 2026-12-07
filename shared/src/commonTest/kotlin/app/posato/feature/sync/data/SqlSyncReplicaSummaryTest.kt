package app.posato.feature.sync.data

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlPreparedStatement
import app.posato.core.database.PosatoDatabase
import app.posato.feature.sync.FakeSyncCryptoProvider
import app.posato.feature.sync.domain.EncryptedBundle
import app.posato.feature.sync.domain.HybridLogicalClock
import app.posato.feature.sync.domain.SessionId
import app.posato.feature.sync.domain.StateEntry
import app.posato.feature.sync.domain.SyncOperationPayload
import app.posato.feature.sync.domain.remoteBundle
import app.posato.feature.sync.domain.transportKey
import app.posato.feature.sync.testContext
import app.posato.feature.sync.testIdentifier
import app.posato.feature.sync.testOperation
import app.posato.feature.sync.testTransportProgress
import app.posato.feature.targets.data.LocalPolicyTestDatabase
import app.posato.feature.targets.data.createLocalPolicyTestDatabase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs

/**
 * The replica's durable summary (bounded-join phase 1, `AC-03`): a store call trusts its last snapshot only while
 * the state row matches it, so the summary must follow every row a transaction really changes, survive the
 * migration of a replica the previous release wrote, and expose at the next open a row changed outside the store.
 */
class SqlSyncReplicaSummaryTest {
    private val provider = FakeSyncCryptoProvider()

    @Test
    fun `given a replica the previous release left without a summary when opened then it opens unchanged and gains one`() = runTest {
        withDatabase("summary-migration.db") { database ->
            lateinit var populated: SyncReplicaSnapshot
            database.reopen { driver -> populated = populate(store(driver)) }
            database.reopen { driver ->
                driver.execute(null, "UPDATE sync_replica_state SET summary_revision = NULL, content_rows = NULL, content_digest = NULL", 0)
            }

            database.reopen { driver ->
                assertEquals(populated, opened(store(driver)))
                assertEquals(listOf(populated.revision, ROWS), summary(driver))
            }
            database.reopen { driver -> assertEquals(populated, opened(store(driver))) }
        }
    }

    @Test
    fun `given a database at the previous schema version with a replica when migrated then the replica opens`() = runTest {
        withDatabase("summary-schema.db") { database ->
            database.openDriverAt(PREVIOUS_SCHEMA_VERSION).use { driver ->
                PosatoDatabase(driver).syncReplicaQueries.insertSyncReplicaState(
                    workspace_id = testContext.workspaceId.value.copyBytes(),
                    transport_epoch_id = testContext.transportEpochId.value.copyBytes(),
                    key_epoch_id = testContext.keyEpochId.value.copyBytes(),
                )
            }

            database.reopen { driver ->
                assertEquals(0, opened(store(driver)).revision)
                assertEquals(listOf(0L, 0L), summary(driver))
            }
        }
    }

    @Test
    fun `given a row or summary changed outside a store call when reopened then the open fails closed`() = runTest {
        listOf<Pair<String, suspend (SqlDriver) -> Unit>>(
            "inserted accepted" to { driver ->
                driver.insertAccepted(prepared(9, 3, SyncOperationPayload.ApplicationPolicyAbsent))
            },
            "deleted pending" to { driver -> driver.execute(null, "DELETE FROM sync_pending_bundle", 0) },
            "deleted expiry" to { driver -> driver.execute(null, "DELETE FROM sync_terminal_expiry", 0) },
            "summary ahead of the rows" to { driver ->
                driver.execute(null, "UPDATE sync_replica_state SET summary_revision = revision + 1", 0)
            },
        ).forEachIndexed { index, (name, tamper) ->
            withDatabase("summary-tamper-$index.db") { database ->
                database.reopen { driver -> populate(store(driver)) }
                database.reopen { driver -> tamper(driver) }

                database.reopen { driver ->
                    assertEquals(SyncStoreFailure.CORRUPTION, assertIs<SyncStoreResult.Failure>(store(driver).open(testContext)).reason, name)
                }
            }
        }
    }

    @Test
    fun `given a merged checkpoint when reopened then it is kept and a deleted checkpoint row fails the open closed`() = runTest {
        withDatabase("summary-checkpoint.db") { database ->
            lateinit var merged: SyncReplicaSnapshot
            database.reopen { driver ->
                val populated = populate(store(driver))
                val committed = store(driver).commitRemotePage(
                    populated,
                    emptyList(),
                    emptyList(),
                    emptySet(),
                    populated.clockState,
                    null,
                    mergedCheckpoint(),
                )
                merged = success(committed)
            }

            database.reopen { driver -> assertEquals(merged, opened(store(driver))) }
            database.reopen { driver -> driver.execute(null, "DELETE FROM sync_replica_checkpoint", 0) }
            database.reopen { driver ->
                assertEquals(SyncStoreFailure.CORRUPTION, assertIs<SyncStoreResult.Failure>(store(driver).open(testContext)).reason)
            }
        }
    }

    @Test
    fun `given an expiry marked twice and a publication acknowledged twice when reopened then the summary still matches`() = runTest {
        withDatabase("summary-repeats.db") { database ->
            val driver = database.openDriver()
            val store = store(driver)
            val populated = populate(store)
            val bundleId = populated.pendingBundles.keys.first()
            val once = success(store.acknowledgePublication(populated, bundleId))
            val twice = success(store.acknowledgePublication(once, bundleId))
            val markedAgain = success(store.markTerminalExpiry(twice, SESSION))
            driver.close()

            database.reopen { reopened -> assertEquals(markedAgain, opened(store(reopened))) }
        }
    }

    @Test
    fun `given a removed workspace when the same context opens again in one process then the replica starts empty`() = runTest {
        withDatabase("summary-clear.db") { database ->
            val driver = database.openDriver()
            val store = store(driver)
            populate(store)
            // The removal's own statements (SqlBootstrapStore.clearEstablished), outside this store.
            PosatoDatabase(driver).syncReplicaQueries.run {
                clearPendingBundles()
                clearStagedBundles()
                clearTerminalExpiry()
                clearCheckpoints()
                clearAcceptedBundles()
                clearReplicaState()
            }

            val reopened = opened(store)

            assertEquals(0, reopened.revision)
            assertEquals(0, reopened.acceptedBundles.size + reopened.pendingBundles.size + reopened.stagedBundles.size)
            assertEquals(reopened, success(store.read(testContext)))
            driver.close()
        }
    }

    @Test
    fun `given a process stop inside a commit when read and reopened then the previous state remains`() = runTest {
        withDatabase("summary-stop.db") { database ->
            val driver = database.openDriver()
            var stopAtStateUpdate = false
            val stopping = object : SqlDriver by driver {
                override fun execute(
                    identifier: Int?,
                    sql: String,
                    parameters: Int,
                    binders: (SqlPreparedStatement.() -> Unit)?,
                ): QueryResult<Long> {
                    if (stopAtStateUpdate && sql.contains("UPDATE sync_replica_state")) throw CancellationException("Synthetic process stop")
                    return driver.execute(identifier, sql, parameters, binders)
                }
            }
            val store = SqlSyncReplicaStore(PosatoDatabase(stopping), Dispatchers.Default, provider)
            val populated = populate(store)

            stopAtStateUpdate = true
            assertFailsWith<CancellationException> {
                store.commitLocal(populated, listOf(prepared(20, 4, SyncOperationPayload.ApplicationPolicyAbsent)), populated.clockState)
            }
            stopAtStateUpdate = false

            assertEquals(populated, success(store.read(testContext)))
            driver.close()
            database.reopen { reopened -> assertEquals(populated, opened(store(reopened))) }
        }
    }

    @Test
    fun `given an older release advanced the replica without a summary when opened then it opens with its rows`() = runTest {
        withDatabase("summary-downgrade.db") { database ->
            lateinit var populated: SyncReplicaSnapshot
            database.reopen { driver -> populated = populate(store(driver)) }
            val older = prepared(30, 4, SyncOperationPayload.ApplicationPolicyAbsent)
            database.reopen { driver ->
                driver.insertAccepted(older)
                driver.execute(null, "UPDATE sync_replica_state SET revision = revision + 1", 0)
            }

            database.reopen { driver ->
                val reopened = opened(store(driver))
                assertEquals(populated.revision + 1, reopened.revision)
                assertEquals(populated.acceptedBundles.size + 1, reopened.acceptedBundles.size)
                assertEquals(listOf(reopened.revision, ROWS + 1), summary(driver))
            }
        }
    }

    private fun store(driver: SqlDriver): SqlSyncReplicaStore {
        return SqlSyncReplicaStore(PosatoDatabase(driver), Dispatchers.Default, provider)
    }

    /** Two accepted (one pending after acknowledging none), one staged, one expiry, and progress. */
    private suspend fun populate(store: SqlSyncReplicaStore): SyncReplicaSnapshot {
        val initial = opened(store)
        val registration = prepared(1, 1, SyncOperationPayload.AuthorRegister)
        val start = prepared(2, 2, SyncOperationPayload.SessionStart(SESSION, 100, 200))
        val local = success(store.commitLocal(initial, listOf(registration, start), DurableClockState(HybridLogicalClock(100, 1), false)))
        val staged = prepared(3, 2, SyncOperationPayload.ApplicationPolicyAbsent, author = 11)
        val remote = success(
            store.commitRemotePage(local, emptyList(), listOf(staged.toStaged()), emptySet(), local.clockState, testTransportProgress(4)),
        )
        return success(store.markTerminalExpiry(remote, SESSION))
    }

    private suspend fun opened(store: SqlSyncReplicaStore): SyncReplicaSnapshot {
        return success(store.open(testContext))
    }

    private fun mergedCheckpoint(): MergedCheckpoint {
        val registration = testOperation(40, 1, SyncOperationPayload.AuthorRegister, author = 12)
        val state = CheckpointState(
            highestKind = CHECKPOINT_HIGHEST_KIND,
            greatestClock = registration.clock,
            authors = listOf(CheckpointBundle(remoteBundle(provider, registration), registration)),
            retired = emptyList(),
            entries = listOf(StateEntry(null, SyncOperationPayload.PauseSetsEnabled)),
            carried = emptyList(),
            optional = emptyList(),
            token = ImmutableBytes(byteArrayOf(7)),
        )
        val codec = CheckpointCodec(provider)
        val signingKey = checkNotNull(provider.createSigningKey())
        val chunks = assertIs<SealCheckpointResult.Success>(
            codec.seal(state, registration.clock.physicalMillis, registration.authorId, signingKey, transportKey(), testContext, testIdentifier(41)),
        ).chunks
        return MergedCheckpoint(
            testIdentifier(42),
            registration.clock.physicalMillis,
            1_000,
            registration.authorId,
            state,
            chunks.map(CheckpointChunk::bundle),
        )
    }

    private fun summary(driver: SqlDriver): List<Long?> {
        return driver.executeQuery(
            identifier = null,
            sql = "SELECT summary_revision, content_rows FROM sync_replica_state",
            mapper = { cursor ->
                cursor.next()
                QueryResult.Value(listOf(cursor.getLong(0), cursor.getLong(1)))
            },
            parameters = 0,
        ).value
    }

    private fun prepared(
        id: Int,
        sequence: Long,
        payload: SyncOperationPayload,
        author: Int = 10,
    ): PreparedStoredBundle {
        return PreparedStoredBundle(
            bundle = checkNotNull(EncryptedBundle.fromBytes(ByteArray(32) { id.toByte() })),
            operation = testOperation(id, sequence, payload, author = author),
        )
    }

    private suspend fun withDatabase(
        name: String,
        block: suspend (LocalPolicyTestDatabase) -> Unit,
    ) {
        val database = createLocalPolicyTestDatabase(name)
        try {
            block(database)
        } finally {
            database.delete()
        }
    }

    private suspend fun LocalPolicyTestDatabase.reopen(block: suspend (SqlDriver) -> Unit) {
        val driver = openDriver()
        try {
            block(driver)
        } finally {
            driver.close()
        }
    }

    private companion object {
        val SESSION = SessionId(testIdentifier(90))

        /** Two accepted, two pending, one staged, and one expiry row. */
        const val ROWS = 6L
        const val PREVIOUS_SCHEMA_VERSION = 19L
    }
}

private suspend fun SqlDriver.insertAccepted(bundle: PreparedStoredBundle) {
    PosatoDatabase(this).syncReplicaQueries.insertAcceptedBundle(
        bundle_id = bundle.operation.operationId.value.copyBytes(),
        bundle_bytes = bundle.bundle.copyBytes(),
        operation_bytes = bundle.operationBytes.copyBytes(),
        author_id = bundle.operation.authorId.value.copyBytes(),
        author_sequence = bundle.operation.authorSequence,
        public_key = bundle.operation.publicSigningKey.copyBytes(),
        hlc_physical = bundle.operation.clock.physicalMillis,
        hlc_logical = bundle.operation.clock.logicalCounter.toLong(),
    )
}

private fun PreparedStoredBundle.toStaged(): StoredStagedBundle {
    return StoredStagedBundle(bundle, operationBytes, operation)
}

private fun <T> success(result: SyncStoreResult<T>): T {
    return assertIs<SyncStoreResult.Success<T>>(result).value
}

private inline fun <R> SqlDriver.use(block: (SqlDriver) -> R): R {
    return try {
        block(this)
    } finally {
        close()
    }
}
