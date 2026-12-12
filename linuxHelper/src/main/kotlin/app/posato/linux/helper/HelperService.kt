package app.posato.linux.helper

import jdk.net.ExtendedSocketOptions
import java.io.IOException
import java.net.InetAddress
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.ByteBuffer
import java.nio.channels.ServerSocketChannel
import java.nio.channels.SocketChannel
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.attribute.PosixFilePermissions
import java.time.ZoneId
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * The root service of ADR 0010 on Linux. It answers one request per connection from the person who installed it (or
 * root), keeps `/etc/hosts`, the [resolver]'s rules and routing (PLATFORM-007), and the state file in step, ends the
 * chosen programs while a pause runs, and clears a pause by itself at its end. At the close of a budget window it ends
 * the TCP connections to the addresses the resolver answered for that website ([addresses], TARGETS-015).
 */
internal class HelperService(
    private val paths: HelperPaths,
    private val person: Person,
    private val now: () -> Long = System::currentTimeMillis,
    private val zone: () -> ZoneId = { currentSystemZone() },
    private val resolver: ResolverHost? = null,
    private val addresses: WindowAddresses = WindowAddresses(),
    private val endConnections: (Set<InetAddress>) -> Unit = {},
) {
    private val lock = Any()
    private var state = readState()

    /** The hosts the block holds since this process last wrote it; null until then, so a restart writes it once. */
    private var written: List<String>? = null

    fun serve() {
        Files.createDirectories(paths.socket.parent)
        Files.setPosixFilePermissions(paths.socket.parent, PosixFilePermissions.fromString("rwxr-xr-x"))
        Files.deleteIfExists(paths.socket)
        val server = ServerSocketChannel.open(StandardProtocolFamily.UNIX)
        server.bind(UnixDomainSocketAddress.of(paths.socket))
        Files.setPosixFilePermissions(paths.socket, PosixFilePermissions.fromString("rw-rw-rw-"))
        Runtime.getRuntime().addShutdownHook(Thread { Files.deleteIfExists(paths.socket) })
        synchronized(lock) {
            resolver?.start()
            resolver?.follow(state.applied, now(), zone())
        }
        val timer = Executors.newSingleThreadScheduledExecutor()
        timer.scheduleWithFixedDelay(::tick, 0, TICK_MILLIS, TimeUnit.MILLISECONDS)
        val workers = Executors.newFixedThreadPool(CONNECTION_WORKERS)
        while (true) {
            val channel = try {
                server.accept()
            } catch (_: IOException) {
                continue
            }
            // A client that never sends its line is cut off, so it cannot hold a worker.
            val deadline = timer.schedule({ closeQuietly(channel) }, CONNECTION_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS)
            workers.execute {
                channel.use(::answer)
                deadline.cancel(false)
            }
        }
    }

    fun cleanup() {
        synchronized(lock) {
            writeHosts(emptyList())
            resolver?.stop()
            Files.deleteIfExists(paths.state)
        }
    }

    fun handle(request: HelperRequest): String {
        return synchronized(lock) {
            when (request) {
                is HelperRequest.Apply -> {
                    val blocked = request.blockedAt(now(), zone())
                    writeHosts(blocked)
                    save(HelperState(request, state.expiredSessionId.takeUnless { it == request.sessionId }))
                    resolver?.follow(state.applied, now(), zone())
                    addresses.followClose(state.applied, now(), blocked, endConnections)
                    endChosenProcesses()
                    "ok"
                }

                HelperRequest.Clear -> {
                    writeHosts(emptyList())
                    save(state.copy(applied = null))
                    resolver?.follow(state.applied, now(), zone())
                    addresses.followClose(state.applied, now(), emptyList(), endConnections)
                    "ok"
                }

                HelperRequest.Status -> {
                    "ok\t${state.applied?.sessionId ?: "-"}\t${state.expiredSessionId ?: "-"}"
                }

                is HelperRequest.Acknowledge -> {
                    if (state.expiredSessionId == request.sessionId) save(state.copy(expiredSessionId = null))
                    "ok"
                }
            }
        }
    }

    /** Any failure of one connection, such as a client that left before the answer, ends only that connection. */
    private fun answer(channel: SocketChannel) {
        try {
            val peer = channel.getOption(ExtendedSocketOptions.SO_PEERCRED)
            val response = if (peer.user.name != person.name && peer.user.name != ROOT) {
                "error\tpeer"
            } else {
                HelperRequest.parse(readLine(channel))?.let(::handle) ?: "error\trequest"
            }
            channel.write(ByteBuffer.wrap("$response\n".toByteArray(StandardCharsets.UTF_8)))
        } catch (_: IOException) {
            return
        } catch (_: RuntimeException) {
            return
        }
    }

    /**
     * A failed pass, such as a full disk, is retried on the next tick; the scheduled task must never end. Each tick
     * also follows the window plans of the last apply on the wall clock, so a window opens or closes, and a part's end
     * changes the segment, with the application gone (ADR 0010 TARGETS-013 amendment).
     */
    internal fun tick() {
        runCatching {
            synchronized(lock) {
                val applied = state.applied
                if (applied == null) {
                    resolver?.retryRemoval()
                    return@runCatching
                }
                if (now() >= applied.endEpochMillis) {
                    writeHosts(emptyList())
                    save(HelperState(null, applied.sessionId))
                    resolver?.follow(state.applied, now(), zone())
                    addresses.followClose(state.applied, now(), emptyList(), endConnections)
                } else {
                    val blocked = applied.blockedAt(now(), zone())
                    if (blocked != written) writeHosts(blocked)
                    resolver?.sync(applied.hosts, blocked)
                    addresses.followClose(state.applied, now(), blocked, endConnections)
                    endChosenProcesses()
                }
            }
        }
    }

    private fun endChosenProcesses() {
        val matchers = state.applied?.executables.orEmpty()
        if (matchers.isEmpty()) return
        ProcessHandle.allProcesses().forEach { process ->
            val pid = process.pid()
            val executable = runCatching { Files.readSymbolicLink(Paths.get("/proc/$pid/exe")).toString() }.getOrNull() ?: return@forEach
            val owner = runCatching { Files.getAttribute(Paths.get("/proc/$pid"), "unix:uid") as Int }.getOrNull() ?: return@forEach
            if (ProcessMatch.shouldEnd(executable, owner, person.uid, matchers)) process.destroyForcibly()
        }
    }

    private fun writeHosts(hosts: List<String>) {
        val existing = if (Files.exists(paths.hosts)) Files.readString(paths.hosts) else ""
        val rewritten = HostsBlock.rewrite(existing, hosts)
        if (rewritten != existing) writeAtomically(paths.hosts, rewritten, "rw-r--r--")
        written = hosts
    }

    private fun save(next: HelperState) {
        state = next
        writeAtomically(paths.state, next.encode())
    }

    private fun readState(): HelperState {
        return runCatching { HelperState.decode(Files.readString(paths.state)) }.getOrDefault(HelperState.EMPTY)
    }

    private fun readLine(channel: SocketChannel): String {
        val buffer = ByteBuffer.allocate(MAX_REQUEST_BYTES)
        var open = true
        while (open && buffer.hasRemaining() && '\n'.code.toByte() !in buffer.array().copyOf(buffer.position())) {
            open = channel.read(buffer) >= 0
        }
        return String(buffer.array(), 0, buffer.position(), StandardCharsets.UTF_8).substringBefore('\n')
    }

    private fun closeQuietly(channel: SocketChannel) {
        try {
            channel.close()
        } catch (_: IOException) {
            return
        }
    }

    private companion object {
        const val TICK_MILLIS = 1_000L
        const val CONNECTION_WORKERS = 4
        const val CONNECTION_TIMEOUT_MILLIS = 5_000L
        const val MAX_REQUEST_BYTES = 1_048_576
        const val ROOT = "root"
    }
}

