package app.posato.feature.sync.bootstrap

import app.posato.feature.sync.data.CheckpointChunk
import app.posato.feature.sync.domain.CheckpointSealResult
import app.posato.feature.sync.domain.LocalMutationResult
import app.posato.feature.sync.domain.LocalSyncMutation
import app.posato.feature.sync.mailbox.BundleSaveResult
import app.posato.feature.sync.mailbox.MailboxPort
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** The checkpoint seal of the verification seam, over the writer and the exchange of [AppleSync]. */
internal class AppleCheckpointSeam(
    private val coordinator: BootstrapCoordinator,
    private val writers: AppleSyncWriter,
    private val exchange: AppleMailboxExchange,
    private val mailbox: MailboxPort,
    private val backgroundDispatcher: CoroutineDispatcher,
) {
    /**
     * The checkpoint seal of the verification seam (ADR 0007 amendment, phase 2a), under the synchronization lock
     * of an established workspace: authors one kind 19 when this process has not authored, publishes, consumes to
     * the end, seals at that revision, and saves the chunks, the head last. Returns one outcome word.
     */
    suspend fun sealCheckpointForVerification(): CheckpointSeamOutcome {
        return AppleBootstrap.flight.withLock {
            withContext(backgroundDispatcher) {
                val check = coordinator.checkEstablished()
                val workspace = check.workspace
                val writer = if (check.status == EstablishedStatus.READY) writers.open() else null
                when {
                    workspace == null || writer == null -> {
                        CheckpointSeamOutcome("workspace-not-ready")
                    }

                    !writer.hasAuthored && writer.mutate(LocalSyncMutation.EnablePauseSets) !is LocalMutationResult.Success -> {
                        CheckpointSeamOutcome("author-failed")
                    }

                    exchange.publishPending(workspace, writer) != null -> {
                        CheckpointSeamOutcome("publish-failed")
                    }

                    exchange.consume(workspace, writer) != SyncStatus.COMPLETED -> {
                        CheckpointSeamOutcome("consume-failed")
                    }

                    else -> {
                        saveCheckpoint(workspace, writer.checkpoints.sealCheckpoint(writer.revision))
                    }
                }
            }
        }
    }

    private suspend fun saveCheckpoint(
        workspace: EstablishedWorkspace,
        sealed: CheckpointSealResult,
    ): CheckpointSeamOutcome {
        if (sealed !is CheckpointSealResult.Sealed) return CheckpointSeamOutcome("seal-refused")
        val names = sealed.chunks.dropLast(1).map(CheckpointChunk::name) + sealed.headName
        sealed.chunks.zip(names).forEach { (chunk, name) ->
            val saved = mailbox.saveBundle(workspace.binding, name.copyBytes(), chunk.bundle.copyBytes())
            if (saved != BundleSaveResult.Saved && saved != BundleSaveResult.Identical) return CheckpointSeamOutcome("save-failed")
        }
        val bytes = sealed.chunks.sumOf { chunk -> chunk.bundle.copyBytes().size }
        return CheckpointSeamOutcome("checkpoint-saved", sealed.chunks.size, bytes, sealed.authors)
    }
}

/** What the checkpoint seal of the verification seam did; the counts are set only when it saved. */
internal data class CheckpointSeamOutcome(
    val outcome: String,
    val chunks: Int = 0,
    val bytes: Int = 0,
    val authors: Int = 0,
)
