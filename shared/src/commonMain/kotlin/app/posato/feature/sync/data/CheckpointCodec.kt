package app.posato.feature.sync.data

import app.posato.feature.sync.domain.AuthorId
import app.posato.feature.sync.domain.EncryptedBundle
import app.posato.feature.sync.domain.SyncContext
import app.posato.feature.sync.domain.SyncFormatLimits
import app.posato.feature.sync.domain.SyncIdentifier
import app.posato.feature.sync.domain.TransportKey

/**
 * Seals and opens checkpoints (ADR 0006 checkpoint amendment; ADR 0007 head names). Sealing does not judge the
 * state; opening applies every reader check, so a writer's mistake and a forgery are refused alike.
 */
internal class CheckpointCodec(
    private val crypto: SyncCryptoProvider,
) {
    private val bundleCodec = EncryptedBundleCodec(crypto)
    private val chunkCrypto = CheckpointChunkCrypto(crypto)

    /** The head record name of [epochDay] (UTC days since 1970), keyed by the workspace key. */
    fun headName(
        context: SyncContext,
        transportKey: TransportKey,
        epochDay: Long,
    ): SyncIdentifier? {
        return chunkCrypto.headName(context, transportKey, epochDay)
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
        return body.useAndClear { bytes ->
            sealBody(bytes, horizonMillis, signer, signingKey, transportKey, context, headName)
        }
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
        if (body.size !in BODY_SIZES || horizonMillis !in 0..SyncFormatLimits.MAX_PHYSICAL_MILLIS) {
            return SealCheckpointResult.Failure
        }
        val count = chunkCount(body.size)
        val checkpointId = chunkCrypto.randomIdentifier() ?: return SealCheckpointResult.Failure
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
                val name = chunkCrypto.randomIdentifier() ?: return SealCheckpointResult.Failure
                val header = CheckpointHeader(checkpointId, context, horizonMillis, index, count, ByteArray(0), 0)
                val envelope = chunkCrypto.sealChunk(header, parts[index], signingKey, transportKey)
                    ?: return SealCheckpointResult.Failure
                val hash = crypto.sha256(envelope) ?: return SealCheckpointResult.Failure
                headPlaintext.writeOwnedBytes(name.copyBytes())
                headPlaintext.writeBytes(hash)
                sealed += CheckpointChunk(name, checkNotNull(EncryptedBundle.fromBytes(envelope)))
            }
            headPlaintext.writeBytes(parts[0])
            val header = CheckpointHeader(checkpointId, context, horizonMillis, 0, count, ByteArray(0), 0)
            val head = headPlaintext.consumeBytes().useAndClear { plaintext ->
                chunkCrypto.sealChunk(header, plaintext, signingKey, transportKey)
            } ?: return SealCheckpointResult.Failure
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
        val opened = when (val result = chunkCrypto.openChunk(envelope, expectedContext, transportKey)) {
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
            val hash = reader.readBytes(CHUNK_HASH_BYTES)
            if (name != null && hash != null) {
                names += name
                hashes += hash
            }
        }
        val bodyPart = reader.readBytes(reader.remaining)
        opened.plaintext.fill(0)
        val complete = format == HEAD_FORMAT && signer != null && names.size == opened.header.count - 1 &&
            names.toSet().size == names.size && bodyPart != null && bodyPart.isNotEmpty()
        if (!complete) {
            val reason = if (format != null && format != HEAD_FORMAT) CheckpointFailure.UNSUPPORTED_VERSION else CheckpointFailure.MALFORMED
            return ReadCheckpointHeadResult.Failure(reason)
        }
        val head = CheckpointHead(opened.header, envelope, checkNotNull(signer), names, hashes, checkNotNull(bodyPart))
        return ReadCheckpointHeadResult.Success(head)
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
        val parts = mutableListOf<ByteArray>()
        val envelopes = mutableListOf<ByteArray>()
        val chunkFailure = chunkCrypto.openChunks(head, chunks, expectedContext, transportKey, parts, envelopes)
        if (chunkFailure != null) return OpenCheckpointResult.Failure(chunkFailure)
        val body = assembleBody(parts, header.count) ?: return OpenCheckpointResult.Failure(CheckpointFailure.INVALID_STATE)
        val state = body.useAndClear { bytes -> decodeBody(bytes, expectedContext, transportKey) }
            ?: return OpenCheckpointResult.Failure(CheckpointFailure.INVALID_STATE)
        val reason = checkpointStateFailure(state) ?: chunkCrypto.signerFailure(state, head.signer, envelopes)
            ?: checkpointHorizonFailure(header.horizonMillis, state.greatestClock, readerNowMillis)
        if (reason != null) return OpenCheckpointResult.Failure(reason)
        return OpenCheckpointResult.Success(OpenedCheckpoint(header.checkpointId, header.horizonMillis, head.signer, state, chunks))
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
            val state = raw.resolve { bundle, _ -> openBundle(bundle, context, transportKey) } ?: return@useAndClear null
            state.takeIf { encodeState(state)?.useAndClear { reencoded -> reencoded.contentEquals(bytes) } == true }
        }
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
}

private const val HEAD_FORMAT = 1
private const val ZERO: Byte = 0