internal data class Person(
    val name: String,
    val uid: Int,
)

internal data class HelperPaths(
    val socket: Path = Paths.get("/run/posato/helper.sock"),
    val state: Path = Paths.get("/var/lib/posato/state"),
    val hosts: Path = Paths.get("/etc/hosts"),
    val config: Path = Paths.get("/etc/posato/helper.conf"),
)

/**
 * Follows the budget windows of [applied] at [epochMillis] after the block and the resolver follow the pause, so a
 * connection ended at a close cannot be opened again by name. Only a website that leaves its window [blocked] ends
 * connections; nothing ends at a pause end or a clear.
 */
private fun WindowAddresses.followClose(
    applied: HelperRequest.Apply?,
    epochMillis: Long,
    blocked: List<String>,
    end: (Set<InetAddress>) -> Unit,
) {
    val ending = follow(applied?.budgetOpenAt(epochMillis).orEmpty(), blocked)
    if (ending.isNotEmpty()) end(ending)
}

/**
 * The zone the system uses now, read at each call: the `zoneinfo` link target (also under `posix/` or `right/`), else
 * the name in `/etc/timezone`, else the JVM default, which the JVM read at start.
 */
internal fun currentSystemZone(
    localtime: Path = Paths.get("/etc/localtime"),
    timezone: Path = Paths.get("/etc/timezone"),
): ZoneId {
    val linked = runCatching {
        ZoneId.of(Files.readSymbolicLink(localtime).toString().substringAfter("zoneinfo/").removePrefix("posix/").removePrefix("right/"))
    }
    return linked.recoverCatching { ZoneId.of(Files.readString(timezone).trim()) }.getOrElse { ZoneId.systemDefault() }
}
