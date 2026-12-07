package app.posato.feature.sync.domain

import app.posato.feature.schedules.domain.ScheduleDate
import app.posato.feature.schedules.domain.ScheduleLimits
import app.posato.feature.sync.data.DurableClockState
import app.posato.feature.sync.data.EncryptedBundleCodec
import app.posato.feature.sync.data.InspectBundleHeaderResult
import app.posato.feature.sync.data.OpaqueTransportProgress
import app.posato.feature.sync.data.PrepareBundleResult
import app.posato.feature.sync.data.PreparedStoredBundle
import app.posato.feature.sync.data.RemoteBundleFailure
import app.posato.feature.sync.data.StoredAcceptedBundle
import app.posato.feature.sync.data.StoredStagedBundle
import app.posato.feature.sync.data.SyncCryptoProvider
import app.posato.feature.sync.data.SyncReplicaSnapshot
import app.posato.feature.sync.data.SyncReplicaStore
import app.posato.feature.sync.data.SyncSigningKey
import app.posato.feature.sync.data.SyncStoreFailure
import app.posato.feature.sync.data.SyncStoreResult
import app.posato.feature.targets.domain.ApplicationPolicyName
import app.posato.feature.targets.domain.ExactDomain
import app.posato.feature.targets.domain.WebsiteWindow
import app.posato.feature.targets.domain.normalizeApplicationPolicyNameNfc
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.concurrent.Volatile

internal fun interface SyncWallClock {
    fun currentEpochMillis(): Long
}

/** Every mutation that names a pause set is authored with it (kinds 14, 15, 17 and 18), never as kinds 2, 3, 6 or 8. */
internal sealed interface LocalSyncMutation {
    data class PresentDomain(
        val domain: ExactDomain,
        val setId: PauseSetId,
    ) : LocalSyncMutation

    data class RemoveDomain(
        val domain: ExactDomain,
        val setId: PauseSetId,
    ) : LocalSyncMutation

    /** The writer trims and normalizes [name] to NFC, then refuses a name the wire rules reject. */
    data class PutPauseSet(
        val setId: PauseSetId,
        val name: String,
    ) : LocalSyncMutation {
        override fun toString(): String {
            return "LocalSyncMutation.PutPauseSet(redacted)"
        }
    }

    data class RemovePauseSet(
        val setId: PauseSetId,
    ) : LocalSyncMutation

    data class ChoosePauseSetDefault(
        val setId: PauseSetId,
    ) : LocalSyncMutation

    data object EnablePauseSets : LocalSyncMutation

    /**
     * Kind 22: sets [domain]'s window rule in [setId], or clears it when [window] is null. The writer authors it
     * only for a domain present in a live set of its own projection.
     */
    data class SetDomainWindow(
        val domain: ExactDomain,
        val setId: PauseSetId,
        val window: WebsiteWindow?,
    ) : LocalSyncMutation {
        override fun toString(): String {
            return "LocalSyncMutation.SetDomainWindow(redacted)"
        }
    }

    data class StartSession(
        val sessionId: SessionId,
        val startEpochMillis: Long,
        val mandatoryEndEpochMillis: Long,
        val setId: PauseSetId,
    ) : LocalSyncMutation {
        override fun toString(): String {
            return "LocalSyncMutation.StartSession(redacted)"
        }
    }

    data class EndSession(
        val sessionId: SessionId,
    ) : LocalSyncMutation

    /** The writer trims and normalizes [name] to NFC, then refuses any schedule the wire rules reject. */
    data class PutSchedule(
        val scheduleId: ScheduleSyncId,
        val name: String,
        val weekdays: Int,
        val startMinute: Int,
        val endMinute: Int,
        val enabled: Boolean,
        val setId: PauseSetId,
    ) : LocalSyncMutation {
        override fun toString(): String {
            return "LocalSyncMutation.PutSchedule(redacted)"
        }
    }

