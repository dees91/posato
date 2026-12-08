package app.posato.feature.sync.data

import app.posato.feature.sync.domain.SyncFormatLimits

/** Every part but the last fills its chunk, and together they are one allowed body size. */
internal fun assembleBody(
    parts: List<ByteArray>,
    count: Int,
): ByteArray? {
    val full = parts.dropLast(1).withIndex().all { (index, part) ->
        part.size == if (index == 0) headCapacity(count) else CHUNK_PLAINTEXT_BYTES
    }
    val size = parts.sumOf(ByteArray::size)
    if (!full || parts.last().isEmpty()) return null
    if (size !in BODY_SIZES || chunkCount(size) != count) return null
    val body = ByteArray(size)
    var offset = 0
    parts.forEach { part ->
        part.copyInto(body, offset)
        offset += part.size
        part.fill(0)
    }
    return body
}

internal fun headCapacity(count: Int): Int {
    return CHUNK_PLAINTEXT_BYTES - HEAD_PREFIX_BYTES - (count - 1) * NAMED_CHUNK_BYTES
}

/** The fewest chunks whose capacity holds a body of [size] bytes. */
internal fun chunkCount(size: Int): Int {
    return (1..MAX_CHUNKS).first { count -> headCapacity(count) + (count - 1) * CHUNK_PLAINTEXT_BYTES >= size }
}

internal fun u32(value: Long): ByteArray {
    return ByteArray(Int.SIZE_BYTES) { index -> (value ushr (Byte.SIZE_BITS * (Int.SIZE_BYTES - 1 - index))).toByte() }
}

internal fun CanonicalWriter.writeBlobs(blobs: List<ByteArray>) {
    writeU32(blobs.size.toLong())
    blobs.forEach { blob ->
        writeU32(blob.size.toLong())
        writeOwnedBytes(blob)
    }
}

internal fun CanonicalReader.readCount(minimumBytes: Int): Int? {
    return readU32()?.takeIf { count -> count * minimumBytes <= remaining }?.toInt()
}

internal fun CanonicalReader.readBlobs(): List<ByteArray>? {
    val count = readCount(Int.SIZE_BYTES) ?: return null
    return List(count) {
        val length = readU32()?.takeIf { value -> value in 1..remaining.toLong() }?.toInt() ?: return null
        readBytes(length) ?: return null
    }
}

internal fun compareBytes(
    first: ByteArray,
    second: ByteArray,
): Int {
    for (index in 0 until minOf(first.size, second.size)) {
        val comparison = (first[index].toInt() and BYTE_MASK).compareTo(second[index].toInt() and BYTE_MASK)
        if (comparison != 0) return comparison
    }
    return first.size.compareTo(second.size)
}

internal fun List<ByteArray>.isStrictlyAscendingBytes(): Boolean {
    return zipWithNext().all { (first, second) -> compareBytes(first, second) < 0 }
}

internal val BODY_SIZES = listOf(16, 32, 64, 128, 256, 512).map { kibibytes -> kibibytes * 1_024 }
internal const val CHECKPOINT_HEADER_BYTES = 120
internal const val CHUNK_PLAINTEXT_BYTES = SyncFormatLimits.COMPLETE_BUNDLE_BYTES - CHECKPOINT_HEADER_BYTES -
    SyncFormatLimits.AES_TAG_BYTES - SyncFormatLimits.SIGNATURE_BYTES
internal const val MAX_CHUNKS = 9
internal const val CHUNK_HASH_BYTES = 32
private const val HEAD_PREFIX_BYTES = 2 + SyncFormatLimits.IDENTIFIER_BYTES
private const val NAMED_CHUNK_BYTES = SyncFormatLimits.IDENTIFIER_BYTES + CHUNK_HASH_BYTES
private const val BYTE_MASK = 0xFF
