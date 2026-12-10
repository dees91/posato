package app.posato.feature.sync.push

import app.posato.PosatoRuntime
import app.posato.feature.sync.bootstrap.PushOutcome
import app.posato.feature.sync.bootstrap.exchangeForPush
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

private val pushScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

/**
 * The workspace zone's CloudKit subscription fired (`SYNC-028`). Runs one exchange and the session transitions it
 * settled, then calls [completion] exactly once, before iOS's background grant of about 30 s ends.
 */
fun onSyncZoneChanged(
    runtime: PosatoRuntime,
    completion: (SyncPushResult) -> Unit,
) {
    pushScope.launch {
        val outcome = runCatching {
            runtime.runtime.appleSync.exchangeForPush(runtime.runtime.sessionOwner, PUSH_DEADLINE_MILLIS)
        }.getOrDefault(PushOutcome.FAILED)
        completion(
            when (outcome) {
                PushOutcome.NEW_DATA -> SyncPushResult.NewData
                PushOutcome.NO_DATA -> SyncPushResult.NoData
                PushOutcome.FAILED -> SyncPushResult.Failed
            },
        )
    }
}

// iOS grants about 30 s to a woken app; the rest is the margin for the completion handler.
private const val PUSH_DEADLINE_MILLIS = 25_000L
