package app.posato.helper.dns

import app.posato.helper.dns.Packets.u16At
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The resolver against fake upstream servers on loopback. Failure modes no guest run can set up on purpose: a blocked
 * name reaches an upstream (a privacy leak); a forged reply with another id is passed to the client; an early
 * NXDOMAIN from one server hides a NOERROR from the other; a silent first server leaves the lookup failing although
 * the next round answers, or uses up the whole time over TCP; a reply too large for UDP cannot be retried over TCP; an open window's answer keeps the
 * upstream's lifetime; the root's DNSKEY, which systemd-resolved validates with, gets no answer; a lookup that no
 * server answers, as after a network change, leaves the host's server list stale.
 */
class LocalResolverTest {
    private val loopback = InetAddress.getLoopbackAddress()
    private val closers = CopyOnWriteArrayList<AutoCloseable>()
    private var rules = ResolverRules(held = listOf("youtube.com", "example.org"), blocked = setOf("youtube.com"))
    private var rounds: List<List<InetSocketAddress>> = emptyList()
    private val failures = java.util.concurrent.atomic.AtomicInteger()

    @AfterTest
    fun close() = closers.forEach { runCatching { it.close() } }

    @Test
    fun `given a blocked name then the client gets 0_0_0_0 and no upstream hears of it`() {
        val upstream = FakeUdp { query -> listOf(Packets.response(query, emptyList())) }
        rounds = listOf(listOf(upstream.address))

        val reply = askUdp(resolver(), Packets.query("m.youtube.com"))

        assertEquals(1, u16At(reply, 6))
        assertContentEquals(byteArrayOf(0, 0, 0, 0), reply.copyOfRange(reply.size - 4, reply.size))
        assertEquals(0, upstream.received.size)
    }

    @Test
    fun `given a name no entry covers then the upstream's reply is passed on unchanged`() {
        var sent = ByteArray(0)
        val upstream = FakeUdp { query ->
            sent = Packets.response(query, listOf(Packets.record(Packets.A, 3_600, byteArrayOf(9, 9, 9, 9))))
            listOf(sent)
        }
        rounds = listOf(listOf(upstream.address))

        val reply = askUdp(resolver(), Packets.query("example.net"))

        assertContentEquals(sent, reply)
    }

    @Test
    fun `given a covered name open in its window then its lifetime is capped`() {
        val upstream = FakeUdp { query -> listOf(Packets.response(query, listOf(Packets.record(Packets.A, 3_600, byteArrayOf(9, 9, 9, 9))))) }
        rounds = listOf(listOf(upstream.address))

        val reply = askUdp(resolver(), Packets.query("en.example.org"))

        assertEquals(ResolverRules.OPEN_TTL_SECONDS, u16At(reply, reply.size - 4 - 2 - 2))
    }

    @Test
    fun `given a forged reply with another id first then the client gets the real one`() {
        val upstream = FakeUdp { query ->
            val forged = Packets.response(query, listOf(Packets.record(Packets.A, 60, byteArrayOf(6, 6, 6, 6)))).also { it[1] = (it[1] + 1).toByte() }
            listOf(forged, Packets.response(query, listOf(Packets.record(Packets.A, 60, byteArrayOf(1, 1, 1, 1)))))
        }
        rounds = listOf(listOf(upstream.address))

        val reply = askUdp(resolver(), Packets.query("example.net"))

        assertContentEquals(byteArrayOf(1, 1, 1, 1), reply.copyOfRange(reply.size - 4, reply.size))
    }

    @Test
    fun `given an early NXDOMAIN and a later NOERROR in one round then the NOERROR wins`() {
        val negative = FakeUdp { query -> listOf(Packets.response(query, emptyList(), rcode = 3)) }
        val address = Packets.record(Packets.A, 60, byteArrayOf(2, 2, 2, 2))
        val positive = FakeUdp(delayMillis = 200) { query -> listOf(Packets.response(query, listOf(address))) }
        rounds = listOf(listOf(negative.address, positive.address))

        val reply = askUdp(resolver(), Packets.query("intranet.corp.example"))

        assertEquals(0, u16At(reply, 2) and 0x000F)
        assertContentEquals(byteArrayOf(2, 2, 2, 2), reply.copyOfRange(reply.size - 4, reply.size))
    }

    @Test
    fun `given a silent first round then the second round answers`() {
        val silent = FakeUdp { emptyList() }
        val second = FakeUdp { query -> listOf(Packets.response(query, emptyList(), rcode = 3)) }
        rounds = listOf(listOf(silent.address), listOf(second.address))

        val reply = askUdp(resolver(), Packets.query("example.net"))

        assertEquals(3, u16At(reply, 2) and 0x000F)
        assertEquals(1, silent.received.size)
    }

