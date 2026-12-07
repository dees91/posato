package app.posato.feature.sync.bootstrap

import app.posato.feature.sync.data.EncryptedBundleCodec
import app.posato.feature.sync.data.InspectBundleHeaderResult
import app.posato.feature.sync.data.OpaqueTransportProgress
import app.posato.feature.sync.data.SyncCryptoProvider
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
                    restarted = true
                    cursor = checkNotNull(MailboxCursor.fromBytes(byteArrayOf()))
                }

                ChangeFetchResult.ZoneMissing, ChangeFetchResult.IntegrityFailure -> {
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
