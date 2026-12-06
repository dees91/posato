package app.posato.feature.sync.ui

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import app.posato.core.designsystem.PosatoActivityIndicator
import app.posato.core.designsystem.PosatoCaption
import app.posato.core.designsystem.PosatoNotice
import app.posato.core.designsystem.PosatoTone
import app.posato.feature.sync.bootstrap.AppleSyncState
import app.posato.feature.sync.bootstrap.SyncStatus
import app.posato.generated.resources.Res
import app.posato.generated.resources.session_icloud_running
import app.posato.generated.resources.sync_finished_now
import app.posato.generated.resources.sync_folder_creating
import app.posato.generated.resources.sync_folder_creating_code
import app.posato.generated.resources.sync_icloud_connecting
import app.posato.generated.resources.sync_now_running
import app.posato.generated.resources.sync_removal_failed
import app.posato.generated.resources.sync_removed
import app.posato.generated.resources.sync_removing_note
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The removal's progress: its sentence comes from the caller's caption; the indicator, and the note where it resumes. */
@Composable
internal fun WorkspaceRemovalProgress(removal: WorkspaceRemovalView) {
    if (!removal.running) return
    PosatoActivityIndicator()
    if (removal.resumes) PosatoCaption(stringResource(Res.string.sync_removing_note))
}

/** The confirmation that **Remove workspace** removed the workspace from this device, until the next press. */
@Composable
internal fun WorkspaceRemovedNotice(
    state: SyncBootstrapUiState,
    snapshot: AppleSyncState,
) {
    if (state.notice != SyncNotice.REMOVED || snapshot.linked) return
    PosatoNotice(tone = PosatoTone.Positive, announceChanges = true) { Text(stringResource(Res.string.sync_removed)) }
}

/** The sentence for a linked workspace after a press: a removal that did not finish, or a sync confirmed just now. */
internal fun SyncBootstrapUiState.pressMessage(snapshot: AppleSyncState): StringResource? {
    return when {
        !snapshot.linked -> null
        notice == SyncNotice.REMOVAL_FAILED -> Res.string.sync_removal_failed
        notice == SyncNotice.SYNCED && snapshot.status == SyncStatus.COMPLETED -> Res.string.sync_finished_now
        else -> null
    }
}

/** **Sync now** reads "Syncing…" until the exchange it asked for ends; the other labels stay while busy. */
internal fun SyncBootstrapUiState.syncLabel(idle: StringResource): StringResource {
    return if (activity == SyncActivity.SYNCING) Res.string.sync_now_running else idle
}

/** The collapsed row's line while a press runs. */
internal fun SyncBootstrapUiState.activitySummary(folderMode: Boolean): StringResource {
    return when (activity) {
        SyncActivity.CONNECTING -> if (folderMode) Res.string.sync_folder_creating else Res.string.sync_icloud_connecting
        SyncActivity.CREATING_CODE -> Res.string.sync_folder_creating_code
        SyncActivity.SYNCING, null -> Res.string.session_icloud_running
    }
}
