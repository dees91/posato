package app.posato.feature.sync.data

import app.posato.feature.sync.domain.AuthorId
import app.posato.feature.sync.domain.BundleId
import app.posato.feature.sync.domain.EncryptedBundle
import app.posato.feature.sync.domain.HybridLogicalClock
import app.posato.feature.sync.domain.KeyEpochId
import app.posato.feature.sync.domain.OperationOrder
import app.posato.feature.sync.domain.PauseSetId
import app.posato.feature.sync.domain.PublicSigningKey
import app.posato.feature.sync.domain.StateEntry
import app.posato.feature.sync.domain.SyncContext
import app.posato.feature.sync.domain.SyncFormatLimits
import app.posato.feature.sync.domain.SyncIdentifier
import app.posato.feature.sync.domain.SyncOperation
import app.posato.feature.sync.domain.SyncOperationPayload
import app.posato.feature.sync.domain.TransportEpochId
import app.posato.feature.sync.domain.TransportKey
import app.posato.feature.sync.domain.WorkspaceId

/** The highest operation kind this release understands, and so the highest a checkpoint it reads may claim. */
internal const val CHECKPOINT_HIGHEST_KIND: Int = 22

/** A signed ADR 0006 bundle a checkpoint carries, with the operation it holds. */
internal data class CheckpointBundle(
    val bundle: EncryptedBundle,
    val operation: SyncOperation,
) {
    override fun toString(): String {
        return "CheckpointBundle(redacted)"
    }
}

/** The state a checkpoint carries (ADR 0006 checkpoint amendment, "State"). */
internal data class CheckpointState(
    val highestKind: Int,
    val greatestClock: HybridLogicalClock,
    val authors: List<CheckpointBundle>,
    val retired: List<AuthorId>,
    val entries: List<StateEntry>,
    val carried: List<CheckpointBundle>,
    val optional: List<CheckpointBundle>,
    val token: ImmutableBytes,
) {
    override fun toString(): String {
        return "CheckpointState(redacted)"
    }
}

/** One sealed chunk and the record name it is saved under. */
internal data class CheckpointChunk(
    val name: SyncIdentifier,
    val bundle: EncryptedBundle,
) {
    override fun toString(): String {
        return "CheckpointChunk(redacted)"
    }
}

/** A head chunk that opened: what the reader needs to fetch and check the other chunks. */
internal class CheckpointHead internal constructor(
    internal val header: CheckpointHeader,
    internal val envelope: ByteArray,
    internal val signer: AuthorId,
    val chunkNames: List<SyncIdentifier>,
    internal val chunkHashes: List<ByteArray>,
    internal val bodyPart: ByteArray,
) {
    val checkpointId: SyncIdentifier
        get() {
            return header.checkpointId
        }

    override fun toString(): String {
        return "CheckpointHead(redacted)"
    }
}

internal data class OpenedCheckpoint(
    val checkpointId: SyncIdentifier,
    val horizonMillis: Long,
    val signer: AuthorId,
    val state: CheckpointState,
    val chunks: List<EncryptedBundle>,
) {
    override fun toString(): String {
        return "OpenedCheckpoint(redacted)"
    }
}

internal enum class CheckpointFailure {
    MALFORMED,
    UNSUPPORTED_VERSION,
    WRONG_CONTEXT,
    CHUNK_MISMATCH,
    AUTHENTICATION_FAILED,
    INVALID_SIGNATURE,
    INVALID_SIGNER,
    INVALID_STATE,
    UNSUPPORTED_KIND,
    MISSING_TOKEN,
    CLOCK_MISMATCH,
    INVALID_HORIZON,
}

internal sealed interface SealCheckpointResult {
    data class Success(
        val checkpointId: SyncIdentifier,
        val chunks: List<CheckpointChunk>,
    ) : SealCheckpointResult

    data object Failure : SealCheckpointResult
}

internal sealed interface ReadCheckpointHeadResult {
    data class Success(
        val head: CheckpointHead,
    ) : ReadCheckpointHeadResult

    data class Failure(
        val reason: CheckpointFailure,
    ) : ReadCheckpointHeadResult
}

internal sealed interface OpenCheckpointResult {
    data class Success(
        val checkpoint: OpenedCheckpoint,
    ) : OpenCheckpointResult

    data class Failure(
        val reason: CheckpointFailure,
    ) : OpenCheckpointResult
}

internal data class CheckpointHeader(
    val checkpointId: SyncIdentifier,
    val context: SyncContext,
    val horizonMillis: Long,
    val index: Int,
    val count: Int,
    val salt: ByteArray,
    val ciphertextLength: Int,
) {
    override fun equals(other: Any?): Boolean {
        return other is CheckpointHeader &&
            checkpointId == other.checkpointId &&
            context == other.context &&
            horizonMillis == other.horizonMillis &&
            index == other.index &&
            count == other.count &&
            salt.contentEquals(other.salt) &&
            ciphertextLength == other.ciphertextLength
    }

    override fun hashCode(): Int {
        return 31 * checkpointId.hashCode() + index
    }

    override fun toString(): String {
        return "CheckpointHeader(redacted)"
    }
}

/**
 * Seals and opens checkpoints (ADR 0006 checkpoint amendment; ADR 0007 head names). Sealing does not judge the
 * state; opening applies every reader check, so a writer's mistake and a forgery are refused alike.
 */
