package app.posato.feature.sync.data

import app.posato.feature.sync.domain.AuthorId
import app.posato.feature.sync.domain.BundleId
import app.posato.feature.sync.domain.EncryptedBundle
import app.posato.feature.sync.domain.HybridLogicalClock
import app.posato.feature.sync.domain.SessionId
import app.posato.feature.sync.domain.SyncContext
import app.posato.feature.sync.domain.SyncFormatLimits
import app.posato.feature.sync.domain.SyncIdentifier
import app.posato.feature.sync.domain.SyncOperation
import kotlinx.collections.immutable.PersistentList
import kotlinx.collections.immutable.PersistentMap
import kotlinx.collections.immutable.PersistentSet
import kotlinx.collections.immutable.persistentListOf

internal class OpaqueTransportProgress private constructor(
    private val bytes: ByteArray,
) {
    fun copyBytes(): ByteArray {
        return bytes.copyOf()
    }

    override fun equals(other: Any?): Boolean {
        return other is OpaqueTransportProgress && bytes.contentEquals(other.bytes)
    }

    override fun hashCode(): Int {
        return bytes.contentHashCode()
    }

    override fun toString(): String {
        return "OpaqueTransportProgress(redacted)"
    }

    companion object {
        fun fromBytes(bytes: ByteArray): OpaqueTransportProgress? {
            return bytes
                .takeIf { value -> value.size <= SyncFormatLimits.MAX_TRANSPORT_PROGRESS_BYTES }
                ?.copyOf()
                ?.let(::OpaqueTransportProgress)
        }
    }
}

internal data class DurableClockState(
    val last: HybridLogicalClock,
    val isExhausted: Boolean,
)

internal data class StoredAcceptedBundle(
    val bundle: EncryptedBundle,
    val operationBytes: ImmutableBytes,
    val operation: SyncOperation,
)

/** A checkpoint this replica merged, in merge order, with the time it was merged on this device. */
internal data class MergedCheckpoint(
    val checkpointId: SyncIdentifier,
    val horizonMillis: Long,
    val mergedAtMillis: Long,
    val signer: AuthorId,
    val state: CheckpointState,
    val chunks: List<EncryptedBundle>,
) {
    override fun toString(): String {
        return "MergedCheckpoint(redacted)"
    }
}

/**
 * The compacted base of a replica (bounded join phase 3): the pruned state of the accepted rows a compaction
 * dropped, with its horizon [horizonMillis], the replica's durable clock [clock] at that compaction, and [mac], the
 * workspace key's MAC over them. [state] uses the checkpoint state form with no retired author, carried or optional
 * bundle, or token. It is never published.
 */
internal data class ReplicaBase(
    val horizonMillis: Long,
    val clock: HybridLogicalClock,
    val state: CheckpointState,
    val mac: ImmutableBytes,
) {
    override fun toString(): String {
        return "ReplicaBase(redacted)"
    }
}

internal data class StoredStagedBundle(
    val bundle: EncryptedBundle,
    val operationBytes: ImmutableBytes,
    val operation: SyncOperation,
)

/**
 * The replica as one store transaction left it. Its collections are persistent, so a commit derives the next
 * snapshot by changing only its own rows, and comparing two snapshots that share structure skips the shared part.
 * [pendingBundles] keeps publication order.
 */
internal data class SyncReplicaSnapshot(
    val context: SyncContext,
    val revision: Long,
    val clockState: DurableClockState,
    val acceptedBundles: PersistentMap<BundleId, StoredAcceptedBundle>,
    val stagedBundles: PersistentMap<BundleId, StoredStagedBundle>,
    val pendingBundles: PersistentMap<BundleId, EncryptedBundle>,
    val terminalExpiryFacts: PersistentSet<SessionId>,
    val transportProgress: OpaqueTransportProgress?,
    val checkpoints: PersistentList<MergedCheckpoint> = persistentListOf(),
    val base: ReplicaBase? = null,
) {
    override fun toString(): String {
        return "SyncReplicaSnapshot(redacted)"
    }
}

internal class ImmutableBytes(
    bytes: ByteArray,
) {
    private val bytes = bytes.copyOf()

    fun copyBytes(): ByteArray {
        return bytes.copyOf()
    }

    fun contentEquals(other: ByteArray): Boolean {
        return bytes.contentEquals(other)
    }

    override fun equals(other: Any?): Boolean {
        return other is ImmutableBytes && bytes.contentEquals(other.bytes)
    }

    override fun hashCode(): Int {
        return bytes.contentHashCode()
    }

    override fun toString(): String {
        return "ImmutableBytes(redacted)"
    }
}

internal data class PreparedStoredBundle(
    val bundle: EncryptedBundle,
    val operation: SyncOperation,
) {
    val operationBytes = checkNotNull(SyncOperationCodec.encode(operation)).useAndClear(::ImmutableBytes)
}

internal sealed interface SyncStoreResult<out T> {
    data class Success<T>(
        val value: T,
    ) : SyncStoreResult<T>

    data class Failure(
        val reason: SyncStoreFailure,
    ) : SyncStoreResult<Nothing>
}

internal enum class SyncStoreFailure {
    WRONG_CONTEXT,
    REVISION_CONFLICT,
    REVISION_EXHAUSTED,
    CORRUPTION,
    STORAGE_FAILURE,
    AMBIGUOUS_RESULT,
}

internal interface SyncReplicaStore {
    suspend fun open(context: SyncContext): SyncStoreResult<SyncReplicaSnapshot>

    suspend fun read(context: SyncContext): SyncStoreResult<SyncReplicaSnapshot>

    suspend fun acknowledgePublication(
        expectedCheckpoint: SyncReplicaSnapshot,
        bundleId: BundleId,
    ): SyncStoreResult<SyncReplicaSnapshot>

    suspend fun commitLocal(
        expectedCheckpoint: SyncReplicaSnapshot,
        bundles: List<PreparedStoredBundle>,
        clockState: DurableClockState,
    ): SyncStoreResult<SyncReplicaSnapshot>

    /**
     * Writes one remote page's net change in one transaction: [accepted] and [staged] are new rows, [unstaged] are
     * staged rows that left staging (promoted into [accepted] or purged), [transportProgress], when present,
     * replaces the stored progress, and [merged], when present, is a checkpoint this page merged.
     */
    suspend fun commitRemotePage(
        expectedCheckpoint: SyncReplicaSnapshot,
        accepted: List<StoredAcceptedBundle>,
        staged: List<StoredStagedBundle>,
        unstaged: Set<BundleId>,
        clockState: DurableClockState,
        transportProgress: OpaqueTransportProgress?,
        merged: MergedCheckpoint? = null,
    ): SyncStoreResult<SyncReplicaSnapshot>

    suspend fun commitTransportProgress(
        expectedCheckpoint: SyncReplicaSnapshot,
        transportProgress: OpaqueTransportProgress,
    ): SyncStoreResult<SyncReplicaSnapshot>

    suspend fun markTerminalExpiry(
        expectedCheckpoint: SyncReplicaSnapshot,
        sessionId: SessionId,
    ): SyncStoreResult<SyncReplicaSnapshot>

    /**
     * Compacts in one transaction (bounded join phase 3): [base] replaces the stored base, and the accepted rows
     * [dropped] and the terminal-expiry rows [droppedExpiry] are deleted. Pending rows are never among [dropped].
     */
    suspend fun compact(
        expectedCheckpoint: SyncReplicaSnapshot,
        base: ReplicaBase,
        dropped: Set<BundleId>,
        droppedExpiry: Set<SessionId>,
    ): SyncStoreResult<SyncReplicaSnapshot>
}
