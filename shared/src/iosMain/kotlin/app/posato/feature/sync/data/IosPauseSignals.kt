package app.posato.feature.sync.data

import app.posato.feature.sync.bootstrap.AccountBinding
import app.posato.feature.sync.mailbox.PauseAlertPort
import app.posato.feature.sync.mailbox.PauseSignal
import app.posato.feature.sync.mailbox.PauseSignalPort
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import platform.Foundation.NSData
import platform.Foundation.create

/**
 * The pause signal on iOS (`SYNC-028`), implemented by the app in Swift next to [IosCloudKitMailboxProvider]. Every
 * call blocks while it waits for CloudKit and checks the account binding before and after.
 */
interface IosPauseSignalProvider {
    /** Saves the signal of a pause started ([started]) or ended early; true once CloudKit accepted it. */
    fun saveSignal(
        binding: NSData,
        started: Boolean,
    ): Boolean

    /** Deletes the signal zones and their subscriptions after Remove workspace. */
    fun clearSignals(binding: NSData): Boolean

    /** Saves the subscriptions that turn another device's signal into a notice and lets this iPhone receive them. */
    fun startAlerts(binding: NSData): Boolean

    /** Stops this iPhone receiving the notices, until [startAlerts]. */
    fun stopAlerts()
}

/** The signal and the notices through the app's own provider, off the caller's thread; without one, nothing. */
internal class IosPauseSignals(
    private val provider: IosPauseSignalProvider?,
) : PauseSignalPort,
    PauseAlertPort {
    override suspend fun signal(
        expectedBinding: AccountBinding,
        signal: PauseSignal,
    ): Boolean {
        val target = provider ?: return false
        return withBinding(expectedBinding) { binding -> target.saveSignal(binding, signal == PauseSignal.STARTED) }
    }

    override suspend fun clear(expectedBinding: AccountBinding) {
        val target = provider ?: return
        withBinding(expectedBinding) { binding -> target.clearSignals(binding) }
    }

    override suspend fun linked(expectedBinding: AccountBinding): Boolean {
        val target = provider ?: return false
        return withBinding(expectedBinding) { binding -> target.startAlerts(binding) }
    }

    override suspend fun unlinked() {
        val target = provider ?: return
        withContext(Dispatchers.IO) { target.stopAlerts() }
    }

    private suspend fun withBinding(
        expectedBinding: AccountBinding,
        call: (NSData) -> Boolean,
    ): Boolean {
        val bytes = expectedBinding.copyBytes()
        return try {
            withContext(Dispatchers.IO) { call(bytes.toNSData()) }
        } finally {
            bytes.fill(0)
        }
    }
}

@OptIn(BetaInteropApi::class)
private fun ByteArray.toNSData(): NSData {
    return usePinned { pinned ->
        NSData.create(bytes = pinned.addressOf(0), length = size.toULong())
    }
}
