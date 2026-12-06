package app.posato.feature.sync.mailbox

import app.posato.feature.sync.bootstrap.AccountBinding

/** Keeps checkpoints for the life of the process only, for tests. */
internal class MemoryRemovalResumeStore : RemovalResumeStore {
    private val saved = mutableMapOf<RemovalOperation, Pair<AccountBinding, ByteArray>>()

    override suspend fun read(
        operation: RemovalOperation,
        binding: AccountBinding,
    ): ByteArray? {
        val (savedBinding, checkpoint) = saved[operation] ?: return null
        if (savedBinding == binding && checkpoint.size in 1..operation.maximumCheckpointBytes) return checkpoint.copyOf()
        clear(operation)
        return null
    }

    override suspend fun save(
        operation: RemovalOperation,
        binding: AccountBinding,
        checkpoint: ByteArray,
    ) {
        clear(operation)
        saved[operation] = binding to checkpoint.copyOf()
    }

    override suspend fun clear(operation: RemovalOperation) {
        saved.remove(operation)?.second?.fill(0)
    }
}
