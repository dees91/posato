package app.posato.feature.sync.bootstrap

import app.posato.feature.sync.data.EncryptedBundleCodec
import app.posato.feature.sync.data.InspectBundleHeaderResult
import app.posato.feature.sync.data.OpaqueTransportProgress
import app.posato.feature.sync.data.SyncCryptoProvider
import app.posato.feature.sync.data.isCheckpointChunk
import app.posato.feature.sync.domain.CheckpointMergeResult
import app.posato.feature.sync.domain.EncryptedBundle
import app.posato.feature.sync.domain.RemotePageResult
import app.posato.feature.sync.domain.SyncIdentifier
import app.posato.feature.sync.domain.SyncWriter
import app.posato.feature.sync.domain.commitTransportProgress
import app.posato.feature.sync.mailbox.BundleSaveResult
import app.posato.feature.sync.mailbox.ChangeFetchResult
import app.posato.feature.sync.mailbox.ChangePage
import app.posato.feature.sync.mailbox.MAILBOX_PAGE_BUNDLES
import app.posato.feature.sync.mailbox.MailboxBundle
import app.posato.feature.sync.mailbox.MailboxCursor
import app.posato.feature.sync.mailbox.MailboxPort
import app.posato.feature.sync.mailbox.RecordLookupResult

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
    private val checkpointJoin = AppleCheckpointJoin(mailbox, onRetryable)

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

    /**
     * The cheap timed check of a live device (SYNC-027): one change fetch from the stored position. True only when it
     * shows nothing new and nothing waits to be sent; any other answer, a failure included, leaves the full pass to
     * decide, so the `SYNC-020` retry rules stay with it. A moved position with no changes is kept locally.
     */
    suspend fun unchangedSince(
        workspace: EstablishedWorkspace,
        writer: SyncWriter,
    ): Boolean {
        if (writer.pendingBundles.isNotEmpty()) return false
        val stored = writer.transportProgress ?: return false
        val cursor = MailboxCursor.fromBytes(stored.copyBytes()) ?: return false
        val page = (mailbox.fetchChanges(workspace.binding, cursor) as? ChangeFetchResult.Page)?.page ?: return false
        if (page.bundles.isNotEmpty() || page.moreChanges) return false
        if (page.nextCursor == cursor) return true
        val moved = OpaqueTransportProgress.fromBytes(page.nextCursor.copyBytes()) ?: return false
        return writer.commitTransportProgress(moved)
    }

    suspend fun consume(
        workspace: EstablishedWorkspace,
        writer: SyncWriter,
        acceptedProgress: suspend () -> Unit = {},
    ): SyncStatus {
        if (writer.transportProgress == null) {
            (checkpointJoin.join(workspace, writer) as? CheckpointJoin.Stop)?.let { stop -> return stop.status }
        }
        val start = MailboxCursor.fromBytes(writer.transportProgress?.copyBytes() ?: byteArrayOf()) ?: return SyncStatus.ACTION_REQUIRED
        val walk = ChangeWalk(start)
        while (walk.outcome == null) {
            when (val fetched = mailbox.fetchChanges(workspace.binding, walk.cursor)) {
                is ChangeFetchResult.Page -> {
                    val page = fetched.page
                    walk.outcome = consumePage(page, workspace, walk.cursor, writer)
                    acceptedProgress()
                    walk.cursor = page.nextCursor
                }

                ChangeFetchResult.TokenExpired -> {
                    tokenExpired(walk, workspace, writer)
                }

                ChangeFetchResult.IntegrityFailure -> {
                    integrityFailure(walk, writer)
                }

                ChangeFetchResult.ZoneMissing -> {
                    walk.outcome = SyncStatus.ACTION_REQUIRED
                }

                ChangeFetchResult.AccountChanged -> {
                    onRetryable(SyncFailureCause.ACCOUNT)
                    walk.outcome = SyncStatus.RETRYABLE
                }

                ChangeFetchResult.Retryable, ChangeFetchResult.UnknownOutcome -> {
                    onRetryable(SyncFailureCause.CONNECTION)
                    walk.outcome = SyncStatus.RETRYABLE
                }
            }
        }
        return checkNotNull(walk.outcome)
    }

    private suspend fun tokenExpired(
        walk: ChangeWalk,
        workspace: EstablishedWorkspace,
        writer: SyncWriter,
    ) {
        if (walk.restarted || walk.cursor.isFirstPage()) {
            onRetryable(SyncFailureCause.CONNECTION)
            walk.outcome = SyncStatus.RETRYABLE
        }
        // A checkpoint's own token goes straight to the walk; any other expired token tries the newest checkpoint (D5).
        val joined = if (walk.outcome == null && !writer.checkpoints.usesCheckpointToken) {
            checkpointJoin.join(workspace, writer)
        } else {
            CheckpointJoin.None
        }
        walk.restarted = true
        val restart = if (joined == CheckpointJoin.Merged) checkNotNull(writer.transportProgress).copyBytes() else byteArrayOf()
        walk.cursor = checkNotNull(MailboxCursor.fromBytes(restart))
        if (joined is CheckpointJoin.Stop) walk.outcome = joined.status
    }

    private fun integrityFailure(
        walk: ChangeWalk,
        writer: SyncWriter,
    ) {
        if (!walk.restarted && writer.checkpoints.usesCheckpointToken) {
            walk.restarted = true
            walk.cursor = checkNotNull(MailboxCursor.fromBytes(byteArrayOf()))
        } else {
            walk.outcome = SyncStatus.ACTION_REQUIRED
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
            when (classifyPageBundle(mailboxBundle, bytes, workspace)) {
                PageBundle.ACCEPT -> accepted += bytes
                PageBundle.SKIP -> Unit
                PageBundle.REJECT -> return false
            }
        }
        if (accepted.isEmpty()) return writer.commitTransportProgress(progress)
        return writer.acceptRemotePage(accepted, progress) is RemotePageResult.Accepted
    }

    /** Checkpoint chunks and bundles of another workspace context are skipped; an unreadable or misnamed bundle fails the page. */
    private fun classifyPageBundle(
        mailboxBundle: MailboxBundle,
        bytes: ByteArray,
        workspace: EstablishedWorkspace,
    ): PageBundle {
        if (isCheckpointChunk(bytes)) return PageBundle.SKIP
        val bundle = EncryptedBundle.fromBytes(bytes) ?: return PageBundle.REJECT
        val header = codec.inspectHeader(bundle) as? InspectBundleHeaderResult.Success ?: return PageBundle.REJECT
        return when {
            header.header.context != workspace.context -> PageBundle.SKIP
            !header.header.bundleId.value.copyBytes().contentEquals(mailboxBundle.copyIdentifier()) -> PageBundle.REJECT
            else -> PageBundle.ACCEPT
        }
    }
}

