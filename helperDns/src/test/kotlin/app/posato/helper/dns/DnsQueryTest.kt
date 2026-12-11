package app.posato.helper.dns

import app.posato.helper.dns.Packets.u16At
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * Failure modes the resolver's input can bring, which E2E cannot choose: a truncated header or question, a response
 * sent to the resolver, several questions, a compression pointer or an oversized label in the question, a name over
 * 255 bytes, or trailing bytes that are not one OPT record are each read as a name, where they must be refused. A
 * blocked answer that loses the id, the RD flag, the question, or the OPT record is rejected or downgraded by
 * systemd-resolved; an HTTPS record for a blocked name would carry address hints.
 */
class DnsQueryTest {
    @Test
    fun `given a plain query then the lowercase name and type are read`() {
        val query = assertNotNull(DnsQuery.parse(Packets.query("WWW.Example.ORG", Packets.AAAA)))

        assertEquals("www.example.org", query.name)
        assertEquals(Packets.AAAA, query.type)
    }

    @Test
    fun `given malformed or foreign packets then each is refused`() {
        val good = Packets.query("example.org")
        val compressed = good.copyOfRange(0, 12) + byteArrayOf(0xC0.toByte(), 12) + Packets.u16(1) + Packets.u16(1)
        val label = ByteArray(64) { 'a'.code.toByte() }
        val longLabel = good.copyOfRange(0, 12) + byteArrayOf(64) + label + byteArrayOf(0) + Packets.u16(1) + Packets.u16(1)
        val longName = Packets.query((1..60).joinToString(".") { "abcd" })
        val twoQuestions = good.copyOf().also { it[5] = 2 }
        val response = good.copyOf().also { it[2] = (it[2].toInt() or 0x80).toByte() }
        val trailing = good + byteArrayOf(1, 2, 3)
        listOf(
            ByteArray(0),
            good.copyOfRange(0, 11),
            good.copyOfRange(0, good.size - 1),
            compressed,
            longLabel,
            longName,
            twoQuestions,
            response,
            trailing,
        ).forEachIndexed { index, packet -> assertNull(DnsQuery.parse(packet), "packet $index") }
    }

    @Test
    fun `given a question for the root then it is read as the empty name, so it is forwarded like any other`() {
        val query = assertNotNull(DnsQuery.parse(Packets.query("", 48)))

        assertEquals("", query.name)
        assertEquals(48, query.type)
    }

    @Test
    fun `given an A query then the blocked answer keeps id, RD, and the question and answers 0_0_0_0 briefly`() {
        val bytes = Packets.query("m.youtube.com", Packets.A, id = 0xBEEF)
        val reply = assertNotNull(DnsQuery.parse(bytes)).blockedReply()

        assertEquals(0xBEEF, u16At(reply, 0))
        assertEquals(0x8180, u16At(reply, 2))
        assertEquals(1, u16At(reply, 4))
        assertEquals(1, u16At(reply, 6))
        assertContentEquals(bytes.copyOfRange(12, bytes.size), reply.copyOfRange(12, bytes.size))
        val record = reply.copyOfRange(bytes.size, reply.size)
        assertEquals(0xC00C, u16At(record, 0))
        assertEquals(Packets.A, u16At(record, 2))
        assertEquals(DnsQuery.BLOCKED_TTL_SECONDS, u16At(record, 8))
        assertContentEquals(byteArrayOf(0, 4, 0, 0, 0, 0), record.copyOfRange(10, 16))
    }

    @Test
    fun `given an AAAA query then the blocked answer is the unspecified IPv6 address`() {
        val reply = assertNotNull(DnsQuery.parse(Packets.query("youtube.com", Packets.AAAA))).blockedReply()

        assertContentEquals(Packets.u16(16) + ByteArray(16), reply.copyOfRange(reply.size - 18, reply.size))
    }

    @Test
    fun `given an HTTPS query then the blocked answer has no records`() {
        val bytes = Packets.query("youtube.com", Packets.HTTPS)
        val reply = assertNotNull(DnsQuery.parse(bytes)).blockedReply()

        assertEquals(0, u16At(reply, 6))
        assertEquals(bytes.size, reply.size)
    }

    @Test
    fun `given a query with an OPT record then the blocked answer echoes it with the DO bit`() {
        val bytes = Packets.query("youtube.com", Packets.HTTPS, opt = true)
        val reply = assertNotNull(DnsQuery.parse(bytes)).blockedReply()

        assertEquals(1, u16At(reply, 10))
        val opt = reply.copyOfRange(reply.size - 11, reply.size)
        assertEquals(0, opt[0].toInt())
        assertEquals(Packets.OPT, u16At(opt, 1))
        assertEquals(0x8000, u16At(opt, 7))
        assertEquals(0, u16At(opt, 9))
    }
}
