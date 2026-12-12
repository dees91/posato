package app.posato.feature.sync.data

import app.posato.feature.schedules.domain.ScheduleDate
import app.posato.feature.sync.domain.AuthorId
import app.posato.feature.sync.domain.BudgetWireRules
import app.posato.feature.sync.domain.BundleId
import app.posato.feature.sync.domain.EncryptedBundle
import app.posato.feature.sync.domain.HybridLogicalClock
import app.posato.feature.sync.domain.KeyEpochId
import app.posato.feature.sync.domain.OperationOrder
import app.posato.feature.sync.domain.PauseSetId
import app.posato.feature.sync.domain.ReplicaReduction
import app.posato.feature.sync.domain.ScheduleOccurrenceRef
import app.posato.feature.sync.domain.ScheduleSyncId
import app.posato.feature.sync.domain.SessionId
import app.posato.feature.sync.domain.StateEntry
import app.posato.feature.sync.domain.SyncContext
import app.posato.feature.sync.domain.SyncFormatLimits
import app.posato.feature.sync.domain.SyncIdentifier
import app.posato.feature.sync.domain.SyncOperation
import app.posato.feature.sync.domain.SyncOperationPayload
import app.posato.feature.sync.domain.TransportKey
import app.posato.feature.sync.domain.order
import app.posato.feature.sync.testContext
import app.posato.feature.sync.testIdentifier
import app.posato.feature.targets.domain.ApplicationPolicyName
import app.posato.feature.targets.domain.DailyLimit
import app.posato.feature.targets.domain.ExactDomain
import app.posato.feature.targets.domain.WebsiteWindow
import java.security.MessageDigest
import java.security.SecureRandom
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals

/**
 * A checkpoint reaches a joining device only through the cloud, where anyone holding the workspace key can write a
 * record; the device merges it with no history to compare against. These tests pin what end to end runs cannot make
 * happen on demand: tampered, substituted, missing, and forged chunks, and states that break a reader rule
 * (ADR 0006 checkpoint amendment, "Checks").
 */
class CheckpointCodecTest {
    private val provider = JdkSyncCryptoProvider()
    private val codec = CheckpointCodec(provider)
    private val signingKey = FixedSigningKey()
    private val key = checkNotNull(TransportKey.fromBytes(ByteArray(SyncFormatLimits.TRANSPORT_KEY_BYTES) { 9 }))
    private val headName = testIdentifier(900)

    @Test
    fun `given states of one and several chunks when sealed and opened then a joiner merging them has the writer's state`() {
        listOf(SMALL_DOMAINS to 1, LARGE_DOMAINS to 5).forEach { (domains, chunks) ->
            val (writer, state) = writerState(domains)

            val sealed = seal(state)
            val opened = open(sealed)

            assertEquals(chunks, sealed.size, "$domains chunks")
            assertEquals(headName, sealed.last().name)
            assertEquals(signer, opened.signer)
            assertEquals(state.greatestClock.physicalMillis, opened.horizonMillis)
            assertEquals(state.token, opened.state.token)
            val joiner = ReplicaReduction()
            joiner.merge(opened.state.authors.map(CheckpointBundle::operation), opened.state.entries)
            assertEquals(writer.projection(), joiner.projection(), "$domains projection")
        }
    }

    @Test
    fun `given a checkpoint whose chunks were altered when opened then it is rejected`() {
        val (_, state) = writerState(LARGE_DOMAINS)
        val sealed = seal(state)
        val other = seal(state)
        val tampered = sealed[1].bundle.copyBytes().also { bytes -> bytes[bytes.size / 2] = (bytes[bytes.size / 2] + 1).toByte() }

        val cases = mapOf(
            "tampered middle chunk" to sealed.replacing(1, checkNotNull(EncryptedBundle.fromBytes(tampered))),
            "chunk of another checkpoint" to sealed.replacing(1, other[1].bundle),
            "missing chunk" to sealed.filterIndexed { index, _ -> index != 1 },
        )

        cases.forEach { (label, chunks) ->
            assertEquals(CheckpointFailure.CHUNK_MISMATCH, openFailure(chunks), label)
        }
    }

    @Test
    fun `given a checkpoint of another workspace when its head is read then it is rejected`() {
        val (_, state) = writerState(SMALL_DOMAINS)
        val sealed = seal(state)
        val otherContext = testContext.copy(keyEpochId = KeyEpochId(testIdentifier(33)))

        val result = codec.readHead(sealed.last().bundle, otherContext, key)

        assertEquals(CheckpointFailure.WRONG_CONTEXT, assertIs<ReadCheckpointHeadResult.Failure>(result).reason)
    }

