package app.posato.helper.dns

import java.io.ByteArrayOutputStream

/** DNS messages written byte by byte for the tests, independent of the code under test. */
internal object Packets {
    const val A = 1
    const val CNAME = 5
    const val AAAA = 28
    const val OPT = 41
    const val HTTPS = 65

    fun name(name: String): ByteArray {
        val out = ByteArrayOutputStream()
        name.split('.').filter { it.isNotEmpty() }.forEach { label ->
            out.write(label.length)
            out.write(label.toByteArray())
        }
        out.write(0)
        return out.toByteArray()
    }

    fun u16(value: Int): ByteArray = byteArrayOf((value shr 8).toByte(), value.toByte())

    fun u32(value: Long): ByteArray = byteArrayOf((value shr 24).toByte(), (value shr 16).toByte(), (value shr 8).toByte(), value.toByte())

    /** A query with recursion desired, one question, and optionally an OPT record with the DO bit. */
    fun query(
        name: String,
        type: Int = A,
        id: Int = 0x1234,
        opt: Boolean = false,
        flags: Int = 0x0100,
    ): ByteArray {
        val header = u16(id) + u16(flags) + u16(1) + u16(0) + u16(0) + u16(if (opt) 1 else 0)
        val question = name(name) + u16(type) + u16(1)
        val additional = if (opt) byteArrayOf(0) + u16(OPT) + u16(4096) + u32(0x8000) + u16(0) else ByteArray(0)
        return header + question + additional
    }

    /** One resource record whose owner is a pointer to the question name at offset 12. */
    fun record(
        type: Int,
        ttl: Long,
        data: ByteArray,
        owner: ByteArray = u16(0xC00C),
    ): ByteArray = owner + u16(type) + u16(1) + u32(ttl) + u16(data.size) + data

    /** A response to [query] with [rcode] and the given answer records. */
    fun response(
        query: ByteArray,
        answers: List<ByteArray>,
        rcode: Int = 0,
        truncated: Boolean = false,
    ): ByteArray {
        val questionEnd = 12 + questionLength(query)
        val flags = 0x8180 or rcode or (if (truncated) 0x0200 else 0)
        val header = query.copyOfRange(0, 2) + u16(flags) + u16(1) + u16(answers.size) + u16(0) + u16(0)
        return answers.fold(header + query.copyOfRange(12, questionEnd)) { acc, record -> acc + record }
    }

    private fun questionLength(query: ByteArray): Int {
        var position = 12
        while (query[position].toInt() != 0) position += 1 + query[position]
        return position + 1 + 4 - 12
    }

    fun u16At(
        bytes: ByteArray,
        offset: Int,
    ): Int = ((bytes[offset].toInt() and 0xFF) shl 8) or (bytes[offset + 1].toInt() and 0xFF)
}
