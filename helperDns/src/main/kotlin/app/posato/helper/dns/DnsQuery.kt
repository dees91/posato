package app.posato.helper.dns

import app.posato.helper.dns.Wire.put16
import app.posato.helper.dns.Wire.put32

/**
 * One question asked of the resolver, read from untrusted bytes: a standard query with exactly one uncompressed
 * question and at most one OPT record, nothing more. Anything else is refused, never guessed at. The name lives only
 * as long as the request; it is never logged.
 */
class DnsQuery private constructor(
    val bytes: ByteArray,
    val id: Int,
    val name: String,
    val type: Int,
    internal val questionClass: Int,
    private val questionEnd: Int,
    private val dnssecOk: Boolean?,
) {
    /** `0.0.0.0` for A, `::` for AAAA, no records otherwise (an HTTPS record could carry address hints). */
    fun blockedReply(): ByteArray {
        val address = when {
            questionClass != Wire.CLASS_INTERNET -> null
            type == Wire.TYPE_A -> ByteArray(Wire.IPV4)
            type == Wire.TYPE_AAAA -> ByteArray(Wire.IPV6)
            else -> null
        }
        val answer = address?.let { rdata ->
            val record = ByteArray(2 + Wire.RECORD_FIXED)
            record.put16(0, NAME_POINTER_TO_QUESTION)
            record.put16(2, type)
            record.put16(2 + 2, Wire.CLASS_INTERNET)
            record.put32(2 + Wire.RECORD_TTL, BLOCKED_TTL_SECONDS)
            record.put16(2 + Wire.RECORD_LENGTH, rdata.size)
            record + rdata
        } ?: ByteArray(0)
        return header(Wire.RCODE_NOERROR, if (address == null) 0 else 1) + question() + answer + opt()
    }

    /** The answer when no server answered: SERVFAIL, so the asker may try again. */
    fun failureReply(): ByteArray = header(Wire.RCODE_SERVFAIL, 0) + question() + opt()

    private fun header(
        rcode: Int,
        answers: Int,
    ): ByteArray {
        val header = ByteArray(Wire.HEADER)
        header.put16(0, id)
        val recursion = Wire.u16(bytes, Wire.FLAGS) and Wire.FLAG_RECURSION_DESIRED
        header.put16(Wire.FLAGS, Wire.FLAG_RESPONSE or recursion or Wire.FLAG_RECURSION_AVAILABLE or rcode)
        header.put16(Wire.QUESTIONS, 1)
        header.put16(Wire.ANSWERS, answers)
        header.put16(Wire.ADDITIONALS, if (dnssecOk == null) 0 else 1)
        return header
    }

    private fun question(): ByteArray = bytes.copyOfRange(Wire.HEADER, questionEnd)

    /** The asker's OPT record answered in kind, with the DO bit it sent, so systemd-resolved keeps its feature level. */
    private fun opt(): ByteArray {
        val ok = dnssecOk ?: return ByteArray(0)
        val record = ByteArray(1 + Wire.RECORD_FIXED)
        record.put16(1, Wire.TYPE_OPT)
        record.put16(1 + 2, OPT_PAYLOAD)
        record.put16(1 + Wire.RECORD_TTL + 2, if (ok) DO_BIT else 0)
        return record
    }

    override fun toString(): String = "DnsQuery(redacted)"

    companion object {
        /** Short, so a website that a window opens or a pause end releases is asked again soon. */
        const val BLOCKED_TTL_SECONDS = 5
        private const val NAME_POINTER_TO_QUESTION = 0xC00C
        private const val OPT_PAYLOAD = 1232
        private const val DO_BIT = 0x8000

        fun parse(bytes: ByteArray): DnsQuery? {
            if (bytes.size < Wire.HEADER) return null
            val flags = Wire.u16(bytes, Wire.FLAGS)
            val standard = flags and Wire.FLAG_RESPONSE == 0 && flags and Wire.OPCODE_MASK == 0
            val counts = Wire.u16(bytes, Wire.QUESTIONS) == 1 && Wire.u16(bytes, Wire.ANSWERS) == 0 && Wire.u16(bytes, Wire.AUTHORITIES) == 0
            val additionals = Wire.u16(bytes, Wire.ADDITIONALS)
            if (!standard || !counts || additionals > 1) return null
            val (name, nameEnd) = Wire.readName(bytes, Wire.HEADER) ?: return null
            val questionEnd = nameEnd + Wire.QUESTION_TAIL
            if (questionEnd > bytes.size) return null
            val dnssecOk = if (additionals == 1) readOpt(bytes, questionEnd) ?: return null else null
            if (additionals == 0 && questionEnd != bytes.size) return null
            return DnsQuery(bytes, Wire.u16(bytes, 0), name, Wire.u16(bytes, nameEnd), Wire.u16(bytes, nameEnd + 2), questionEnd, dnssecOk)
        }

        /** The DO bit of the one OPT record that must end the message exactly; null for anything else. */
        private fun readOpt(
            bytes: ByteArray,
            start: Int,
        ): Boolean? {
            val fixed = start + 1
            if (fixed + Wire.RECORD_FIXED > bytes.size || Wire.u8(bytes, start) != 0 || Wire.u16(bytes, fixed) != Wire.TYPE_OPT) return null
            if (fixed + Wire.RECORD_FIXED + Wire.u16(bytes, fixed + Wire.RECORD_LENGTH) != bytes.size) return null
            return Wire.u16(bytes, fixed + Wire.RECORD_TTL + 2) and DO_BIT != 0
        }
    }
}
