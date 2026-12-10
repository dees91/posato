package app.posato.feature.session.ui

import app.posato.feature.session.domain.LocalSessionStatus
import app.posato.feature.sync.domain.SessionId
import app.posato.feature.sync.mailbox.PauseSignal

/**
 * Which pause signal this device owes its other devices (`SYNC-028`). A signal raises a notice on another iPhone, so
 * it is owed only for a pause the person started or ended here, in this process, once the change is authored for the
 * workspace, and only while it is still true and at most [FRESH_MILLIS] old. A start and its own end before either
 * was signalled owe nothing. The caller holds the session owner's lock.
 */
internal class PauseSignalTracker {
    private var pending: Pending? = null

    fun onLocalStart(
        sessionId: SessionId,
        atEpochMillis: Long,
    ) {
        pending = Pending(PauseSignal.STARTED, sessionId, atEpochMillis)
    }

    fun onLocalEnd(
        sessionId: SessionId,
        atEpochMillis: Long,
    ) {
        val unsignalledStart = pending?.takeIf { it.signal == PauseSignal.STARTED && it.sessionId == sessionId }
        pending = if (unsignalledStart != null) null else Pending(PauseSignal.ENDED, sessionId, atEpochMillis)
    }

    /** The change reached the replica, so the pass that completes next publishes it. */
    fun onAuthored(
        signal: PauseSignal,
        sessionId: SessionId,
    ) {
        val current = pending ?: return
        if (current.signal == signal && current.sessionId == sessionId) {
            pending = current.copy(authored = true)
        }
    }

    /** After a completed pass: the signal to write now, if any. A stale or no longer true one is dropped. */
    fun take(
        nowEpochMillis: Long,
        status: LocalSessionStatus?,
    ): PauseSignal? {
        val current = pending ?: return null
        if (nowEpochMillis - current.atEpochMillis > FRESH_MILLIS) {
            pending = null
            return null
        }
        if (!current.authored) {
            return null
        }
        pending = null
        val running = (status as? LocalSessionStatus.Active)?.record?.sessionId == current.sessionId
        val stillTrue = if (current.signal == PauseSignal.STARTED) running else !running
        return current.signal.takeIf { stillTrue }
    }

    private data class Pending(
        val signal: PauseSignal,
        val sessionId: SessionId,
        val atEpochMillis: Long,
        val authored: Boolean = false,
    )

    companion object {
        const val FRESH_MILLIS = 120_000L
    }
}
