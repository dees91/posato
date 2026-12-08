package app.posato.feature.sync.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.posato.feature.sync.bootstrap.AppleSync
import app.posato.feature.sync.bootstrap.SyncStatus
import app.posato.feature.sync.bootstrap.syncNowAndWait
import app.posato.feature.sync.folder.AppleOnlySync
import app.posato.feature.sync.folder.FOLDER_PICK_FAILED
import app.posato.feature.sync.folder.FolderChoiceResult
import app.posato.feature.sync.folder.FolderSyncControls
import app.posato.feature.sync.folder.PairingLinks
import app.posato.feature.sync.folder.PairingOffer
import app.posato.feature.sync.folder.PairingOfferResult
import app.posato.feature.sync.folder.pairingLink
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** What a press in the sync section is doing while it runs, so its button and the section can say so. */
internal enum class SyncActivity {
    /** **Sync now** on a linked workspace, until the exchange it asked for ends. */
    SYNCING,

    /** The first link with iCloud, or creating a folder workspace, until the bootstrap returns. */
    CONNECTING,

    /** **Add a device**, until the pairing code is written to the folder. */
    CREATING_CODE,
}

/** The result of the latest press that the section confirms or explains once it ends, until the next press. */
internal enum class SyncNotice {
    /** **Sync now** completed on this device. */
    SYNCED,

    /** **Remove workspace** removed it from this device. */
    REMOVED,

    /** **Remove workspace** did not finish, so the workspace is still linked. */
    REMOVAL_FAILED,

    /** The folder picker could not open or could not give Posato access to the chosen folder. */
    PICKER_FAILED,
}

