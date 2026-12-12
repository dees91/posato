package app.posato.feature.sync.domain

import app.posato.feature.schedules.domain.ScheduleDate
import app.posato.feature.schedules.domain.ScheduleLimits
import app.posato.feature.sync.data.CHECKPOINT_HIGHEST_KIND
import app.posato.feature.sync.data.CheckpointBundle
import app.posato.feature.sync.data.CheckpointChunk
import app.posato.feature.sync.data.CheckpointCodec
import app.posato.feature.sync.data.CheckpointHead
import app.posato.feature.sync.data.CheckpointState
import app.posato.feature.sync.data.DurableClockState
import app.posato.feature.sync.data.EncryptedBundleCodec
import app.posato.feature.sync.data.ImmutableBytes
import app.posato.feature.sync.data.InspectBundleHeaderResult
import app.posato.feature.sync.data.MergedCheckpoint
import app.posato.feature.sync.data.OpaqueTransportProgress
import app.posato.feature.sync.data.OpenCheckpointResult
import app.posato.feature.sync.data.OpenedCheckpoint
import app.posato.feature.sync.data.PrepareBundleResult
import app.posato.feature.sync.data.PreparedStoredBundle
import app.posato.feature.sync.data.ReadCheckpointHeadResult
import app.posato.feature.sync.data.RemoteBundleFailure
import app.posato.feature.sync.data.SealCheckpointResult
import app.posato.feature.sync.data.StoredAcceptedBundle
import app.posato.feature.sync.data.StoredStagedBundle
import app.posato.feature.sync.data.SyncCryptoProvider
import app.posato.feature.sync.data.SyncReplicaSnapshot
import app.posato.feature.sync.data.SyncReplicaStore
import app.posato.feature.sync.data.SyncSigningKey
import app.posato.feature.sync.data.SyncStoreFailure
import app.posato.feature.sync.data.SyncStoreResult
import app.posato.feature.targets.domain.ApplicationPolicyName
import app.posato.feature.targets.domain.DailyLimit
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

    /**
     * Kind 23: sets [domain]'s daily limit in [setId], replacing any rule through the shared register, or clears it
     * when [limit] is null. The writer authors it only for a domain present in a live set of its own projection.
     */
    data class SetDomainBudget(
        val domain: ExactDomain,
        val setId: PauseSetId,
        val limit: DailyLimit?,
    ) : LocalSyncMutation {
        override fun toString(): String {
            return "LocalSyncMutation.SetDomainBudget(redacted)"
        }
    }

    /**
     * Kind 24 authored as the operation [windowId], which names the window everywhere. [startEpochMillis] is the
     * press, clamped like a break's start to the reserved clock; the caller has checked that the website opens here.
     */
    data class OpenBudgetWindow(
        val windowId: SyncIdentifier,
        val domain: ExactDomain,
        val startEpochMillis: Long,
        val date: Int,
        val lengthMinutes: Int,
        val appliedLimit: DailyLimit,
    ) : LocalSyncMutation {
        override fun toString(): String {
            return "LocalSyncMutation.OpenBudgetWindow(redacted)"
        }
    }

    /** Kind 25, authored only for a window open on the writer's clock. */
    data class CloseBudgetWindow(
        val windowId: BundleId,
    ) : LocalSyncMutation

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

internal sealed interface CheckpointMergeResult {
    data object Merged : CheckpointMergeResult

