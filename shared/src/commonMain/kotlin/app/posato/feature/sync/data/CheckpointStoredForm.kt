package app.posato.feature.sync.data

import app.posato.feature.sync.domain.EncryptedBundle
import app.posato.feature.sync.domain.SyncIdentifier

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