    data class RemoveSchedule(
        val scheduleId: ScheduleSyncId,
    ) : LocalSyncMutation

    /** [authorLocalDate] is today on the author's clock; a date more than 400 days after it is refused. */
    data class SkipOccurrence(
        val occurrence: ScheduleOccurrenceRef,
        val authorLocalDate: ScheduleDate,
    ) : LocalSyncMutation {
        override fun toString(): String {
            return "LocalSyncMutation.SkipOccurrence(redacted)"
        }
    }

    data class EndOccurrence(
        val occurrence: ScheduleOccurrenceRef,
        val authorLocalDate: ScheduleDate,
    ) : LocalSyncMutation {
        override fun toString(): String {
            return "LocalSyncMutation.EndOccurrence(redacted)"
        }
    }

    /**
     * Kind 20 for an occurrence running at the press: [startEpochMillis] is the press instant, which the writer
     * clamps to the reserved clock's physical time so the start is never after it.
     */
    data class BreakOccurrence(
        val occurrence: ScheduleOccurrenceRef,
        val authorLocalDate: ScheduleDate,
        val startEpochMillis: Long,
        val minutes: Int,
    ) : LocalSyncMutation {
        override fun toString(): String {
            return "LocalSyncMutation.BreakOccurrence(redacted)"
        }
    }

    data class EndOccurrenceBreak(
        val occurrence: ScheduleOccurrenceRef,
        val authorLocalDate: ScheduleDate,
    ) : LocalSyncMutation {
        override fun toString(): String {
            return "LocalSyncMutation.EndOccurrenceBreak(redacted)"
        }
    }
}

internal enum class LocalMutationFailure {
    CLOCK_OUT_OF_RANGE,
    HLC_EXHAUSTED,
    AUTHOR_SEQUENCE_EXHAUSTED,
    INVALID_MUTATION,
    CRYPTOGRAPHY_FAILURE,
    LOCAL_COMMIT_UNCERTAIN,
    STORAGE_FAILURE,
    WRITER_CLOSED,
}

internal sealed interface LocalMutationResult {
    data class Success(
        val pendingBundles: List<EncryptedBundle>,
        val projection: SyncProjection,
    ) : LocalMutationResult {
        override fun toString(): String {
            return "LocalMutationResult.Success(redacted)"
        }
    }

    data class Failure(
        val reason: LocalMutationFailure,
    ) : LocalMutationResult
}

internal data class RemoteTransportReceipt(
    val progress: OpaqueTransportProgress?,
    val exactRefetchAvailable: Boolean,
)

internal enum class RemoteAcceptanceFailure {
    UNSUPPORTED_VERSION,
    MALFORMED,
    OVERSIZED,
    WRONG_CONTEXT,
    UNKNOWN_AUTHOR,
    INVALID_SIGNATURE,
    AUTHENTICATION_FAILED,
    REPLAY_CONFLICT,
    SEQUENCE_CONFLICT,
    INVALID_OPERATION,
    DEFERRED_CAPACITY,
    LOCAL_COMMIT_UNCERTAIN,
    STORAGE_FAILURE,
    WRITER_CLOSED,
}

internal sealed interface RemoteAcceptanceResult {
    data class Accepted(
        val projection: SyncProjection,
    ) : RemoteAcceptanceResult

    data class Staged(
        val projection: SyncProjection,
    ) : RemoteAcceptanceResult

    data class Duplicate(
        val projection: SyncProjection,
    ) : RemoteAcceptanceResult

    data class Failure(
        val reason: RemoteAcceptanceFailure,
    ) : RemoteAcceptanceResult
}

internal sealed interface RemotePageResult {
    /** Every bundle was accepted, staged, or a duplicate ([kinds], in the order applied), and the progress was committed. */
    data class Accepted(
        val kinds: List<RemoteStepKind>,
    ) : RemotePageResult

