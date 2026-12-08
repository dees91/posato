package app.posato.feature.sync.data

/**
 * The number of replica rows and the sum, modulo 2^256, of the SHA-256 of each row's tagged content. Adding and
 * removing a row are inverse, so a commit updates the summary from the rows it changes alone, in any order, and a
 * full read recomputes the same value from every row (bounded-join phase 1).
 */
internal data class ReplicaContentSummary(
    val rows: Long,
    val digest: ContentDigest,
) {
    companion object {
        val EMPTY = ReplicaContentSummary(0, ContentDigest(ByteArray(ContentDigest.BYTES)))
    }
}

/** A 256-bit unsigned sum, big-endian. */
internal class ContentDigest(
    bytes: ByteArray,
) {
    private val bytes = bytes.copyOf()

    init {
        require(bytes.size == BYTES)
    }

    fun copyBytes(): ByteArray {
        return bytes.copyOf()
    }

    fun plus(other: ByteArray): ContentDigest {
        val sum = ByteArray(BYTES)
        var carry = 0
        for (index in BYTES - 1 downTo 0) {
            val total = (bytes[index].toInt() and BYTE_MASK) + (other[index].toInt() and BYTE_MASK) + carry
            sum[index] = total.toByte()
            carry = total ushr Byte.SIZE_BITS
        }
        return ContentDigest(sum)
    }

    fun minus(other: ByteArray): ContentDigest {
        val difference = ByteArray(BYTES)
        var borrow = 0
        for (index in BYTES - 1 downTo 0) {
            val total = (bytes[index].toInt() and BYTE_MASK) - (other[index].toInt() and BYTE_MASK) - borrow
            difference[index] = total.toByte()
            borrow = if (total < 0) 1 else 0
        }
        return ContentDigest(difference)
    }

    override fun equals(other: Any?): Boolean {
        return other is ContentDigest && bytes.contentEquals(other.bytes)
    }

    override fun hashCode(): Int {
        return bytes.contentHashCode()
    }

    override fun toString(): String {
        return "ContentDigest(redacted)"
    }

    companion object {
        const val BYTES = 32
        private const val BYTE_MASK = 0xFF
    }
}

/** The tagged content of each kind of replica row; a row's tag keeps equal bytes in two tables apart. */
internal enum class ReplicaRowKind(
    val tag: Byte,
) {
    ACCEPTED(ACCEPTED_ROW_TAG),
    STAGED(STAGED_ROW_TAG),
    PENDING(PENDING_ROW_TAG),
    TERMINAL_EXPIRY(TERMINAL_EXPIRY_ROW_TAG),
    CHECKPOINT(CHECKPOINT_ROW_TAG),
    BASE(BASE_ROW_TAG),
}

// Persisted inside every summary: a changed tag makes each stored summary disagree with its rows.
private const val ACCEPTED_ROW_TAG: Byte = 1
private const val STAGED_ROW_TAG: Byte = 2
private const val PENDING_ROW_TAG: Byte = 3
private const val TERMINAL_EXPIRY_ROW_TAG: Byte = 4
private const val CHECKPOINT_ROW_TAG: Byte = 5
private const val BASE_ROW_TAG: Byte = 6

internal class ReplicaContentHasher(
    private val cryptoProvider: SyncCryptoProvider,
) {
    fun hash(
        kind: ReplicaRowKind,
        content: ByteArray,
    ): ByteArray {
        val tagged = ByteArray(content.size + 1)
        tagged[0] = kind.tag
        content.copyInto(tagged, destinationOffset = 1)
        return cryptoProvider.sha256(tagged)?.takeIf { hash -> hash.size == ContentDigest.BYTES }
            ?: throw IllegalStateException("The replica content hash is unavailable")
    }

    fun summarize(snapshot: SyncReplicaSnapshot): ReplicaContentSummary {
        var summary = ReplicaContentSummary.EMPTY

        fun add(
            kind: ReplicaRowKind,
            content: ByteArray,
        ) {
            summary = ReplicaContentSummary(summary.rows + 1, summary.digest.plus(hash(kind, content)))
        }
        snapshot.acceptedBundles.values.forEach { stored -> add(ReplicaRowKind.ACCEPTED, stored.operationBytes.copyBytes()) }
        snapshot.stagedBundles.values.forEach { stored -> add(ReplicaRowKind.STAGED, stored.operationBytes.copyBytes()) }
        snapshot.pendingBundles.keys.forEach { bundleId -> add(ReplicaRowKind.PENDING, bundleId.value.copyBytes()) }
        snapshot.terminalExpiryFacts.forEach { sessionId -> add(ReplicaRowKind.TERMINAL_EXPIRY, sessionId.value.copyBytes()) }
        snapshot.checkpoints.forEachIndexed { ordinal, merged ->
            add(ReplicaRowKind.CHECKPOINT, merged.rowContent(ordinal) ?: throw IllegalStateException("A merged checkpoint cannot be encoded"))
        }
        snapshot.base?.let { base -> add(ReplicaRowKind.BASE, base.rowContent() ?: throw IllegalStateException("The base cannot be encoded")) }
        return summary
    }
}
