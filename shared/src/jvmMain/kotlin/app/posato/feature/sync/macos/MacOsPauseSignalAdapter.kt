package app.posato.feature.sync.macos

import app.posato.feature.sync.bootstrap.AccountBinding
import app.posato.feature.sync.mailbox.PauseSignal
import app.posato.feature.sync.mailbox.PauseSignalPort
import kotlinx.coroutines.CancellationException

/**
 * Writes and clears the pause signal through the companion (`SYNC-028`), which holds the iCloud entitlement and checks
 * the account binding before and after. The Mac only writes: it never subscribes, so it never shows these notices.
 */
internal class MacOsPauseSignalAdapter(
    private val transport: SyncCompanionTransport,
    private val deadlineMilliseconds: Int = SIGNAL_DEADLINE_MILLISECONDS,
) : PauseSignalPort {
    override suspend fun signal(
        expectedBinding: AccountBinding,
        signal: PauseSignal,
    ): Boolean {
        val action = when (signal) {
            PauseSignal.STARTED -> MacOsSyncCompanionProtocol.SIGNAL_STARTED
            PauseSignal.ENDED -> MacOsSyncCompanionProtocol.SIGNAL_ENDED
        }
        return send(expectedBinding, action)
    }

    override suspend fun clear(expectedBinding: AccountBinding) {
        send(expectedBinding, MacOsSyncCompanionProtocol.SIGNAL_CLEAR)
    }

    private suspend fun send(
        expectedBinding: AccountBinding,
        action: Byte,
    ): Boolean {
        val binding = expectedBinding.copyBytes()
        val payload = MacOsSyncCompanionProtocol.signalPayload(binding, action)
        binding.fill(0)
        val message = SyncCompanionMessage(
            operation = SyncCompanionOperation.PauseSignal,
            requestIdentifier = transport.newRequestIdentifier(),
            deadlineMilliseconds = deadlineMilliseconds,
            capabilities = MacOsSyncCompanionProtocol.CLOUDKIT_CAPABILITY,
            outcome = null,
            payload = payload,
        )
        return try {
            val response = transport.transact(message)
            response is CompanionExchange.Message && response.message.outcome == SyncCompanionOutcome.Created
        } catch (error: CancellationException) {
            throw error
        } catch (_: IllegalArgumentException) {
            false
        } catch (_: IllegalStateException) {
            false
        } finally {
            payload.fill(0)
        }
    }

    private companion object {
        /** Shorter than an exchange's: a signal is best effort and the pass waits for it. */
        const val SIGNAL_DEADLINE_MILLISECONDS = 15_000
    }
}
