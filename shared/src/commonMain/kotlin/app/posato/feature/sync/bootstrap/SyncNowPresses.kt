package app.posato.feature.sync.bootstrap

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update

/**
 * Presses of **Sync now** that wait for an exchange. A press registers before it asks for a pass, and a pass takes the
 * presses registered before it starts, so each press is answered by a pass that began after it.
 */
internal class SyncNowPresses(
    private val requestPass: () -> Unit,
) {
    private val waiting = MutableStateFlow<List<CompletableDeferred<SyncStatus>>>(emptyList())

    /** Asks for a pass and returns its outcome once it ends. */
    suspend fun await(): SyncStatus {
        val done = CompletableDeferred<SyncStatus>()
        waiting.update { it + done }
        requestPass()
        try {
            return done.await()
        } finally {
            waiting.update { it - done }
        }
    }

    /** The presses a starting pass answers. */
    fun take(): Answering {
        return Answering(waiting.getAndUpdate { emptyList() })
    }

    /** Ends every waiting press when the sync closes, so none waits for a pass that never comes. */
    fun cancel() {
        waiting.getAndUpdate { emptyList() }.forEach { it.cancel() }
    }

    class Answering(
        private val presses: List<CompletableDeferred<SyncStatus>>,
    ) {
        /** No press waits for this pass. */
        val isEmpty: Boolean
            get() = presses.isEmpty()

        fun answer(outcome: SyncStatus) {
            presses.forEach { it.complete(outcome) }
        }
    }
}

/**
 * **Sync now** pressed by a person: asks for a pass like [AppleSync.syncNow] and returns its outcome once it ends, so
 * the section shows the press running for as long as the exchange does. Background triggers keep using syncNow.
 */
internal suspend fun AppleSync.syncNowAndWait(): SyncStatus {
    return presses.await()
}