/** The position of one change walk: its cursor, whether it restarted from the first page, and its outcome once known. */
private class ChangeWalk(
    var cursor: MailboxCursor,
) {
    var restarted = false
    var outcome: SyncStatus? = null
}

private enum class PageBundle {
    ACCEPT,
    SKIP,
    REJECT,
}

/** The checkpoint join of a change walk (ADR 0007 amendment, phase 2a). */
private class AppleCheckpointJoin(
    private val mailbox: MailboxPort,
    private val onRetryable: (SyncFailureCause) -> Unit,
) {
    /**
     * Looks up the newest checkpoint head from tomorrow back 730 days, passes over each that fails a check for the
     * next older one, and merges the first usable one (ADR 0007 amendment, phase 2a).
     */
    suspend fun join(
        workspace: EstablishedWorkspace,
        writer: SyncWriter,
    ): CheckpointJoin {
        var step: HeadStep = HeadStep.Next(writer.checkpoints.checkpointHeadNames())
        while (step is HeadStep.Next && step.names.isNotEmpty()) {
            step = tryNewestHead(workspace, writer, step.names)
        }
        return (step as? HeadStep.Done)?.join ?: CheckpointJoin.None
    }

    /** Looks up the newest of [names] and merges it; a head that fails a check passes on to the names older than it. */
    private suspend fun tryNewestHead(
        workspace: EstablishedWorkspace,
        writer: SyncWriter,
        names: List<SyncIdentifier>,
    ): HeadStep {
        val found = when (val result = mailbox.fetchFirstRecord(workspace.binding, names.map(SyncIdentifier::copyBytes))) {
            is RecordLookupResult.Found -> result
            else -> return HeadStep.Done(lookupEnd(result))
        }
        val position = names.indexOfFirst { name -> name.copyBytes().contentEquals(found.copyIdentifier()) }
        if (position < 0) return HeadStep.Done(CheckpointJoin.Stop(SyncStatus.ACTION_REQUIRED))
        val joined = mergeHead(workspace, writer, found.copyPayload())
        return if (joined == CheckpointJoin.None) HeadStep.Next(names.drop(position + 1)) else HeadStep.Done(joined)
    }

    /** Merges the checkpoint of one head; [CheckpointJoin.None] passes over it. */
    private suspend fun mergeHead(
        workspace: EstablishedWorkspace,
        writer: SyncWriter,
        headPayload: ByteArray,
    ): CheckpointJoin {
        val head = writer.checkpoints.readCheckpointHead(headPayload) ?: return CheckpointJoin.None
        val chunks = mutableListOf(headPayload)
        val ended = fetchChunks(workspace, head.chunkNames, chunks)
        if (ended != null) return ended
        val opened = writer.checkpoints.openCheckpoint(head, chunks) ?: return CheckpointJoin.None
        return when {
            writer.checkpoints.mergeCheckpoint(opened) == CheckpointMergeResult.Merged -> CheckpointJoin.Merged
            writer.isActive -> CheckpointJoin.None
            else -> CheckpointJoin.Stop(SyncStatus.ACTION_REQUIRED)
        }
    }

    /** Adds the chunk saved under each of [names] to [chunks]; the join that ends the lookup when one is not found. */
    private suspend fun fetchChunks(
        workspace: EstablishedWorkspace,
        names: List<SyncIdentifier>,
        chunks: MutableList<ByteArray>,
    ): CheckpointJoin? {
        for (name in names) {
            when (val result = mailbox.fetchFirstRecord(workspace.binding, listOf(name.copyBytes()))) {
                is RecordLookupResult.Found -> chunks += result.copyPayload()
                else -> return lookupEnd(result)
            }
        }
        return null
    }

    private fun lookupEnd(result: RecordLookupResult): CheckpointJoin {
        return when (result) {
            RecordLookupResult.NotFound, RecordLookupResult.Unsupported -> CheckpointJoin.None
            else -> CheckpointJoin.Stop(lookupStop(result))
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
}

private sealed interface HeadStep {
    data class Next(
        val names: List<SyncIdentifier>,
    ) : HeadStep

    data class Done(
        val join: CheckpointJoin,
    ) : HeadStep
}
