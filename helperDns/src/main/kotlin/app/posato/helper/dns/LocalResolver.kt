package app.posato.helper.dns

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketAddress
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * The resolver a helper runs on a loopback [address] while a pause holds websites (PLATFORM-007): it answers names
 * that [rules] block with no reachable address and forwards every other question, as asked, to the system's own
 * servers ([upstreams], see [Forwarder]). It compares each name with the rules in memory and keeps, logs, and caches
 * nothing; a blocked name never leaves the computer. Malformed questions get no answer; when the bounded queue is
 * full a question is dropped and the asker retries.
 */
class LocalResolver(
    private val address: InetAddress,
    private val requestedPort: Int,
    private val rules: () -> ResolverRules,
    private val upstreams: () -> List<List<InetSocketAddress>>,
    roundMillis: Long = Forwarder.DEFAULT_ROUND_MILLIS,
    timeoutMillis: Long = Forwarder.DEFAULT_TIMEOUT_MILLIS,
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
    private var udp: DatagramSocket? = null
    private var tcp: ServerSocket? = null

    /** The bound port, [requestedPort] unless that was 0. */
    @Volatile
    var port: Int = requestedPort
        private set

    /** Binds UDP and TCP on the same port and starts answering; false, with nothing bound, when either is taken. */
    @Synchronized
    fun start(): Boolean {
        if (udp != null) return true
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
            Thread({ accept(stream) }, "posato-resolver-tcp").apply { isDaemon = true }.start()
            true
        } catch (_: IOException) {
            false
        }
    }

    @Synchronized
    fun stop() {
        udp?.close()
        tcp?.close()
        udp = null
        tcp = null
        workers.shutdownNow()
    }

    private fun receive(socket: DatagramSocket) {
        val buffer = ByteArray(MAX_MESSAGE)
        while (!socket.isClosed) {
            val packet = DatagramPacket(buffer, buffer.size)
            try {
                socket.receive(packet)
            } catch (_: IOException) {
                continue
            }
            val bytes = buffer.copyOf(packet.length)
            val asker: SocketAddress = packet.socketAddress
            workers.execute {
                val reply = answer(bytes, overTcp = false) ?: return@execute
                try {
                    socket.send(DatagramPacket(reply, reply.size, asker))
                } catch (_: IOException) {
                    return@execute
                }
            }
        }
    }

    private fun accept(server: ServerSocket) {
        while (!server.isClosed) {
            val connection = try {
                server.accept()
            } catch (_: IOException) {
                null
            }
            when {
                connection == null -> Unit
                workers.queue.remainingCapacity() == 0 -> connection.close()
                else -> workers.execute { connection.use(::serve) }
            }
        }
    }

    /** One TCP connection: length-prefixed questions until the asker closes it or stays idle past the timeout. */
    private fun serve(connection: Socket) {
        try {
            connection.soTimeout = TCP_IDLE_MILLIS
            val input = DataInputStream(connection.getInputStream())
            val output = DataOutputStream(connection.getOutputStream())
            while (true) {
                val bytes = ByteArray(input.readUnsignedShort()).also(input::readFully)
                val reply = answer(bytes, overTcp = true) ?: return
                output.writeShort(reply.size)
                output.write(reply)
                output.flush()
            }
        } catch (_: EOFException) {
            return
        } catch (_: IOException) {
            return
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
                val reply = (if (overTcp) forwarder.exchangeTcp(query, rounds) else forwarder.exchangeUdp(query, rounds))
                    ?: return query.failureReply()
                val cap = decision.maxTtlSeconds ?: return reply
                DnsAnswers.clampTtl(reply, cap) ?: query.failureReply()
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
    }
}
