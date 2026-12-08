package app.posato.feature.sync.data

import app.posato.feature.sync.domain.AuthorId
import app.posato.feature.sync.domain.EncryptedBundle
import app.posato.feature.sync.domain.HybridLogicalClock
import app.posato.feature.sync.domain.StateEntry
import app.posato.feature.sync.domain.SyncContext
import app.posato.feature.sync.domain.SyncIdentifier
import app.posato.feature.sync.domain.SyncOperation

/** The highest operation kind this release understands, and so the highest a checkpoint it reads may claim. */
internal const val CHECKPOINT_HIGHEST_KIND: Int = 22

/** A signed ADR 0006 bundle a checkpoint carries, with the operation it holds. */
internal data class CheckpointBundle(
    val bundle: EncryptedBundle,
    val operation: SyncOperation,
) {
    override fun toString(): String {
        return "CheckpointBundle(redacted)"
    }
}

/** The state a checkpoint carries (ADR 0006 checkpoint amendment, "State"). */
internal data class CheckpointState(
    val highestKind: Int,
    val greatestClock: HybridLogicalClock,
    val authors: List<CheckpointBundle>,
    val retired: List<AuthorId>,
    val entries: List<StateEntry>,
    val carried: List<CheckpointBundle>,
    val optional: List<CheckpointBundle>,
    val token: ImmutableBytes,
) {
    override fun toString(): String {
        return "CheckpointState(redacted)"
    }
}

/** One sealed chunk and the record name it is saved under. */
internal data class CheckpointChunk(
    val name: SyncIdentifier,
    val bundle: EncryptedBundle,
) {
    override fun toString(): String {
        return "CheckpointChunk(redacted)"
    }
}

/** A head chunk that opened: what the reader needs to fetch and check the other chunks. */
internal class CheckpointHead internal constructor(
    internal val header: CheckpointHeader,
    internal val envelope: ByteArray,
    internal val signer: AuthorId,
    val chunkNames: List<SyncIdentifier>,
    internal val chunkHashes: List<ByteArray>,
    internal val bodyPart: ByteArray,
) {
    val checkpointId: SyncIdentifier
        get() {
            return header.checkpointId
        }

    override fun toString(): String {
        return "CheckpointHead(redacted)"
    }
}

internal data class OpenedCheckpoint(
    val checkpointId: SyncIdentifier,
    val horizonMillis: Long,
    val signer: AuthorId,
    val state: CheckpointState,
    val chunks: List<EncryptedBundle>,
) {
    override fun toString(): String {
        return "OpenedCheckpoint(redacted)"
    }
}

internal enum class CheckpointFailure {
    MALFORMED,
    UNSUPPORTED_VERSION,
    WRONG_CONTEXT,
    CHUNK_MISMATCH,
    AUTHENTICATION_FAILED,
    INVALID_SIGNATURE,
    INVALID_SIGNER,
    INVALID_STATE,
    UNSUPPORTED_KIND,
    MISSING_TOKEN,
    CLOCK_MISMATCH,
    INVALID_HORIZON,
}

internal sealed interface SealCheckpointResult {
    data class Success(
        val checkpointId: SyncIdentifier,
        val chunks: List<CheckpointChunk>,
    ) : SealCheckpointResult

    data object Failure : SealCheckpointResult
}

internal sealed interface ReadCheckpointHeadResult {
    data class Success(
        val head: CheckpointHead,
    ) : ReadCheckpointHeadResult

    data class Failure(
        val reason: CheckpointFailure,
    ) : ReadCheckpointHeadResult
}

internal sealed interface OpenCheckpointResult {
    data class Success(
        val checkpoint: OpenedCheckpoint,
    ) : OpenCheckpointResult

    data class Failure(
        val reason: CheckpointFailure,
    ) : OpenCheckpointResult
}

internal data class CheckpointHeader(
    val checkpointId: SyncIdentifier,
    val context: SyncContext,
    val horizonMillis: Long,
    val index: Int,
    val count: Int,
    val salt: ByteArray,
    val ciphertextLength: Int,
) {
    override fun equals(other: Any?): Boolean {
        return other is CheckpointHeader &&
            checkpointId == other.checkpointId &&
            context == other.context &&
            horizonMillis == other.horizonMillis &&
            index == other.index &&
            count == other.count &&
            salt.contentEquals(other.salt) &&
            ciphertextLength == other.ciphertextLength
    }

    override fun hashCode(): Int {
        return 31 * checkpointId.hashCode() + index
    }

    override fun toString(): String {
        return "CheckpointHeader(redacted)"
    }
}
