package app.posato.helper.dns

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.security.SecureRandom

/**
 * Asks the system's own servers, in the order the system would: [rounds] of servers, the first round at once and each
 * next one after [roundMillis] without a usable answer. A reply counts only from a server asked, with the query's id
 * and question; the first NOERROR wins, an NXDOMAIN or a failure only once every server asked has answered or the
 * [timeoutMillis] deadline passes. Each exchange uses a new socket on a random port.
 */
class Forwarder(
    private val roundMillis: Long = DEFAULT_ROUND_MILLIS,
    private val timeoutMillis: Long = DEFAULT_TIMEOUT_MILLIS,
) {
    private val random = SecureRandom()

    /** The best reply over UDP, or null when no server answered. A truncated reply is returned as it is. */
    fun exchangeUdp(
        query: DnsQuery,
        rounds: List<List<InetSocketAddress>>,
    ): ByteArray? {
        val pending = rounds.filter { it.isNotEmpty() }.toMutableList()
        if (pending.isEmpty()) return null
        return try {
            DatagramSocket().use { socket -> UdpExchange(socket, query, pending).run() }
        } catch (_: IOException) {
            null
        }
    }

    /**
     * The best reply over TCP, asking the servers one by one in round order. Each gets an equal share of the time left,
     * so one that drops TCP does not keep the others from being asked.
     */
    fun exchangeTcp(
        query: DnsQuery,
        rounds: List<List<InetSocketAddress>>,
    ): ByteArray? {
        val deadline = System.currentTimeMillis() + timeoutMillis
        var best: ByteArray? = null
        val servers = rounds.flatten()
        servers.forEachIndexed { position, server ->
            val share = (deadline - System.currentTimeMillis()) / (servers.size - position)
            val reply = if (share > 0) askTcp(server, query, share) else null
            if (reply != null && DnsAnswers.rcode(reply) == Wire.RCODE_NOERROR) return reply
            if (reply != null) best = preferred(best, reply)
        }
        return best
    }

    /** The A and AAAA addresses [name] has at the system's servers, bypassing the local resolver. */
    fun addresses(
        name: String,
        rounds: List<List<InetSocketAddress>>,
    ): List<InetAddress> {
        return listOf(Wire.TYPE_A, Wire.TYPE_AAAA).flatMap { type ->
            val query = DnsQuery.parse(DnsAnswers.question(random.nextInt(ID_LIMIT), name, type)) ?: return@flatMap emptyList()
            val udp = exchangeUdp(query, rounds) ?: return@flatMap emptyList()
            val reply = if (DnsAnswers.isTruncated(udp)) exchangeTcp(query, rounds) ?: udp else udp
            DnsAnswers.addresses(reply)
        }
    }

    private fun askTcp(
        server: InetSocketAddress,
        query: DnsQuery,
        timeout: Long,
    ): ByteArray? {
        val until = System.currentTimeMillis() + timeout
        return try {
            Socket().use { socket ->
                socket.connect(server, timeout.toInt())
                socket.soTimeout = (until - System.currentTimeMillis()).coerceAtLeast(1).toInt()
                DataOutputStream(socket.getOutputStream()).apply {
                    writeShort(query.bytes.size)
                    write(query.bytes)
                    flush()
                }
                val input = DataInputStream(socket.getInputStream())
                ByteArray(input.readUnsignedShort()).also(input::readFully).takeIf { DnsAnswers.matches(query, it) }
            }
        } catch (_: IOException) {
            null
        }
    }

    private inner class UdpExchange(
        private val socket: DatagramSocket,
        private val query: DnsQuery,
        private val pending: MutableList<List<InetSocketAddress>>,
    ) {
        private val asked = mutableSetOf<Pair<InetAddress, Int>>()
        private val answered = mutableSetOf<Pair<InetAddress, Int>>()
        private val deadline = System.currentTimeMillis() + timeoutMillis
        private var nextRound = 0L
        private var best: ByteArray? = null

        private val buffer = ByteArray(MAX_MESSAGE)

        fun run(): ByteArray? {
            sendRound()
            var result: ByteArray? = null
            while (result == null && !finished()) {
                if (roundDue()) sendRound()
                result = receive()?.let(::take)
            }
            return result ?: best
        }

        private fun finished(): Boolean {
            val allAnswered = answered.size == asked.size
            return System.currentTimeMillis() >= deadline || (pending.isEmpty() && allAnswered)
        }

        /** The next round goes out at its time, or at once when every server asked failed. */
        private fun roundDue(): Boolean {
            val allFailed = answered.size == asked.size && best.isFailure()
            return pending.isNotEmpty() && (System.currentTimeMillis() >= nextRound || allFailed)
        }

        /** One reply from a server asked that answers the query, or null after a timeout or anything else. */
        private fun receive(): ByteArray? {
            val waitUntil = if (pending.isEmpty()) deadline else minOf(deadline, nextRound)
            socket.soTimeout = (waitUntil - System.currentTimeMillis()).coerceIn(1, Int.MAX_VALUE.toLong()).toInt()
            val packet = DatagramPacket(buffer, buffer.size)
            try {
                socket.receive(packet)
            } catch (_: SocketTimeoutException) {
                return null
            }
            val from = packet.address to packet.port
            val reply = buffer.copyOf(packet.length)
            val fresh = from in asked && from !in answered && DnsAnswers.matches(query, reply)
            if (fresh) answered += from
            return reply.takeIf { fresh }
        }

        /** The final reply when [reply] settles the exchange: a NOERROR, or an NXDOMAIN once every server answered. */
        private fun take(reply: ByteArray): ByteArray? {
            if (DnsAnswers.rcode(reply) == Wire.RCODE_NOERROR) return reply
            best = preferred(best, reply)
            return best.takeIf { best.isNegative() && answered.size == asked.size }
        }

        private fun sendRound() {
            val round = pending.removeAt(0)
            round.forEach { server ->
                val key = server.address to server.port
                if (asked.add(key)) {
                    try {
                        socket.send(DatagramPacket(query.bytes, query.bytes.size, server))
                    } catch (_: IOException) {
                        answered += key
                    }
                }
            }
            nextRound = System.currentTimeMillis() + roundMillis
        }
    }

    private fun ByteArray?.isNegative(): Boolean = this != null && DnsAnswers.rcode(this) == Wire.RCODE_NXDOMAIN

    private fun ByteArray?.isFailure(): Boolean = this == null || !isNegative()

    /** An NXDOMAIN beats a failure code; among equals the earlier reply stays. */
    private fun preferred(
        current: ByteArray?,
        reply: ByteArray,
    ): ByteArray = if (current == null || (!current.isNegative() && reply.isNegative())) reply else current

    companion object {
        const val DEFAULT_ROUND_MILLIS = 1_000L
        const val DEFAULT_TIMEOUT_MILLIS = 4_000L
        private const val MAX_MESSAGE = 65_535
        private const val ID_LIMIT = 65_536
    }
}