internal class CheckpointCodec(
    private val crypto: SyncCryptoProvider,
) {
    private val bundleCodec = EncryptedBundleCodec(crypto)

    /** The head record name of [epochDay] (UTC days since 1970), keyed by the workspace key. */
    fun headName(
        context: SyncContext,
        transportKey: TransportKey,
        epochDay: Long,
    ): SyncIdentifier? {
        val message = nameDomain + context.bytes() + u32(epochDay)
        val mac = transportKey.useBytes { key -> crypto.hmacSha256(key, message) ?: ByteArray(0) } ?: return null
        if (mac.size < SyncFormatLimits.IDENTIFIER_BYTES) return null
        return mac.copyOfRange(0, SyncFormatLimits.IDENTIFIER_BYTES).useAndClear(::uuidV4)
    }

    /** The state's length, the state, and zero bytes up to the smallest allowed body size; null when too large. */
    fun encodeBody(state: CheckpointState): ByteArray? {
        val encoded = encodeState(state) ?: return null
        val size = BODY_SIZES.firstOrNull { candidate -> candidate >= encoded.size + Int.SIZE_BYTES } ?: return null
        return ByteArray(size).also { body ->
            u32(encoded.size.toLong()).copyInto(body)
            encoded.copyInto(body, Int.SIZE_BYTES)
            encoded.fill(0)
        }
    }

    fun seal(
        state: CheckpointState,
        horizonMillis: Long,
        signer: AuthorId,
        signingKey: SyncSigningKey,
        transportKey: TransportKey,
        context: SyncContext,
        headName: SyncIdentifier,
    ): SealCheckpointResult {
        val body = encodeBody(state) ?: return SealCheckpointResult.Failure
        return body.useAndClear { bytes -> sealBody(bytes, horizonMillis, signer, signingKey, transportKey, context, headName) }
    }

    /** Splits [body] over the head and the other chunks, seals the others first, and the head, which names them, last. */
    fun sealBody(
        body: ByteArray,
        horizonMillis: Long,
        signer: AuthorId,
        signingKey: SyncSigningKey,
        transportKey: TransportKey,
        context: SyncContext,
        headName: SyncIdentifier,
    ): SealCheckpointResult {
        if (body.size !in BODY_SIZES || horizonMillis !in 0..SyncFormatLimits.MAX_PHYSICAL_MILLIS) return SealCheckpointResult.Failure
        val count = chunkCount(body.size)
        val checkpointId = randomIdentifier() ?: return SealCheckpointResult.Failure
        val headCapacity = headCapacity(count)
        val parts = listOf(body.copyOfRange(0, minOf(headCapacity, body.size))) +
            (1 until count).map { index ->
                val start = headCapacity + (index - 1) * CHUNK_PLAINTEXT_BYTES
                body.copyOfRange(start, minOf(start + CHUNK_PLAINTEXT_BYTES, body.size))
            }
        val sealed = mutableListOf<CheckpointChunk>()
        val headPlaintext = CanonicalWriter()
        try {
            headPlaintext.writeU16(HEAD_FORMAT)
            headPlaintext.writeOwnedBytes(signer.value.copyBytes())
            for (index in 1 until count) {
                val name = randomIdentifier() ?: return SealCheckpointResult.Failure
                val header = CheckpointHeader(checkpointId, context, horizonMillis, index, count, ByteArray(0), 0)
                val envelope = sealChunk(header, parts[index], signingKey, transportKey) ?: return SealCheckpointResult.Failure
                val hash = crypto.sha256(envelope) ?: return SealCheckpointResult.Failure
                headPlaintext.writeOwnedBytes(name.copyBytes())
                headPlaintext.writeBytes(hash)
                sealed += CheckpointChunk(name, checkNotNull(EncryptedBundle.fromBytes(envelope)))
            }
            headPlaintext.writeBytes(parts[0])
            val header = CheckpointHeader(checkpointId, context, horizonMillis, 0, count, ByteArray(0), 0)
            val head = headPlaintext.consumeBytes().useAndClear { plaintext -> sealChunk(header, plaintext, signingKey, transportKey) }
                ?: return SealCheckpointResult.Failure
            sealed += CheckpointChunk(headName, checkNotNull(EncryptedBundle.fromBytes(head)))
            return SealCheckpointResult.Success(checkpointId, sealed)
        } finally {
            headPlaintext.clear()
            parts.forEach { part -> part.fill(0) }
        }
    }

    /** Opens the head chunk; the other chunks and every signature are checked by [open]. */
    fun readHead(
        bundle: EncryptedBundle,
        expectedContext: SyncContext,
        transportKey: TransportKey,
    ): ReadCheckpointHeadResult {
        val envelope = bundle.copyBytes()
        val opened = when (val result = openChunk(envelope, expectedContext, transportKey)) {
            is ChunkOpen.Failure -> return ReadCheckpointHeadResult.Failure(result.reason)
            is ChunkOpen.Success -> result
        }
        if (opened.header.index != 0) return ReadCheckpointHeadResult.Failure(CheckpointFailure.MALFORMED)
        val reader = CanonicalReader(opened.plaintext)
        val format = reader.readU16()
        val signer = reader.readBytes(SyncFormatLimits.IDENTIFIER_BYTES)?.let(SyncIdentifier::fromUuidV4Bytes)?.let(::AuthorId)
        val names = mutableListOf<SyncIdentifier>()
        val hashes = mutableListOf<ByteArray>()
        repeat(opened.header.count - 1) {
            val name = reader.readBytes(SyncFormatLimits.IDENTIFIER_BYTES)?.let(SyncIdentifier::fromUuidV4Bytes)
            val hash = reader.readBytes(SHA256_BYTES)
            if (name != null && hash != null) {
                names += name
                hashes += hash
            }
        }
        val bodyPart = reader.readBytes(reader.remaining)
        opened.plaintext.fill(0)
        val complete = format == HEAD_FORMAT && signer != null && names.size == opened.header.count - 1 && names.toSet().size == names.size &&
            bodyPart != null && bodyPart.isNotEmpty()
        if (!complete) return ReadCheckpointHeadResult.Failure(if (format != null && format != HEAD_FORMAT) CheckpointFailure.UNSUPPORTED_VERSION else CheckpointFailure.MALFORMED)
        return ReadCheckpointHeadResult.Success(CheckpointHead(opened.header, envelope, checkNotNull(signer), names, hashes, checkNotNull(bodyPart)))
    }

    /**
     * Opens a checkpoint from its [head] and [chunks]: the head's envelope first, then the chunk saved under each of the
     * head's names in order. Applies every reader check of the ADR 0006 checkpoint amendment.
     */
    fun open(
        head: CheckpointHead,
        chunks: List<EncryptedBundle>,
        expectedContext: SyncContext,
        transportKey: TransportKey,
        readerNowMillis: Long,
    ): OpenCheckpointResult {
        val header = head.header
        if (chunks.size != header.count || !chunks[0].copyBytes().contentEquals(head.envelope)) return failure(CheckpointFailure.CHUNK_MISMATCH)
        val parts = mutableListOf(head.bodyPart)
        val envelopes = mutableListOf(head.envelope)
        for (index in 1 until header.count) {
            val envelope = chunks[index].copyBytes()
            if (!crypto.sha256(envelope).contentEqualsOrFalse(head.chunkHashes[index - 1])) return failure(CheckpointFailure.CHUNK_MISMATCH)
            val opened = when (val result = openChunk(envelope, expectedContext, transportKey)) {
                is ChunkOpen.Failure -> return failure(result.reason)
                is ChunkOpen.Success -> result
            }
            val matches = opened.header.checkpointId == header.checkpointId && opened.header.horizonMillis == header.horizonMillis &&
                opened.header.count == header.count && opened.header.index == index
            if (!matches) return failure(CheckpointFailure.CHUNK_MISMATCH)
            parts += opened.plaintext
            envelopes += envelope
        }
        val body = assembleBody(parts, header.count) ?: return failure(CheckpointFailure.INVALID_STATE)
        val state = body.useAndClear { bytes -> decodeBody(bytes, expectedContext, transportKey) } ?: return failure(CheckpointFailure.INVALID_STATE)
        val reason = stateFailure(state) ?: signerFailure(state, head.signer, envelopes)
            ?: horizonFailure(header.horizonMillis, state.greatestClock, readerNowMillis)
        return if (reason != null) failure(reason) else OpenCheckpointResult.Success(OpenedCheckpoint(header.checkpointId, header.horizonMillis, head.signer, state, chunks))
    }

    private fun failure(reason: CheckpointFailure): OpenCheckpointResult {
        return OpenCheckpointResult.Failure(reason)
    }

    private fun sealChunk(
        template: CheckpointHeader,
        plaintext: ByteArray,
        signingKey: SyncSigningKey,
        transportKey: TransportKey,
    ): ByteArray? {
        val salt = crypto.randomBytes(SyncFormatLimits.BUNDLE_SALT_BYTES)?.takeIf { bytes -> bytes.size == SyncFormatLimits.BUNDLE_SALT_BYTES } ?: return null
        val header = template.copy(salt = salt, ciphertextLength = plaintext.size + SyncFormatLimits.AES_TAG_BYTES)
        val headerBytes = encodeHeader(header)
        val key = deriveKey(transportKey, header) ?: return null
        val ciphertext = try {
            crypto.sealAesGcm(key, implicitNonce, headerBytes, plaintext)
        } catch (_: Exception) {
            null
        } finally {
            key.fill(0)
        }?.takeIf { sealed -> sealed.size == header.ciphertextLength } ?: return null
        val signature = try {
            signaturePreimage(headerBytes, ciphertext).useAndClear(signingKey::sign)
        } catch (_: Exception) {
            null
        }?.takeIf { bytes -> bytes.size == SyncFormatLimits.SIGNATURE_BYTES } ?: return null
        return (headerBytes + ciphertext + signature).takeIf { envelope -> envelope.size <= SyncFormatLimits.COMPLETE_BUNDLE_BYTES }
    }

    private fun openChunk(
        envelope: ByteArray,
        expectedContext: SyncContext,
        transportKey: TransportKey,
    ): ChunkOpen {
        val header = when (val decoded = decodeHeader(envelope)) {
            is HeaderDecode.Failure -> return ChunkOpen.Failure(decoded.reason)
            is HeaderDecode.Success -> decoded.header
        }
        if (header.context != expectedContext) return ChunkOpen.Failure(CheckpointFailure.WRONG_CONTEXT)
        if (envelope.size != CHECKPOINT_HEADER_BYTES + header.ciphertextLength + SyncFormatLimits.SIGNATURE_BYTES) {
            return ChunkOpen.Failure(CheckpointFailure.MALFORMED)
        }
        val key = deriveKey(transportKey, header) ?: return ChunkOpen.Failure(CheckpointFailure.AUTHENTICATION_FAILED)
        val plaintext = try {
            crypto.openAesGcm(
                key,
                implicitNonce,
                envelope.copyOfRange(0, CHECKPOINT_HEADER_BYTES),
                envelope.copyOfRange(CHECKPOINT_HEADER_BYTES, CHECKPOINT_HEADER_BYTES + header.ciphertextLength),
            )
        } catch (_: Exception) {
            null
        } finally {
            key.fill(0)
        }
        return plaintext?.let { bytes -> ChunkOpen.Success(header, bytes) } ?: ChunkOpen.Failure(CheckpointFailure.AUTHENTICATION_FAILED)
    }

    private fun deriveKey(
        transportKey: TransportKey,
        header: CheckpointHeader,
    ): ByteArray? {
        val info = keyDomain + header.context.bytes() + header.checkpointId.copyBytes() + u16(header.index)
        return transportKey.useBytes { key -> crypto.hkdfSha256(key, header.salt, info) ?: ByteArray(0) }
            ?.takeIf { key -> key.size == SyncFormatLimits.AES_KEY_BYTES }
    }

    private fun randomIdentifier(): SyncIdentifier? {
        return crypto.randomBytes(SyncFormatLimits.IDENTIFIER_BYTES)?.useAndClear(::uuidV4)
    }

    /** Every part but the last fills its chunk, and together they are one allowed body size. */
    private fun assembleBody(
        parts: List<ByteArray>,
        count: Int,
    ): ByteArray? {
        val full = parts.dropLast(1).withIndex().all { (index, part) ->
            part.size == if (index == 0) headCapacity(count) else CHUNK_PLAINTEXT_BYTES
        }
        val size = parts.sumOf(ByteArray::size)
        if (!full || parts.last().isEmpty() || size !in BODY_SIZES || chunkCount(size) != count) return null
        val body = ByteArray(size)
        var offset = 0
        parts.forEach { part ->
            part.copyInto(body, offset)
            offset += part.size
            part.fill(0)
        }
        return body
    }

    private fun decodeBody(
        body: ByteArray,
        context: SyncContext,
        transportKey: TransportKey,
    ): CheckpointState? {
        val length = CanonicalReader(body).readU32()?.takeIf { value -> value <= body.size - Int.SIZE_BYTES }?.toInt() ?: return null
        val end = Int.SIZE_BYTES + length
        if ((end until body.size).any { index -> body[index] != ZERO }) return null
        val encoded = body.copyOfRange(Int.SIZE_BYTES, end)
        return encoded.useAndClear { bytes ->
            val raw = decodeRawState(bytes) ?: return@useAndClear null
            val state = resolve(raw, context, transportKey) ?: return@useAndClear null
            state.takeIf { encodeState(state)?.useAndClear { reencoded -> reencoded.contentEquals(bytes) } == true }
        }
    }

    private fun resolve(
        raw: RawState,
        context: SyncContext,
        transportKey: TransportKey,
    ): CheckpointState? {
        return raw.resolve { bytes, _ -> openBundle(bytes, context, transportKey) }
    }

    private fun openBundle(
        bytes: ByteArray,
        context: SyncContext,
        transportKey: TransportKey,
    ): CheckpointBundle? {
        val bundle = EncryptedBundle.fromBytes(bytes) ?: return null
        val decoded = bundleCodec.decode(bundle, context, transportKey) as? DecodeBundleResult.Success ?: return null
        return CheckpointBundle(bundle, decoded.operation)
    }

    /** The structural rules a canonical encoding cannot express. */
    private fun stateFailure(state: CheckpointState): CheckpointFailure? {
        val authorIds = state.authors.map { author -> author.operation.authorId }
        val orderedIds = state.entries.mapNotNull { entry -> entry.order?.operationId }
        val clocks = state.entries.mapNotNull { entry -> entry.order?.clock } +
            (state.authors + state.carried + state.optional).map { carried -> carried.operation.clock }
        val optionalBytes = state.optional.sumOf { carried -> carried.bundle.copyBytes().size.toLong() }
        val wellFormed = authorIds.isStrictlyAscending { id -> id.value } &&
            state.retired.isStrictlyAscending { id -> id.value } &&
            authorIds.none { id -> id in state.retired } &&
            orderedIds.toSet().size == orderedIds.size &&
            state.entries.all(::isValidEntry) &&
            state.carried.size <= SyncFormatLimits.MAX_STAGED_BUNDLES &&
            state.carried.isStrictlyAscending { carried -> carried.operation.operationId.value } &&
            state.optional.isStrictlyAscending { carried -> carried.operation.operationId.value } &&
            state.optional.all { carried -> carried.operation.payload is SyncOperationPayload.OptionalExtension } &&
            optionalBytes <= MAX_OPTIONAL_BYTES &&
            state.token.copyBytes().size <= MAX_TOKEN_BYTES
        return when {
            !wellFormed -> CheckpointFailure.INVALID_STATE
            state.highestKind > CHECKPOINT_HIGHEST_KIND -> CheckpointFailure.UNSUPPORTED_KIND
            state.token.copyBytes().size == 0 -> CheckpointFailure.MISSING_TOKEN
            clocks.maxOrNull() != state.greatestClock -> CheckpointFailure.CLOCK_MISMATCH
            else -> null
        }
    }

    private fun signerFailure(
        state: CheckpointState,
        signer: AuthorId,
        envelopes: List<ByteArray>,
    ): CheckpointFailure? {
        val key = state.authors.firstOrNull { author -> author.operation.authorId == signer }?.operation?.publicSigningKey
            ?: return CheckpointFailure.INVALID_SIGNER
        return CheckpointFailure.INVALID_SIGNATURE.takeUnless { envelopes.all { envelope -> verifies(envelope, key) } }
    }

    private fun verifies(
        envelope: ByteArray,
        key: PublicSigningKey,
    ): Boolean {
        val ciphertextEnd = envelope.size - SyncFormatLimits.SIGNATURE_BYTES
        return try {
            signaturePreimage(envelope.copyOfRange(0, CHECKPOINT_HEADER_BYTES), envelope.copyOfRange(CHECKPOINT_HEADER_BYTES, ciphertextEnd))
                .useAndClear { preimage -> crypto.verifyEd25519(key, preimage, envelope.copyOfRange(ciphertextEnd, envelope.size)) }
        } catch (_: Exception) {
            false
        }
    }

    private fun horizonFailure(
        horizonMillis: Long,
        greatestClock: HybridLogicalClock,
        readerNowMillis: Long,
    ): CheckpointFailure? {
        val valid = horizonMillis <= greatestClock.physicalMillis && horizonMillis <= readerNowMillis + MAX_HORIZON_LEAD_MILLIS
        return CheckpointFailure.INVALID_HORIZON.takeUnless { valid }
    }
}

