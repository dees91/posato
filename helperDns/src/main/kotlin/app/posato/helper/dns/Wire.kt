package app.posato.helper.dns

/** Offsets, sizes, and field access of the DNS wire format (RFC 1035, RFC 6891) shared by the readers here. */
internal object Wire {
    const val HEADER = 12
    const val FLAGS = 2
    const val QUESTIONS = 4
    const val ANSWERS = 6
    const val AUTHORITIES = 8
    const val ADDITIONALS = 10
    const val QUESTION_TAIL = 4
    const val RECORD_FIXED = 10
    const val RECORD_TTL = 4
    const val RECORD_LENGTH = 8
    const val MAX_LABEL = 63
    const val MAX_NAME = 255
    const val POINTER = 0xC0
    const val TYPE_A = 1
    const val TYPE_AAAA = 28
    const val TYPE_OPT = 41
    const val CLASS_INTERNET = 1
    const val FLAG_RESPONSE = 0x8000
    const val FLAG_TRUNCATED = 0x0200
    const val FLAG_RECURSION_DESIRED = 0x0100
    const val FLAG_RECURSION_AVAILABLE = 0x0080
    const val OPCODE_MASK = 0x7800
    const val RCODE_MASK = 0x000F
    const val RCODE_NOERROR = 0
    const val RCODE_SERVFAIL = 2
    const val RCODE_NXDOMAIN = 3
    const val IPV4 = 4
    const val IPV6 = 16
    private const val BYTE = 0xFF
    private const val BITS = 8
    private const val HALF = 16

    fun u8(
        bytes: ByteArray,
        offset: Int,
    ): Int = bytes[offset].toInt() and BYTE

    fun u16(
        bytes: ByteArray,
        offset: Int,
    ): Int = (u8(bytes, offset) shl BITS) or u8(bytes, offset + 1)

    fun u32(
        bytes: ByteArray,
        offset: Int,
    ): Long = (u16(bytes, offset).toLong() shl HALF) or u16(bytes, offset + 2).toLong()

    fun ByteArray.put16(
        offset: Int,
        value: Int,
    ) {
        this[offset] = (value shr BITS).toByte()
        this[offset + 1] = value.toByte()
    }

    fun ByteArray.put32(
        offset: Int,
        value: Int,
    ) {
        put16(offset, value ushr HALF)
        put16(offset + 2, value)
    }

    fun field16(value: Int): ByteArray = ByteArray(2).also { it.put16(0, value) }

    /** The offset after a name of labels that may end in a compression pointer; null when it runs past the end. */
    fun skipName(
        bytes: ByteArray,
        start: Int,
    ): Int? {
        var position = start
        var end: Int? = null
        var valid = true
        while (end == null && valid && position < bytes.size) {
            val length = u8(bytes, position)
            when {
                length == 0 -> end = position + 1
                length and POINTER == POINTER -> end = position + 2
                length > MAX_LABEL -> valid = false
                else -> position += 1 + length
            }
        }
        return end?.takeIf { valid && it <= bytes.size }
    }

    /** The lowercase labels of an uncompressed name and the offset after it, or null if it is not one. */
    fun readName(
        bytes: ByteArray,
        start: Int,
    ): Pair<String, Int>? {
        val labels = mutableListOf<String>()
        var position = start
        var end: Int? = null
        var valid = true
        while (end == null && valid && position < bytes.size) {
            val length = u8(bytes, position)
            val label = if (length in 1..MAX_LABEL &&
                position + 1 + length <= bytes.size
            ) {
                String(bytes, position + 1, length, Charsets.ISO_8859_1)
            } else {
                null
            }
            when {
                length == 0 -> {
                    end = position + 1
                }

                label == null || '.' in label -> {
                    valid = false
                }

                else -> {
                    labels += label.lowercase()
                    position += 1 + length
                }
            }
        }
        return end?.takeIf { valid && labels.isNotEmpty() && it - start <= MAX_NAME }?.let { labels.joinToString(".") to it }
    }
}
