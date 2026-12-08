package app.posato.feature.sync.bootstrap

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlCursor
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlPreparedStatement
import app.posato.core.database.PosatoDatabase
import app.posato.feature.sync.FakeSyncCryptoProvider
import app.posato.feature.sync.data.OpaqueTransportProgress
import app.posato.feature.sync.data.SqlSyncReplicaStore
import app.posato.feature.sync.data.SyncReplicaSnapshot
import app.posato.feature.sync.data.SyncStoreResult
import app.posato.feature.sync.domain.BundleId
import app.posato.feature.sync.domain.EncryptedBundle
import app.posato.feature.sync.domain.OpenSyncWriterResult
import app.posato.feature.sync.domain.PublicSigningKey
import app.posato.feature.sync.domain.SyncFormatLimits
import app.posato.feature.sync.domain.SyncOperation
import app.posato.feature.sync.domain.SyncOperationCore
import app.posato.feature.sync.domain.SyncOperationPayload
import app.posato.feature.sync.domain.SyncWallClock
import app.posato.feature.sync.domain.SyncWriter
import app.posato.feature.sync.domain.WorkspaceId
import app.posato.feature.sync.domain.remoteBundle
import app.posato.feature.sync.domain.transportKey
import app.posato.feature.sync.mailbox.BundleSaveResult
import app.posato.feature.sync.mailbox.BundleSweepResult
import app.posato.feature.sync.mailbox.ChangeFetchResult
import app.posato.feature.sync.mailbox.ChangePage
import app.posato.feature.sync.mailbox.ChunkDeleteResult
import app.posato.feature.sync.mailbox.MailboxBundle
import app.posato.feature.sync.mailbox.MailboxCursor
import app.posato.feature.sync.mailbox.MailboxPort
import app.posato.feature.sync.mailbox.RecordDeleteResult
import app.posato.feature.sync.mailbox.RecordLookupResult
import app.posato.feature.sync.mailbox.RemovalBudget
import app.posato.feature.sync.testContext
import app.posato.feature.sync.testIdentifier
import app.posato.feature.sync.testOperation
import app.posato.feature.targets.data.createLocalPolicyTestDatabase
import app.posato.feature.targets.domain.ExactDomain
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Pages of many changes share one change token, so the consume path must commit that token only with every bundle
 * of the page (ADR 0006 atomic apply, ADR 0007 amendment of 2026-12-07). The real SQL replica is used, because the
 * guarantee rests on its transaction.
 */
class AppleMailboxPagedConsumeTest {
    private val provider = FakeSyncCryptoProvider()
    private val workspace = EstablishedWorkspace(testContext, bindingA)

    @Test
    fun `given a page whose later bundle is rejected when consumed twice then nothing of the page is committed`() = runTest {
        val replica = Replica(StandardTestDispatcher(testScheduler), "paged-rejected.db")
        val conflicting = operation(testOperation(id = 400, sequence = 2, payload = domain("conflict.example")))
        val mailbox = PagedMailbox(
            listOf(
                listOf(registration(10), business(id = 101, author = 10, sequence = 2), conflicting),
                listOf(business(id = 102, author = 10, sequence = 3)),
            ),
        )
        try {
            repeat(2) {
                val writer = replica.openWriter()
                assertEquals(SyncStatus.ACTION_REQUIRED, AppleMailboxExchange(mailbox, provider).consume(workspace, writer))
                writer.close()
                val stored = replica.snapshot()
                assertNull(stored.transportProgress)
                assertTrue(stored.acceptedBundles.isEmpty())
            }
        } finally {
            replica.close()
        }
    }