private sealed interface ChunkOpen {
    class Success(
        val header: CheckpointHeader,
        val plaintext: ByteArray,
    ) : ChunkOpen

    class Failure(
        val reason: CheckpointFailure,
    ) : ChunkOpen
}

private sealed interface HeaderDecode {
    class Success(
        val header: CheckpointHeader,
    ) : HeaderDecode

    class Failure(
        val reason: CheckpointFailure,
    ) : HeaderDecode
}

private class RawEntry(
    val clock: HybridLogicalClock?,
    val authorIndex: Int,
    val operationId: BundleId?,
    val payload: SyncOperationPayload,
)

private class RawState(
    val highestKind: Int,
    val greatestClock: HybridLogicalClock,
    val authors: List<ByteArray>,
    val retired: List<AuthorId>,
    val entries: List<RawEntry>,
    val carried: List<ByteArray>,
    val optional: List<ByteArray>,
    val token: ByteArray,
)

/** Kinds whose register needs the total order; the others are facts that hold whatever their order. */
private fun SyncOperationPayload.isOrderedEntry(): Boolean? {
    return when (this) {
        is SyncOperationPayload.DomainPresent,
        is SyncOperationPayload.DomainAbsent,
        is SyncOperationPayload.SetDomainWindow,
        is SyncOperationPayload.PauseSetPut,
        is SyncOperationPayload.PauseSetDefault,
        is SyncOperationPayload.ApplicationPolicyPresent,
        SyncOperationPayload.ApplicationPolicyAbsent,
        is SyncOperationPayload.SessionStart,
        is SyncOperationPayload.SchedulePut,
        is SyncOperationPayload.ScheduleBreak -> true

        is SyncOperationPayload.PauseSetRemove,
        is SyncOperationPayload.ScheduleRemove,
        is SyncOperationPayload.SessionEnd,
        is SyncOperationPayload.ScheduleSkip,
        is SyncOperationPayload.ScheduleOccurrenceEnd,
        is SyncOperationPayload.ScheduleBreakEnd,
        SyncOperationPayload.PauseSetsEnabled -> false

        SyncOperationPayload.AuthorRegister,
        is SyncOperationPayload.OptionalExtension -> null
    }
}

