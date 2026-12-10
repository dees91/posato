package app.posato.control.cli

import app.posato.control.core.ControlException
import app.posato.control.core.ControlJson
import app.posato.control.core.ErrorCode
import app.posato.control.core.Target
import app.posato.control.core.refuseHostDesktop
import app.posato.control.core.runsInVirtualMachine
import app.posato.control.desktop.HttpProxy
import app.posato.control.desktop.classifyPage
import app.posato.control.desktop.curlCommand
import app.posato.control.desktop.parseHttpProxy
import app.posato.control.desktop.splitCurlOutput
import com.github.ajalt.clikt.parameters.options.check
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.options.required
import com.github.ajalt.clikt.parameters.types.choice
import com.github.ajalt.clikt.parameters.types.int
import com.github.ajalt.clikt.parameters.types.restrictTo
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import java.util.concurrent.TimeUnit

/** One reading of the system HTTP proxy; null when it was off. */
private data class ProxySample(
    val atEpochMs: Long,
    val proxy: HttpProxy?,
) {
    val port: Int
        get() = proxy?.port ?: 0
}

/** A stretch in which every reading found the proxy off, bounded by the readings around it. */
@Serializable
data class ProxyGap(
    /** The last reading that found the proxy on before the gap, or the first reading when it started off. */
    val lastOnEpochMs: Long,
    val firstOffEpochMs: Long,
    val lastOffEpochMs: Long,
    /** The first reading that found it on again; null when it was still off at the end. */
    val nextOnEpochMs: Long? = null,
    val offSamples: Int,
)

/** The listener port in force from one reading on. */
@Serializable
data class ProxyPortChange(
    val fromEpochMs: Long,
    val port: Int,
)

/** A request that got the website itself rather than the pause page. */
@Serializable
data class ProxyGapLoad(
    val startedAtEpochMs: Long,
    val proxied: Boolean,
    val status: Int,
)

@Serializable
data class ProxyGapResult(
    val website: String,
    val startedAtEpochMs: Long,
    val endedAtEpochMs: Long,
    val samples: Int,
    /** The mean time between two readings; a gap shorter than this can fall between them. */
    val meanSampleIntervalMs: Long,
    val offSamples: Int,
    val gaps: List<ProxyGap>,
    val portChanges: List<ProxyPortChange>,
    /** Requests by outcome as `observe` names them: `paused`, `loaded`, or `unreachable`. */
    val requests: Map<String, Int>,
    val loads: List<ProxyGapLoad>,
)

/**
 * The `SCHEDULE-004` gap probe (`MACOS-025`) in a macOS guest during a pause: for N seconds it reads the system proxy
 * that `scutil --proxy` reports about every 50 ms, and requests the paused website without pause between requests,
 * through that proxy or directly while it is off, as a browser would. It reports every stretch with the proxy off,
 * each listener port in force, and each request that got the website itself, and asserts `--expect` when given.
 * Readings and requests run outside the transcript, which would otherwise hold thousands of lines.
 */
