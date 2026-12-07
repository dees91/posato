package app.posato.feature.sync.bootstrap

import app.posato.feature.sync.data.EncryptedBundleCodec
import app.posato.feature.sync.data.InspectBundleHeaderResult
import app.posato.feature.sync.data.OpaqueTransportProgress
import app.posato.feature.sync.data.SyncCryptoProvider
import app.posato.feature.sync.data.isCheckpointChunk
import app.posato.feature.sync.domain.CheckpointMergeResult
import app.posato.feature.sync.domain.SyncIdentifier
import app.posato.feature.sync.mailbox.RecordLookupResult
import app.posato.feature.sync.domain.EncryptedBundle
import app.posato.feature.sync.domain.RemotePageResult
import app.posato.feature.sync.domain.SyncWriter
import app.posato.feature.sync.domain.commitTransportProgress
import app.posato.feature.sync.mailbox.BundleSaveResult
import app.posato.feature.sync.mailbox.ChangeFetchResult
import app.posato.feature.sync.mailbox.ChangePage
import app.posato.feature.sync.mailbox.MAILBOX_PAGE_BUNDLES
import app.posato.feature.sync.mailbox.MailboxCursor
import app.posato.feature.sync.mailbox.MailboxPort

private sealed interface CheckpointJoin {
    data object Merged : CheckpointJoin

    data object None : CheckpointJoin

    data class Stop(
        val status: SyncStatus,
    ) : CheckpointJoin
}

