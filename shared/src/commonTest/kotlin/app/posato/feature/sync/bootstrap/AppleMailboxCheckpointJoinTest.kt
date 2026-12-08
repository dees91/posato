package app.posato.feature.sync.bootstrap

import app.posato.feature.sync.FakeSyncCryptoProvider
import app.posato.feature.sync.data.CHECKPOINT_HIGHEST_KIND
import app.posato.feature.sync.data.CheckpointBundle
import app.posato.feature.sync.data.CheckpointChunk
import app.posato.feature.sync.data.CheckpointCodec
import app.posato.feature.sync.data.CheckpointState
import app.posato.feature.sync.data.EncryptedBundleCodec
import app.posato.feature.sync.data.ImmutableBytes
import app.posato.feature.sync.data.PrepareBundleResult
import app.posato.feature.sync.data.SealCheckpointResult
import app.posato.feature.sync.data.SyncCryptoProvider
import app.posato.feature.sync.domain.AuthorId
import app.posato.feature.sync.domain.EncryptedBundle
import app.posato.feature.sync.domain.FakeSyncReplicaStore
import app.posato.feature.sync.domain.OpenSyncWriterResult
import app.posato.feature.sync.domain.ReplicaReduction
import app.posato.feature.sync.domain.SyncFormatLimits
import app.posato.feature.sync.domain.SyncOperation
import app.posato.feature.sync.domain.SyncOperationCore
import app.posato.feature.sync.domain.SyncOperationPayload
import app.posato.feature.sync.domain.SyncReducer
import app.posato.feature.sync.domain.SyncWallClock
import app.posato.feature.sync.domain.SyncWriter
import app.posato.feature.sync.domain.snapshot
import app.posato.feature.sync.domain.transportKey
import app.posato.feature.sync.mailbox.BundleSaveResult
import app.posato.feature.sync.mailbox.BundleSweepResult
import app.posato.feature.sync.mailbox.ChangeFetchResult
import app.posato.feature.sync.mailbox.ChangePage
import app.posato.feature.sync.mailbox.MailboxBundle
import app.posato.feature.sync.mailbox.MailboxCursor
import app.posato.feature.sync.mailbox.MailboxPort
import app.posato.feature.sync.mailbox.RecordDeleteResult
import app.posato.feature.sync.mailbox.RecordLookupResult
import app.posato.feature.sync.mailbox.RemovalBudget
import app.posato.feature.sync.testContext
import app.posato.feature.sync.testIdentifier
import app.posato.feature.sync.testOperation
import app.posato.feature.targets.domain.ExactDomain
import kotlinx.coroutines.test.runTest
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/**
 * Joining from a checkpoint (ADR 0007 amendment, phase 2a) and every way back to the walk from the empty token: no
 * checkpoint, a checkpoint that fails a check, an established token that expired (decision D5), and a checkpoint
 * token that expired, also after a stop before its first fetch (`AC-03`). Change tokens that expire cannot be
 * produced on demand on devices, so the transport is a fake that serves pages by position.
 */
class AppleMailboxCheckpointJoinTest {
    private val provider = DayKeyedProvider(FakeSyncCryptoProvider())
    private val workspace = EstablishedWorkspace(testContext, bindingA)
    private val history = listOf(testOperation(1, 1, SyncOperationPayload.AuthorRegister)) +
        (2..PAGES * PAGE_SIZE).map { sequence ->
            testOperation(sequence, sequence.toLong(), domain("site-$sequence.example"), physical = sequence.toLong())
        }

    @Test
    fun `given no checkpoint when a new replica consumes then it reads every page from the empty token`() = runTest {
        val mailbox = CloudMailbox(history)
        val writer = open(FakeSyncReplicaStore(snapshot()))

        val status = AppleMailboxExchange(mailbox, provider).consume(workspace, writer)

        assertEquals(SyncStatus.COMPLETED, status)
        assertEquals(SyncReducer.reduce(history), writer.projection())
        assertEquals(0, mailbox.fetchedFrom.first())
        assertEquals(1, mailbox.lookups)
    }

    @Test
    fun `given a checkpoint of the first pages when a new replica consumes then it merges and reads only the later pages`() = runTest {
        val mailbox = CloudMailbox(history)
        mailbox.publish(checkpoint(coveredPages = 2), daysAgo = 3)
        val writer = open(FakeSyncReplicaStore(snapshot()))

        val status = AppleMailboxExchange(mailbox, provider).consume(workspace, writer)

        assertEquals(SyncStatus.COMPLETED, status)
        assertEquals(SyncReducer.reduce(history), writer.projection())
        assertEquals(listOf(2, 3), mailbox.fetchedFrom)
    }