    @Test
    fun `given a truncated reply over UDP then it reaches the client, which then asks over TCP and gets the full reply`() {
        val udp = FakeUdp { query -> listOf(Packets.response(query, emptyList(), truncated = true)) }
        val tcp = FakeTcp(udp.address.port) { query -> Packets.response(query, listOf(Packets.record(Packets.A, 60, byteArrayOf(3, 3, 3, 3)))) }
        rounds = listOf(listOf(udp.address))
        val resolver = resolver()

        val truncated = askUdp(resolver, Packets.query("example.net"))
        val full = askTcp(resolver, Packets.query("example.net"))

        assertEquals(0x0200, u16At(truncated, 2) and 0x0200)
        assertContentEquals(byteArrayOf(3, 3, 3, 3), full.copyOfRange(full.size - 4, full.size))
        assertEquals(1, tcp.received.size)
    }

    @Test
    fun `given a first server that never answers over TCP then the next one is asked in time`() {
        val silent = ServerSocket(0, 1, loopback).also { closers += it }
        val second = FakeTcp(0) { query -> Packets.response(query, listOf(Packets.record(Packets.A, 60, byteArrayOf(4, 4, 4, 4)))) }
        rounds = listOf(listOf(InetSocketAddress(loopback, silent.localPort), second.address))

        val reply = askTcp(resolver(), Packets.query("example.net"))

        assertContentEquals(byteArrayOf(4, 4, 4, 4), reply.copyOfRange(reply.size - 4, reply.size))
    }

    @Test
    fun `given a question for the root then the upstream's reply is passed on`() {
        val upstream = FakeUdp { query -> listOf(Packets.response(query, listOf(Packets.record(48, 60, byteArrayOf(1, 2, 3))))) }
        rounds = listOf(listOf(upstream.address))
        val query = Packets.query("", 48)

        val reply = askUdp(resolver(), query)

        assertEquals(1, upstream.received.size)
        assertEquals(1, u16At(reply, 6))
    }

    @Test
    fun `given no server answers then the client gets SERVFAIL and the host is told to read its servers again`() {
        val silent = FakeUdp { emptyList() }
        rounds = listOf(listOf(silent.address))

        val reply = askUdp(resolver(), Packets.query("example.net"))

        assertEquals(2, u16At(reply, 2) and 0x000F)
        assertEquals(1, failures.get())
    }

    private fun resolver(): LocalResolver {
        val resolver =
            LocalResolver(loopback, 0, { rules }, { rounds }, roundMillis = 300, timeoutMillis = 1_500, onFailure = { failures.incrementAndGet() })
        assertTrue(resolver.start())
        closers += AutoCloseable { resolver.stop() }
        return resolver
    }

    private fun askUdp(
        resolver: LocalResolver,
        query: ByteArray,
    ): ByteArray {
        DatagramSocket().use { socket ->
            socket.soTimeout = 3_000
            socket.send(DatagramPacket(query, query.size, loopback, resolver.port))
            val buffer = ByteArray(4_096)
            val packet = DatagramPacket(buffer, buffer.size)
            socket.receive(packet)
            return buffer.copyOf(packet.length)
        }
    }

    private fun askTcp(
        resolver: LocalResolver,
        query: ByteArray,
    ): ByteArray {
        Socket(loopback, resolver.port).use { socket ->
            socket.soTimeout = 3_000
            DataOutputStream(socket.getOutputStream()).apply {
                writeShort(query.size)
                write(query)
                flush()
            }
            val input = DataInputStream(socket.getInputStream())
            return ByteArray(input.readUnsignedShort()).also(input::readFully)
        }
    }

    private inner class FakeUdp(
        private val delayMillis: Long = 0,
        private val answer: (ByteArray) -> List<ByteArray>,
    ) {
        private val socket = DatagramSocket(0, loopback).also { closers += it }
        val received = CopyOnWriteArrayList<ByteArray>()
        val address = InetSocketAddress(loopback, socket.localPort)

        init {
            thread(isDaemon = true) {
                val buffer = ByteArray(4_096)
                while (!socket.isClosed) {
                    val packet = DatagramPacket(buffer, buffer.size)
                    runCatching { socket.receive(packet) }.onFailure { return@thread }
                    val query = buffer.copyOf(packet.length)
                    received += query
                    val from = packet.socketAddress
                    thread(isDaemon = true) {
                        Thread.sleep(delayMillis)
                        answer(query).forEach { reply -> runCatching { socket.send(DatagramPacket(reply, reply.size, from)) } }
                    }
                }
            }
        }
    }

    private inner class FakeTcp(
        port: Int,
        private val answer: (ByteArray) -> ByteArray,
    ) {
        private val server = ServerSocket(port, 1, loopback).also { closers += it }
        val received = CopyOnWriteArrayList<ByteArray>()
        val address = InetSocketAddress(loopback, server.localPort)

        init {
            thread(isDaemon = true) {
                while (!server.isClosed) {
                    val socket = runCatching { server.accept() }.getOrNull() ?: return@thread
                    socket.use {
                        val input = DataInputStream(it.getInputStream())
                        val query = ByteArray(input.readUnsignedShort()).also(input::readFully)
                        received += query
                        val reply = answer(query)
                        DataOutputStream(it.getOutputStream()).apply {
                            writeShort(reply.size)
                            write(reply)
                            flush()
                        }
                    }
                }
            }
        }
    }
}