    /** Nothing of the page was committed. */
    data class Failure(
        val reason: RemoteAcceptanceFailure,
    ) : RemotePageResult
}

internal sealed interface OpenSyncWriterResult {
    data class Success(
        val writer: SyncWriter,
    ) : OpenSyncWriterResult

    data class Failure(
        val reason: OpenSyncWriterFailure,
    ) : OpenSyncWriterResult
}

internal enum class OpenSyncWriterFailure {
    ALREADY_OPEN,
    TRANSPORT_KEY_CLOSED,
    WRONG_CONTEXT,
    CORRUPTION,
    STORAGE_FAILURE,
}

internal class SyncOperationCore(
    private val store: SyncReplicaStore,
    private val cryptoProvider: SyncCryptoProvider,
    internal val wallClock: SyncWallClock,
) {
    private val mutex = Mutex()
    private var activeWriter: SyncWriter? = null
    private var activeTransportKey: TransportKey? = null

    suspend fun open(
        context: SyncContext,
        transportKey: TransportKey,
    ): OpenSyncWriterResult {
        var isTransportKeyOwnedByWriter = false
        return try {
            mutex.withLock {
                if (transportKey.isClosed) {
                    return@withLock OpenSyncWriterResult.Failure(OpenSyncWriterFailure.TRANSPORT_KEY_CLOSED)
                }
                if (activeWriter != null) {
                    isTransportKeyOwnedByWriter = transportKey === activeTransportKey
                    return@withLock OpenSyncWriterResult.Failure(OpenSyncWriterFailure.ALREADY_OPEN)
                }

                when (val result = store.open(context)) {
                    is SyncStoreResult.Success -> {
                        if (!result.value.isAuthenticatedBy(cryptoProvider, transportKey)) {
                            return@withLock OpenSyncWriterResult.Failure(OpenSyncWriterFailure.CORRUPTION)
                        }
                        val writer = SyncWriter(
                            store = store,
                            cryptoProvider = cryptoProvider,
                            wallClock = wallClock,
                            transportKey = transportKey,
                            initialSnapshot = result.value,
                            onClose = ::release,
                        )
                        activeWriter = writer
                        activeTransportKey = transportKey
                        isTransportKeyOwnedByWriter = true
                        OpenSyncWriterResult.Success(writer)
                    }

                    is SyncStoreResult.Failure -> {
                        OpenSyncWriterResult.Failure(result.reason.toOpenFailure())
                    }
                }
            }
        } finally {
            if (!isTransportKeyOwnedByWriter) transportKey.close()
        }
    }

    private suspend fun release(writer: SyncWriter) {
        mutex.withLock {
            if (activeWriter === writer) {
                activeWriter = null
                activeTransportKey = null
            }
        }
    }
}