@Stable
internal class SyncBootstrapUiState(
    private val sync: AppleSync,
    private val scope: CoroutineScope,
    val folderControls: FolderSyncControls = AppleOnlySync,
    /** A time of the last sync as the device writes times: the clock time today, the date and time before. */
    val formatLastSync: (Long) -> String,
) {
    val syncState = sync.state
    val folder = folderControls.folder

    /** A code from a join link the system opened Posato with, until it is used. */
    val linkCode = PairingLinks.code

    var offer by mutableStateOf<PairingOffer?>(null)
        private set
    var offerFailed by mutableStateOf(false)
        private set
    var linkCopied by mutableStateOf(false)
        private set

    /** The share sheet or clipboard did not take the link, so the code must be read out or typed instead. */
    var linkShareFailed by mutableStateOf(false)
        private set
    val joining = FolderJoinState(folderControls)

    var folderRefused by mutableStateOf(false)
        private set

    /** The folder picked to open a stored one again was a different folder. */
    var anotherFolderPicked by mutableStateOf(false)
        private set
    val folderLost = folderControls.folderLost
    var running by mutableStateOf(false)
        private set

    /** What the running press does; null while none runs, or while a join key is checked ([checking]). */
    var activity by mutableStateOf<SyncActivity?>(null)
        private set
    var notice by mutableStateOf<SyncNotice?>(null)
        private set

    var checking by mutableStateOf(false)
        private set
    var completedChecks by mutableLongStateOf(0)
        private set

    fun sync() {
        if (running || syncState.value.checkingJoin) return
        running = true
        notice = null
        checking = syncState.value.joinPending
        val linked = syncState.value.linked
        activity = when {
            checking -> null
            linked -> SyncActivity.SYNCING
            else -> SyncActivity.CONNECTING
        }
        scope.launch {
            try {
                if (linked) {
                    // A press waits for its exchange, so a fast one is still seen running and then confirmed.
                    if (sync.syncNowAndWait() == SyncStatus.COMPLETED) notice = SyncNotice.SYNCED
                } else {
                    sync.syncWithIcloud()
                }
                if (checking) completedChecks += 1
                // A folder may now hold a workspace (created here, or a removed copy refused) that the steps read from.
                if (!syncState.value.linked && folder.value != null) readFolder()
            } finally {
                activity = null
                checking = false
                running = false
            }
        }
    }

    fun removeWorkspace() {
        if (running) return
        running = true
        notice = null
        scope.launch {
            try {
                if (offer != null) closeCode()
                sync.removeWorkspace()
                notice = if (syncState.value.linked) SyncNotice.REMOVAL_FAILED else SyncNotice.REMOVED
            } finally {
                running = false
            }
        }
    }

    /** A folder may be chosen only while nothing is linked, so a workspace never changes transport under it. */
    fun chooseFolder(path: String) {
        if (running || syncState.value.linked) return
        folderRefused = folderControls.choose(path) != FolderChoiceResult.CHOSEN
        if (folderRefused) return
        joining.forgetFolder()
        scope.launch {
            sync.discardCandidate()
            readFolder()
        }
    }

    /**
     * A folder from the system picker. While a linked workspace's folder cannot be opened, the pick must be that same
     * folder, and once it opens the workspace syncs at once; without a workspace any folder may replace it.
     */
    fun browseFolder() {
        if (running) return
        scope.launch {
            val picked = folderControls.browse()
            notice = SyncNotice.PICKER_FAILED.takeIf { picked == FOLDER_PICK_FAILED }
            if (picked == null || picked == FOLDER_PICK_FAILED) return@launch
            if (!folderLost.value || !syncState.value.linked) {
                chooseFolder(picked)
                return@launch
            }
            val result = folderControls.chooseAgain(picked)
            anotherFolderPicked = result == FolderChoiceResult.ANOTHER_FOLDER
            folderRefused = result == FolderChoiceResult.NOT_A_FOLDER
            if (result == FolderChoiceResult.CHOSEN) sync()
        }
    }

    fun clearFolder() {
        if (running || syncState.value.linked) return
        folderControls.clear()
        joining.forgetFolder()
        folderRefused = false
        scope.launch { sync.discardCandidate() }
    }

    fun showCode() {
        if (running) return
        running = true
        notice = null
        activity = SyncActivity.CREATING_CODE
        scope.launch {
            try {
                val result = folderControls.offer()
                offer = (result as? PairingOfferResult.Offered)?.offer
                offerFailed = offer == null
            } finally {
                activity = null
                running = false
            }
        }
    }

    /** Passes the shown code on as a link: the share sheet on a phone, the clipboard on a computer. */
    fun shareLink() {
        val code = offer?.code ?: return
        linkShareFailed = false
        scope.launch {
            val sharing = folderControls.linkSharing
            val shared = sharing.share(pairingLink(code))
            linkCopied = shared && !sharing.usesShareSheet
            linkShareFailed = !shared
        }
    }

    fun closeCode() {
        offer = null
        offerFailed = false
        linkCopied = false
        linkShareFailed = false
        scope.launch { folderControls.dismissOffer() }
    }

    /** Joins with a pending code once both steps are done, then links this device with the received key. */
    suspend fun join(code: PendingCode) {
        joining.join(code, linkWithStoredKey)
    }

    /** Reads the chosen folder; one whose key this device already holds while nothing is linked links at once. */
    suspend fun readFolder() {
        joining.readFolder(syncState.value.linked, sync.removedWorkspaces::contains, linkWithStoredKey)
    }

    /** Links with the key a join stored; shown as a check, like a press of Sync. */
    private val linkWithStoredKey: suspend () -> Unit = {
        running = true
        checking = true
        try {
            sync.syncWithIcloud(waitForRunning = true)
            completedChecks += 1
        } finally {
            checking = false
            running = false
        }
    }

    fun onForeground() {
        scope.launch { sync.onForeground() }
    }
}

@Composable
internal fun rememberSyncBootstrapUiState(
    sync: AppleSync,
    folderControls: FolderSyncControls = AppleOnlySync,
    formatLastSync: (Long) -> String,
): SyncBootstrapUiState {
    val scope = rememberCoroutineScope()
    val state = remember(sync, folderControls) { SyncBootstrapUiState(sync, scope, folderControls, formatLastSync) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME, onEvent = state::onForeground)
    // While Posato is in the front, it checks the workspace every few seconds, so another device's change arrives.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(sync, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { sync.live.stay() }
    }
    return state
}