private fun isValidEntry(entry: StateEntry): Boolean {
    val payload = entry.payload
    val explicitSet = when (payload) {
        is SyncOperationPayload.DomainPresent -> payload.setId != null
        is SyncOperationPayload.DomainAbsent -> payload.setId != null
        is SyncOperationPayload.SchedulePut -> payload.setId != null
        is SyncOperationPayload.SessionStart -> payload.setId != null
        else -> true
    }
    val breakConsistent = (payload as? SyncOperationPayload.ScheduleBreak)?.let { taken ->
        entry.order?.let { order -> taken.startEpochMillis <= order.clock.physicalMillis } ?: false
    } ?: true
    return explicitSet && breakConsistent && payload.isOrderedEntry() == (entry.order != null)
}

/** Entries name their set explicitly, so the reader never meets the legacy kinds 2, 3, 6, and 8. */
private fun SyncOperationPayload.withExplicitSet(): SyncOperationPayload {
    return when (this) {
        is SyncOperationPayload.DomainPresent -> if (setId == null) copy(setId = PauseSetId.FIRST) else this
        is SyncOperationPayload.DomainAbsent -> if (setId == null) copy(setId = PauseSetId.FIRST) else this
        is SyncOperationPayload.SchedulePut -> if (setId == null) copy(setId = PauseSetId.FIRST) else this
        is SyncOperationPayload.SessionStart -> if (setId == null) copy(setId = PauseSetId.FIRST) else this
        else -> this
    }
}