internal class AppleMailboxExchange(
    private val mailbox: MailboxPort,
    crypto: SyncCryptoProvider,
    /** Names the cause of a retryable result just before it is returned. */
    private val onRetryable: (SyncFailureCause) -> Unit = {},
) {
    private val codec = EncryptedBundleCodec(crypto)

    suspend fun publishPending(
        workspace: EstablishedWorkspace,
        writer: SyncWriter,
    ): SyncStatus? {
        for (bundle in writer.pendingBundles) {
            val header = codec.inspectHeader(bundle) as? InspectBundleHeaderResult.Success ?: return SyncStatus.ACTION_REQUIRED
            when (mailbox.saveBundle(workspace.binding, header.header.bundleId.value.copyBytes(), bundle.copyBytes())) {
                BundleSaveResult.Saved, BundleSaveResult.Identical -> {
                    if (!writer.acknowledgePublication(bundle)) return SyncStatus.ACTION_REQUIRED
                }

                BundleSaveResult.Conflict, BundleSaveResult.IntegrityFailure -> {
                    return SyncStatus.ACTION_REQUIRED
                }

                BundleSaveResult.AccountChanged -> {
                    onRetryable(SyncFailureCause.ACCOUNT)
                    return SyncStatus.RETRYABLE
                }

                BundleSaveResult.Retryable, BundleSaveResult.UnknownOutcome -> {
                    onRetryable(SyncFailureCause.CONNECTION)
                    return SyncStatus.RETRYABLE
                }
            }
        }
        return null
    }

    suspend fun consume(
        workspace: EstablishedWorkspace,
        writer: SyncWriter,
        acceptedProgress: suspend () -> Unit = {},
    ): SyncStatus {
        if (writer.transportProgress == null) {
            (joinFromCheckpoint(workspace, writer) as? CheckpointJoin.Stop)?.let { stop -> return stop.status }
        }
        var cursor = MailboxCursor.fromBytes(writer.transportProgress?.copyBytes() ?: byteArrayOf()) ?: return SyncStatus.ACTION_REQUIRED
        var restarted = false
        var outcome: SyncStatus? = null
        while (outcome == null) {
            when (val fetched = mailbox.fetchChanges(workspace.binding, cursor)) {
                is ChangeFetchResult.Page -> {
                    val page = fetched.page
                    outcome = consumePage(page, workspace, cursor, writer)
                    acceptedProgress()
                    cursor = page.nextCursor
                }

                ChangeFetchResult.TokenExpired -> {
                    if (restarted || cursor.isFirstPage()) {
                        onRetryable(SyncFailureCause.CONNECTION)
                        outcome = SyncStatus.RETRYABLE
                    }
                    // A checkpoint's own token goes straight to the walk; any other expired token tries the newest checkpoint (D5).
                    val joined = if (outcome == null && !writer.usesCheckpointToken) joinFromCheckpoint(workspace, writer) else CheckpointJoin.None
                    restarted = true
                    cursor = checkNotNull(MailboxCursor.fromBytes(if (joined == CheckpointJoin.Merged) checkNotNull(writer.transportProgress).copyBytes() else byteArrayOf()))
                    if (joined is CheckpointJoin.Stop) outcome = joined.status
                }

                ChangeFetchResult.IntegrityFailure -> {
                    if (!restarted && writer.usesCheckpointToken) {
                        restarted = true
                        cursor = checkNotNull(MailboxCursor.fromBytes(byteArrayOf()))
                    } else {
                        outcome = SyncStatus.ACTION_REQUIRED
                    }
                }

                ChangeFetchResult.ZoneMissing -> {
                    outcome = SyncStatus.ACTION_REQUIRED
                }

                ChangeFetchResult.AccountChanged -> {
                    onRetryable(SyncFailureCause.ACCOUNT)
                    outcome = SyncStatus.RETRYABLE
                }

                ChangeFetchResult.Retryable, ChangeFetchResult.UnknownOutcome -> {
                    onRetryable(SyncFailureCause.CONNECTION)
                    outcome = SyncStatus.RETRYABLE
                }
            }
        }
        return outcome
    }

    /**
     * Looks up the newest checkpoint head from tomorrow back 730 days, passes over each that fails a check for the
     * next older one, and merges the first usable one (ADR 0007 amendment, phase 2a).
     */
    private suspend fun joinFromCheckpoint(
        workspace: EstablishedWorkspace,
        writer: SyncWriter,
    ): CheckpointJoin {
        var names = writer.checkpointHeadNames()
        while (names.isNotEmpty()) {
            val found = when (val result = mailbox.fetchFirstRecord(workspace.binding, names.map(SyncIdentifier::copyBytes))) {
                is RecordLookupResult.Found -> result
                RecordLookupResult.NotFound, RecordLookupResult.Unsupported -> return CheckpointJoin.None
                else -> return CheckpointJoin.Stop(lookupStop(result))
            }
            val position = names.indexOfFirst { name -> name.copyBytes().contentEquals(found.copyIdentifier()) }
            if (position < 0) return CheckpointJoin.Stop(SyncStatus.ACTION_REQUIRED)
            names = names.drop(position + 1)
            when (val joined = mergeHead(workspace, writer, found.copyPayload())) {
                CheckpointJoin.None -> continue
                else -> return joined
            }
        }
        return CheckpointJoin.None
    }

    /** Merges the checkpoint of one head; [CheckpointJoin.None] passes over it. */
    private suspend fun mergeHead(
        workspace: EstablishedWorkspace,
        writer: SyncWriter,
        headPayload: ByteArray,
    ): CheckpointJoin {
        val head = writer.readCheckpointHead(headPayload) ?: return CheckpointJoin.None
        val chunks = mutableListOf(headPayload)
        for (name in head.chunkNames) {
            when (val result = mailbox.fetchFirstRecord(workspace.binding, listOf(name.copyBytes()))) {
                is RecordLookupResult.Found -> chunks += result.copyPayload()
                RecordLookupResult.NotFound, RecordLookupResult.Unsupported -> return CheckpointJoin.None
                else -> return CheckpointJoin.Stop(lookupStop(result))
            }
        }
        val opened = writer.openCheckpoint(head, chunks) ?: return CheckpointJoin.None
        return when {
            writer.mergeCheckpoint(opened) == CheckpointMergeResult.Merged -> CheckpointJoin.Merged
            writer.isActive -> CheckpointJoin.None
            else -> CheckpointJoin.Stop(SyncStatus.ACTION_REQUIRED)
        }
    }

    private fun lookupStop(result: RecordLookupResult): SyncStatus {
        return when (result) {
            RecordLookupResult.AccountChanged -> {
                onRetryable(SyncFailureCause.ACCOUNT)
                SyncStatus.RETRYABLE
            }

            RecordLookupResult.ZoneMissing -> {
                SyncStatus.ACTION_REQUIRED
            }

            else -> {
                onRetryable(SyncFailureCause.CONNECTION)
                SyncStatus.RETRYABLE
            }
        }
    }

    private suspend fun consumePage(
        page: ChangePage,
        workspace: EstablishedWorkspace,
        cursor: MailboxCursor,
        writer: SyncWriter
    ): SyncStatus? {
        return when {
            page.moreChanges && page.nextCursor == cursor -> SyncStatus.ACTION_REQUIRED
            !acceptPage(page, workspace, writer) -> SyncStatus.ACTION_REQUIRED
            !page.moreChanges -> SyncStatus.COMPLETED
            else -> null
        }
    }

    /**
     * Applies a page all or nothing: its token covers every bundle in it, so it is committed only together with all
     * of them. A bundle of another workspace context is skipped without committing anything on its own.
     */
    private suspend fun acceptPage(
        page: ChangePage,
        workspace: EstablishedWorkspace,
        writer: SyncWriter
    ): Boolean {
        val progress = OpaqueTransportProgress.fromBytes(page.nextCursor.copyBytes()) ?: return false
        if (page.bundles.size > MAILBOX_PAGE_BUNDLES) return false
        val accepted = ArrayList<ByteArray>(page.bundles.size)
        for (mailboxBundle in page.bundles) {
            val bytes = mailboxBundle.copyPayload()
            if (isCheckpointChunk(bytes)) continue
            val bundle = EncryptedBundle.fromBytes(bytes) ?: return false
            val header = codec.inspectHeader(bundle) as? InspectBundleHeaderResult.Success ?: return false
            if (header.header.context != workspace.context) continue
            if (!header.header.bundleId.value.copyBytes().contentEquals(mailboxBundle.copyIdentifier())) return false
            accepted += bytes
        }
        if (accepted.isEmpty()) return writer.commitTransportProgress(progress)
        return writer.acceptRemotePage(accepted, progress) is RemotePageResult.Accepted
    }
}