internal class SyncWriter internal constructor(
    private val store: SyncReplicaStore,
    private val cryptoProvider: SyncCryptoProvider,
    private val wallClock: SyncWallClock,
    private val transportKey: app.posato.feature.sync.domain.TransportKey,
    initialSnapshot: SyncReplicaSnapshot,
    private val onClose: suspend (SyncWriter) -> Unit,
) {
    private val mutex = Mutex()
    private val codec = EncryptedBundleCodec(cryptoProvider)

    @Volatile
    private var checkpoint = initialSnapshot
    private var authoringIncarnation: AuthoringIncarnation? = null
    private var state = WriterState.ACTIVE
    private val localMutationPreparer = LocalMutationPreparer(cryptoProvider, codec, transportKey)
    private val commitReconciler = SyncCommitReconciler(store) { reconciled ->
        if (reconciled == null) freeze() else checkpoint = reconciled
    }
    private val remoteApplier = RemoteBundleApplier(RemoteBundleClassifier(codec, transportKey))

    suspend fun mutate(mutation: LocalSyncMutation): LocalMutationResult {
        return mutex.withLock {
            if (state != WriterState.ACTIVE) {
                return@withLock LocalMutationResult.Failure(state.toLocalFailure())
            }
            if (!verifyCheckpoint()) {
                return@withLock LocalMutationResult.Failure(LocalMutationFailure.LOCAL_COMMIT_UNCERTAIN)
            }
            val payload = mutation.toPayload()
                ?.takeIf { authored -> authored.isAuthorableIn(projection()) }
                ?: return@withLock LocalMutationResult.Failure(LocalMutationFailure.INVALID_MUTATION)
            if (authoringIncarnation?.let { incarnation -> incarnation.nextSequence == null } == true) {
                freeze()
                return@withLock LocalMutationResult.Failure(LocalMutationFailure.AUTHOR_SEQUENCE_EXHAUSTED)
            }
            val wallTime = wallClock.currentEpochMillis()
            if (wallTime !in 0..SyncFormatLimits.MAX_PHYSICAL_MILLIS) {
                return@withLock LocalMutationResult.Failure(LocalMutationFailure.CLOCK_OUT_OF_RANGE)
            }
            val isFirstMutation = authoringIncarnation == null
            val reservedClocks = reserveLocalClocks(checkpoint.clockState, wallTime, if (isFirstMutation) 2 else 1)
            if (reservedClocks == null) {
                val exhausted = commitReconciler.commitExhaustion(checkpoint)
                return@withLock if (exhausted) {
                    LocalMutationResult.Failure(LocalMutationFailure.HLC_EXHAUSTED)
                } else {
                    LocalMutationResult.Failure(LocalMutationFailure.LOCAL_COMMIT_UNCERTAIN)
                }
            }
            val authored = payload.clampedTo(reservedClocks.last())
            val prepared = localMutationPreparer.prepare(authored, reservedClocks, authoringIncarnation, checkpoint.context)
            if (prepared == null) {
                freeze()
                return@withLock LocalMutationResult.Failure(LocalMutationFailure.CRYPTOGRAPHY_FAILURE)
            }
            authoringIncarnation = prepared.nextIncarnation
            val committedSnapshot = try {
                commitReconciler.commitLocal(checkpoint, prepared)
            } catch (cancellation: CancellationException) {
                freeze()
                throw cancellation
            }
                ?: return@withLock LocalMutationResult.Failure(LocalMutationFailure.LOCAL_COMMIT_UNCERTAIN).also { freeze() }
            checkpoint = committedSnapshot

            LocalMutationResult.Success(
                pendingBundles = prepared.bundles.map(PreparedStoredBundle::bundle),
                projection = projection(),
            )
        }
    }

    /**
     * Applies one transport page all or nothing: every bundle in author-sequence order against the state the ones before it left,
     * then one store transaction with the net change and [progress]. Any rejected bundle commits nothing of the page,
     * so a redelivery starts from the same state; only a page of one bundle with [exactRefetchAvailable] still
     * commits [progress] after a rejection. The store compares its snapshot with the checkpoint inside that transaction, so no separate
     * verification read precedes the page. An empty page commits only [progress].
     */
    suspend fun acceptRemotePage(
        bundles: List<ByteArray>,
        progress: OpaqueTransportProgress?,
        exactRefetchAvailable: Boolean = false,
    ): RemotePageResult {
        return mutex.withLock {
            if (state != WriterState.ACTIVE) {
                return@withLock RemotePageResult.Failure(state.toRemoteFailure())
            }
            val page = remoteApplier.applyPage(checkpoint, bundles)
            val failure = page.rejection
            when {
                // Only a transport that can return the exact bundle again may move past a rejected one, and only on a
                // page of one: on a longer page it would skip the valid bundles before the rejected one.
                failure != null && !(exactRefetchAvailable && progress != null && bundles.size == 1) -> {
                    RemotePageResult.Failure(failure)
                }

                failure != null -> {
                    val committed = commitRemoteState(checkpoint, progress)
                    RemotePageResult.Failure(if (committed == null) RemoteAcceptanceFailure.LOCAL_COMMIT_UNCERTAIN else failure)
                }

                commitRemoteState(page.next, progress) == null -> {
                    RemotePageResult.Failure(RemoteAcceptanceFailure.LOCAL_COMMIT_UNCERTAIN)
                }

                else -> {
                    RemotePageResult.Accepted(page.kinds)
                }
            }
        }
    }

    val isActive: Boolean
        get() {
            return state == WriterState.ACTIVE
        }

    val transportProgress: OpaqueTransportProgress?
        get() {
            return checkpoint.transportProgress
        }

    suspend fun acknowledgePublication(bundle: EncryptedBundle): Boolean {
        return mutex.withLock {
            if (state != WriterState.ACTIVE || !verifyCheckpoint()) return@withLock false
            val identifier = checkpoint.pendingBundles.entries.firstOrNull { it.value == bundle }?.key
                ?: return@withLock false
            val expected = checkpoint.copy(
                revision = checkpoint.revision + 1,
                pendingBundles = checkpoint.pendingBundles - identifier,
            )
            val committed = commitReconciler.commitRemote(checkpoint, expected) {
                store.acknowledgePublication(checkpoint, identifier)
            }
            if (committed != null) checkpoint = committed else freeze()
            committed != null
        }
    }

    fun projection(): SyncProjection {
        return SyncReducer.reduce(checkpoint.acceptedBundles.values.map { stored -> stored.operation })
    }

    val pendingBundles: List<EncryptedBundle>
        get() {
            return checkpoint.pendingBundles.values.toList()
        }

    val sessionSnapshot: SessionReplicaSnapshot?
        get() {
            if (!isActive) return null
            val snapshot = checkpoint
            return SessionReplicaSnapshot(
                snapshot.context,
                snapshot.revision,
                SyncReducer.reduce(snapshot.acceptedBundles.values.map { it.operation }),
                snapshot.terminalExpiryFacts,
            )
        }

    fun sessionCandidate(evaluationEpochMillis: Long): SessionCandidate {
        val snapshot = checkpoint
        return SyncReducer.describeSession(
            SyncReducer.reduce(snapshot.acceptedBundles.values.map { stored -> stored.operation }),
            evaluationEpochMillis,
            snapshot.terminalExpiryFacts,
        )
    }

    suspend fun markTerminalExpiry(sessionId: SessionId): Boolean {
        return mutex.withLock {
            if (state != WriterState.ACTIVE || !verifyCheckpoint()) {
                return@withLock false
            }
            val projection = projection()
            val retainsSessionStart = sessionId in checkpoint.retainedNonGapSessionIds(projection)
            if (!retainsSessionStart) {
                return@withLock false
            }
            val expected = checkpoint.copy(
                revision = checkpoint.revision + 1,
                terminalExpiryFacts = checkpoint.terminalExpiryFacts + sessionId,
            )
            val committed = commitReconciler.commitRemote(checkpoint, expected) {
                store.markTerminalExpiry(checkpoint, sessionId)
            }
            if (committed != null) checkpoint = committed else freeze()
            committed != null
        }
    }

    suspend fun close() {
        withContext(NonCancellable) {
            mutex.withLock {
                if (state != WriterState.CLOSED) {
                    state = WriterState.CLOSED
                    authoringIncarnation?.signingKey?.close()
                    authoringIncarnation = null
                    transportKey.close()
                }
            }
            onClose(this@SyncWriter)
        }
    }

    override fun toString(): String {
        return "SyncWriter(redacted)"
    }

    /** Commits [next] (an in-memory successor of the checkpoint) and [progress] in one transaction; null froze the writer. */
    private suspend fun commitRemoteState(
        next: SyncReplicaSnapshot,
        progress: OpaqueTransportProgress?,
    ): SyncReplicaSnapshot? {
        val base = checkpoint
        val nextProgress = progress ?: base.transportProgress
        if (next === base && nextProgress == base.transportProgress) return base
        val accepted = next.acceptedBundles.filterKeys { it !in base.acceptedBundles }.values.toList()
        val staged = next.stagedBundles.filterKeys { it !in base.stagedBundles }.values.toList()
        val unstaged = base.stagedBundles.keys.filterTo(mutableSetOf()) { it !in next.stagedBundles }
        val expected = next.copy(revision = base.revision + 1, transportProgress = nextProgress)
        // A cancellation is reconciled inside commitRemote, which adopts the stored state or freezes the writer.
        val committed = commitReconciler.commitRemote(base, expected) {
            store.commitRemotePage(base, accepted, staged, unstaged, next.clockState, progress)
        }
        if (committed != null) checkpoint = committed else freeze()
        return committed
    }

    private suspend fun verifyCheckpoint(): Boolean {
        return when (val observed = store.read(checkpoint.context)) {
            is SyncStoreResult.Success -> {
                if (observed.value == checkpoint) {
                    true
                } else {
                    freeze()
                    false
                }
            }

            is SyncStoreResult.Failure -> {
                freeze()
                false
            }
        }
    }

    private fun freeze() {
        state = WriterState.FROZEN
        authoringIncarnation?.signingKey?.close()
        authoringIncarnation = null
    }
}