class ProxyGapCommand :
    ControlCommand(
        "proxy-gap",
        "Desktop in a VM during a pause: for N seconds read the system proxy every ~50 ms and request a paused website " +
            "through it, then report the stretches with the proxy off, the listener ports, and any request that loaded.",
    ) {
    private val website by option("--website", help = "An http:// URL of a website the pause blocks.")
        .required()
        .check("--website takes an http:// URL.") { it.startsWith("http://") }
    private val seconds by option("--seconds", help = "How long to watch.").int().restrictTo(MIN_SECONDS, MAX_SECONDS).default(DEFAULT_SECONDS)
    private val expect by option(
        "--expect",
        help = "gap: some reading found the proxy off; no-gap: none did, no request loaded, and one port held throughout.",
    ).choice("gap", "no-gap")

    override fun execute(session: Session): JsonElement {
        validate(session)
        session.context.log("proxy-gap: watching $website for $seconds s")
        val started = System.currentTimeMillis()
        val deadline = started + seconds * MILLIS_PER_SECOND
        // The first request waits for no thread: it goes through the proxy read here, so it never runs direct by mistake.
        val samples = mutableListOf(ProxySample(started, readProxy()))
        val watcher = Thread {
            while (System.currentTimeMillis() < deadline) {
                val at = System.currentTimeMillis()
                val proxy = readProxy()
                synchronized(samples) { samples.add(ProxySample(at, proxy)) }
                Thread.sleep(SAMPLE_INTERVAL_MS)
            }
        }
        watcher.start()
        val outcomes = mutableMapOf<String, Int>()
        val loads = mutableListOf<ProxyGapLoad>()
        while (System.currentTimeMillis() < deadline) {
            val proxy = synchronized(samples) { samples.lastOrNull() }?.proxy
            val at = System.currentTimeMillis()
            val separator = if ('?' in website) '&' else '?'
            val (body, status) = splitCurlOutput(run(curlCommand("$website${separator}probe=$at", proxy), REQUEST_TIMEOUT_SECONDS))
            val outcome = classifyPage(status, body).name.lowercase()
            outcomes.merge(outcome, 1, Int::plus)
            if (outcome == LOADED) loads.add(ProxyGapLoad(at, proxy != null, status))
        }
        watcher.join()
        val readings = synchronized(samples) { samples.toList() }
        val result = ProxyGapResult(
            website = website,
            startedAtEpochMs = started,
            endedAtEpochMs = System.currentTimeMillis(),
            samples = readings.size,
            meanSampleIntervalMs = if (readings.size < 2) 0 else (readings.last().atEpochMs - readings.first().atEpochMs) / (readings.size - 1),
            offSamples = readings.count { it.port == 0 },
            gaps = gapsOf(readings),
            portChanges = portChangesOf(readings),
            requests = outcomes.toSortedMap(),
            loads = loads,
        )
        val element = ControlJson.pretty.encodeToJsonElement(ProxyGapResult.serializer(), result)
        if (!met(result)) throw ControlException(ErrorCode.ASSERTION_FAILED, "Expected $expect, observed otherwise.", result = element)
        return element
    }

    private fun met(result: ProxyGapResult): Boolean = when (expect) {
        "gap" -> result.offSamples > 0
        "no-gap" -> result.offSamples == 0 && result.loads.isEmpty() && result.portChanges.size == 1 && sampledThroughout(result)
        else -> true
    }

    /** A watcher that stopped or slowed, such as on a hung `scutil`, must not pass as a run without a gap. */
    private fun sampledThroughout(result: ProxyGapResult): Boolean {
        return result.meanSampleIntervalMs in 1..MAX_MEAN_SAMPLE_INTERVAL_MS &&
            result.samples >= seconds * MILLIS_PER_SECOND / MAX_MEAN_SAMPLE_INTERVAL_MS
    }

    private fun validate(session: Session) {
        if (session.target() != Target.DESKTOP) {
            throw ControlException(ErrorCode.UNSUPPORTED_ON_TARGET, "proxy-gap drives the desktop target in a VM.")
        }
        refuseHostDesktop(Target.DESKTOP, hostAllowed = false, inVirtualMachine = ::runsInVirtualMachine)
        if (readProxy() == null) {
            throw ControlException(
                ErrorCode.PRECONDITION_NOT_MET,
                "The guest has no system HTTP proxy, so no pause is running.",
                "Start a pause first, such as with `flow session -t desktop --vm primary`.",
            )
        }
    }

    /** Each listener port in force, from the reading that first found it; readings with the proxy off are skipped. */
    private fun portChangesOf(readings: List<ProxySample>): List<ProxyPortChange> {
        val changes = mutableListOf<ProxyPortChange>()
        for (reading in readings) {
            if (reading.port != 0 && reading.port != changes.lastOrNull()?.port) changes.add(ProxyPortChange(reading.atEpochMs, reading.port))
        }
        return changes
    }

    private fun readProxy(): HttpProxy? = parseHttpProxy(run(listOf("/usr/sbin/scutil", "--proxy"), SCUTIL_TIMEOUT_SECONDS))

    /** Runs [command] and returns its standard output; curl bounds its own time with `-m`. */
    private fun run(
        command: List<String>,
        timeoutSeconds: Long,
    ): String {
        val process = ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.DISCARD).start()
        process.outputStream.close()
        // The outputs stay far below a pipe's buffer, so the bounded wait comes first and a hung tool cannot hold the run.
        if (!process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) process.destroyForcibly()
        return process.inputStream.bufferedReader().use { it.readText() }
    }

    private fun gapsOf(readings: List<ProxySample>): List<ProxyGap> {
        val gaps = mutableListOf<ProxyGap>()
        var index = 0
        while (index < readings.size) {
            if (readings[index].port != 0) {
                index++
                continue
            }
            val first = index
            while (index < readings.size && readings[index].port == 0) index++
            gaps.add(
                ProxyGap(
                    lastOnEpochMs = readings[maxOf(first - 1, 0)].atEpochMs,
                    firstOffEpochMs = readings[first].atEpochMs,
                    lastOffEpochMs = readings[index - 1].atEpochMs,
                    nextOnEpochMs = readings.getOrNull(index)?.atEpochMs,
                    offSamples = index - first,
                ),
            )
        }
        return gaps
    }

    private companion object {
        const val LOADED = "loaded"
        const val SAMPLE_INTERVAL_MS = 50L
        const val MAX_MEAN_SAMPLE_INTERVAL_MS = 250L
        const val SCUTIL_TIMEOUT_SECONDS = 5L
        const val REQUEST_TIMEOUT_SECONDS = 20L
        const val MILLIS_PER_SECOND = 1_000L
        const val MIN_SECONDS = 5
        const val MAX_SECONDS = 900
        const val DEFAULT_SECONDS = 60
    }
}