    @Test
    fun `given a newest checkpoint that fails a check when a new replica consumes then it merges the next older one`() = runTest {
        val mailbox = CloudMailbox(history)
        mailbox.publish(checkpoint(coveredPages = 1), daysAgo = 5)
        mailbox.publish(checkpoint(coveredPages = 3, id = 61), daysAgo = 1, tampered = true)
        val writer = open(FakeSyncReplicaStore(snapshot()))

        val status = AppleMailboxExchange(mailbox, provider).consume(workspace, writer)

        assertEquals(SyncStatus.COMPLETED, status)
        assertEquals(SyncReducer.reduce(history), writer.projection())
        assertEquals(listOf(1, 2, 3), mailbox.fetchedFrom)
    }

    @Test
    fun `given an established replica whose token expired when it consumes then it merges the newest checkpoint and continues`() = runTest {
        val mailbox = CloudMailbox(history)
        val store = FakeSyncReplicaStore(snapshot())
        mailbox.pages = 1
        val first = open(store)
        assertEquals(SyncStatus.COMPLETED, AppleMailboxExchange(mailbox, provider).consume(workspace, first))
        first.close()
        mailbox.pages = PAGES
        mailbox.publish(checkpoint(coveredPages = 3), daysAgo = 0)
        mailbox.expired += 1
        mailbox.fetchedFrom.clear()

        val writer = open(store)
        val status = AppleMailboxExchange(mailbox, provider).consume(workspace, writer)

        assertEquals(SyncStatus.COMPLETED, status)
        assertEquals(SyncReducer.reduce(history), writer.projection())
        assertEquals(listOf(1, 3), mailbox.fetchedFrom)
    }

    @Test
    fun `given a replica past the checkpoint it joined from when its token expires then it walks instead of merging it again`() = runTest {
        val mailbox = CloudMailbox(history)
        mailbox.publish(checkpoint(coveredPages = 2), daysAgo = 1)
        val store = FakeSyncReplicaStore(snapshot())
        val first = open(store)
        assertEquals(SyncStatus.COMPLETED, AppleMailboxExchange(mailbox, provider).consume(workspace, first))
        first.close()
        mailbox.expired += 1
        mailbox.fetchedFrom.clear()

        val writer = open(store)
        val status = AppleMailboxExchange(mailbox, provider).consume(workspace, writer)
        writer.close()

        assertEquals(SyncStatus.COMPLETED, status)
        assertEquals(listOf(4, 0, 1, 2, 3), mailbox.fetchedFrom)
        assertEquals(1, store.current.checkpoints.size)
        assertEquals(SyncReducer.reduce(history), open(store).projection())
    }

    @Test
    fun `given a merged checkpoint whose token expired even after a stop before its first fetch then the replica walks from the start`() = runTest {
        val mailbox = CloudMailbox(history)
        mailbox.publish(checkpoint(coveredPages = 2), daysAgo = 2)
        mailbox.expired += 1
        mailbox.unavailable = true
        val store = FakeSyncReplicaStore(snapshot())
        val stopped = open(store)
        assertEquals(SyncStatus.RETRYABLE, AppleMailboxExchange(mailbox, provider).consume(workspace, stopped))
        stopped.close()
        mailbox.unavailable = false
        mailbox.fetchedFrom.clear()

        val writer = open(store)
        val status = AppleMailboxExchange(mailbox, provider).consume(workspace, writer)

        assertEquals(SyncStatus.COMPLETED, status)
        assertEquals(SyncReducer.reduce(history), writer.projection())
        assertEquals(listOf(2, 0, 1, 2, 3), mailbox.fetchedFrom)
        assertEquals(1, mailbox.lookups)
    }

    @Test
    fun `given a checkpoint chunk in the change feed when consumed then it is skipped`() = runTest {
        val mailbox = CloudMailbox(history)
        mailbox.feedExtra = checkpoint(coveredPages = 1).chunks.first().bundle
        val writer = open(FakeSyncReplicaStore(snapshot()))

        val status = AppleMailboxExchange(mailbox, provider).consume(workspace, writer)

        assertEquals(SyncStatus.COMPLETED, status)
        assertEquals(SyncReducer.reduce(history), writer.projection())
    }

    private suspend fun open(store: FakeSyncReplicaStore): SyncWriter {
        val opened = SyncOperationCore(store, provider, SyncWallClock { NOW }).open(testContext, transportKey())
        return assertIs<OpenSyncWriterResult.Success>(opened).writer
    }

    private fun checkpoint(
        coveredPages: Int,
        id: Int = 60,
    ): Sealed {
        val covered = history.take(coveredPages * PAGE_SIZE)
        val writer = ReplicaReduction()
        covered.forEach(writer::apply)
        val state = CheckpointState(
            highestKind = CHECKPOINT_HIGHEST_KIND,
            greatestClock = covered.maxOf(SyncOperation::clock),
            authors = writer.checkpointExport.exportAuthors().map { operation -> CheckpointBundle(bundleOf(operation), operation) },
            retired = emptyList(),
            entries = writer.checkpointExport.exportEntries(),
            carried = emptyList(),
            optional = emptyList(),
            token = ImmutableBytes(byteArrayOf(coveredPages.toByte())),
        )
        val codec = CheckpointCodec(DayKeyedProvider(FakeSyncCryptoProvider(random = Random(id))))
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
        return Sealed(codec, assertIs<SealCheckpointResult.Success>(sealed).chunks)
    }

