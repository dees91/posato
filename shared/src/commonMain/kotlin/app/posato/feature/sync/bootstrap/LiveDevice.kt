package app.posato.feature.sync.bootstrap

import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/**
 * Whether this device is in use: an application in the front or a resident desktop process. While any holder runs, a
 * pass that exchanged is followed by a check of the workspace every few seconds, so a change made on another device
 * arrives without a trigger here (`SYNC-027`).
 */
internal class LiveDevice {
    private val count = MutableStateFlow(0)

    val holders: StateFlow<Int>
        get() = count

    /** Keeps the device live until cancelled. */
    suspend fun stay(): Nothing {
        count.update { it + 1 }
        try {
            awaitCancellation()
        } finally {
            count.update { it - 1 }
        }
    }
}