/**
 * A merged checkpoint's state as the replica keeps it: the state's encoding, then each carried bundle's operation in
 * the order the encoding holds the bundles, as a bundle row keeps its operation beside its bundle.
 */
internal fun encodeStoredCheckpointState(state: CheckpointState): ByteArray? {
    val encoded = encodeState(state) ?: return null
    val bundles = state.authors.sortedBy { author -> author.operation.authorId.value } + state.carried.sortedBy(::bundleOrder) +
        state.optional.sortedBy(::bundleOrder)
    val operations = bundles.map { carried -> SyncOperationCodec.encode(carried.operation) ?: return null }
    val writer = CanonicalWriter()
    return try {
        writer.writeU32(encoded.size.toLong())
        writer.writeOwnedBytes(encoded)
        writer.writeBlobs(operations)
        writer.consumeBytes()
    } finally {
        writer.clear()
    }
}

/** The state [encodeStoredCheckpointState] wrote, or null for any other bytes. */
internal fun decodeStoredCheckpointState(bytes: ByteArray): CheckpointState? {
    val reader = CanonicalReader(bytes)
    val length = reader.readU32()?.takeIf { value -> value <= reader.remaining }?.toInt() ?: return null
    val encoded = reader.readBytes(length) ?: return null
    val operations = reader.readBlobs() ?: return null
    if (reader.remaining != 0) return null
    val raw = decodeRawState(encoded) ?: return null
    if (operations.size != raw.authors.size + raw.carried.size + raw.optional.size) return null
    val state = raw.resolve { bundle, position ->
        val operation = SyncOperationCodec.decode(operations[position]) ?: return@resolve null
        EncryptedBundle.fromBytes(bundle)?.let { decoded -> CheckpointBundle(decoded, operation) }
    } ?: return null
    return state.takeIf { encodeState(state)?.contentEquals(encoded) == true }
}