    @Test
    fun `given a page past the unknown-author cap when consumed twice then nothing of it is staged`() = runTest {
        val replica = Replica(StandardTestDispatcher(testScheduler), "paged-cap.db")
        val unregistered = (2L..SyncFormatLimits.MAX_UNKNOWN_AUTHOR_BUNDLES + 3L).map { sequence ->
            business(id = 1_000 + sequence.toInt(), author = 20, sequence = sequence)
        }
        val mailbox = PagedMailbox(listOf(unregistered, listOf(registration(20))))
        try {
            repeat(2) {
                val writer = replica.openWriter()
                assertEquals(SyncStatus.ACTION_REQUIRED, AppleMailboxExchange(mailbox, provider).consume(workspace, writer))
                writer.close()
                val stored = replica.snapshot()
                assertNull(stored.transportProgress)
                assertTrue(stored.stagedBundles.isEmpty())
                assertTrue(stored.acceptedBundles.isEmpty())
            }
        } finally {
            replica.close()
        }
    }

    @Test
    fun `given a full staging page then one more bundle when consumed twice then the cap holds at the page boundary`() = runTest {
        val replica = Replica(StandardTestDispatcher(testScheduler), "paged-cap-boundary.db")
        val atCap = (2L..SyncFormatLimits.MAX_UNKNOWN_AUTHOR_BUNDLES + 1L).map { sequence ->
            business(id = 1_500 + sequence.toInt(), author = 21, sequence = sequence)
        }
        val beyond = business(id = 1_499, author = 21, sequence = SyncFormatLimits.MAX_UNKNOWN_AUTHOR_BUNDLES + 2L)
        val mailbox = PagedMailbox(listOf(atCap, listOf(beyond), listOf(registration(21))))
        try {
            repeat(2) {
                val writer = replica.openWriter()
                assertEquals(SyncStatus.ACTION_REQUIRED, AppleMailboxExchange(mailbox, provider).consume(workspace, writer))
                writer.close()
                val stored = replica.snapshot()
                assertEquals(mailbox.cursorAfter(0), stored.transportProgress)
                assertEquals(SyncFormatLimits.MAX_UNKNOWN_AUTHOR_BUNDLES, stored.stagedBundles.size)
            }
        } finally {
            replica.close()
        }
    }

    @Test
    fun `given a registration after the bundles of its author in one page when consumed then all are accepted with the token`() = runTest {
        val replica = Replica(StandardTestDispatcher(testScheduler), "paged-promote.db")
        val early = (2L..21L).map { sequence -> business(id = 2_000 + sequence.toInt(), author = 30, sequence = sequence) }
        val mailbox = PagedMailbox(listOf(early + registration(30)))
        try {
            val writer = replica.openWriter()
            assertEquals(SyncStatus.COMPLETED, AppleMailboxExchange(mailbox, provider).consume(workspace, writer))
            writer.close()
            val stored = replica.snapshot()
            assertEquals(mailbox.cursorAfter(0), stored.transportProgress)
            assertEquals(early.size + 1, stored.acceptedBundles.size)
            assertTrue(stored.stagedBundles.isEmpty())
        } finally {
            replica.close()
        }
    }

    @Test
    fun `given a foreign bundle then a valid one then a mismatched identifier when consumed then nothing is committed`() = runTest {
        val replica = Replica(StandardTestDispatcher(testScheduler), "paged-foreign.db")
        val foreignContext = testContext.copy(workspaceId = WorkspaceId(testIdentifier(9)))
        val foreignRegistration = testOperation(id = 500, sequence = 1, payload = SyncOperationPayload.AuthorRegister, author = 60)
        val foreign = operation(foreignRegistration.copy(context = foreignContext))
        val valid = registration(61)
        val mislabeled = registration(62).let { (operation, bundle) -> operation.copy(operationId = bundleId(999)) to bundle }
        val mailbox = PagedMailbox(listOf(listOf(foreign, valid, mislabeled)))
        try {
            val writer = replica.openWriter()
            assertEquals(SyncStatus.ACTION_REQUIRED, AppleMailboxExchange(mailbox, provider).consume(workspace, writer))
            writer.close()
            val stored = replica.snapshot()
            assertNull(stored.transportProgress)
            assertTrue(stored.acceptedBundles.isEmpty())
        } finally {
            replica.close()
        }
    }

