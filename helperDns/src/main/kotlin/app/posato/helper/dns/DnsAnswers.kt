package app.posato.helper.dns

import app.posato.helper.dns.Wire.put16
import app.posato.helper.dns.Wire.put32
import java.net.InetAddress

/** Reading the replies of the system's servers: which reply answers a query, its code, lifetimes, and addresses. */
object DnsAnswers {
    /** A response with the query's id and the same one question; a name compares without case (RFC 4343). */
    fun matches(
        query: DnsQuery,
        reply: ByteArray,
    ): Boolean {
        if (reply.size < Wire.HEADER || Wire.u16(reply, 0) != query.id || Wire.u16(reply, Wire.FLAGS) and Wire.FLAG_RESPONSE == 0) return false
        if (Wire.u16(reply, Wire.QUESTIONS) != 1) return false
        val (name, end) = Wire.readName(reply, Wire.HEADER) ?: return false
        if (end + Wire.QUESTION_TAIL > reply.size) return false
        return name == query.name && Wire.u16(reply, end) == query.type && Wire.u16(reply, end + 2) == query.questionClass
    }

    fun rcode(reply: ByteArray): Int? = if (reply.size < Wire.HEADER) null else Wire.u16(reply, Wire.FLAGS) and Wire.RCODE_MASK

    fun isTruncated(reply: ByteArray): Boolean = reply.size >= Wire.HEADER && Wire.u16(reply, Wire.FLAGS) and Wire.FLAG_TRUNCATED != 0

    /**
     * [reply] with every record's time to live at most [maxSeconds]; an OPT record carries flags there and is kept.
     * Null when the message cannot be read to its end.
     */
    fun clampTtl(
        reply: ByteArray,
        maxSeconds: Int,
    ): ByteArray? {
        val clamped = reply.copyOf()
        val ok = forEachRecord(reply) { position ->
            val ttlAt = position + Wire.RECORD_TTL
            if (Wire.u16(reply, position) != Wire.TYPE_OPT && Wire.u32(reply, ttlAt) > maxSeconds) clamped.put32(ttlAt, maxSeconds)
        }
        return clamped.takeIf { ok }
    }

    /** The A and AAAA addresses of the answer section, the end of any CNAME chain included; none when unreadable. */
    fun addresses(reply: ByteArray): List<InetAddress> {
        val answers = if (reply.size < Wire.HEADER) 0 else Wire.u16(reply, Wire.ANSWERS)
        val found = mutableListOf<InetAddress>()
        var index = 0
        val ok = forEachRecord(reply) { position ->
            val length = Wire.u16(reply, position + Wire.RECORD_LENGTH)
            val type = Wire.u16(reply, position)
            val data = position + Wire.RECORD_FIXED
            val address = (type == Wire.TYPE_A && length == Wire.IPV4) || (type == Wire.TYPE_AAAA && length == Wire.IPV6)
            if (index < answers && address && Wire.u16(reply, position + 2) == Wire.CLASS_INTERNET) {
                found += InetAddress.getByAddress(reply.copyOfRange(data, data + length))
            }
            index += 1
        }
        return if (ok) found else emptyList()
    }

    /** A standard query for [name] and [type] with recursion desired. */
    fun question(
        id: Int,
        name: String,
        type: Int,
    ): ByteArray {
        val header = ByteArray(Wire.HEADER)
        header.put16(0, id)
        header.put16(Wire.FLAGS, Wire.FLAG_RECURSION_DESIRED)
        header.put16(Wire.QUESTIONS, 1)
        val labels = name.split('.').filter { it.isNotEmpty() }.flatMap { label ->
            listOf(label.length.toByte()) + label.toByteArray(Charsets.ISO_8859_1).toList()
        }
        return header + labels.toByteArray() + byteArrayOf(0) + Wire.field16(type) + Wire.field16(Wire.CLASS_INTERNET)
    }

    /**
     * Calls [visit] with the offset of each record's fixed part (type) in answer, authority, and additional order;
     * false when a name or a record runs past the end of [reply].
     */
    private fun forEachRecord(
        reply: ByteArray,
        visit: (Int) -> Unit,
    ): Boolean {
        if (reply.size < Wire.HEADER) return false
        var position = Wire.HEADER
        repeat(Wire.u16(reply, Wire.QUESTIONS)) {
            position = (Wire.skipName(reply, position) ?: return false) + Wire.QUESTION_TAIL
        }
        val records = Wire.u16(reply, Wire.ANSWERS) + Wire.u16(reply, Wire.AUTHORITIES) + Wire.u16(reply, Wire.ADDITIONALS)
        repeat(records) {
            position = Wire.skipName(reply, position) ?: return false
            if (position + Wire.RECORD_FIXED > reply.size) return false
            val end = position + Wire.RECORD_FIXED + Wire.u16(reply, position + Wire.RECORD_LENGTH)
            if (end > reply.size) return false
            visit(position)
            position = end
        }
        return position <= reply.size
    }
}
