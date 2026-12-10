package app.posato.feature.sync.mailbox

import app.posato.feature.sync.bootstrap.AccountBinding

/** Which pause change a signal announces (`SYNC-028`). */
internal enum class PauseSignal {
    STARTED,
    ENDED,
}

/**
 * Writes the content-free pause signal of an iCloud workspace (`SYNC-028`, ADR 0007 amendment): one record per kind in
 * the signal zone, outside the workspace zone and its encrypted bundles, whose subscription shows a notice on the
 * account's iPhones. The record says only that a pause started or ended; the change itself travels in the bundles.
 * A folder workspace has no signal.
 */
internal interface PauseSignalPort {
    /**
     * Saves the signal under [expectedBinding], best effort: false when it could not be, which only means no notice.
     * It never changes the pass that called it.
     */
    suspend fun signal(
        expectedBinding: AccountBinding,
        signal: PauseSignal,
    ): Boolean

    /** Deletes the signal zone and the subscriptions on it, after Remove workspace; best effort like [signal]. */
    suspend fun clear(expectedBinding: AccountBinding)

    companion object {
        val None: PauseSignalPort = object : PauseSignalPort {
            override suspend fun signal(
                expectedBinding: AccountBinding,
                signal: PauseSignal,
            ): Boolean = false

            override suspend fun clear(expectedBinding: AccountBinding) = Unit
        }
    }
}

/**
 * The iPhone's side of the signal (`SYNC-028`): after a pass that completed under the account binding it saves the
 * subscriptions that turn a signal into a notice and lets the device receive them; after a pass stopped by an account
 * or key problem, and after a removal, it stops receiving until the next completed pass.
 */
internal interface PauseAlertPort {
    suspend fun linked(expectedBinding: AccountBinding): Boolean

    suspend fun unlinked()

    companion object {
        val None: PauseAlertPort = object : PauseAlertPort {
            override suspend fun linked(expectedBinding: AccountBinding): Boolean = false

            override suspend fun unlinked() = Unit
        }
    }
}