    @Test
    fun `given a page whose registration comes after more bundles than staging holds when consumed then all are accepted`() = runTest {
        val replica = Replica(StandardTestDispatcher(testScheduler), "paged-shuffled.db")
        val later = (2L..60L).map { sequence -> business(id = 6_000 + sequence.toInt(), author = 70, sequence = sequence) }
        val shuffled = later.filter { it.first.authorSequence % 2 == 0L } + later.filter { it.first.authorSequence % 2 == 1L }
        val mailbox = PagedMailbox(listOf(shuffled + registration(70)))
        try {
            val stored = replica.consumeAll(mailbox)
            assertEquals(mailbox.cursorAfter(0), stored.transportProgress)
            assertEquals(later.size + 1, stored.acceptedBundles.size)
            assertTrue(stored.stagedBundles.isEmpty())
        } finally {
            replica.close()
        }
    }

    @Test
    fun `given a registration and a bundle signed with another key in one page when consumed then nothing is committed`() = runTest {
        val replica = Replica(StandardTestDispatcher(testScheduler), "paged-other-key.db")
        val otherKey = checkNotNull(PublicSigningKey.fromBytes(ByteArray(SyncFormatLimits.PUBLIC_KEY_BYTES) { 8 }))
        val otherSigner = testOperation(id = 7_003, sequence = 3, payload = domain("w7003.example"), author = 80)
            .copy(publicSigningKey = otherKey)
            .let { it to remoteBundle(FakeSyncCryptoProvider(signingPublicKey = otherKey), it) }
        val mailbox = PagedMailbox(listOf(listOf(otherSigner, business(id = 7_002, author = 80, sequence = 2), registration(80))))
        try {
            val writer = replica.openWriter()
            assertEquals(SyncStatus.ACTION_REQUIRED, AppleMailboxExchange(mailbox, provider).consume(workspace, writer))
            writer.close()
            val stored = replica.snapshot()
            assertNull(stored.transportProgress)
            assertTrue(stored.acceptedBundles.isEmpty())
            assertTrue(stored.stagedBundles.isEmpty())
        } finally {
            replica.close()
        }
    }

    @Test
    fun `given mixed pages when consumed whole or one bundle per page in sequence order then both replicas end in the same state`() = runTest {
        val otherKey = checkNotNull(PublicSigningKey.fromBytes(ByteArray(SyncFormatLimits.PUBLIC_KEY_BYTES) { 8 }))
        val staged = business(id = 4_002, author = 50, sequence = 2, physical = 40)
        val foreignKey = testOperation(id = 4_003, sequence = 3, payload = domain("w4003.example"), author = 50, physical = 30)
            .copy(publicSigningKey = otherKey)
            .let { it to remoteBundle(FakeSyncCryptoProvider(signingPublicKey = otherKey), it) }
        val registered = operation(
            testOperation(id = 50, sequence = 1, payload = SyncOperationPayload.AuthorRegister, author = 50, physical = 10),
        )
        val retaken = business(id = 4_013, author = 50, sequence = 3, physical = 90)
        val later = business(id = 4_004, author = 50, sequence = 4, physical = 20)
        val inOrder = listOf(staged, foreignKey, staged, registered, retaken, later)
        val pages = listOf(listOf(foreignKey, staged), listOf(later, retaken, staged, registered))
        val whole = Replica(StandardTestDispatcher(testScheduler), "paged-equivalence-whole.db")
        val single = Replica(StandardTestDispatcher(testScheduler), "paged-equivalence-single.db")
        try {
            val wholeState = whole.consumeAll(PagedMailbox(pages))
            val singleState = single.consumeAll(PagedMailbox(inOrder.map { listOf(it) }))
            assertEquals(singleState.acceptedBundles.keys, wholeState.acceptedBundles.keys)
            assertEquals(singleState.stagedBundles.keys, wholeState.stagedBundles.keys)
            // Both sides apply the same order, so the clock folds identically; any clock at or past the maximum is safe.
            assertEquals(singleState.clockState, wholeState.clockState)
            assertEquals(
                setOf(staged, registered, retaken, later).map { it.first.operationId }.toSet(),
                wholeState.acceptedBundles.keys,
            )
            assertTrue(wholeState.stagedBundles.isEmpty())
        } finally {
            whole.close()
            single.close()
        }
    }