    private fun bundleOf(operation: SyncOperation): EncryptedBundle {
        val signingKey = checkNotNull(provider.createSigningKey())
        val salt = ByteArray(SyncFormatLimits.BUNDLE_SALT_BYTES) { 4 }
        val prepared = EncryptedBundleCodec(provider).prepare(operation, transportKey(), signingKey, salt)
        return assertIs<PrepareBundleResult.Success>(prepared).bundle
    }

    /**
     * The fake provider with an HMAC over every message byte: the fake's own HMAC reads only the first 32 bytes, so
     * every day's head name would be the same record.
     */
    private class DayKeyedProvider(
        private val fake: FakeSyncCryptoProvider,
    ) : SyncCryptoProvider by fake {
        override fun hmacSha256(
            key: ByteArray,
            message: ByteArray,
        ): ByteArray {
            val folded = ByteArray(FOLD_BYTES)
            message.forEachIndexed { index, byte -> folded[index % FOLD_BYTES] = (folded[index % FOLD_BYTES] * 31 + byte).toByte() }
            return fake.hmacSha256(key, folded)
        }
    }

    private fun domain(name: String): SyncOperationPayload {
        return SyncOperationPayload.DomainPresent(checkNotNull(ExactDomain.restore(name)))
    }

    private class Sealed(
        val codec: CheckpointCodec,
        val chunks: List<CheckpointChunk>,
    )

    /**
     * The workspace's records: the change feed in pages of [PAGE_SIZE], whose cursor is the page index, and records
     * by name. [expired] change fetches from a stored cursor answer that the token expired.
     */
    private inner class CloudMailbox(
        operations: List<SyncOperation>,
    ) : MailboxPort {
        private val feed = operations.map { operation -> operation to bundleOf(operation) }
        private val records = mutableMapOf<List<Byte>, ByteArray>()
        var pages = PAGES
        var expired = 0
        var unavailable = false
        var lookups = 0
        var feedExtra: EncryptedBundle? = null
        val fetchedFrom = mutableListOf<Int>()

        fun publish(
            sealed: Sealed,
            daysAgo: Int,
            tampered: Boolean = false,
        ) {
            val headName = checkNotNull(sealed.codec.headName(testContext, transportKey(), NOW / DAY_MILLIS - daysAgo))
            sealed.chunks.dropLast(1).forEach { chunk -> records[chunk.name.copyBytes().toList()] = chunk.bundle.copyBytes() }
            val head = sealed.chunks.last().bundle.copyBytes()
            if (tampered) head[CIPHERTEXT_OFFSET] = (head[CIPHERTEXT_OFFSET] + 1).toByte()
            records[headName.copyBytes().toList()] = head
        }

        override suspend fun fetchFirstRecord(
            expectedBinding: AccountBinding,
            identifiers: List<ByteArray>,
        ): RecordLookupResult {
            if (identifiers.size > 1) lookups += 1
            if (unavailable && identifiers.size == 1) return RecordLookupResult.Retryable
            val found = identifiers.firstOrNull { identifier -> identifier.toList() in records } ?: return RecordLookupResult.NotFound
            return RecordLookupResult.Found(found, checkNotNull(records[found.toList()]))
        }

        override suspend fun fetchChanges(
            expectedBinding: AccountBinding,
            cursor: MailboxCursor,
        ): ChangeFetchResult {
            val index = if (cursor.isFirstPage()) 0 else cursor.copyBytes().single().toInt()
            if (unavailable) return ChangeFetchResult.Retryable
            if (!cursor.isFirstPage() && expired > 0) {
                expired -= 1
                fetchedFrom += index
                return ChangeFetchResult.TokenExpired
            }
            fetchedFrom += index
            val bundles = feed.drop(index * PAGE_SIZE).take(PAGE_SIZE).takeIf { index < pages }.orEmpty().map { (operation, bundle) ->
                checkNotNull(MailboxBundle.fromParts(operation.operationId.value.copyBytes(), bundle.copyBytes()))
            } + listOfNotNull(
                feedExtra?.takeIf { index == 0 }?.let { extra -> MailboxBundle.fromParts(testIdentifier(99).copyBytes(), extra.copyBytes()) },
            )
            val next = checkNotNull(MailboxCursor.fromBytes(byteArrayOf(minOf(index + 1, pages).toByte())))
            return ChangeFetchResult.Page(ChangePage(bundles, index + 1 < pages, next))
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

    private companion object {
        const val PAGES = 4
        const val PAGE_SIZE = 10
        const val DAY_MILLIS = 86_400_000L
        const val NOW = 20_000L * DAY_MILLIS + 5_000L
        const val CIPHERTEXT_OFFSET = 130

        /** Folded into the 16 bytes a head name keeps, so the day reaches it. */
        const val FOLD_BYTES = 16
    }
}
