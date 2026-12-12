package app.posato.helper.dns

import app.posato.helper.dns.Packets.u16At
import java.net.InetAddress
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Failure modes of reading upstream replies: a forged reply with another id or question is accepted; a reply cut
 * short is passed on as clamped; an open window's answer keeps the upstream's long time to live; the Windows filters
 * miss the addresses behind a CNAME chain or read a CNAME's data as an address.
 */
class DnsAnswersTest {
    private val query = Packets.query("www.example.org", Packets.A, id = 7)
    private val parsed = assertNotNull(DnsQuery.parse(query))

    @Test
    fun `given replies then only one with the same id and question matches`() {
        val reply = Packets.response(query, emptyList())

        assertTrue(DnsAnswers.matches(parsed, reply))
        assertFalse(DnsAnswers.matches(parsed, Packets.response(Packets.query("www.example.org", Packets.A, id = 8), emptyList())))
        assertFalse(DnsAnswers.matches(parsed, Packets.response(Packets.query("www.example.net", Packets.A, id = 7), emptyList())))
        assertFalse(DnsAnswers.matches(parsed, Packets.response(Packets.query("www.example.org", Packets.AAAA, id = 7), emptyList())))
        assertFalse(DnsAnswers.matches(parsed, query))
        assertTrue(DnsAnswers.matches(parsed, Packets.response(Packets.query("WWW.EXAMPLE.ORG", Packets.A, id = 7), emptyList())))
    }

    @Test
    fun `given a reply then its response code is read`() {
        assertEquals(3, DnsAnswers.rcode(Packets.response(query, emptyList(), rcode = 3)))
        assertNull(DnsAnswers.rcode(ByteArray(5)))
    }

    @Test
    fun `given a reply with long lifetimes then every record but OPT is capped and a cut reply is refused`() {
        val reply = Packets.response(query, listOf(Packets.record(Packets.A, 86_400, byteArrayOf(1, 2, 3, 4)))) +
            byteArrayOf(0) + Packets.u16(Packets.OPT) + Packets.u16(1232) + Packets.u32(0x8000) + Packets.u16(0)
        reply[11] = 1
        val clamped = assertNotNull(DnsAnswers.clampTtl(reply, 30))
        val answerAt = query.size

        assertEquals(30, u16At(clamped, answerAt + 8))
        assertEquals(0x8000, u16At(clamped, clamped.size - 4))
        assertNull(DnsAnswers.clampTtl(reply.copyOfRange(0, reply.size - 3), 30))
    }

    @Test
    fun `given a CNAME chain then the addresses at its end are read and the alias is not`() {
        val alias = Packets.name("cdn.example.net")
        val reply = Packets.response(
            query,
            listOf(
                Packets.record(Packets.CNAME, 60, alias),
                Packets.record(Packets.A, 60, byteArrayOf(93, 184.toByte(), 216.toByte(), 34), owner = alias),
                Packets.record(Packets.AAAA, 60, ByteArray(15) + byteArrayOf(1), owner = alias),
            ),
        )

        assertEquals(listOf(InetAddress.getByName("93.184.216.34"), InetAddress.getByName("::1")), DnsAnswers.addresses(reply))
        assertEquals(emptyList(), DnsAnswers.addresses(reply.copyOfRange(0, reply.size - 4)))
    }

    @Test
    fun `given a name and type then the built query reads back as that question with recursion desired`() {
        val built = assertNotNull(DnsQuery.parse(DnsAnswers.question(42, "en.example.org", Packets.AAAA)))

        assertEquals("en.example.org", built.name)
        assertEquals(Packets.AAAA, built.type)
        assertEquals(42, built.id)
        assertEquals(0x0100, u16At(built.bytes, 2) and 0x0100)
    }
}
