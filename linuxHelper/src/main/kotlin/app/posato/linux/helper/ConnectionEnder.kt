package app.posato.linux.helper

import java.net.Inet6Address
import java.net.InetAddress
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Ends the TCP connections to the addresses of a closed budget window with `SOCK_DESTROY`, through `ss -K` from
 * iproute2 (TARGETS-015, ADR 0010 amendment, Linux connections). The filter travels on standard input, so no address
 * appears in a process's arguments, and nothing is logged. QUIC and other UDP flows are not ended. A kernel without
 * `CONFIG_INET_DIAG_DESTROY`, or a missing `ss`, ends nothing, and the close relies on the answer lifetime. Runs on a
 * thread of its own, so the service's tick never waits for it.
 */
internal class ConnectionEnder(
    private val ss: String = "/usr/bin/ss",
) {
    private val worker = Executors.newSingleThreadExecutor { task -> Thread(task, "posato-connection-ender").apply { isDaemon = true } }

    fun end(addresses: Set<InetAddress>) {
        val chunks = addresses.chunked(ADDRESSES_PER_CALL)
        worker.execute { chunks.forEach { chunk -> runCatching { destroy(chunk) } } }
    }

    private fun destroy(chunk: List<InetAddress>) {
        val process = ProcessBuilder(ss, "-K", "-t", "-n", "-F", "-")
            .redirectOutput(ProcessBuilder.Redirect.DISCARD)
            .redirectError(ProcessBuilder.Redirect.DISCARD)
            .start()
        try {
            process.outputStream.use { input -> input.write(filter(chunk).toByteArray(Charsets.US_ASCII)) }
            process.waitFor(COMMAND_SECONDS, TimeUnit.SECONDS)
        } finally {
            if (process.isAlive) process.destroyForcibly()
        }
    }

    /** `dst 192.0.2.1 or dst [2001:db8::1]`; brackets keep an IPv6 address apart from a port. */
    private fun filter(chunk: List<InetAddress>): String {
        return chunk.joinToString(" or ", postfix = "\n") { address ->
            val literal = address.hostAddress.substringBefore('%')
            if (address is Inet6Address) "dst [$literal]" else "dst $literal"
        }
    }

    private companion object {
        const val ADDRESSES_PER_CALL = 64
        const val COMMAND_SECONDS = 5L
    }
}
