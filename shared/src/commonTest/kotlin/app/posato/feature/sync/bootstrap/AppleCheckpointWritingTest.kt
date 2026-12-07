package app.posato.feature.sync.bootstrap

import app.posato.feature.sync.FakeSyncCryptoProvider
import app.posato.feature.sync.data.OpaqueTransportProgress
import app.posato.feature.sync.data.OpenedCheckpoint
import app.posato.feature.sync.domain.AuthorId
import app.posato.feature.sync.domain.CheckpointSealResult
import app.posato.feature.sync.domain.FakeSyncReplicaStore
import app.posato.feature.sync.domain.LocalSyncMutation
import app.posato.feature.sync.domain.OpenSyncWriterResult
import app.posato.feature.sync.domain.SyncOperation
import app.posato.feature.sync.domain.SyncOperationCore
import app.posato.feature.sync.domain.SyncOperationPayload
import app.posato.feature.sync.domain.SyncWallClock
import app.posato.feature.sync.domain.SyncWriter
import app.posato.feature.sync.domain.WorkspaceId
import app.posato.feature.sync.domain.remoteBundle
import app.posato.feature.sync.domain.snapshot
import app.posato.feature.sync.domain.transportKey
import app.posato.feature.sync.mailbox.BundleSaveResult
import app.posato.feature.sync.mailbox.BundleSweepResult
import app.posato.feature.sync.mailbox.ChangeFetchResult
import app.posato.feature.sync.mailbox.ChunkDeleteResult
import app.posato.feature.sync.mailbox.MailboxCursor
import app.posato.feature.sync.mailbox.MailboxPort
import app.posato.feature.sync.mailbox.RecordDeleteResult
import app.posato.feature.sync.mailbox.RecordLookupResult
import app.posato.feature.sync.mailbox.RemovalBudget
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
 * The writing rules of ADR 0006 **Writing** (AC-01). Day races, a lost head, a failed chunk, and a fast clock cannot
 * be staged on demand with real devices, so the policy runs here against a real writer and a fake mailbox.
 */
class AppleCheckpointWritingTest {
    private val provider = FakeSyncCryptoProvider()
    private val crypto = DayKeyedProvider(provider)
    private var now = NOW
    private val clock = SyncWallClock { now }
    private val workspace = EstablishedWorkspace(testContext, checkNotNull(AccountBinding.fromBytes(ByteArray(32) { 1 })))
    private val store = MemoryWritingStore()
    private val mailbox = WritingMailbox()

    /** What the last [consumedWriter] authored and published. */
    private var published: List<ByteArray> = emptyList()

    @Test
    fun `given 100 operations and no known checkpoint when a pass completes then it writes once that UTC day`() = runTest {
        val writer = consumedWriter(operations(100))
        val writing = writing()

        assertEquals(CheckpointWritingOutcome.WRITTEN, writing.afterCompletedPass(workspace, writer))
        val headName = writer.checkpoints.recentHeadNames(0).single().copyBytes().toList()
        assertEquals(headName, mailbox.savedNames.last())
        val head = assertIsNotNull(writer.checkpoints.readCheckpointHead(checkNotNull(mailbox.records[headName])))
        assertEquals(store.record.knownHorizon, head.header.horizonMillis)
        val saves = mailbox.savedNames.size

        assertEquals(CheckpointWritingOutcome.ATTEMPTED_TODAY, writing.afterCompletedPass(workspace, writer))
        assertEquals(saves, mailbox.savedNames.size)
    }

    @Test
    fun `given fewer than 100 operations since the newest known checkpoint when a pass completes then nothing is looked up`() = runTest {
        // With this device's registration and its one edit, 99 accepted operations.
        val writer = consumedWriter(operations(97))

        assertEquals(CheckpointWritingOutcome.NOT_DUE, writing().afterCompletedPass(workspace, writer))
        store.record = CheckpointWritingRecord(null, NOW - SIX_DAYS)
        val recent = consumedWriter(operations(150, physical = NOW - SEVEN_DAYS))
        assertEquals(CheckpointWritingOutcome.NOT_DUE, writing().afterCompletedPass(workspace, recent))
        assertEquals(0, mailbox.lookups)
    }

    @Test
    fun `given a known checkpoint older than 7 days when a pass completes then it writes without new operations`() = runTest {
        store.record = CheckpointWritingRecord(null, NOW - SEVEN_DAYS - 1)
        val writer = consumedWriter(operations(3, physical = NOW - SEVEN_DAYS - 2))

        assertEquals(CheckpointWritingOutcome.WRITTEN, writing().afterCompletedPass(workspace, writer))
    }