internal data class AuthoringIncarnation(
    val authorId: AuthorId,
    val signingKey: SyncSigningKey,
    val nextSequence: Long?,
) {
    override fun toString(): String {
        return "AuthoringIncarnation(redacted)"
    }
}

internal data class PreparedLocalMutation(
    val bundles: List<PreparedStoredBundle>,
    val clockState: DurableClockState,
    val nextIncarnation: AuthoringIncarnation,
) {
    override fun toString(): String {
        return "PreparedLocalMutation(redacted)"
    }

    fun expectedAfter(snapshot: SyncReplicaSnapshot): SyncReplicaSnapshot {
        val accepted = snapshot.acceptedBundles.toMutableMap()
        val pending = snapshot.pendingBundles.toMutableMap()
        bundles.forEach { prepared ->
            accepted[prepared.operation.operationId] = StoredAcceptedBundle(
                bundle = prepared.bundle,
                operationBytes = prepared.operationBytes,
                operation = prepared.operation,
            )
            pending[prepared.operation.operationId] = prepared.bundle
        }

        return snapshot.copy(
            revision = snapshot.revision + 1,
            clockState = clockState,
            acceptedBundles = accepted,
            pendingBundles = pending,
        )
    }
}

internal fun SyncReplicaSnapshot.expectedAfterAccepted(
    bundles: List<PreparedStoredBundle>,
    stagedBundleIdsToDelete: Set<BundleId>,
    nextClockState: DurableClockState,
    nextProgress: OpaqueTransportProgress?,
): SyncReplicaSnapshot {
    val accepted = acceptedBundles.toMutableMap()
    bundles.forEach { prepared ->
        accepted[prepared.operation.operationId] = StoredAcceptedBundle(
            prepared.bundle,
            prepared.operationBytes,
            prepared.operation,
        )
    }

    return copy(
        revision = revision + 1,
        clockState = nextClockState,
        acceptedBundles = accepted,
        stagedBundles = stagedBundles - stagedBundleIdsToDelete,
        transportProgress = nextProgress ?: transportProgress,
    )
}

