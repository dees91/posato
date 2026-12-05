package app.posato.control.cli

import app.posato.control.core.ControlException
import app.posato.control.core.ControlJson
import app.posato.control.core.ErrorCode
import app.posato.control.core.Target
import app.posato.control.core.refuseHostDesktop
import app.posato.control.core.runsInVirtualMachine
import app.posato.control.desktop.HttpProxy
import app.posato.control.desktop.parseHttpProxy
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.types.int
import com.github.ajalt.clikt.parameters.types.restrictTo
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import java.io.IOException
import java.io.InputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** What one CONNECT through the proxy got. */
enum class TunnelOutcome { ESTABLISHED, UNAVAILABLE, OTHER_STATUS, CLOSED, TIMED_OUT }

@Serializable
data class ProxyCapacityResult(
    val proxy: String,
    val target: String,
    val tunnels: Int,
    /** Tunnels the proxy answered with a 2xx status and kept open. */
    val established: Int,
    /** Tunnels answered `503 Service Unavailable`: the relay limit was reached. */
    val unavailable: Int,
    /** Tunnels answered with another status, such as the pause page's for a paused host; by status code. */
    val otherStatuses: Map<Int, Int>,
    /** Tunnels closed or reset before any answer: the client limit, past which the proxy reads nothing. */
    val closedWithoutAnswer: Int,
    val timedOut: Int,
    /** The status of one more CONNECT while every established tunnel is still held; 0 when it got no answer. */
    val statusWhileFull: Int,
    /** The status of a CONNECT after half the established tunnels closed, retried until 2xx or the deadline. */
    val statusAfterRelease: Int,
    /** Whether the proxy answered the overflow with 503: some tunnels and the request while full got 503. */
    val overflowAnswered503: Boolean,
)

/**
 * The MACOS-032 capacity check in a macOS guest during a pause: holds [tunnels] CONNECT tunnels through the system
 * proxy that Posato's helper serves, more than its relay limit by default, then reports how many were established,
 * how many got `503 Service Unavailable`, and how many were closed unanswered, what one more request got while they
 * were held, and what one got after half of them closed. It asserts nothing; the row's criteria are applied to the
 * result.
 */
