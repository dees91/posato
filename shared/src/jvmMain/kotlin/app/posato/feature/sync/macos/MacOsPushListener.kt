package app.posato.feature.sync.macos

import app.posato.feature.sync.mailbox.ZoneSubscriptionPort
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.nio.file.Path
import java.util.concurrent.TimeUnit

/**
 * The push listener of the resident Mac application (`SYNC-028`, ADR 0007 amendment): a small signed process nested
 * in the application that holds only the iCloud container and push entitlements. It reports the workspace zone's
 * pushes as `changed` lines, and saves the zone subscription when asked. It reads and writes no workspace data, so
 * the lines it sends can at most start an extra exchange here.
 *
 * [run] keeps it running while the application is resident and restarts it after an exit with a capped backoff.
 */
internal class MacOsPushListener(
    private val start: () -> Process?,
    private val restartDelaysMillis: List<Long> = RESTART_DELAYS_MILLIS,
) : ZoneSubscriptionPort {
    private val current = MutableStateFlow<Process?>(null)
    private val requests = Mutex()

    @Volatile
    private var answer: CompletableDeferred<Boolean>? = null

    /** Calls [onChanged] after each push of the workspace zone until cancelled. */
    suspend fun run(onChanged: suspend () -> Unit) {
        var failures = 0
        while (true) {
            val process = withContext(Dispatchers.IO) { start() } ?: return
            val ranLong = try {
                current.value = process
                serve(process, onChanged)
            } finally {
                current.value = null
                answer?.complete(false)
                withContext(NonCancellable + Dispatchers.IO) { stop(process) }
            }
            failures = if (ranLong) 0 else failures + 1
            delay(restartDelaysMillis[minOf(failures, restartDelaysMillis.lastIndex)])
        }
    }

    override suspend fun ensure(): Boolean {
        val process = current.value ?: return false
        return requests.withLock {
            val reply = CompletableDeferred<Boolean>()
            answer = reply
            try {
                val sent = withContext(Dispatchers.IO) {
                    try {
                        process.outputStream.write(SUBSCRIBE)
                        process.outputStream.flush()
                        true
                    } catch (_: IOException) {
                        false
                    }
                }
                sent && withTimeoutOrNull(SUBSCRIBE_TIMEOUT_MILLIS) { reply.await() } == true
            } finally {
                answer = null
            }
        }
    }

    /** Relays the listener's lines until it exits; true when it ran long enough to count as healthy. */
    private suspend fun serve(
        process: Process,
        onChanged: suspend () -> Unit,
    ): Boolean {
        val started = System.nanoTime()
        val changes = Channel<Unit>(Channel.CONFLATED)
        coroutineScope {
            val relay = launch { for (change in changes) onChanged() }
            val reader = BufferedReader(InputStreamReader(process.inputStream, Charsets.US_ASCII), MAXIMUM_LINE_BYTES)
            runInterruptible(Dispatchers.IO) {
                while (true) {
                    val line = reader.readLine() ?: break
                    when (line) {
                        "changed" -> changes.trySend(Unit)
                        "subscribed" -> answer?.complete(true)
                        "not-subscribed" -> answer?.complete(false)
                        else -> Unit
                    }
                }
            }
            changes.close()
            relay.join()
        }
        return System.nanoTime() - started >= HEALTHY_RUN_NANOS
    }

    private fun stop(process: Process) {
        try {
            process.outputStream.close()
        } catch (_: IOException) {
            // The listener already exited.
        }
        if (!process.waitFor(STOP_WAIT_SECONDS, TimeUnit.SECONDS)) process.destroyForcibly()
    }

    companion object {
        const val BUNDLE_NAME: String = "PosatoMacOSPush.app"
        const val IDENTIFIER: String = "app.posato.macos.push"
        const val RELATIVE_EXECUTABLE: String = "Contents/Helpers/PosatoMacOSPush.app/Contents/MacOS/PosatoMacOSPush"
        private val SUBSCRIBE = "subscribe\n".toByteArray(Charsets.US_ASCII)
        private const val MAXIMUM_LINE_BYTES: Int = 64
        private const val SUBSCRIBE_TIMEOUT_MILLIS: Long = 20_000L
        private const val STOP_WAIT_SECONDS: Long = 2L
        private const val HEALTHY_RUN_NANOS: Long = 60_000_000_000L
        private val RESTART_DELAYS_MILLIS: List<Long> = listOf(5_000L, 30_000L, 5 * 60_000L, 30 * 60_000L)

        /** Starts the verified listener of the running application, or null outside a signed macOS bundle. */
        fun verifiedStart(): () -> Process? {
            return start@{
                val executable = verifiedExecutable() ?: return@start null
                try {
                    ProcessBuilder(listOf(executable.toString()))
                        .apply { environment().clear() }
                        .redirectError(ProcessBuilder.Redirect.DISCARD)
                        .start()
                } catch (_: IOException) {
                    null
                }
            }
        }

        private fun verifiedExecutable(): Path? {
            if (!System.getProperty("os.name").orEmpty().startsWith("Mac")) return null
            return try {
                MacOsSyncCompanionVerifier(RELATIVE_EXECUTABLE, BUNDLE_NAME, IDENTIFIER).verify(applicationBundleRoot())
            } catch (_: IllegalStateException) {
                null
            } catch (_: IOException) {
                null
            }
        }
    }
}