    @Test
    fun `given states that break a reader rule when sealed and opened then each is rejected for its rule`() {
        val (_, state) = writerState(SMALL_DOMAINS)
        val entry = state.entries.first { candidate -> candidate.order != null }
        val ordered = checkNotNull(entry.order)
        val stranger = AuthorId(testIdentifier(777))
        val greatest = state.greatestClock.physicalMillis
        val cases = listOf(
            Triple("highest kind above the reader's", state.copy(highestKind = CHECKPOINT_HIGHEST_KIND + 1), CheckpointFailure.UNSUPPORTED_KIND),
            Triple("no token", state.copy(token = ImmutableBytes(ByteArray(0))), CheckpointFailure.MISSING_TOKEN),
            Triple(
                "greatest clock above every clock",
                state.copy(greatestClock = HybridLogicalClock(greatest + 1, 0)),
                CheckpointFailure.CLOCK_MISMATCH,
            ),
            Triple(
                "greatest clock below an entry",
                state.copy(greatestClock = HybridLogicalClock(greatest - 1, 0)),
                CheckpointFailure.CLOCK_MISMATCH,
            ),
            Triple("signer retired", state.copy(authors = emptyList(), retired = listOf(signer)), CheckpointFailure.INVALID_SIGNER),
            Triple(
                "two entries with one operation",
                state.copy(entries = state.entries + entry.copy(payload = SyncOperationPayload.PauseSetDefault(PauseSetId.FIRST))),
                CheckpointFailure.INVALID_STATE,
            ),
            Triple(
                "an order on a removal",
                state.copy(
                    entries = state.entries +
                        StateEntry(ordered.copy(operationId = BundleId(testIdentifier(778))), SyncOperationPayload.PauseSetRemove(PauseSetId.FIRST)),
                ),
                CheckpointFailure.INVALID_STATE,
            ),
            Triple(
                "a put without order",
                state.copy(entries = state.entries + StateEntry(null, SyncOperationPayload.PauseSetPut(PauseSetId.FIRST, "Work"))),
                CheckpointFailure.INVALID_STATE,
            ),
            Triple("a break after its clock", state.copy(entries = state.entries + breakEntry(start = greatest)), CheckpointFailure.INVALID_STATE),
            Triple("a window after its clock", state.copy(entries = state.entries + windowEntry(start = greatest)), CheckpointFailure.INVALID_STATE),
            Triple(
                "a close without order",
                state.copy(entries = state.entries + StateEntry(null, SyncOperationPayload.BudgetWindowClose(BundleId(testIdentifier(781))))),
                CheckpointFailure.INVALID_STATE,
            ),
        )

        cases.forEach { (label, invalid, reason) ->
            assertEquals(reason, openFailure(seal(invalid)), label)
        }
        assertEquals(CheckpointFailure.INVALID_SIGNER, openFailure(seal(state, signedBy = stranger)), "signer not an author")
    }

    @Test
    fun `given a checkpoint signed with another key when opened then its signature is rejected`() {
        val (_, state) = writerState(SMALL_DOMAINS)
        val otherKey = checkNotNull(provider.createSigningKey())

        val result = try {
            openFailure(seal(state, key = otherKey))
        } finally {
            otherKey.close()
        }

        assertEquals(CheckpointFailure.INVALID_SIGNATURE, result)
    }

    @Test
    fun `given a horizon above the greatest clock or more than an hour ahead of the reader when opened then it is rejected`() {
        val (_, state) = writerState(SMALL_DOMAINS)
        val greatest = state.greatestClock.physicalMillis
        val aboveClock = seal(state, horizon = greatest + 1)
        val ahead = seal(state, horizon = greatest)
        val head = assertIs<ReadCheckpointHeadResult.Success>(codec.readHead(ahead.last().bundle, testContext, key)).head

        val early = codec.open(head, ordered(head, ahead), testContext, key, readerNowMillis = greatest - HOUR_MILLIS - 1)

        assertEquals(CheckpointFailure.INVALID_HORIZON, openFailure(aboveClock))
        assertEquals(CheckpointFailure.INVALID_HORIZON, assertIs<OpenCheckpointResult.Failure>(early).reason)
    }

    @Test
    fun `given a body with bytes after its padding starts when opened then it is rejected`() {
        val (_, state) = writerState(SMALL_DOMAINS)
        val sealed = codec.sealBody(
            body = checkNotNull(codec.encodeBody(state)).also { body -> body[body.lastIndex] = 1 },
            horizonMillis = state.greatestClock.physicalMillis,
            signer = signer,
            signingKey = signingKey,
            transportKey = key,
            context = testContext,
            headName = headName,
        )

        assertEquals(CheckpointFailure.INVALID_STATE, openFailure(assertIs<SealCheckpointResult.Success>(sealed).chunks))
    }