    @Test
    fun `given a crash during consume when the replica reopens and consumes again then every operation lands once`() = runTest {
        val replica = Replica(StandardTestDispatcher(testScheduler), "paged-crash.db")
        val pages = listOf(
            listOf(registration(40)) + (2L..6L).map { business(id = 3_000 + it.toInt(), author = 40, sequence = it) },
            (7L..12L).map { business(id = 3_000 + it.toInt(), author = 40, sequence = it) },
        )
        val mailbox = PagedMailbox(pages)
        try {
            val crashing = replica.openWriter()
            replica.crashAtStateUpdate = 2
            assertFailsWith<CancellationException> { AppleMailboxExchange(mailbox, provider).consume(workspace, crashing) }
            crashing.close()
            replica.crashAtStateUpdate = null

            val writer = replica.openWriter()
            assertEquals(SyncStatus.COMPLETED, AppleMailboxExchange(mailbox, provider).consume(workspace, writer))
            writer.close()
            val stored = replica.snapshot()
            assertEquals(12, stored.acceptedBundles.size)
            assertEquals(mailbox.cursorAfter(pages.lastIndex), stored.transportProgress)
        } finally {
            replica.close()
        }
    }

    @Test
    fun `given a page of many bundles when consumed then the history is read a bounded number of times`() = runTest {
        val replica = Replica(StandardTestDispatcher(testScheduler), "paged-visits.db")
        val page = listOf(registration(50)) + (2L..100L).map { business(id = 4_000 + it.toInt(), author = 50, sequence = it) }
        val mailbox = PagedMailbox(listOf(page))
        try {
            val writer = replica.openWriter()
            replica.historyReads = 0
            assertEquals(SyncStatus.COMPLETED, AppleMailboxExchange(mailbox, provider).consume(workspace, writer))
            val reads = replica.historyReads
            writer.close()
            assertEquals(100, replica.snapshot().acceptedBundles.size)
            assertTrue(reads <= MAXIMUM_HISTORY_READS_PER_PAGE, "full history reads: $reads")
        } finally {
            replica.close()
        }
    }

    private fun registration(author: Int): Pair<SyncOperation, EncryptedBundle> {
        return operation(testOperation(id = author, sequence = 1, payload = SyncOperationPayload.AuthorRegister, author = author))
    }

    private fun business(
        id: Int,
        author: Int,
        sequence: Long,
        physical: Long = sequence,
    ): Pair<SyncOperation, EncryptedBundle> {
        return operation(testOperation(id = id, sequence = sequence, payload = domain("w$id.example"), author = author, physical = physical))
    }

    private fun operation(operation: SyncOperation): Pair<SyncOperation, EncryptedBundle> {
        return operation to remoteBundle(provider, operation)
    }

    private fun Pair<SyncOperation, EncryptedBundle>.toMailbox(): MailboxBundle {
        return checkNotNull(MailboxBundle.fromParts(first.operationId.value.copyBytes(), second.copyBytes()))
    }