    @Test
    fun `given another device wrote today's head when a pass completes then it seals nothing and waits for tomorrow`() = runTest {
        val writer = consumedWriter(operations(100))
        mailbox.records[writer.checkpoints.recentHeadNames(0).single().copyBytes().toList()] = byteArrayOf(1)

        assertEquals(CheckpointWritingOutcome.HEAD_EXISTS, writing().afterCompletedPass(workspace, writer))
        assertTrue(mailbox.savedNames.isEmpty())
        assertEquals(NOW.floorDiv(DAY), store.record.attemptDay)
    }

    @Test
    fun `given a recent head of an earlier day when a pass completes then its horizon counts as known unless it is ahead of the clock`() = runTest {
        val writer = consumedWriter(operations(100, physical = NOW - 3 * HOUR))
        val yesterday = writer.checkpoints.recentHeadNames(1).last().copyBytes().toList()
        mailbox.records[yesterday] = headSealedAt(NOW - 2 * HOUR)
        assertEquals(CheckpointWritingOutcome.NOT_DUE, writing().afterCompletedPass(workspace, writer))
        assertEquals(NOW - 2 * HOUR, store.record.knownHorizon)

        store.record = CheckpointWritingRecord(null, null)
        mailbox.records[yesterday] = headSealedAt(NOW + 2 * HOUR)
        assertEquals(
            CheckpointWritingOutcome.WRITTEN,
            writing().afterCompletedPass(
                workspace,
                consumedWriter(
                    operations(
                        100,
                        physical =
                            NOW - 3 * HOUR,
                    ),
                ),
            ),
        )
    }

    @Test
    fun `given the head was won by another device when saving then its own chunks are deleted and the next UTC day writes`() = runTest {
        now = DAY_START + DAY - 60_000
        val writer = consumedWriter(operations(LARGE))
        val headName = writer.checkpoints.recentHeadNames(0).single().copyBytes().toList()
        mailbox.conflictOn = headName

        assertEquals(CheckpointWritingOutcome.LOST, writing().afterCompletedPass(workspace, writer))
        val deleted = mailbox.deletions.single()
        assertEquals(mailbox.savedNames.filter { name -> name != headName }, deleted.second)
        assertTrue(deleted.second.size >= 2)
        assertTrue(headName !in deleted.second)

        mailbox.conflictOn = null
        now = DAY_START + DAY + 60_000
        assertEquals(CheckpointWritingOutcome.WRITTEN, writing().afterCompletedPass(workspace, consumedWriter(operations(LARGE))))
    }

    @Test
    fun `given a head save with no known outcome when saving then no chunk is deleted`() = runTest {
        val writer = consumedWriter(operations(LARGE))
        mailbox.unknownOn = writer.checkpoints.recentHeadNames(0).single().copyBytes().toList()

        assertEquals(CheckpointWritingOutcome.HEAD_UNKNOWN, writing().afterCompletedPass(workspace, writer))
        assertTrue(mailbox.deletions.isEmpty())
    }

    @Test
    fun `given a chunk save that fails or is cancelled when saving then the chunks already saved are deleted and no head is saved`() = runTest {
        val writer = consumedWriter(operations(LARGE))
        mailbox.failChunkAt = 1
        assertEquals(CheckpointWritingOutcome.CHUNK_FAILED, writing().afterCompletedPass(workspace, writer))
        assertEquals(listOf(mailbox.savedNames.single()), mailbox.deletions.single().second)

        store.record = CheckpointWritingRecord(null, null)
        mailbox.reset()
        mailbox.cancelChunkAt = 1
        assertFailsWith<CancellationException> { writing().afterCompletedPass(workspace, consumedWriter(operations(LARGE))) }
        assertEquals(listOf(mailbox.savedNames.single()), mailbox.deletions.single().second)
    }

    @Test
    fun `given the folder transport, a failed lookup, or a throwing mailbox when a pass completes then nothing is saved and nothing throws`() =
        runTest {
            val writer = consumedWriter(operations(100))
            mailbox.lookup = RecordLookupResult.Unsupported
            assertEquals(CheckpointWritingOutcome.UNSUPPORTED, writing().afterCompletedPass(workspace, writer))
            mailbox.lookup = RecordLookupResult.Retryable
            assertEquals(CheckpointWritingOutcome.LOOKUP_FAILED, writing().afterCompletedPass(workspace, writer))
            assertEquals(null, store.record.attemptDay)
            mailbox.lookup = null
            mailbox.throwOnLookup = true
            assertEquals(CheckpointWritingOutcome.FAILED, writing().afterCompletedPass(workspace, writer))
            assertTrue(mailbox.savedNames.isEmpty())
        }