    data class Rejected(
        val reason: RemoteAcceptanceFailure,
    ) : CheckpointMergeResult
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
                        val reduction = result.value.reduction()
                        if (!result.value.isAuthenticatedBy(cryptoProvider, transportKey, reduction)) {
                            return@withLock OpenSyncWriterResult.Failure(OpenSyncWriterFailure.CORRUPTION)
                        }
                        val writer = SyncWriter(
                            store = store,
                            cryptoProvider = cryptoProvider,
                            wallClock = wallClock,
                            transportKey = transportKey,
                            initialSnapshot = result.value,
                            onClose = ::release,
                            reduction = reduction,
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
    reduction: ReplicaReduction = initialSnapshot.reduction(),
) {
    private val mutex = Mutex()
    private val codec = EncryptedBundleCodec(cryptoProvider)
    private val view = CheckpointView(initialSnapshot, reduction)
    private val checkpoint: SyncReplicaSnapshot
        get() {
            return view.published.checkpoint
        }

    /** The accepted operations of the commit in flight, which a reconciled cancellation may have made durable. */
    private var inFlight: List<SyncOperation> = emptyList()
    private var authoringIncarnation: AuthoringIncarnation? = null
    private var state = WriterState.ACTIVE
    private val localMutationPreparer = LocalMutationPreparer(cryptoProvider, codec, transportKey)
    private val commitReconciler = SyncCommitReconciler(store) { reconciled ->
        if (reconciled == null || !view.adopt(reconciled, inFlight, inFlightReduction)) freeze()
    }

    /** The reduction a checkpoint merge or a compaction in flight would install, so a reconciled commit adopts it. */
    private var inFlightReduction: ReplicaReduction? = null
    private val remoteApplier = RemoteBundleApplier(RemoteBundleClassifier(codec, transportKey))
    private val checkpointCodec = CheckpointCodec(cryptoProvider)

    /** Checkpoint merge, seal, and lookup, and the local compaction into a base. */
    val checkpoints = Checkpoints()

    suspend fun mutate(mutation: LocalSyncMutation): LocalMutationResult {
        return mutex.withLock {
            if (state != WriterState.ACTIVE) {
                return@withLock LocalMutationResult.Failure(state.toLocalFailure())
            }
            if (!verifyCheckpoint()) {
                return@withLock LocalMutationResult.Failure(LocalMutationFailure.LOCAL_COMMIT_UNCERTAIN)
            }
            // One reading serves the authoring rules and the reserved clock, which is never before it.
            val wallTime = wallClock.currentEpochMillis()
            val payload = mutation.authorablePayload(projection(), wallTime, view.reduction)
                ?: return@withLock LocalMutationResult.Failure(LocalMutationFailure.INVALID_MUTATION)
            if (authoringIncarnation?.let { incarnation -> incarnation.nextSequence == null } == true) {
                freeze()
                return@withLock LocalMutationResult.Failure(LocalMutationFailure.AUTHOR_SEQUENCE_EXHAUSTED)
            }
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
            val prepared = localMutationPreparer.prepare(
                authored,
                reservedClocks,
                authoringIncarnation,
                checkpoint.context,
                mutation.chosenOperationId,
            )
            if (prepared == null) {
                freeze()
                return@withLock LocalMutationResult.Failure(LocalMutationFailure.CRYPTOGRAPHY_FAILURE)
            }
            authoringIncarnation = prepared.nextIncarnation
            val operations = prepared.bundles.map(PreparedStoredBundle::operation)
            inFlight = operations
            try {
                commitReconciler.commitLocal(checkpoint, prepared)
            } catch (cancellation: CancellationException) {
                freeze()
                throw cancellation
            } finally {
                inFlight = emptyList()
            }
                ?.takeIf { committed -> view.adopt(committed, operations) }
                ?: return@withLock LocalMutationResult.Failure(LocalMutationFailure.LOCAL_COMMIT_UNCERTAIN).also { freeze() }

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
            val page = remoteApplier.applyPage(checkpoint, view.reduction, bundles)
            val failure = page.rejection
            when {
                // Only a transport that can return the exact bundle again may move past a rejected one, and only on a
                // page of one: on a longer page it would skip the valid bundles before the rejected one.
                failure != null && !(exactRefetchAvailable && progress != null && bundles.size == 1) -> {
                    RemotePageResult.Failure(failure)
                }

                failure != null -> {
                    val committed = commitRemoteState(checkpoint, emptyList(), progress)
                    RemotePageResult.Failure(if (committed == null) RemoteAcceptanceFailure.LOCAL_COMMIT_UNCERTAIN else failure)
                }

                commitRemoteState(page.next, page.accepted, progress) == null -> {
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

    val revision: Long
        get() {
            return checkpoint.revision
        }

    /** Whether this process has authored, so a seal has a signer. */
    val hasAuthored: Boolean
        get() {
            return authoringIncarnation != null
        }

    /** The author of this process's incarnation, once it has authored. */
    val authoringAuthorId: AuthorId?
        get() {
            return authoringIncarnation?.authorId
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
                pendingBundles = checkpoint.pendingBundles.removing(identifier),
            )
            val committed = commitReconciler.commitRemote(checkpoint, expected) {
                store.acknowledgePublication(checkpoint, identifier)
            }
            val adopted = committed != null && view.adopt(committed, emptyList())
            if (!adopted) freeze()
            adopted
        }
    }

    fun projection(): SyncProjection {
        return view.published.projection
    }

    val pendingBundles: List<EncryptedBundle>
        get() {
            return checkpoint.pendingBundles.values.toList()
        }

    val sessionSnapshot: SessionReplicaSnapshot?
        get() {
            if (!isActive) return null
            val current = view.published
            return SessionReplicaSnapshot(
                current.checkpoint.context,
                current.checkpoint.revision,
                current.projection,
                current.checkpoint.terminalExpiryFacts,
            )
        }

    fun sessionCandidate(evaluationEpochMillis: Long): SessionCandidate {
        val current = view.published
        return SyncReducer.describeSession(current.projection, evaluationEpochMillis, current.checkpoint.terminalExpiryFacts)
    }

    suspend fun markTerminalExpiry(sessionId: SessionId): Boolean {
        return mutex.withLock {
            if (state != WriterState.ACTIVE || !verifyCheckpoint()) {
                return@withLock false
            }
            val retainsSessionStart = sessionId in view.reduction.applicableSessionStartIds()
            if (!retainsSessionStart) {
                return@withLock false
            }
            val expected = checkpoint.copy(
                revision = checkpoint.revision + 1,
                terminalExpiryFacts = checkpoint.terminalExpiryFacts.adding(sessionId),
            )
            val committed = commitReconciler.commitRemote(checkpoint, expected) {
                store.markTerminalExpiry(checkpoint, sessionId)
            }
            val adopted = committed != null && view.adopt(committed, emptyList())
            if (!adopted) freeze()
            adopted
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

    /**
     * Commits [next] (an in-memory successor of the checkpoint that added [accepted]) and [progress] in one
     * transaction; null froze the writer. Only the staged maps, at most 128 bundles, are compared.
     */
    private suspend fun commitRemoteState(
        next: SyncReplicaSnapshot,
        accepted: List<PreparedStoredBundle>,
        progress: OpaqueTransportProgress?,
        merged: MergedCheckpoint? = null,
        mergedReduction: ReplicaReduction? = null,
    ): SyncReplicaSnapshot? {
        val base = checkpoint
        val nextProgress = progress ?: base.transportProgress
        if (next === base && nextProgress == base.transportProgress) return base
        val stored = accepted.map { prepared -> StoredAcceptedBundle(prepared.bundle, prepared.operationBytes, prepared.operation) }
        val staged = next.stagedBundles.filterKeys { it !in base.stagedBundles }.values.toList()
        val unstaged = base.stagedBundles.keys.filterTo(mutableSetOf()) { it !in next.stagedBundles }
        val expected = next.copy(revision = base.revision + 1, transportProgress = nextProgress)
        val operations = accepted.map(PreparedStoredBundle::operation)
        inFlight = operations
        inFlightReduction = mergedReduction
        // A cancellation is reconciled inside commitRemote, which adopts the stored state or freezes the writer.
        val committed = try {
            commitReconciler.commitRemote(base, expected) {
                store.commitRemotePage(base, stored, staged, unstaged, next.clockState, progress, merged)
            }
        } finally {
            inFlight = emptyList()
            inFlightReduction = null
        }
        val adopted = committed?.takeIf { view.adopt(it, operations, mergedReduction) }
        if (adopted == null) freeze()
        return adopted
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

    /** The checkpoint operations of this writer, under its lock and over its state (ADR 0006 checkpoint amendment). */
    inner class Checkpoints {
        /**
         * Local compaction (bounded join phase 3; ADR 0006 local compaction amendment): replaces the accepted rows the
         * replica's state covers, older than the policy's window, with one authenticated base, in one transaction, and
         * adopts the reduction the compacted replica opens to. Nothing is committed unless the compacted replica
         * evaluates like this one; an uncertain commit freezes the writer like any other.
         */
        suspend fun compactReplica(policy: CompactionPolicy = CompactionPolicy.DEFAULT): CompactionOutcome {
            return mutex.withLock {
                if (state != WriterState.ACTIVE) return@withLock CompactionOutcome.NOT_READY
                val base = checkpoint
                val (outcome, plan) = planCompaction(base, view.reduction, cryptoProvider, transportKey, wallClock.currentEpochMillis(), policy)
                if (plan == null) return@withLock outcome
                val expected = plan.next.copy(revision = base.revision + 1)
                inFlightReduction = plan.reduction
                // A cancellation is reconciled inside commitRemote, which adopts the stored state or freezes the writer.
                val committed = try {
                    commitReconciler.commitRemote(base, expected) {
                        store.compact(base, plan.base, plan.dropped, plan.droppedExpiry)
                    }
                } finally {
                    inFlightReduction = null
                }
                val adopted = committed != null && view.adopt(committed, emptyList(), plan.reduction)
                if (adopted) {
                    CompactionOutcome.COMPACTED
                } else {
                    freeze()
                    CompactionOutcome.FAILED
                }
            }
        }

        /**
         * Merges an opened checkpoint in one transaction (ADR 0006 checkpoint amendment, "Merge"): its state, the
         * staged bundles of the authors it makes known (promoted with the same key, purged otherwise), its carried
         * bundles through ordinary validation, and its token as the transport progress. Any rejection commits nothing.
         */
        suspend fun mergeCheckpoint(opened: OpenedCheckpoint): CheckpointMergeResult {
            return mutex.withLock {
                if (state != WriterState.ACTIVE) return@withLock CheckpointMergeResult.Rejected(state.toRemoteFailure())
                val base = checkpoint
                val authors = opened.state.authors.map(CheckpointBundle::operation)
                val keys = authors.associate { author -> author.authorId to author.publicSigningKey }
                val conflicting = authors.any { author ->
                    view.reduction.authorKey(author.authorId).let { key -> key != null && key != author.publicSigningKey }
                }
                val progress = OpaqueTransportProgress.fromBytes(opened.state.token.copyBytes())
                // A checkpoint merged before is passed over, so an expired token past it walks instead (review R1).
                val held = base.checkpoints.any { merged -> merged.checkpointId == opened.checkpointId }
                if (conflicting || held || progress == null) {
                    return@withLock CheckpointMergeResult.Rejected(RemoteAcceptanceFailure.SEQUENCE_CONFLICT)
                }
                val merged = MergedCheckpoint(
                    opened.checkpointId,
                    opened.horizonMillis,
                    wallClock.currentEpochMillis(),
                    opened.signer,
                    opened.state,
                    opened.chunks,
                )
                val trial = base.reduction()
                trial.merge(authors, opened.state.entries)
                // Nothing is committed yet, so an inconsistent trial rejects the checkpoint and the writer stays usable.
                if (!trial.isConsistent) return@withLock CheckpointMergeResult.Rejected(RemoteAcceptanceFailure.SEQUENCE_CONFLICT)
                val known = base.stagedBundles.values.filter { stored -> stored.operation.authorId in keys }
                val promoted = known.filter { stored -> stored.operation.publicSigningKey == keys[stored.operation.authorId] }
                val start = base.copy(
                    stagedBundles = known.fold(base.stagedBundles) { staged, stored -> staged.removing(stored.operation.operationId) },
                    checkpoints = base.checkpoints.adding(merged),
                    clockState = advancePast(base.clockState, opened.state.greatestClock),
                )
                val carried = (
                    promoted.map(StoredStagedBundle::bundle) +
                        (opened.state.carried + opened.state.optional).map(CheckpointBundle::bundle)
                ).map(EncryptedBundle::copyBytes)
                val page = remoteApplier.applyPage(start, trial, carried, storeCovered = true)
                val rejection = page.rejection
                when {
                    rejection != null -> {
                        CheckpointMergeResult.Rejected(rejection)
                    }

                    commitRemoteState(page.next, page.accepted, progress, merged, trial) == null -> {
                        CheckpointMergeResult.Rejected(RemoteAcceptanceFailure.LOCAL_COMMIT_UNCERTAIN)
                    }

                    else -> {
                        CheckpointMergeResult.Merged
                    }
                }
            }
        }

        /**
         * Seals this replica's state as a checkpoint signed by this process's author (ADR 0006 checkpoint amendment;
         * phase 2b writing). Refused unless the replica is still at [expectedRevision], nothing is pending, this process
         * has authored, and its author is applied with its key. With [ownEarlier], this device's earlier incarnations,
         * the seal retires and prunes as a written checkpoint does; without it (the verification seam of phase 2a) it
         * carries every author and entry, with `H` at the greatest clock.
         */
        suspend fun sealCheckpoint(
            expectedRevision: Long,
            ownEarlier: Set<AuthorId>? = null,
        ): CheckpointSealResult {
            return mutex.withLock {
                val incarnation = authoringIncarnation
                val base = checkpoint
                val token = base.transportProgress?.copyBytes()
                val signerKey = incarnation?.let { view.reduction.authorKey(it.authorId) }
                val ready = state == WriterState.ACTIVE && base.revision == expectedRevision && base.pendingBundles.isEmpty() &&
                    incarnation != null && token != null && signerKey == incarnation.signingKey.publicKey
                if (!ready) return@withLock CheckpointSealResult.Refused
                val now = wallClock.currentEpochMillis()
                val sealable = checkpointState(
                    base,
                    view.reduction,
                    checkNotNull(token),
                    signer = checkNotNull(incarnation).authorId,
                    ownEarlier = ownEarlier.orEmpty(),
                    wallMillis = now.takeIf { ownEarlier != null },
                ) ?: return@withLock CheckpointSealResult.Refused
                val sealState = sealable.state
                val headName = checkpointCodec.headName(base.context, transportKey, now.floorDiv(DAY_MILLIS))
                val sealed = headName?.let { name ->
                    checkpointCodec.seal(
                        sealState,
                        sealable.horizonMillis,
                        checkNotNull(incarnation).authorId,
                        incarnation.signingKey,
                        transportKey,
                        base.context,
                        name,
                    )
                }
                when (sealed) {
                    is SealCheckpointResult.Success -> {
                        CheckpointSealResult.Sealed(
                            checkNotNull(headName),
                            sealed.chunks,
                            sealState.authors.size,
                            sealed.checkpointId,
                            sealable.horizonMillis,
                            sealState.retired.size,
                        )
                    }

                    else -> {
                        CheckpointSealResult.Refused
                    }
                }
            }
        }

        /** Whether a seal would have a signer and nothing pending: the local half of the writing rules. */
        val canSeal: Boolean
            get() = sealBlocker == null

        /** The first local rule a seal fails now, named for the diagnostic log; null when [canSeal]. */
        val sealBlocker: String?
            get() {
                val incarnation = authoringIncarnation ?: return "no-incarnation"
                val published = checkpoint
                return when {
                    state != WriterState.ACTIVE -> "writer-${state.name.lowercase()}"
                    published.pendingBundles.isNotEmpty() -> "pending-${published.pendingBundles.size}"
                    published.transportProgress == null -> "no-transport-progress"
                    view.reduction.authorKey(incarnation.authorId) != incarnation.signingKey.publicKey -> "signer-not-applied"
                    else -> null
                }
            }

        /** The horizon of the newest checkpoint this replica merged, or null. */
        val newestMergedHorizon: Long?
            get() {
                return checkpoint.checkpoints.maxOfOrNull { merged -> merged.horizonMillis }
            }

        /**
         * How many accepted operations have a clock after [horizonMillis]; every one when it is null, where a
         * compacted base stands for at least the default compaction minimum it dropped.
         */
        fun operationsAfter(horizonMillis: Long?): Int {
            val accepted = checkpoint.acceptedBundles.values
            if (horizonMillis == null) return accepted.size + if (checkpoint.base != null) CompactionPolicy.DEFAULT.minimumRows else 0
            return accepted.count { stored -> stored.operation.clock.physicalMillis > horizonMillis }
        }

        /** The head names of today's UTC day back [days] days, newest first: the writer's lookup. */
        fun recentHeadNames(days: Int): List<SyncIdentifier> {
            val today = wallClock.currentEpochMillis().floorDiv(DAY_MILLIS)
            return (today downTo today - days).mapNotNull { day -> checkpointCodec.headName(checkpoint.context, transportKey, day) }
        }

        /** The head record names to look up: the day after today's UTC day, then each day back 730 days. */
        fun checkpointHeadNames(): List<SyncIdentifier> {
            val today = wallClock.currentEpochMillis().floorDiv(DAY_MILLIS)
            return (today + 1 downTo today - CHECKPOINT_LOOKBACK_DAYS).mapNotNull { day ->
                checkpointCodec.headName(checkpoint.context, transportKey, day)
            }
        }

        fun readCheckpointHead(payload: ByteArray): CheckpointHead? {
            val bundle = EncryptedBundle.fromBytes(payload) ?: return null
            return (checkpointCodec.readHead(bundle, checkpoint.context, transportKey) as? ReadCheckpointHeadResult.Success)?.head
        }

        /** The checkpoint of [head] when [chunks], the head's envelope then each named chunk, pass every reader check. */
        fun openCheckpoint(
            head: CheckpointHead,
            chunks: List<ByteArray>,
        ): OpenedCheckpoint? {
            val bundles = chunks.map { bytes -> EncryptedBundle.fromBytes(bytes) ?: return null }
            val opened = checkpointCodec.open(head, bundles, checkpoint.context, transportKey, wallClock.currentEpochMillis())
            return (opened as? OpenCheckpointResult.Success)?.checkpoint
        }

        /** Whether the stored progress is still the token of the newest merged checkpoint, unused by any page. */
        val usesCheckpointToken: Boolean
            get() {
                val token = checkpoint.checkpoints.lastOrNull()?.state?.token ?: return false
                return checkpoint.transportProgress?.copyBytes()?.let(token::contentEquals) == true
            }
    }
}

/**
 * The writer's checkpoint and the reduction of its accepted operations. Only [adopt], under the writer's lock,
 * advances them; [published] pairs the checkpoint with its projection so a reader outside the lock never mixes two
 * commits.
 */
private class CheckpointView(
    initial: SyncReplicaSnapshot,
    reduction: ReplicaReduction,
) {
    var reduction = reduction
        private set

    @Volatile
    var published = PublishedCheckpoint(initial, reduction.projection())
        private set

    /**
     * Applies each of [candidates] that [next] holds to the reduction and publishes [next] with its projection;
     * false, publishing nothing, when the reduction then holds another number of operations than [next].
     */
    fun adopt(
        next: SyncReplicaSnapshot,
        candidates: List<SyncOperation>,
        merged: ReplicaReduction? = null,
    ): Boolean {
        // A merge adds a checkpoint and a compaction installs another base; either brings its own reduction.
        val replaced = next.checkpoints.size > published.checkpoint.checkpoints.size || next.base != published.checkpoint.base
        if (merged != null && replaced) reduction = merged
        candidates.forEach { operation ->
            if (operation.operationId in next.acceptedBundles) reduction.apply(operation)
        }
        if (reduction.size != next.acceptedBundles.size || !reduction.isConsistent) return false
        published = PublishedCheckpoint(next, reduction.projection())
        return true
    }
}

private class PublishedCheckpoint(
    val checkpoint: SyncReplicaSnapshot,
    val projection: SyncProjection,
)

internal sealed interface CheckpointSealResult {
    /** The chunks to save: each under its own name, the head (last) under [headName]. */
    class Sealed(
        val headName: SyncIdentifier,
        val chunks: List<CheckpointChunk>,
        val authors: Int,
        val checkpointId: SyncIdentifier,
        val horizonMillis: Long,
        val retired: Int,
    ) : CheckpointSealResult {
        override fun toString(): String {
            return "CheckpointSealResult.Sealed(redacted)"
        }
    }

    data object Refused : CheckpointSealResult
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
        var accepted = snapshot.acceptedBundles
        var pending = snapshot.pendingBundles
        bundles.forEach { prepared ->
            accepted = accepted.putting(
                prepared.operation.operationId,
                StoredAcceptedBundle(prepared.bundle, prepared.operationBytes, prepared.operation),
            )
            pending = pending.putting(prepared.operation.operationId, prepared.bundle)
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
    var accepted = acceptedBundles
    bundles.forEach { prepared ->
        accepted = accepted.putting(
            prepared.operation.operationId,
            StoredAcceptedBundle(prepared.bundle, prepared.operationBytes, prepared.operation),
        )
    }

    return copy(
        revision = revision + 1,
        clockState = nextClockState,
        acceptedBundles = accepted,
        stagedBundles = stagedBundleIdsToDelete.fold(stagedBundles) { staged, bundleId -> staged.removing(bundleId) },
        transportProgress = nextProgress ?: transportProgress,
    )
}

internal fun SyncReplicaSnapshot.expectedAfterStaged(
    bundle: PreparedStoredBundle,
    nextProgress: OpaqueTransportProgress?,
): SyncReplicaSnapshot {
    val staged = stagedBundles.putting(
        bundle.operation.operationId,
        StoredStagedBundle(bundle.bundle, bundle.operationBytes, bundle.operation),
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

private const val DAY_MILLIS = 86_400_000L
private const val CHECKPOINT_LOOKBACK_DAYS = 730L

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
    return operations.sortedBy { operation -> operation.clock }.fold(current) { state, operation -> advancePast(state, operation.clock) }
}