    @Test
    fun `given the format one fixture when the head name is derived and a checkpoint sealed then both match the pinned bytes`() {
        val fixed = CheckpointCodec(JdkSyncCryptoProvider(FixedRandom()))
        val operation = signedOperation(1, SyncOperationPayload.AuthorRegister, physical = GREATEST)
        // The fixture was pinned when the highest kind was 22; a later release still seals and reads it byte for byte.
        val state = CheckpointState(
            highestKind = 22,
            greatestClock = HybridLogicalClock(GREATEST, 0),
            authors = listOf(bundleOf(operation)),
            retired = emptyList(),
            entries = listOf(StateEntry(operation.order(), SyncOperationPayload.DomainPresent(domain(1), PauseSetId.FIRST))),
            carried = emptyList(),
            optional = emptyList(),
            token = ImmutableBytes(byteArrayOf(1, 2, 3)),
        )

        val name = checkNotNull(fixed.headName(testContext, key, epochDay = 20_000))
        val sealed = assertIs<SealCheckpointResult.Success>(fixed.seal(state, GREATEST, signer, signingKey, key, testContext, name)).chunks

        assertNotEquals(name, checkNotNull(fixed.headName(testContext, key, epochDay = 20_001)))
        assertEquals(GOLDEN_HEAD_NAME, name.copyBytes().toHex())
        assertEquals(GOLDEN_HEAD_DIGEST, MessageDigest.getInstance("SHA-256").digest(sealed.single().bundle.copyBytes()).toHex())
    }

    private val signer = AuthorId(testIdentifier(AUTHOR))

    private fun writerState(domains: Int): Pair<ReplicaReduction, CheckpointState> {
        val payloads = listOf(
            SyncOperationPayload.PauseSetPut(set(1), "Work"),
            SyncOperationPayload.PauseSetDefault(set(1)),
            SyncOperationPayload.PauseSetsEnabled,
            SyncOperationPayload.SetDomainWindow(set(1), domain(0), WebsiteWindow.ALL.first()),
            SyncOperationPayload.ApplicationPolicyPresent(checkNotNull(ApplicationPolicyName.restore("Focus"))),
            SyncOperationPayload.SessionStart(SessionId(testIdentifier(300)), 10, 20, null),
            SyncOperationPayload.SessionEnd(SessionId(testIdentifier(300))),
            SyncOperationPayload.SchedulePut(ScheduleSyncId(testIdentifier(200)), "Mornings", 31, 60, 600, true, null),
            SyncOperationPayload.ScheduleSkip(occurrence()),
            SyncOperationPayload.ScheduleBreak(occurrence(), 5, 10),
            SyncOperationPayload.DomainAbsent(domain(0), set(1)),
            SyncOperationPayload.PauseSetRemove(set(2)),
            SyncOperationPayload.SetDomainBudget(set(1), domain(1), DailyLimit.of(30)),
            SyncOperationPayload.BudgetWindowOpen(domain(1), WINDOW_START, 0, 15, checkNotNull(DailyLimit.of(30))),
            SyncOperationPayload.BudgetWindowOpen(domain(1), WINDOW_START, 0, 15, checkNotNull(DailyLimit.of(15))),
            SyncOperationPayload.BudgetWindowClose(BundleId(testIdentifier(780))),
        ) + (0 until domains).map { index -> SyncOperationPayload.DomainPresent(domain(index), if (index % 2 == 0) null else set(1)) }
        val operations = listOf(signedOperation(1, SyncOperationPayload.AuthorRegister)) +
            payloads.mapIndexed { index, payload -> signedOperation(index + 2L, payload, physical = FIRST_CLOCK + index) }
        val writer = ReplicaReduction()
        operations.forEach(writer::apply)
        val authors = writer.checkpointExport.exportAuthors().map(::bundleOf)
        val greatest = operations.maxOf(SyncOperation::clock)
        return writer to CheckpointState(
            highestKind = CHECKPOINT_HIGHEST_KIND,
            greatestClock = greatest,
            authors = authors,
            retired = emptyList(),
            entries = writer.checkpointExport.exportEntries(),
            carried = emptyList(),
            optional = emptyList(),
            token = ImmutableBytes(ByteArray(TOKEN_BYTES) { index -> index.toByte() }),
        )
    }

    private fun seal(
        state: CheckpointState,
        signedBy: AuthorId = signer,
        key: SyncSigningKey = signingKey,
        horizon: Long = state.greatestClock.physicalMillis,
    ): List<CheckpointChunk> {
        return assertIs<SealCheckpointResult.Success>(codec.seal(state, horizon, signedBy, key, this.key, testContext, headName)).chunks
    }

