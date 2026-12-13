package app.posato.helper.dns

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketAddress
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.Executors
import java.util.concurrent.Semaphore
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * The resolver a helper runs on a loopback [address] while a pause holds websites (PLATFORM-007): it answers names
 * that [rules] block with no reachable address and forwards every other question, as asked, to the system's own
 * servers ([upstreams], see [Forwarder]). It compares each name with the rules in memory and keeps, logs, and caches
 * nothing; a blocked name never leaves the computer. Malformed questions get no answer; when the bounded queue is
 * full a question is dropped and the asker retries. TCP has its own few workers and a lifetime per connection, so
 * slow connections cannot starve UDP. [onFailure] runs when no server answered, so the host reads its servers again.
 * [onOpenAnswer] receives the name and the A and AAAA addresses of each answer for a website open in its window, before
 * the answer is sent; a host that keeps them does so in memory only (TARGETS-015).
 */
class LocalResolver(
    private val address: InetAddress,
    private val requestedPort: Int,
    private val rules: () -> ResolverRules,
    private val upstreams: () -> List<List<InetSocketAddress>>,
    roundMillis: Long = Forwarder.DEFAULT_ROUND_MILLIS,
    timeoutMillis: Long = Forwarder.DEFAULT_TIMEOUT_MILLIS,
    private val onFailure: () -> Unit = {},
    private val onOpenAnswer: (String, List<InetAddress>) -> Unit = { _, _ -> },
) {
    private val forwarder = Forwarder(roundMillis, timeoutMillis)
    private val workers = ThreadPoolExecutor(
        WORKERS,
        WORKERS,
        IDLE_SECONDS,
        TimeUnit.SECONDS,
        ArrayBlockingQueue(QUEUE),
        { task -> Thread(task, "posato-resolver").apply { isDaemon = true } },
        ThreadPoolExecutor.DiscardPolicy(),
    ).apply { allowCoreThreadTimeOut(true) }
    private val connections = Executors.newCachedThreadPool { task -> Thread(task, "posato-resolver-tcp").apply { isDaemon = true } }
    private val connectionSlots = Semaphore(TCP_CONNECTIONS)
    private var udp: DatagramSocket? = null
    private var tcp: ServerSocket? = null

    /** The bound port, [requestedPort] unless that was 0. */
    @Volatile
    var port: Int = requestedPort
        private set

    /**
     * Binds UDP and TCP on the same port and starts answering; false, with nothing bound, when either is taken. With
     * port 0 a few ports are tried, since the TCP side of a free UDP port can be taken.
     */
    @Synchronized
    fun start(): Boolean {
        if (udp != null) return true
        val attempts = if (requestedPort == 0) BIND_ATTEMPTS else 1
        return (1..attempts).any { bind() }
    }

    @Synchronized
    fun stop() {
        udp?.close()
        tcp?.close()
        udp = null
        tcp = null
        workers.shutdownNow()
        connections.shutdownNow()
    }

    private fun bind(): Boolean {
        return try {
            val datagram = DatagramSocket(InetSocketAddress(address, requestedPort))
            val stream = try {
                ServerSocket().apply { bind(InetSocketAddress(address, datagram.localPort), BACKLOG) }
            } catch (failure: IOException) {
                datagram.close()
                throw failure
            }
            udp = datagram
            tcp = stream
            port = datagram.localPort
            Thread({ receive(datagram) }, "posato-resolver-udp").apply { isDaemon = true }.start()
            Thread({ accept(stream) }, "posato-resolver-accept").apply { isDaemon = true }.start()
            true
        } catch (_: IOException) {
            false
        }
    }

    /** Any failure of one packet is dropped with that packet, so the listener never ends while the socket is open. */
    private fun receive(socket: DatagramSocket) {
        val buffer = ByteArray(MAX_MESSAGE)
        while (!socket.isClosed) {
            runCatching {
                val packet = DatagramPacket(buffer, buffer.size)
                socket.receive(packet)
                val bytes = buffer.copyOf(packet.length)
                val asker: SocketAddress = packet.socketAddress
                workers.execute {
                    runCatching {
                        val reply = answer(bytes, overTcp = false)
                        if (reply != null) socket.send(DatagramPacket(reply, reply.size, asker))
                    }
                }
            }
        }
    }

    private fun accept(server: ServerSocket) {
        while (!server.isClosed) {
            runCatching {
                val connection = server.accept()
                if (connectionSlots.tryAcquire()) {
                    connections.execute {
                        try {
                            connection.use(::serve)
                        } finally {
                            connectionSlots.release()
                        }
                    }
                } else {
                    connection.close()
                }
            }
        }
    }

    /** One TCP connection: length-prefixed questions until the asker closes it, idles, or the lifetime passes. */
    private fun serve(connection: Socket) {
        runCatching {
            val deadline = System.currentTimeMillis() + TCP_LIFETIME_MILLIS
            connection.soTimeout = TCP_IDLE_MILLIS
            val input = DataInputStream(connection.getInputStream())
            val output = DataOutputStream(connection.getOutputStream())
            var open = true
            while (open && System.currentTimeMillis() < deadline) {
                val bytes = ByteArray(input.readUnsignedShort()).also(input::readFully)
                val reply = answer(bytes, overTcp = true)
                if (reply == null) {
                    open = false
                } else {
                    output.writeShort(reply.size)
                    output.write(reply)
                    output.flush()
                }
            }
        }
    }

    private fun answer(
        bytes: ByteArray,
        overTcp: Boolean,
    ): ByteArray? {
        val query = DnsQuery.parse(bytes) ?: return null
        return when (val decision = rules().decide(query.name)) {
            Decision.Blocked -> {
                query.blockedReply()
            }

            is Decision.Forward -> {
                val rounds = upstreams()
                val reply = if (overTcp) forwarder.exchangeTcp(query, rounds) else forwarder.exchangeUdp(query, rounds)
                if (reply == null) onFailure()
                val cap = decision.maxTtlSeconds
                if (cap != null && reply != null) onOpenAnswer(query.name, DnsAnswers.addresses(reply))
                when {
                    reply == null -> query.failureReply()
                    cap == null -> reply
                    else -> DnsAnswers.clampTtl(reply, cap) ?: query.failureReply()
                }
            }
        }
    }

    private companion object {
        const val WORKERS = 32
        const val QUEUE = 256
        const val IDLE_SECONDS = 30L
        const val BACKLOG = 16
        const val MAX_MESSAGE = 65_535
        const val TCP_IDLE_MILLIS = 5_000
        const val TCP_LIFETIME_MILLIS = 15_000L
        const val TCP_CONNECTIONS = 8
        const val BIND_ATTEMPTS = 5
    }
}
