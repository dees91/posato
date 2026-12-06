package app.posato.feature.sync.bootstrap

import app.cash.sqldelight.async.coroutines.awaitAsOneOrNull
import app.posato.core.database.PosatoDatabase
import app.posato.feature.sync.mailbox.RemovalOperation
import app.posato.feature.sync.mailbox.RemovalResumeStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * Keeps removal and sweep checkpoints in the sync database next to the bootstrap state, so a relaunch resumes the
 * zone history where the last press stopped. Committing or clearing the established workspace clears them in the
 * same transaction ([SqlBootstrapStore]). A checkpoint that cannot be read or written only costs that resume: the
 * call then starts from the beginning of the history, as a fresh one does.
 */
internal class SqlRemovalResumeStore(
    private val database: PosatoDatabase,
    private val databaseDispatcher: CoroutineDispatcher,
) : RemovalResumeStore {
    override suspend fun read(
        operation: RemovalOperation,
        binding: AccountBinding,
    ): ByteArray? {
        return quietly {
            val row = database.syncBootstrapQueries.selectRemovalResume(operation.code).awaitAsOneOrNull()
                ?: return@quietly null
            val expected = binding.copyBytes()
            try {
                if (row.binding.contentEquals(expected) && row.checkpoint.size in 1..operation.maximumCheckpointBytes) {
                    row.checkpoint
                } else {
                    row.checkpoint.fill(0)
                    database.syncBootstrapQueries.clearRemovalResume(operation.code)
                    null
                }
            } finally {
                expected.fill(0)
                row.binding.fill(0)
            }
        }
    }

    override suspend fun save(
        operation: RemovalOperation,
        binding: AccountBinding,
        checkpoint: ByteArray,
    ) {
        val bindingBytes = binding.copyBytes()
        val checkpointBytes = checkpoint.copyOf()
        try {
            quietly { database.syncBootstrapQueries.saveRemovalResume(operation.code, bindingBytes, checkpointBytes) }
        } finally {
            bindingBytes.fill(0)
            checkpointBytes.fill(0)
        }
    }

    override suspend fun clear(operation: RemovalOperation) {
        quietly { database.syncBootstrapQueries.clearRemovalResume(operation.code) }
    }

    private suspend fun <T> quietly(block: suspend () -> T): T? {
        return withContext(databaseDispatcher) {
            try {
                block()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                null
            }
        }
    }
}