    @Test
    fun `given the gate is closed or something is pending when a pass completes then only the author id is recorded`() = runTest {
        val writer = consumedWriter(operations(100))

        assertEquals(CheckpointWritingOutcome.GATED, writing(allowed = false).afterCompletedPass(workspace, writer))
        assertEquals(setOf(checkNotNull(writer.authoringAuthorId)), store.authors)
        writer.mutate(LocalSyncMutation.EnablePauseSets)
        assertEquals(CheckpointWritingOutcome.NOT_READY, writing().afterCompletedPass(workspace, writer))
        assertEquals(0, mailbox.lookups)
        assertEquals(CheckpointWritingOutcome.NOT_AUTHORED, writing().afterCompletedPass(workspace, receivedOnly(operations(100))))
    }

    @Test
    fun `given an earlier incarnation of this device when a later one writes then the checkpoint no longer lists it as an author`() = runTest {
        val first = consumedWriter(operations(100))
        val firstBundles = published
        writing(allowed = false).afterCompletedPass(workspace, first)
        val earlier = checkNotNull(first.authoringAuthorId)
        val second = consumedWriter(operations(100), extra = firstBundles)

        assertEquals(CheckpointWritingOutcome.WRITTEN, writing().afterCompletedPass(workspace, second))
        val opened = openWritten(second)
        assertTrue(opened.state.authors.none { author -> author.operation.authorId == earlier })
        assertTrue(opened.state.authors.any { author -> author.operation.authorId == second.authoringAuthorId })
    }

    private fun writing(allowed: Boolean = true): AppleCheckpointWriting {
        return AppleCheckpointWriting(mailbox, store, clock, allowed)
    }

    private fun operations(
        count: Int,
        physical: Long = NOW - HOUR,
    ): List<SyncOperation> {
        return listOf(testOperation(1, 1, SyncOperationPayload.AuthorRegister, physical = physical)) +
            (2..count).map { sequence ->
                val domain = checkNotNull(ExactDomain.restore("site-$sequence-${"x".repeat(DOMAIN_PADDING)}.example"))
                testOperation(sequence, sequence.toLong(), SyncOperationPayload.DomainPresent(domain), physical = physical + sequence)
            }
    }

    /** A writer that received [remote] with a token, authored once, and published it. */
    private suspend fun consumedWriter(
        remote: List<SyncOperation>,
        replica: FakeSyncReplicaStore = FakeSyncReplicaStore(snapshot()),
        extra: List<ByteArray> = emptyList(),
    ): SyncWriter {
        val writer = receivedOnly(remote, replica, extra)
        writer.mutate(LocalSyncMutation.EnablePauseSets)
        published = writer.pendingBundles.map { bundle -> bundle.copyBytes() }
        writer.pendingBundles.forEach { bundle -> writer.acknowledgePublication(bundle) }
        return writer
    }

    private suspend fun receivedOnly(
        remote: List<SyncOperation>,
        replica: FakeSyncReplicaStore = FakeSyncReplicaStore(snapshot()),
        extra: List<ByteArray> = emptyList(),
    ): SyncWriter {
        val opened = SyncOperationCore(replica, crypto, clock).open(testContext, transportKey())
        val writer = assertIs<OpenSyncWriterResult.Success>(opened).writer
        val bundles = remote.map { operation -> remoteBundle(crypto, operation).copyBytes() } + extra
        bundles.chunked(PAGE).forEach { page -> writer.acceptRemotePage(page, TOKEN) }
        return writer
    }

    /** The checkpoint [reader]'s workspace holds under today's head name, opened with every reader check. */
    private suspend fun openWritten(reader: SyncWriter): OpenedCheckpoint {
        val headBytes = checkNotNull(mailbox.records[reader.checkpoints.recentHeadNames(0).single().copyBytes().toList()])
        val head = checkNotNull(reader.checkpoints.readCheckpointHead(headBytes))
        val chunks = listOf(headBytes) + head.chunkNames.map { name -> checkNotNull(mailbox.records[name.copyBytes().toList()]) }
        return checkNotNull(reader.checkpoints.openCheckpoint(head, chunks))
    }