/** The chunks of a merged checkpoint as the replica keeps them, in the order the codec opens them. */
internal fun encodeCheckpointChunks(chunks: List<EncryptedBundle>): ByteArray {
    val writer = CanonicalWriter()
    return try {
        writer.writeBlobs(chunks.map(EncryptedBundle::copyBytes))
        writer.consumeBytes()
    } finally {
        writer.clear()
    }
}

internal fun decodeCheckpointChunks(bytes: ByteArray): List<EncryptedBundle>? {
    val reader = CanonicalReader(bytes)
    val chunks = reader.readBlobs()?.map { chunk -> EncryptedBundle.fromBytes(chunk) ?: return null } ?: return null
    return chunks.takeIf { reader.remaining == 0 && chunks.size in 1..MAX_CHUNKS }
}

/** The content a merged checkpoint's replica row adds to the content summary. */
internal fun MergedCheckpoint.rowContent(ordinal: Int): ByteArray? {
    val stored = encodeStoredCheckpointState(state) ?: return null
    val writer = CanonicalWriter()
    return try {
        writer.writeOwnedBytes(checkpointId.copyBytes())
        writer.writeU32(ordinal.toLong())
        writer.writeLong(horizonMillis)
        writer.writeLong(mergedAtMillis)
        writer.writeOwnedBytes(signer.value.copyBytes())
        writer.writeBlobs(listOf(encodeCheckpointChunks(chunks), stored))
        writer.consumeBytes()
    } finally {
        writer.clear()
    }
}

private fun bundleOrder(carried: CheckpointBundle): SyncIdentifier {
    return carried.operation.operationId.value
}

/** Resolves bundles with [open], given each bundle and its position over authors, carried, then optional. */
private fun RawState.resolve(open: (ByteArray, Int) -> CheckpointBundle?): CheckpointState? {
    var position = 0
    val authors = authors.map { bytes -> open(bytes, position++) ?: return null }
    val carried = carried.map { bytes -> open(bytes, position++) ?: return null }
    val optional = optional.map { bytes -> open(bytes, position++) ?: return null }
    val table = authors.map { author -> author.operation.authorId } + retired
    val entries = entries.map { entry ->
        val order = entry.clock?.let { clock ->
            OperationOrder(clock, table.getOrNull(entry.authorIndex) ?: return null, checkNotNull(entry.operationId))
        }
        StateEntry(order, entry.payload)
    }
    return CheckpointState(highestKind, greatestClock, authors, retired, entries, carried, optional, ImmutableBytes(token))
}

private fun encodeState(state: CheckpointState): ByteArray? {
    val authors = state.authors.sortedBy { author -> author.operation.authorId.value }
    val retired = state.retired.sortedBy(AuthorId::value)
    val indexes = (authors.map { author -> author.operation.authorId } + retired).withIndex().associate { (index, id) -> id to index }
    val entries = state.entries.map { entry -> encodeEntry(entry, indexes) ?: return null }.sortedWith(::compareBytes)
    val writer = CanonicalWriter()
    return try {
        writer.writeU16(STATE_FORMAT)
        writer.writeU16(state.highestKind)
        writer.writeLong(state.greatestClock.physicalMillis)
        writer.writeU16(state.greatestClock.logicalCounter)
        writer.writeBlobs(authors.map { author -> author.bundle.copyBytes() })
        writer.writeU32(retired.size.toLong())
        retired.forEach { id -> writer.writeOwnedBytes(id.value.copyBytes()) }
        writer.writeBlobs(entries)
        writer.writeBlobs(state.carried.sortedBy { carried -> carried.operation.operationId.value }.map { carried -> carried.bundle.copyBytes() })
        writer.writeBlobs(state.optional.sortedBy { carried -> carried.operation.operationId.value }.map { carried -> carried.bundle.copyBytes() })
        writer.writeU32(state.token.copyBytes().size.toLong())
        writer.writeOwnedBytes(state.token.copyBytes())
        writer.consumeBytes().takeIf { bytes -> bytes.size <= MAX_STATE_BYTES }
    } catch (_: IllegalArgumentException) {
        null
    } finally {
        writer.clear()
    }
}

private fun encodeEntry(
    entry: StateEntry,
    indexes: Map<AuthorId, Int>,
): ByteArray? {
    val payload = SyncOperationCodec.encodePayload(entry.payload.withExplicitSet()) ?: return null
    val writer = CanonicalWriter()
    return try {
        val order = entry.order
        if (order == null) {
            writer.writeByte(0)
        } else {
            writer.writeByte(1)
            writer.writeLong(order.clock.physicalMillis)
            writer.writeU16(order.clock.logicalCounter)
            writer.writeU32((indexes[order.authorId] ?: return null).toLong())
            writer.writeOwnedBytes(order.operationId.value.copyBytes())
        }
        writer.writeOwnedBytes(payload)
        writer.consumeBytes()
    } finally {
        writer.clear()
    }
}

private fun decodeRawState(bytes: ByteArray): RawState? {
    val reader = CanonicalReader(bytes)
    if (reader.readU16() != STATE_FORMAT) return null
    val highestKind = reader.readU16() ?: return null
    val physical = reader.readLong()?.takeIf { value -> value in 0..SyncFormatLimits.MAX_PHYSICAL_MILLIS } ?: return null
    val logical = reader.readU16() ?: return null
    val authors = reader.readBlobs() ?: return null
    val retiredCount = reader.readCount(SyncFormatLimits.IDENTIFIER_BYTES) ?: return null
    val retired = List(retiredCount) { reader.readBytes(SyncFormatLimits.IDENTIFIER_BYTES)?.let(SyncIdentifier::fromUuidV4Bytes)?.let(::AuthorId) ?: return null }
    val entryBytes = reader.readBlobs() ?: return null
    if (!entryBytes.isStrictlyAscendingBytes()) return null
    val entries = entryBytes.map { entry -> decodeEntry(entry) ?: return null }
    val carried = reader.readBlobs() ?: return null
    val optional = reader.readBlobs() ?: return null
    val tokenLength = reader.readU32()?.takeIf { value -> value <= reader.remaining }?.toInt() ?: return null
    val token = reader.readBytes(tokenLength) ?: return null
    if (reader.remaining != 0) return null
    return RawState(highestKind, HybridLogicalClock(physical, logical), authors, retired, entries, carried, optional, token)
}

