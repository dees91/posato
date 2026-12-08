package app.posato.feature.sync.bootstrap

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeoutOrNull

/**
 * How a pass started: [quiet] passes started by time alone and show no running state; a [check] is the timed check of
 * a live device, which may end after one cheap change fetch.
 */
internal data class PassStart(
    val quiet: Boolean,
    val check: Boolean = false,
)

/**
 * What a pass reports to the loop: whether it failed retryably, whether it reached a linked workspace, and whether it
 * exchanged with it.
 */
internal data class PassEnd(
    val retryable: Boolean,
    val linked: Boolean,
    val exchanged: Boolean,
)

internal class ExchangeLoop(
    private val opportunities: ReceiveChannel<Unit>,
    private val backgroundTime: SyncBackgroundTime,
    /** How many holders keep this device live: an application in the front or a resident desktop process. */
    private val live: StateFlow<Int>,
) {
    suspend fun run(exchange: suspend (PassStart) -> PassEnd) {
        var failures = 0
        var retryDelayMillis: Long? = null
        var checkDelayMillis: Long? = null
        var quietSeries = false
        while (true) {
            val wake = when {
                retryDelayMillis != null -> awaitRetry(retryDelayMillis)
                checkDelayMillis != null -> awaitCheck(checkDelayMillis)
                else -> opportunities.receive().let { Wake.OPPORTUNITY }
            }
            // A retry keeps its series and its quietness; an opportunity starts a new, visible one.
            if (wake == Wake.OPPORTUNITY) failures = 0
            if (wake != Wake.RETRY) quietSeries = wake == Wake.CHECK
            val end = backgroundTime.begin().use { exchange(PassStart(quiet = quietSeries, check = wake == Wake.CHECK)) }
            if (end.retryable) {
                retryDelayMillis = RETRY_DELAYS_MILLIS.getOrNull(failures)
                failures++
                // Once the series ends, a live device checks a linked workspace again at its slowest pace, also
                // when the writer never opened (no account yet, an unmounted folder).
                checkDelayMillis = RETRY_DELAYS_MILLIS.last().takeIf { retryDelayMillis == null && end.linked }
            } else {
                retryDelayMillis = null
                failures = 0
                quietSeries = false
                checkDelayMillis = LIVE_CHECK_INTERVAL_MILLIS.takeIf { end.exchanged }
            }
        }
    }

    private suspend fun awaitRetry(retryDelayMillis: Long): Wake {
        val hold = if (retryDelayMillis <= HELD_WAIT_LIMIT_MILLIS) backgroundTime else SyncBackgroundTime.None
        return hold.begin().use {
            if (withTimeoutOrNull(retryDelayMillis) { opportunities.receive() } != null) Wake.OPPORTUNITY else Wake.RETRY
        }
    }

    /**
     * Waits for an opportunity, or for [delayMillis] of being live. It never holds background time: a check is for a
     * device in use. Becoming live again starts the wait afresh, so a device returning to the front keeps checking.
     */
    private suspend fun awaitCheck(delayMillis: Long): Wake {
        while (true) {
            if (live.value <= 0) {
                if (awaitOpportunityOrLive()) return Wake.OPPORTUNITY
                continue
            }
            val opportunity = withTimeoutOrNull(delayMillis) { opportunities.receive() }
            if (opportunity != null) return Wake.OPPORTUNITY
            if (live.value > 0) return Wake.CHECK
        }
    }

    /** True for an opportunity, false once the device is live. */
    private suspend fun awaitOpportunityOrLive(): Boolean {
        return coroutineScope {
            val becameLive = async(start = CoroutineStart.UNDISPATCHED) { live.first { it > 0 } }
            try {
                select {
                    opportunities.onReceive { true }
                    becameLive.onAwait { false }
                }
            } finally {
                becameLive.cancel()
            }
        }
    }

    private enum class Wake {
        OPPORTUNITY,
        RETRY,
        CHECK,
    }
}

// A retryable pass retries on its own, then a live device checks again every
// 15 minutes; a local change, foreground, or Sync now starts a new series.
private val RETRY_DELAYS_MILLIS = longArrayOf(5_000L, 15_000L, 60_000L, 300_000L, 900_000L)

// A device in use checks the workspace this often after a pass that exchanged (SYNC-027).
private const val LIVE_CHECK_INTERVAL_MILLIS = 10_000L

// iOS grants a backgrounded app about 30 s in total, so only waits that can
// end inside that grant keep it awake.
private const val HELD_WAIT_LIMIT_MILLIS = 15_000L