    /** The head of a checkpoint sealed by another device whose clock reads [wall], for an earlier day's name. */
    private suspend fun headSealedAt(wall: Long): ByteArray {
        val saved = now
        now = wall
        try {
            val other = consumedWriter(operations(2, physical = wall - HOUR))
            val sealed = assertIs<CheckpointSealResult.Sealed>(other.checkpoints.sealCheckpoint(other.revision, emptySet()))
            return sealed.chunks.last().bundle.copyBytes()
        } finally {
            now = saved
        }
    }

    private fun <T : Any> assertIsNotNull(value: T?): T {
        return checkNotNull(value)
    }

    private companion object {
        const val NOW = 1_800_000_000_000L
        const val HOUR = 3_600_000L
        const val DAY = 86_400_000L
        const val DAY_START = NOW / DAY * DAY
        const val SIX_DAYS = 6 * DAY
        const val SEVEN_DAYS = 7 * DAY
        const val PAGE = 200
        const val LARGE = 2_400
        const val DOMAIN_PADDING = 40
        val TOKEN = checkNotNull(OpaqueTransportProgress.fromBytes(byteArrayOf(4, 5, 6)))
    }
}

private class MemoryWritingStore : CheckpointWritingStore {
    var record = CheckpointWritingRecord(null, null)
    val authors = mutableSetOf<AuthorId>()

    override suspend fun read(workspaceId: WorkspaceId): CheckpointWritingRecord = record

    override suspend fun recordAttempt(
        workspaceId: WorkspaceId,
        day: Long,
    ): Boolean {
        record = record.copy(attemptDay = day)
        return true
    }

    override suspend fun raiseKnownHorizon(
        workspaceId: WorkspaceId,
        horizonMillis: Long,
    ): Boolean {
        record = record.copy(knownHorizon = maxOf(record.knownHorizon ?: horizonMillis, horizonMillis))
        return true
    }

    override suspend fun recordOwnAuthor(
        workspaceId: WorkspaceId,
        authorId: AuthorId,
    ): Boolean {
        authors += authorId
        return true
    }

    override suspend fun ownAuthors(workspaceId: WorkspaceId): Set<AuthorId> = authors.toSet()
}

private class WritingMailbox : MailboxPort {
    val records = mutableMapOf<List<Byte>, ByteArray>()
    val savedNames = mutableListOf<List<Byte>>()
    val deletions = mutableListOf<Pair<List<Byte>, List<List<Byte>>>>()
    var lookups = 0
    var lookup: RecordLookupResult? = null
    var throwOnLookup = false
    var conflictOn: List<Byte>? = null
    var unknownOn: List<Byte>? = null
    var failChunkAt: Int? = null
    var cancelChunkAt: Int? = null

    fun reset() {
        records.clear()
        savedNames.clear()
        deletions.clear()
        failChunkAt = null
        cancelChunkAt = null
    }

    override suspend fun saveBundle(
        expectedBinding: AccountBinding,
        identifier: ByteArray,
        payload: ByteArray,
    ): BundleSaveResult {
        val name = identifier.toList()
        if (savedNames.size == failChunkAt) return BundleSaveResult.Retryable
        if (savedNames.size == cancelChunkAt) throw CancellationException("cancelled")
        if (name == conflictOn) return BundleSaveResult.Conflict
        if (name == unknownOn) return BundleSaveResult.UnknownOutcome
        savedNames += name
        records[name] = payload
        return BundleSaveResult.Saved
    }

    override suspend fun fetchFirstRecord(
        expectedBinding: AccountBinding,
        identifiers: List<ByteArray>,
    ): RecordLookupResult {
        lookups += 1
        check(!throwOnLookup) { "lookup failed" }
        lookup?.let { result -> return result }
        val found = identifiers.firstOrNull { identifier -> identifier.toList() in records } ?: return RecordLookupResult.NotFound
        return RecordLookupResult.Found(found, checkNotNull(records[found.toList()]))
    }

    override suspend fun deleteCheckpointChunks(
        expectedBinding: AccountBinding,
        checkpointId: ByteArray,
        identifiers: List<ByteArray>,
    ): ChunkDeleteResult {
        deletions += checkpointId.toList() to identifiers.map(ByteArray::toList)
        return ChunkDeleteResult.DELETED
    }

    override suspend fun fetchChanges(
        expectedBinding: AccountBinding,
        cursor: MailboxCursor,
    ): ChangeFetchResult = error("not used")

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
