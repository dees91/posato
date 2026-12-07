package app.posato.feature.sync.data

import app.posato.feature.sync.domain.AuthorId
import app.posato.feature.sync.domain.EncryptedBundle
import app.posato.feature.sync.domain.KeyEpochId
import app.posato.feature.sync.domain.PublicSigningKey
import app.posato.feature.sync.domain.SyncContext
import app.posato.feature.sync.domain.SyncFormatLimits
import app.posato.feature.sync.domain.SyncIdentifier
import app.posato.feature.sync.domain.TransportEpochId
import app.posato.feature.sync.domain.TransportKey
import app.posato.feature.sync.domain.WorkspaceId

/** The keyed cryptography of checkpoint chunks: head names, chunk keys, sealing, opening, and signatures. */
internal class CheckpointChunkCrypto(
    private val crypto: SyncCryptoProvider,
) {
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

    fun randomIdentifier(): SyncIdentifier? {
        return crypto.randomBytes(SyncFormatLimits.IDENTIFIER_BYTES)?.useAndClear(::uuidV4)
    }

    fun sealChunk(
        template: CheckpointHeader,
        plaintext: ByteArray,
        signingKey: SyncSigningKey,
        transportKey: TransportKey,
    ): ByteArray? {
        val salt = crypto.randomBytes(SyncFormatLimits.BUNDLE_SALT_BYTES)
            ?.takeIf { bytes -> bytes.size == SyncFormatLimits.BUNDLE_SALT_BYTES } ?: return null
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

    fun openChunk(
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

    /**
     * Checks [chunks] against [head]: the head's envelope first, then the chunk saved under each of the head's names in
     * order. Adds each chunk's plaintext to [parts] and its envelope to [envelopes]; returns the first failure, if any.
     */
    fun openChunks(
        head: CheckpointHead,
        chunks: List<EncryptedBundle>,
        expectedContext: SyncContext,
        transportKey: TransportKey,
        parts: MutableList<ByteArray>,
        envelopes: MutableList<ByteArray>,
    ): CheckpointFailure? {
        val header = head.header
        if (chunks.size != header.count || !chunks[0].copyBytes().contentEquals(head.envelope)) return CheckpointFailure.CHUNK_MISMATCH
        parts += head.bodyPart
        envelopes += head.envelope
        for (index in 1 until header.count) {
            val envelope = chunks[index].copyBytes()
            when (val opened = openFollowing(head, index, envelope, expectedContext, transportKey)) {
                is ChunkOpen.Failure -> {
                    return opened.reason
                }

                is ChunkOpen.Success -> {
                    parts += opened.plaintext
                    envelopes += envelope
                }
            }
        }
        return null
    }

    fun signerFailure(
        state: CheckpointState,
        signer: AuthorId,
        envelopes: List<ByteArray>,
    ): CheckpointFailure? {
        val key = state.authors.firstOrNull { author -> author.operation.authorId == signer }?.operation?.publicSigningKey
            ?: return CheckpointFailure.INVALID_SIGNER
        return CheckpointFailure.INVALID_SIGNATURE.takeUnless { envelopes.all { envelope -> verifies(envelope, key) } }
    }

    /** Opens the chunk at [index] after the head, which must hash to the head's entry and belong to the same checkpoint. */
    private fun openFollowing(
        head: CheckpointHead,
        index: Int,
        envelope: ByteArray,
        expectedContext: SyncContext,
        transportKey: TransportKey,
    ): ChunkOpen {
        if (!crypto.sha256(envelope).contentEqualsOrFalse(head.chunkHashes[index - 1])) return ChunkOpen.Failure(CheckpointFailure.CHUNK_MISMATCH)
        val opened = openChunk(envelope, expectedContext, transportKey)
        if (opened !is ChunkOpen.Success) return opened
        val header = head.header
        val matches = opened.header.checkpointId == header.checkpointId && opened.header.horizonMillis == header.horizonMillis &&
            opened.header.count == header.count && opened.header.index == index
        return if (matches) opened else ChunkOpen.Failure(CheckpointFailure.CHUNK_MISMATCH)
    }

    private fun deriveKey(
        transportKey: TransportKey,
        header: CheckpointHeader,
    ): ByteArray? {
        val info = keyDomain + header.context.bytes() + header.checkpointId.copyBytes() + u16(header.index)
        return transportKey.useBytes { key -> crypto.hkdfSha256(key, header.salt, info) ?: ByteArray(0) }
            ?.takeIf { key -> key.size == SyncFormatLimits.AES_KEY_BYTES }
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
}

internal sealed interface ChunkOpen {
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

/** Whether [bytes] begin with the checkpoint chunk magic, so the change feed can pass a chunk over. */
internal fun isCheckpointChunk(bytes: ByteArray): Boolean {
    return bytes.size >= checkpointMagic.size && checkpointMagic.indices.all { index -> bytes[index] == checkpointMagic[index] }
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
        CheckpointHeader(
            checkNotNull(checkpointId),
            context,
            checkNotNull(horizon),
            checkNotNull(index),
            checkNotNull(count),
            checkNotNull(salt),
            checkNotNull(ciphertextLength),
        ),
    )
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

private fun CanonicalReader.readIdentifier(): SyncIdentifier? {
    return readBytes(SyncFormatLimits.IDENTIFIER_BYTES)?.let(SyncIdentifier::fromUuidV4Bytes)
}

private fun ByteArray?.contentEqualsOrFalse(other: ByteArray): Boolean {
    return this != null && contentEquals(other)
}

private val checkpointMagic = "PSC1".encodeToByteArray()
private val keyDomain = "app.posato.sync.checkpoint-key.v1".encodeToByteArray()
private val signatureDomain = "app.posato.sync.checkpoint-signature.v1".encodeToByteArray()
private val nameDomain = "app.posato.sync.checkpoint-name.v1".encodeToByteArray()
private val implicitNonce = ByteArray(SyncFormatLimits.AES_NONCE_BYTES)
private const val CHECKPOINT_FORMAT = 1
private const val CHECKPOINT_SUITE = 1
private const val MAX_CIPHERTEXT_BYTES = (CHUNK_PLAINTEXT_BYTES + SyncFormatLimits.AES_TAG_BYTES).toLong()
private const val UUID_VERSION_INDEX = 6
private const val UUID_VARIANT_INDEX = 8
private const val UUID_VERSION_CLEAR_MASK = 0x0F
private const val UUID_VERSION_FOUR = 0x40
private const val UUID_VARIANT_CLEAR_MASK = 0x3F
private const val UUID_RFC_VARIANT = 0x80