private fun decodeEntry(bytes: ByteArray): RawEntry? {
    val reader = CanonicalReader(bytes)
    return when (reader.readByte()) {
        0 -> {
            val payload = reader.readBytes(reader.remaining)?.let(SyncOperationCodec::decodePayload) ?: return null
            RawEntry(null, 0, null, payload)
        }

        1 -> {
            val physical = reader.readLong()?.takeIf { value -> value in 0..SyncFormatLimits.MAX_PHYSICAL_MILLIS } ?: return null
            val logical = reader.readU16() ?: return null
            val index = reader.readU32()?.takeIf { value -> value <= Int.MAX_VALUE }?.toInt() ?: return null
            val operationId = reader.readBytes(SyncFormatLimits.IDENTIFIER_BYTES)?.let(SyncIdentifier::fromUuidV4Bytes)?.let(::BundleId) ?: return null
            val payload = reader.readBytes(reader.remaining)?.let(SyncOperationCodec::decodePayload) ?: return null
            RawEntry(HybridLogicalClock(physical, logical), index, operationId, payload)
        }

        else -> {
            null
        }
    }
}

private fun encodeHeader(header: CheckpointHeader): ByteArray {
    val writer = CanonicalWriter(CHECKPOINT_HEADER_BYTES)
    return try {
        writer.writeBytes(checkpointMagic)
        writer.writeU16(CHECKPOINT_FORMAT)
        writer.writeU16(CHECKPOINT_SUITE)
        writer.writeOwnedBytes(header.checkpointId.copyBytes())
        writer.writeOwnedBytes(header.context.bytes())
        writer.writeLong(header.horizonMillis)
        writer.writeU16(header.index)
        writer.writeU16(header.count)
        writer.writeBytes(header.salt)
        writer.writeU32(header.ciphertextLength.toLong())
        writer.consumeBytes()
    } finally {
        writer.clear()
    }
}

private fun decodeHeader(envelope: ByteArray): HeaderDecode {
    if (envelope.size < CHECKPOINT_HEADER_BYTES) return HeaderDecode.Failure(CheckpointFailure.MALFORMED)
    val reader = CanonicalReader(envelope.copyOfRange(0, CHECKPOINT_HEADER_BYTES))
    val validMagic = reader.readBytes(checkpointMagic.size)?.contentEquals(checkpointMagic) == true
    val format = reader.readU16()
    val suite = reader.readU16()
    if (validMagic && (format != CHECKPOINT_FORMAT || suite != CHECKPOINT_SUITE)) return HeaderDecode.Failure(CheckpointFailure.UNSUPPORTED_VERSION)
    val checkpointId = reader.readIdentifier()
    val workspaceId = reader.readIdentifier()?.let(::WorkspaceId)
    val transportEpochId = reader.readIdentifier()?.let(::TransportEpochId)
    val keyEpochId = reader.readIdentifier()?.let(::KeyEpochId)
    val horizon = reader.readLong()?.takeIf { value -> value in 0..SyncFormatLimits.MAX_PHYSICAL_MILLIS }
    val index = reader.readU16()
    val count = reader.readU16()?.takeIf { value -> value in 1..MAX_CHUNKS }
    val salt = reader.readBytes(SyncFormatLimits.BUNDLE_SALT_BYTES)
    val ciphertextLength = reader.readU32()?.takeIf { value -> value in SyncFormatLimits.AES_TAG_BYTES.toLong()..MAX_CIPHERTEXT_BYTES }?.toInt()
    val fields = listOf(checkpointId, workspaceId, transportEpochId, keyEpochId, horizon, index, count, salt, ciphertextLength)
    if (!validMagic || fields.any { field -> field == null } || checkNotNull(index) >= checkNotNull(count)) {
        return HeaderDecode.Failure(CheckpointFailure.MALFORMED)
    }
    val context = SyncContext(checkNotNull(workspaceId), checkNotNull(transportEpochId), checkNotNull(keyEpochId))
    return HeaderDecode.Success(
        CheckpointHeader(checkNotNull(checkpointId), context, checkNotNull(horizon), checkNotNull(index), checkNotNull(count), checkNotNull(salt), checkNotNull(ciphertextLength)),
    )
}

/** Whether [bytes] begin with the checkpoint chunk magic, so the change feed can pass a chunk over. */
internal fun isCheckpointChunk(bytes: ByteArray): Boolean {
    return bytes.size >= checkpointMagic.size && checkpointMagic.indices.all { index -> bytes[index] == checkpointMagic[index] }
}

private fun signaturePreimage(
    header: ByteArray,
    ciphertext: ByteArray,
): ByteArray {
    val writer = CanonicalWriter(signatureDomain.size + 2 * Int.SIZE_BYTES + header.size + ciphertext.size)
    return try {
        writer.writeBytes(signatureDomain)
        writer.writeU32(header.size.toLong())
        writer.writeBytes(header)
        writer.writeU32(ciphertext.size.toLong())
        writer.writeBytes(ciphertext)
        writer.consumeBytes()
    } finally {
        writer.clear()
    }
}

private fun headCapacity(count: Int): Int {
    return CHUNK_PLAINTEXT_BYTES - HEAD_PREFIX_BYTES - (count - 1) * NAMED_CHUNK_BYTES
}