    private fun open(chunks: List<CheckpointChunk>): OpenedCheckpoint {
        val head = assertIs<ReadCheckpointHeadResult.Success>(codec.readHead(chunks.last().bundle, testContext, key)).head
        return assertIs<OpenCheckpointResult.Success>(codec.open(head, ordered(head, chunks), testContext, key, READER_NOW)).checkpoint
    }

    private fun openFailure(chunks: List<CheckpointChunk>): CheckpointFailure {
        val head = when (val read = codec.readHead(chunks.last().bundle, testContext, key)) {
            is ReadCheckpointHeadResult.Success -> read.head
            is ReadCheckpointHeadResult.Failure -> return read.reason
        }
        return assertIs<OpenCheckpointResult.Failure>(codec.open(head, ordered(head, chunks), testContext, key, READER_NOW)).reason
    }

    /** The head first, then the chunks the transport returned for the head's names, as the exchange passes them. */
    private fun ordered(
        head: CheckpointHead,
        chunks: List<CheckpointChunk>,
    ): List<EncryptedBundle> {
        val byName = chunks.dropLast(1).associateBy(CheckpointChunk::name)
        val named = head.chunkNames.mapNotNull { name -> byName[name]?.bundle }
        val unnamed = chunks.dropLast(1).map(CheckpointChunk::bundle).filterNot { bundle -> bundle in named }
        return listOf(chunks.last().bundle) + named + unnamed.take(head.chunkNames.size - named.size)
    }

    private fun signedOperation(
        sequence: Long,
        payload: SyncOperationPayload,
        physical: Long = sequence,
    ): SyncOperation {
        return SyncOperation(
            BundleId(testIdentifier(1_000 + sequence.toInt())),
            testContext,
            signer,
            signingKey.publicKey,
            sequence,
            HybridLogicalClock(physical, 0),
            payload,
        )
    }

    private fun bundleOf(operation: SyncOperation): CheckpointBundle {
        val prepared = EncryptedBundleCodec(provider).prepare(operation, key, signingKey, ByteArray(SyncFormatLimits.BUNDLE_SALT_BYTES) { 4 })
        return CheckpointBundle(assertIs<PrepareBundleResult.Success>(prepared).bundle, operation)
    }

    private fun breakEntry(start: Long): StateEntry {
        val order = OperationOrder(HybridLogicalClock(start - 1, 0), signer, BundleId(testIdentifier(779)))
        return StateEntry(order, SyncOperationPayload.ScheduleBreak(occurrence(), start, 10))
    }

    private fun windowEntry(start: Long): StateEntry {
        val order = OperationOrder(HybridLogicalClock(start - 1, 0), signer, BundleId(testIdentifier(782)))
        val date = BudgetWireRules.datesFor(start).first.toInt()
        return StateEntry(order, SyncOperationPayload.BudgetWindowOpen(domain(1), start, date, 5, checkNotNull(DailyLimit.of(30))))
    }

    private fun occurrence(): ScheduleOccurrenceRef {
        return ScheduleOccurrenceRef(ScheduleSyncId(testIdentifier(200)), ScheduleDate(2026, 9, 1))
    }

    private fun set(index: Int): PauseSetId {
        return checkNotNull(PauseSetId.of(testIdentifier(500 + index)))
    }

    private fun domain(index: Int): ExactDomain {
        return checkNotNull(ExactDomain.restore("site-$index.example"))
    }

    private fun List<CheckpointChunk>.replacing(
        index: Int,
        bundle: EncryptedBundle,
    ): List<CheckpointChunk> {
        return mapIndexed { position, chunk -> if (position == index) chunk.copy(bundle = bundle) else chunk }
    }

    private fun ByteArray.toHex(): String {
        return joinToString("") { byte -> (byte.toInt() and 0xFF).toString(16).padStart(2, '0') }
    }

    private class FixedRandom : SecureRandom() {
        private var next = 0

        override fun nextBytes(bytes: ByteArray) {
            bytes.indices.forEach { index -> bytes[index] = (next++).toByte() }
        }
    }

    private companion object {
        const val AUTHOR = 10
        const val SMALL_DOMAINS = 20
        const val LARGE_DOMAINS = 2_000
        const val TOKEN_BYTES = 300
        const val FIRST_CLOCK = 100L
        const val WINDOW_START = 50L
        const val GREATEST = 5_000L
        const val HOUR_MILLIS = 3_600_000L
        const val READER_NOW = 1_000_000L
        const val GOLDEN_HEAD_NAME = "734af9c15feb40ae8d21a70ddb78f5d6"
        const val GOLDEN_HEAD_DIGEST = "c39f391e5becbcf323eb9547ae1fcd64b418f1150acfa9c64e35de97ce7dd9ab"
    }
}