class ProxyCapacityCommand :
    ControlCommand(
        "proxy-capacity",
        "Desktop in a VM during a pause: hold N CONNECT tunnels through the helper's proxy and report how many were " +
            "established, answered 503, or closed, and what a request got while they were held and after half closed.",
    ) {
    private val tunnels by option("--tunnels", help = "How many tunnels to hold; the relay limit is $RELAY_LIMIT.")
        .int()
        .restrictTo(1, MAX_TUNNELS)
        .default(DEFAULT_TUNNELS)
    private val host by option("--host", help = "The tunnels' destination host, which the pause must allow.").default(DEFAULT_HOST)
    private val port by option("--port", help = "The tunnels' destination port.").int().restrictTo(1, MAX_PORT).default(HTTPS_PORT)

    override fun execute(session: Session): JsonElement {
        validate(session)
        val proxy = parseHttpProxy(session.context.subprocess.run(listOf("/usr/sbin/scutil", "--proxy")).stdout)
            ?: throw ControlException(
                ErrorCode.PRECONDITION_NOT_MET,
                "The guest has no system HTTP proxy, so no pause is running.",
                "Start a pause first, such as with `flow session -t desktop --vm primary`.",
            )
        val opened = openAll(proxy)
        try {
            val held = opened.filter { it.outcome == TunnelOutcome.ESTABLISHED }
            val whileFull = Tunnel.open(proxy, host, port).also { it.close() }.status
            held.take(held.size / 2).forEach { it.close() }
            val afterRelease = connectUntilEstablished(proxy)
            val counts = opened.groupingBy { it.outcome }.eachCount()
            val unavailable = counts[TunnelOutcome.UNAVAILABLE] ?: 0
            val result = ProxyCapacityResult(
                proxy = "${proxy.host}:${proxy.port}",
                target = "$host:$port",
                tunnels = tunnels,
                established = counts[TunnelOutcome.ESTABLISHED] ?: 0,
                unavailable = unavailable,
                otherStatuses = opened.filter { it.outcome == TunnelOutcome.OTHER_STATUS }.groupingBy { it.status }.eachCount(),
                closedWithoutAnswer = counts[TunnelOutcome.CLOSED] ?: 0,
                timedOut = counts[TunnelOutcome.TIMED_OUT] ?: 0,
                statusWhileFull = whileFull,
                statusAfterRelease = afterRelease,
                overflowAnswered503 = unavailable > 0 && whileFull == SERVICE_UNAVAILABLE,
            )
            return ControlJson.pretty.encodeToJsonElement(ProxyCapacityResult.serializer(), result)
        } finally {
            opened.forEach { it.close() }
        }
    }

    private fun validate(session: Session) {
        if (session.target() != Target.DESKTOP) {
            throw ControlException(ErrorCode.UNSUPPORTED_ON_TARGET, "proxy-capacity drives the desktop target in a VM.")
        }
        refuseHostDesktop(Target.DESKTOP, hostAllowed = false, inVirtualMachine = ::runsInVirtualMachine)
        if (!HOST.matches(host)) throw ControlException(ErrorCode.USAGE, "--host takes a host name or an IPv4 address.")
    }

    /** Opens every tunnel at once from a pool, as browsers with many tabs do, and keeps the established ones open. */
    private fun openAll(proxy: HttpProxy): List<Tunnel> {
        val pool = Executors.newFixedThreadPool(PARALLEL_OPENS)
        try {
            val futures = pool.invokeAll(List(tunnels) { Callable { Tunnel.open(proxy, host, port) } })
            return futures.map { it.get() }
        } finally {
            pool.shutdown()
            pool.awaitTermination(POOL_SHUTDOWN_SECONDS, TimeUnit.SECONDS)
        }
    }

    /** A closed client frees its relay only once the proxy notices, so the request after the release retries a little. */
    private fun connectUntilEstablished(proxy: HttpProxy): Int {
        val deadline = System.currentTimeMillis() + RELEASE_DEADLINE_MILLIS
        while (true) {
            val tunnel = Tunnel.open(proxy, host, port).also { it.close() }
            if (tunnel.outcome == TunnelOutcome.ESTABLISHED || System.currentTimeMillis() >= deadline) return tunnel.status
            Thread.sleep(RELEASE_POLL_MILLIS)
        }
    }

    private class Tunnel(
        private val socket: Socket?,
        val outcome: TunnelOutcome,
        /** The HTTP status the proxy answered, or 0 without an answer. */
        val status: Int,
    ) {
        fun close() {
            runCatching { socket?.close() }
        }

        companion object {
            fun open(
                proxy: HttpProxy,
                host: String,
                port: Int,
            ): Tunnel {
                val socket = Socket()
                return try {
                    socket.soTimeout = ANSWER_TIMEOUT_MILLIS
                    socket.connect(InetSocketAddress(proxy.host, proxy.port), CONNECT_TIMEOUT_MILLIS)
                    socket.getOutputStream().apply {
                        write("CONNECT $host:$port HTTP/1.1\r\nHost: $host:$port\r\n\r\n".toByteArray(Charsets.US_ASCII))
                        flush()
                    }
                    val status = readStatus(socket.getInputStream())
                    when {
                        status == null -> Tunnel(null, TunnelOutcome.CLOSED, 0).also { socket.close() }
                        status in HTTP_OK -> Tunnel(socket, TunnelOutcome.ESTABLISHED, status)
                        status == SERVICE_UNAVAILABLE -> Tunnel(null, TunnelOutcome.UNAVAILABLE, status).also { socket.close() }
                        else -> Tunnel(null, TunnelOutcome.OTHER_STATUS, status).also { socket.close() }
                    }
                } catch (_: SocketTimeoutException) {
                    socket.close()
                    Tunnel(null, TunnelOutcome.TIMED_OUT, 0)
                } catch (_: IOException) {
                    socket.close()
                    Tunnel(null, TunnelOutcome.CLOSED, 0)
                }
            }

            /** Reads the status line and headers up to the blank line; null when the proxy closes before answering. */
            private fun readStatus(input: InputStream): Int? {
                val head = StringBuilder()
                while (!head.endsWith("\r\n\r\n") && head.length <= MAX_HEAD) {
                    val next = input.read()
                    if (next < 0) break
                    head.append(next.toChar())
                }
                val statusLine = head.lineSequence().firstOrNull()?.takeIf { it.startsWith("HTTP/") } ?: return null
                return statusLine.split(' ').getOrNull(1)?.toIntOrNull()
            }
        }
    }

    private companion object {
        /** `BoundedHTTPProxy.maximumRelays` in the macOS helper (MACOS-032). */
        const val RELAY_LIMIT = 512
        const val DEFAULT_TUNNELS = 600
        const val MAX_TUNNELS = 4_000
        const val DEFAULT_HOST = "example.net"
        const val HTTPS_PORT = 443
        const val MAX_PORT = 65_535
        const val SERVICE_UNAVAILABLE = 503
        const val PARALLEL_OPENS = 32
        const val POOL_SHUTDOWN_SECONDS = 30L
        const val CONNECT_TIMEOUT_MILLIS = 10_000
        const val ANSWER_TIMEOUT_MILLIS = 20_000
        const val RELEASE_DEADLINE_MILLIS = 15_000L
        const val RELEASE_POLL_MILLIS = 500L
        const val MAX_HEAD = 8_192
        val HTTP_OK = 200..299
        val HOST = Regex("""^[A-Za-z0-9.\-]+$""")
    }
}