    private inner class PagedMailbox(
        private val pages: List<List<Pair<SyncOperation, EncryptedBundle>>>,
    ) : MailboxPort {
        fun cursorAfter(index: Int): OpaqueTransportProgress {
            return checkNotNull(OpaqueTransportProgress.fromBytes(byteArrayOf((index + 1).toByte())))
        }

        override suspend fun fetchFirstRecord(
            expectedBinding: AccountBinding,
            identifiers: List<ByteArray>,
        ): RecordLookupResult {
            return RecordLookupResult.NotFound
        }

        override suspend fun deleteCheckpointChunks(
            expectedBinding: AccountBinding,
            checkpointId: ByteArray,
            identifiers: List<ByteArray>,
        ): ChunkDeleteResult {
            return ChunkDeleteResult.UNSUPPORTED
        }

        override suspend fun fetchChanges(
            expectedBinding: AccountBinding,
            cursor: MailboxCursor,
        ): ChangeFetchResult {
            val index = if (cursor.isFirstPage()) 0 else cursor.copyBytes().single().toInt()
            val bundles = pages.getOrNull(index).orEmpty().map { it.toMailbox() }
            val next = checkNotNull(MailboxCursor.fromBytes(byteArrayOf(minOf(index + 1, pages.size).toByte())))
            return ChangeFetchResult.Page(ChangePage(bundles, index < pages.lastIndex, next))
        }

        override suspend fun saveBundle(
            expectedBinding: AccountBinding,
            identifier: ByteArray,
            payload: ByteArray,
        ): BundleSaveResult = error("not used")

        override suspend fun deleteWorkspaceRecords(
            expectedBinding: AccountBinding,
            budget: RemovalBudget,
        ): RecordDeleteResult = error("not used")

        override suspend fun sweepBundlesIfAnchorMissing(
            expectedBinding: AccountBinding,
            budget: RemovalBudget,
        ): BundleSweepResult = error("not used")

        override suspend fun clearRemovalResumeState(expectedBinding: AccountBinding) = Unit
    }

    /**
     * The SQL replica over a driver that counts full reads of the accepted history and can stop the process (a
     * cancellation inside the transaction, which rolls it back) at one replica state update.
     */
    private inner class Replica(
        dispatcher: CoroutineDispatcher,
        name: String,
    ) {
        private val database = createLocalPolicyTestDatabase(name)
        private val driver = database.openDriver()
        private var stateUpdates = 0
        var historyReads = 0
        var crashAtStateUpdate: Int? = null
        private val counting = object : SqlDriver by driver {
            override fun <R> executeQuery(
                identifier: Int?,
                sql: String,
                mapper: (SqlCursor) -> QueryResult<R>,
                parameters: Int,
                binders: (SqlPreparedStatement.() -> Unit)?,
            ): QueryResult<R> {
                if (sql.contains("FROM sync_accepted_bundle") && sql.contains("ORDER BY author_id")) historyReads += 1
                return driver.executeQuery(identifier, sql, mapper, parameters, binders)
            }

            override fun execute(
                identifier: Int?,
                sql: String,
                parameters: Int,
                binders: (SqlPreparedStatement.() -> Unit)?,
            ): QueryResult<Long> {
                if (sql.contains("UPDATE sync_replica_state")) {
                    stateUpdates += 1
                    if (stateUpdates == crashAtStateUpdate) throw CancellationException("Synthetic process stop")
                }
                return driver.execute(identifier, sql, parameters, binders)
            }
        }
        private val sql = SqlSyncReplicaStore(PosatoDatabase(counting), dispatcher, provider)
        private val core = SyncOperationCore(sql, provider, SyncWallClock { 100 })

        suspend fun openWriter(): SyncWriter {
            stateUpdates = 0
            return assertIs<OpenSyncWriterResult.Success>(core.open(testContext, transportKey())).writer
        }

        suspend fun consumeAll(mailbox: PagedMailbox): SyncReplicaSnapshot {
            val writer = openWriter()
            assertEquals(SyncStatus.COMPLETED, AppleMailboxExchange(mailbox, provider).consume(workspace, writer))
            writer.close()
            return snapshot()
        }

        suspend fun snapshot(): SyncReplicaSnapshot {
            return assertIs<SyncStoreResult.Success<SyncReplicaSnapshot>>(sql.read(testContext)).value
        }

        fun close() {
            driver.close()
            database.delete()
        }
    }

    private companion object {
        /** The page commit reads the history before and after its write; one more read is allowed for reconciliation. */
        const val MAXIMUM_HISTORY_READS_PER_PAGE = 3
    }
}

private fun domain(name: String): SyncOperationPayload {
    return SyncOperationPayload.DomainPresent(checkNotNull(ExactDomain.restore(name)))
}

private fun bundleId(id: Int): BundleId {
    return BundleId(testIdentifier(id))
}