/** The fewest chunks whose capacity holds a body of [size] bytes. */
private fun chunkCount(size: Int): Int {
    return (1..MAX_CHUNKS).first { count -> headCapacity(count) + (count - 1) * CHUNK_PLAINTEXT_BYTES >= size }
}

private fun uuidV4(bytes: ByteArray): SyncIdentifier? {
    val fixed = bytes.copyOf()
    fixed[UUID_VERSION_INDEX] = (fixed[UUID_VERSION_INDEX].toInt() and UUID_VERSION_CLEAR_MASK or UUID_VERSION_FOUR).toByte()
    fixed[UUID_VARIANT_INDEX] = (fixed[UUID_VARIANT_INDEX].toInt() and UUID_VARIANT_CLEAR_MASK or UUID_RFC_VARIANT).toByte()
    return fixed.useAndClear(SyncIdentifier::fromUuidV4Bytes)
}

private fun SyncContext.bytes(): ByteArray {
    return workspaceId.value.copyBytes() + transportEpochId.value.copyBytes() + keyEpochId.value.copyBytes()
}

private fun u16(value: Int): ByteArray {
    return byteArrayOf((value ushr Byte.SIZE_BITS).toByte(), value.toByte())
}

private fun u32(value: Long): ByteArray {
    return ByteArray(Int.SIZE_BYTES) { index -> (value ushr (Byte.SIZE_BITS * (Int.SIZE_BYTES - 1 - index))).toByte() }
}

private fun CanonicalWriter.writeBlobs(blobs: List<ByteArray>) {
    writeU32(blobs.size.toLong())
    blobs.forEach { blob ->
        writeU32(blob.size.toLong())
        writeOwnedBytes(blob)
    }
}

private fun CanonicalReader.readCount(minimumBytes: Int): Int? {
    return readU32()?.takeIf { count -> count * minimumBytes <= remaining }?.toInt()
}

private fun CanonicalReader.readBlobs(): List<ByteArray>? {
    val count = readCount(Int.SIZE_BYTES) ?: return null
    return List(count) {
        val length = readU32()?.takeIf { value -> value in 1..remaining.toLong() }?.toInt() ?: return null
        readBytes(length) ?: return null
    }
}

private fun CanonicalReader.readIdentifier(): SyncIdentifier? {
    return readBytes(SyncFormatLimits.IDENTIFIER_BYTES)?.let(SyncIdentifier::fromUuidV4Bytes)
}

private fun compareBytes(
    first: ByteArray,
    second: ByteArray,
): Int {
    for (index in 0 until minOf(first.size, second.size)) {
        val comparison = (first[index].toInt() and BYTE_MASK).compareTo(second[index].toInt() and BYTE_MASK)
        if (comparison != 0) return comparison
    }
    return first.size.compareTo(second.size)
}

private fun List<ByteArray>.isStrictlyAscendingBytes(): Boolean {
    return zipWithNext().all { (first, second) -> compareBytes(first, second) < 0 }
}

private fun <T> List<T>.isStrictlyAscending(key: (T) -> SyncIdentifier): Boolean {
    return zipWithNext().all { (first, second) -> key(first) < key(second) }
}

private fun ByteArray?.contentEqualsOrFalse(other: ByteArray): Boolean {
    return this != null && contentEquals(other)
}

private val checkpointMagic = "PSC1".encodeToByteArray()
private val keyDomain = "app.posato.sync.checkpoint-key.v1".encodeToByteArray()
private val signatureDomain = "app.posato.sync.checkpoint-signature.v1".encodeToByteArray()
private val nameDomain = "app.posato.sync.checkpoint-name.v1".encodeToByteArray()
private val implicitNonce = ByteArray(SyncFormatLimits.AES_NONCE_BYTES)
private val BODY_SIZES = listOf(16, 32, 64, 128, 256, 512).map { kibibytes -> kibibytes * 1_024 }
private const val CHECKPOINT_FORMAT = 1
private const val CHECKPOINT_SUITE = 1
private const val HEAD_FORMAT = 1
private const val STATE_FORMAT = 1
private const val CHECKPOINT_HEADER_BYTES = 120
private const val CHUNK_PLAINTEXT_BYTES = SyncFormatLimits.COMPLETE_BUNDLE_BYTES - CHECKPOINT_HEADER_BYTES -
    SyncFormatLimits.AES_TAG_BYTES - SyncFormatLimits.SIGNATURE_BYTES
private const val MAX_CIPHERTEXT_BYTES = (CHUNK_PLAINTEXT_BYTES + SyncFormatLimits.AES_TAG_BYTES).toLong()
private const val MAX_CHUNKS = 9
private const val SHA256_BYTES = 32
private const val HEAD_PREFIX_BYTES = 2 + SyncFormatLimits.IDENTIFIER_BYTES
private const val NAMED_CHUNK_BYTES = SyncFormatLimits.IDENTIFIER_BYTES + SHA256_BYTES
private const val MAX_STATE_BYTES = 512 * 1_024 - Int.SIZE_BYTES
private const val MAX_OPTIONAL_BYTES = 256L * 1_024
private const val MAX_TOKEN_BYTES = 16_384
private const val MAX_HORIZON_LEAD_MILLIS = 3_600_000L
private const val ZERO: Byte = 0
private const val BYTE_MASK = 0xFF
private const val UUID_VERSION_INDEX = 6
private const val UUID_VARIANT_INDEX = 8
private const val UUID_VERSION_CLEAR_MASK = 0x0F
private const val UUID_VERSION_FOUR = 0x40
private const val UUID_VARIANT_CLEAR_MASK = 0x3F
private const val UUID_RFC_VARIANT = 0x80