internal fun SyncReplicaSnapshot.expectedAfterStaged(
    bundle: PreparedStoredBundle,
    nextProgress: OpaqueTransportProgress?,
): SyncReplicaSnapshot {
    val staged = stagedBundles + (
        bundle.operation.operationId to StoredStagedBundle(
            bundle.bundle,
            bundle.operationBytes,
            bundle.operation,
        )
    )

    return copy(
        revision = revision + 1,
        stagedBundles = staged,
        transportProgress = nextProgress ?: transportProgress,
    )
}

internal fun SyncReplicaSnapshot.expectedAfterProgress(progress: OpaqueTransportProgress): SyncReplicaSnapshot {
    return copy(revision = revision + 1, transportProgress = progress)
}

private enum class WriterState {
    ACTIVE,
    FROZEN,
    CLOSED,
}

private fun WriterState.toLocalFailure(): LocalMutationFailure {
    return if (this == WriterState.CLOSED) LocalMutationFailure.WRITER_CLOSED else LocalMutationFailure.LOCAL_COMMIT_UNCERTAIN
}

private fun WriterState.toRemoteFailure(): RemoteAcceptanceFailure {
    return if (this == WriterState.CLOSED) RemoteAcceptanceFailure.WRITER_CLOSED else RemoteAcceptanceFailure.LOCAL_COMMIT_UNCERTAIN
}

