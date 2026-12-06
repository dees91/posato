package app.posato.feature.sync.mailbox

import app.posato.feature.sync.bootstrap.AccountBinding

/** Which bounded traversal of the zone history a saved checkpoint belongs to. */
internal enum class RemovalOperation(
    val code: Long,
    val maximumCheckpointBytes: Int,
) {
    /** **Remove workspace** with the anchor present; a phase byte precedes the server token. */
    DELETE_WORKSPACE_RECORDS(1, MAXIMUM_SERVER_TOKEN_BYTES + 1),

    /** The leftover sweep a fresh link, or a removal without an anchor, runs; the raw server token. */
    SWEEP_BUNDLES(2, MAXIMUM_SERVER_TOKEN_BYTES),
}

private const val MAXIMUM_SERVER_TOKEN_BYTES: Int = 16_384

/**
 * Where a removal or sweep stopped reading the zone history, kept across presses and launches so the next call
 * resumes past the pages already handled. A checkpoint is the provider's opaque change token bound to the account
 * binding it was read under; it holds no record content. Resuming one is safe: change tokens only move forward,
 * deletion is idempotent, and every resumed pass re-validates before it deletes.
 */
internal interface RemovalResumeStore {
    /** The checkpoint saved for [operation] under exactly [binding], or null; any other one is dropped. */
    suspend fun read(
        operation: RemovalOperation,
        binding: AccountBinding,
    ): ByteArray?

    suspend fun save(
        operation: RemovalOperation,
        binding: AccountBinding,
        checkpoint: ByteArray,
    )

    suspend fun clear(operation: RemovalOperation)
}

/** What one bounded pass of a platform's removal or sweep reported. */
internal sealed interface RemovalPass<out T> {
    /**
     * The traversal ended with [result]. [keepCheckpoint] keeps the saved position for the next press, which only a
     * retryable end without a new token does; every other end drops it, so a checkpoint the provider cannot
     * continue from is never retried forever.
     */
    class Ended<out T>(
        val result: T,
        val keepCheckpoint: Boolean,
    ) : RemovalPass<T>

    /** Work remains after [checkpoint]; null when the provider returned one that cannot be used. */
    class Advanced(
        val checkpoint: ByteArray?,
    ) : RemovalPass<Nothing>

    /** The pass ended without an outcome, such as a companion that died mid-request; the next resumes as before. */
    data object Lost : RemovalPass<Nothing>
}

/**
 * Chains bounded passes of one removal or sweep call under a [RemovalBudget], resuming from the checkpoint saved by
 * an earlier press or launch and saving each new one. Both Apple adapters use it, so the iPhone and the Mac keep
 * going for as long as each pass makes progress (the `SYNC-021` rule) and resume in the same place after a relaunch.
 * A cancellation leaves the saved checkpoint as it was.
 */
internal class ResumableRemoval(
    private val store: RemovalResumeStore,
) {
    suspend fun <T> run(
        operation: RemovalOperation,
        binding: AccountBinding,
        budget: RemovalBudget,
        exhausted: T,
        malformed: T,
        pass: suspend (checkpoint: ByteArray?) -> RemovalPass<T>,
    ): T {
        val passes = PassGovernor(budget)
        var checkpoint = store.read(operation, binding)
        passes.resumeFrom(checkpoint)
        try {
            while (passes.mayRun()) {
                when (val outcome = pass(checkpoint)) {
                    RemovalPass.Lost -> {
                        passes.recordNoProgress()
                    }

                    is RemovalPass.Ended -> {
                        if (!outcome.keepCheckpoint) store.clear(operation)
                        return outcome.result
                    }

                    is RemovalPass.Advanced -> {
                        val next = outcome.checkpoint
                        if (next == null || next.size !in 1..operation.maximumCheckpointBytes) {
                            next?.fill(0)
                            store.clear(operation)
                            return malformed
                        }
                        passes.recordCheckpoint(next)
                        store.save(operation, binding, next)
                        checkpoint?.fill(0)
                        checkpoint = next
                    }
                }
            }
            return exhausted
        } finally {
            checkpoint?.fill(0)
        }
    }
}
