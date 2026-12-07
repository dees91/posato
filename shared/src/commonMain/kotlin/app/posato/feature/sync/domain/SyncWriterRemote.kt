package app.posato.feature.sync.domain

import app.posato.feature.sync.data.OpaqueTransportProgress

/** Commits [progress] alone, as an empty page; false when the writer is closed or froze. */
internal suspend fun SyncWriter.commitTransportProgress(progress: OpaqueTransportProgress): Boolean {
    return acceptRemotePage(emptyList(), progress) is RemotePageResult.Accepted
}