private fun SyncStoreFailure.toOpenFailure(): OpenSyncWriterFailure {
    return when (this) {
        SyncStoreFailure.WRONG_CONTEXT -> OpenSyncWriterFailure.WRONG_CONTEXT
        SyncStoreFailure.CORRUPTION -> OpenSyncWriterFailure.CORRUPTION
        else -> OpenSyncWriterFailure.STORAGE_FAILURE
    }
}

internal fun RemoteBundleFailure.toRemoteResult(): RemoteAcceptanceResult.Failure {
    val failure = when (this) {
        RemoteBundleFailure.UNSUPPORTED_VERSION -> RemoteAcceptanceFailure.UNSUPPORTED_VERSION
        RemoteBundleFailure.MALFORMED -> RemoteAcceptanceFailure.MALFORMED
        RemoteBundleFailure.OVERSIZED -> RemoteAcceptanceFailure.OVERSIZED
        RemoteBundleFailure.WRONG_CONTEXT -> RemoteAcceptanceFailure.WRONG_CONTEXT
        RemoteBundleFailure.INVALID_SIGNATURE -> RemoteAcceptanceFailure.INVALID_SIGNATURE
        RemoteBundleFailure.AUTHENTICATION_FAILED -> RemoteAcceptanceFailure.AUTHENTICATION_FAILED
        RemoteBundleFailure.INVALID_OPERATION -> RemoteAcceptanceFailure.INVALID_OPERATION
    }

    return RemoteAcceptanceResult.Failure(failure)
}

internal fun nextAuthorSequence(current: Long): Long? {
    return current.takeIf { sequence -> sequence < Long.MAX_VALUE }?.plus(1)
}

internal fun advanceRemoteClock(
    current: DurableClockState,
    operations: List<SyncOperation>,
): DurableClockState {
    if (current.isExhausted) {
        return current
    }
    var state = current
    operations.sortedBy { operation -> operation.clock }.forEach { operation ->
        val greater = maxOf(state.last, operation.clock)
        val successor = greater.successor()
        state = when {
            successor == null -> DurableClockState(greater, true)
            successor.successor() == null -> DurableClockState(successor, true)
            else -> DurableClockState(successor, false)
        }
    }

    return state
}

/**
 * A break starts at the earlier of the press and the reserved clock's physical time, so a clock set back between
 * the press and the drain never yields a start that every decoder rejects. An earlier start only releases less.
 */
private fun SyncOperationPayload.clampedTo(clock: HybridLogicalClock): SyncOperationPayload {
    return if (this is SyncOperationPayload.ScheduleBreak && startEpochMillis > clock.physicalMillis) {
        copy(startEpochMillis = clock.physicalMillis)
    } else {
        this
    }
}

/** A window rule, or its clearing, is authored only for a website present in a live set of the writer's projection. */
private fun SyncOperationPayload.isAuthorableIn(projection: SyncProjection): Boolean {
    return this !is SyncOperationPayload.SetDomainWindow || domain in projection.pauseSetDomains(setId)
}
