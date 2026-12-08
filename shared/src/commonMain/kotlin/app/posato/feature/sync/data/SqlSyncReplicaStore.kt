package app.posato.feature.sync.data

import app.cash.sqldelight.async.coroutines.awaitAsList
import app.posato.core.database.PosatoDatabase
import app.posato.feature.sync.domain.AuthorId
import app.posato.feature.sync.domain.BundleId
import app.posato.feature.sync.domain.EncryptedBundle
import app.posato.feature.sync.domain.HybridLogicalClock
import app.posato.feature.sync.domain.KeyEpochId
import app.posato.feature.sync.domain.PublicSigningKey
import app.posato.feature.sync.domain.SessionId
import app.posato.feature.sync.domain.SyncContext
import app.posato.feature.sync.domain.SyncFormatLimits
import app.posato.feature.sync.domain.SyncIdentifier
import app.posato.feature.sync.domain.TransportEpochId
import app.posato.feature.sync.domain.WorkspaceId
import kotlinx.collections.immutable.toPersistentHashMap
import kotlinx.collections.immutable.toPersistentHashSet
import kotlinx.collections.immutable.toPersistentList
import kotlinx.collections.immutable.toPersistentMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlin.concurrent.Volatile

/**
 * The SQL replica. [open] reads and verifies every row and records their content summary in the state row; each
 * later call reads the state row alone and trusts the snapshot it last returned while that row is unchanged, so a
 * commit costs the rows it writes, not the history (bounded-join phase 1). Any other state row, or a summary
 * computed at another revision, makes the call read every row again; a summary that disagrees with the rows at its
 * own revision is corruption.
 */
internal class SqlSyncReplicaStore(
    private val database: PosatoDatabase,
    private val databaseDispatcher: CoroutineDispatcher,
    cryptoProvider: SyncCryptoProvider,
) : SyncReplicaStore {
    private val snapshotReader = SqlSnapshotReader(database)
    private val hasher = ReplicaContentHasher(cryptoProvider)

    /** The last snapshot a call returned and the state row it holds; set only after its transaction ended. */
    @Volatile
    private var cached: LoadedReplica? = null

    override suspend fun open(context: SyncContext): SyncStoreResult<SyncReplicaSnapshot> {
        return databaseCall {
            val existing = snapshotReader.readStateRows()
            if (existing.isEmpty()) {
                if (database.syncReplicaQueries.selectSyncReplicaResidue().awaitAsList().isNotEmpty()) {
                    failStore(SyncStoreFailure.CORRUPTION)
                }
                database.syncReplicaQueries.insertSyncReplicaState(
                    workspace_id = context.workspaceId.value.copyBytes(),
                    transport_epoch_id = context.transportEpochId.value.copyBytes(),
                    key_epoch_id = context.keyEpochId.value.copyBytes(),
                )
            }
            snapshotReader.readVerified(database, hasher, context)
        }
    }

    override suspend fun read(context: SyncContext): SyncStoreResult<SyncReplicaSnapshot> {
        return databaseCall {
            loadCurrent(context)
        }
    }

    override suspend fun acknowledgePublication(
        expectedCheckpoint: SyncReplicaSnapshot,
        bundleId: BundleId,
    ): SyncStoreResult<SyncReplicaSnapshot> {
        return mutate(expectedCheckpoint) { change ->
            change.deletePending(bundleId)
            change.advance(change.current.clockState, change.current.transportProgress)
        }
    }

    override suspend fun commitLocal(
        expectedCheckpoint: SyncReplicaSnapshot,
        bundles: List<PreparedStoredBundle>,
        clockState: DurableClockState,
    ): SyncStoreResult<SyncReplicaSnapshot> {
        return mutate(expectedCheckpoint) { change ->
            bundles.forEach { bundle ->
                change.insertAccepted(StoredAcceptedBundle(bundle.bundle, bundle.operationBytes, bundle.operation))
                change.insertPending(bundle.operation.operationId, bundle.bundle)
            }
            change.advance(clockState, change.current.transportProgress)
        }
    }

    override suspend fun commitRemotePage(
        expectedCheckpoint: SyncReplicaSnapshot,
        accepted: List<StoredAcceptedBundle>,
        staged: List<StoredStagedBundle>,
        unstaged: Set<BundleId>,
        clockState: DurableClockState,
        transportProgress: OpaqueTransportProgress?,
        merged: MergedCheckpoint?,
    ): SyncStoreResult<SyncReplicaSnapshot> {
        return mutate(expectedCheckpoint) { change ->
            merged?.let { checkpoint -> change.insertCheckpoint(checkpoint) }
            unstaged.forEach { bundleId -> change.deleteStaged(bundleId) }
            accepted.forEach { stored -> change.insertAccepted(stored) }
            staged.forEach { stored -> change.insertStaged(stored) }
            change.advance(clockState, transportProgress ?: change.current.transportProgress)
        }
    }

    override suspend fun commitTransportProgress(
        expectedCheckpoint: SyncReplicaSnapshot,
        transportProgress: OpaqueTransportProgress,
    ): SyncStoreResult<SyncReplicaSnapshot> {
        return mutate(expectedCheckpoint) { change ->
            change.advance(change.current.clockState, transportProgress)
        }
    }

    override suspend fun markTerminalExpiry(
        expectedCheckpoint: SyncReplicaSnapshot,
        sessionId: SessionId,
    ): SyncStoreResult<SyncReplicaSnapshot> {
        return mutate(expectedCheckpoint) { change ->
            change.insertTerminalExpiry(sessionId)
            change.advance(change.current.clockState, change.current.transportProgress)
        }
    }

    override suspend fun compact(
        expectedCheckpoint: SyncReplicaSnapshot,
        base: ReplicaBase,
        dropped: Set<BundleId>,
        droppedExpiry: Set<SessionId>,
    ): SyncStoreResult<SyncReplicaSnapshot> {
        return mutate(expectedCheckpoint) { change ->
            change.compactInto(base, dropped, droppedExpiry)
            change.advance(change.current.clockState, change.current.transportProgress)
        }
    }

    private suspend fun mutate(
        expectedCheckpoint: SyncReplicaSnapshot,
        mutation: suspend (ReplicaChange) -> LoadedReplica,
    ): SyncStoreResult<SyncReplicaSnapshot> {
        if (expectedCheckpoint.revision == Long.MAX_VALUE) {
            return SyncStoreResult.Failure(SyncStoreFailure.REVISION_EXHAUSTED)
        }

        return databaseCall {
            val current = loadCurrent(null)
            if (current.snapshot != expectedCheckpoint) {
                failStore(SyncStoreFailure.REVISION_CONFLICT)
            }
            mutation(ReplicaChange(database, hasher, current))
        }
    }

    /** The cached snapshot while the state row still matches it, otherwise every row read again. */
    private suspend fun loadCurrent(expectedContext: SyncContext?): LoadedReplica {
        val state = snapshotReader.readSingleStateRow()
        if (expectedContext != null && state.context != expectedContext) {
            failStore(SyncStoreFailure.WRONG_CONTEXT)
        }
        val known = cached
        return if (known != null && known.state == state && state.summaryRevision == state.revision) {
            known
        } else {
            snapshotReader.readVerified(database, hasher, state.context)
        }
    }

    private suspend fun databaseCall(block: suspend () -> LoadedReplica): SyncStoreResult<SyncReplicaSnapshot> {
        return withContext(databaseDispatcher) {
            try {
                val loaded = database.transactionWithResult { block() }
                cached = loaded
                SyncStoreResult.Success(loaded.snapshot)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (failure: SyncStoreException) {
                SyncStoreResult.Failure(failure.reason)
            } catch (_: Exception) {
                SyncStoreResult.Failure(SyncStoreFailure.STORAGE_FAILURE)
            }
        }
    }
}

/** A snapshot and the state row it was read or written with. */
private class LoadedReplica(
    val snapshot: SyncReplicaSnapshot,
    val state: StateRow,
)

/**
 * One transaction's change: each method writes a row only when it really changes one, and keeps the next snapshot
 * and the content summary in step with it.
 */
private class ReplicaChange(
    private val database: PosatoDatabase,
    private val hasher: ReplicaContentHasher,
    private val base: LoadedReplica,
) {
    val current: SyncReplicaSnapshot
        get() {
            return next
        }

    private var next = base.snapshot
    private var summary = base.state.summary ?: failStore(SyncStoreFailure.CORRUPTION)

    suspend fun insertAccepted(stored: StoredAcceptedBundle) {
        database.insertAccepted(stored.bundle, stored.operationBytes, stored.operation)
        next = next.copy(acceptedBundles = next.acceptedBundles.putting(stored.operation.operationId, stored))
        add(ReplicaRowKind.ACCEPTED, stored.operationBytes.copyBytes())
    }

    suspend fun insertPending(
        bundleId: BundleId,
        bundle: EncryptedBundle,
    ) {
        database.syncReplicaQueries.insertPendingBundle(bundle_id = bundleId.value.copyBytes(), bundle_bytes = bundle.copyBytes())
        next = next.copy(pendingBundles = next.pendingBundles.putting(bundleId, bundle))
        add(ReplicaRowKind.PENDING, bundleId.value.copyBytes())
    }

    suspend fun deletePending(bundleId: BundleId) {
        if (bundleId !in next.pendingBundles) return
        database.syncReplicaQueries.deletePendingBundle(bundleId.value.copyBytes())
        next = next.copy(pendingBundles = next.pendingBundles.removing(bundleId))
        remove(ReplicaRowKind.PENDING, bundleId.value.copyBytes())
    }

    suspend fun insertStaged(stored: StoredStagedBundle) {
        database.syncReplicaQueries.insertStagedBundle(
            bundle_id = stored.operation.operationId.value.copyBytes(),
            bundle_bytes = stored.bundle.copyBytes(),
            operation_bytes = stored.operationBytes.copyBytes(),
            author_id = stored.operation.authorId.value.copyBytes(),
            author_sequence = stored.operation.authorSequence,
            public_key = stored.operation.publicSigningKey.copyBytes(),
        )
        next = next.copy(stagedBundles = next.stagedBundles.putting(stored.operation.operationId, stored))
        add(ReplicaRowKind.STAGED, stored.operationBytes.copyBytes())
    }

    suspend fun deleteStaged(bundleId: BundleId) {
        val stored = next.stagedBundles[bundleId] ?: return
        database.syncReplicaQueries.deleteStagedBundle(bundleId.value.copyBytes())
        next = next.copy(stagedBundles = next.stagedBundles.removing(bundleId))
        remove(ReplicaRowKind.STAGED, stored.operationBytes.copyBytes())
    }

    suspend fun insertCheckpoint(merged: MergedCheckpoint) {
        val ordinal = next.checkpoints.size
        val content = merged.rowContent(ordinal) ?: failStore(SyncStoreFailure.CORRUPTION)
        database.syncReplicaQueries.insertCheckpoint(
            checkpoint_id = merged.checkpointId.copyBytes(),
            merge_ordinal = ordinal.toLong(),
            horizon = merged.horizonMillis,
            merged_at = merged.mergedAtMillis,
            signer_id = merged.signer.value.copyBytes(),
            chunk_bytes = encodeCheckpointChunks(merged.chunks),
            state_bytes = encodeStoredCheckpointState(merged.state) ?: failStore(SyncStoreFailure.CORRUPTION),
        )
        next = next.copy(checkpoints = next.checkpoints.adding(merged))
        add(ReplicaRowKind.CHECKPOINT, content)
    }

    /**
     * Replaces the stored base with [base] and deletes the [dropped] accepted rows and the [droppedExpiry] rows; a
     * dropped row that is absent or pending is corruption of the caller's plan.
     */
    suspend fun compactInto(
        base: ReplicaBase,
        dropped: Set<BundleId>,
        droppedExpiry: Set<SessionId>,
    ) {
        val content = base.rowContent() ?: failStore(SyncStoreFailure.CORRUPTION)
        next.base?.let { old -> remove(ReplicaRowKind.BASE, old.rowContent() ?: failStore(SyncStoreFailure.CORRUPTION)) }
        database.syncReplicaQueries.clearReplicaBase()
        database.syncReplicaQueries.insertReplicaBase(
            horizon = base.horizonMillis,
            hlc_physical = base.clock.physicalMillis,
            hlc_logical = base.clock.logicalCounter.toLong(),
            state_bytes = encodeStoredCheckpointState(base.state) ?: failStore(SyncStoreFailure.CORRUPTION),
            mac = base.mac.copyBytes(),
        )
        add(ReplicaRowKind.BASE, content)
        var accepted = next.acceptedBundles
        dropped.forEach { bundleId ->
            val stored = accepted[bundleId] ?: failStore(SyncStoreFailure.CORRUPTION)
            if (bundleId in next.pendingBundles) failStore(SyncStoreFailure.CORRUPTION)
            database.syncReplicaQueries.deleteAcceptedBundle(bundleId.value.copyBytes())
            accepted = accepted.removing(bundleId)
            remove(ReplicaRowKind.ACCEPTED, stored.operationBytes.copyBytes())
        }
        var expiry = next.terminalExpiryFacts
        droppedExpiry.filter { sessionId -> sessionId in expiry }.forEach { sessionId ->
            database.syncReplicaQueries.deleteTerminalExpiry(sessionId.value.copyBytes())
            expiry = expiry.removing(sessionId)
            remove(ReplicaRowKind.TERMINAL_EXPIRY, sessionId.value.copyBytes())
        }
        next = next.copy(base = base, acceptedBundles = accepted, terminalExpiryFacts = expiry)
    }

    suspend fun insertTerminalExpiry(sessionId: SessionId) {
        if (sessionId in next.terminalExpiryFacts) return
        database.syncReplicaQueries.insertTerminalExpiry(sessionId.value.copyBytes())
        next = next.copy(terminalExpiryFacts = next.terminalExpiryFacts.adding(sessionId))
        add(ReplicaRowKind.TERMINAL_EXPIRY, sessionId.value.copyBytes())
    }

    /** Advances the revision guarded by the expected one, with the summary of the rows as this change leaves them. */
    suspend fun advance(
        clockState: DurableClockState,
        transportProgress: OpaqueTransportProgress?,
    ): LoadedReplica {
        val expectedRevision = base.snapshot.revision
        val nextRevision = expectedRevision + 1
        val changed = database.syncReplicaQueries.advanceSyncReplicaState(
            next_revision = nextRevision,
            hlc_physical = clockState.last.physicalMillis,
            hlc_logical = clockState.last.logicalCounter.toLong(),
            hlc_exhausted = if (clockState.isExhausted) 1 else 0,
            transport_progress = transportProgress?.copyBytes(),
            content_rows = summary.rows,
            content_digest = summary.digest.copyBytes(),
            expected_revision = expectedRevision,
        )
        if (changed != 1L) {
            failStore(SyncStoreFailure.REVISION_CONFLICT)
        }
        val snapshot = next.copy(revision = nextRevision, clockState = clockState, transportProgress = transportProgress)
        val state = base.state.copy(
            revision = nextRevision,
            clockState = clockState,
            transportProgress = transportProgress,
            summaryRevision = nextRevision,
            summary = summary,
        )
        return LoadedReplica(snapshot, state)
    }

    private fun add(
        kind: ReplicaRowKind,
        content: ByteArray,
    ) {
        summary = ReplicaContentSummary(summary.rows + 1, summary.digest.plus(hasher.hash(kind, content)))
    }

    private fun remove(
        kind: ReplicaRowKind,
        content: ByteArray,
    ) {
        summary = ReplicaContentSummary(summary.rows - 1, summary.digest.minus(hasher.hash(kind, content)))
    }
}

private class SqlSnapshotReader(
    private val database: PosatoDatabase,
) {
    suspend fun rejectInvalidPersistedStorage() {
        if (database.syncReplicaQueries.selectInvalidSyncReplicaStorage().awaitAsList().isNotEmpty()) {
            failStore(SyncStoreFailure.CORRUPTION)
        }
    }

    suspend fun readSingleStateRow(): StateRow {
        val stateRows = readStateRows()
        if (stateRows.size != 1) {
            failStore(SyncStoreFailure.CORRUPTION)
        }
        return stateRows.single()
    }

    suspend fun readSnapshot(state: StateRow): SyncReplicaSnapshot {
        val accepted = readAcceptedBundles()
        val staged = readStagedBundles()
        val pending = readPendingBundles(accepted)
        val expiryFacts = readTerminalExpiryFacts()
        val checkpoints = readCheckpoints()
        val base = database.readReplicaBase()

        return SyncReplicaSnapshot(
            context = state.context,
            revision = state.revision,
            clockState = state.clockState,
            acceptedBundles = accepted.toPersistentHashMap(),
            stagedBundles = staged.toPersistentHashMap(),
            pendingBundles = pending.toPersistentMap(),
            terminalExpiryFacts = expiryFacts.toPersistentHashSet(),
            transportProgress = state.transportProgress,
            checkpoints = checkpoints.toPersistentList(),
            base = base,
        )
    }

    /** Merged checkpoints in merge order; their ordinals run from zero without a gap. */
    private suspend fun readCheckpoints(): List<MergedCheckpoint> {
        return database.syncReplicaQueries
            .selectCheckpoints { checkpointId, ordinal, horizon, mergedAt, signerId, chunkBytes, stateBytes ->
                val id = SyncIdentifier.fromUuidV4Bytes(checkpointId) ?: failStore(SyncStoreFailure.CORRUPTION)
                val signer = SyncIdentifier.fromUuidV4Bytes(signerId)?.let(::AuthorId) ?: failStore(SyncStoreFailure.CORRUPTION)
                val chunks = decodeCheckpointChunks(chunkBytes) ?: failStore(SyncStoreFailure.CORRUPTION)
                val state = decodeStoredCheckpointState(stateBytes) ?: failStore(SyncStoreFailure.CORRUPTION)
                ordinal to MergedCheckpoint(id, horizon, mergedAt, signer, state, chunks)
            }
            .awaitAsList()
            .also { rows -> if (rows.map { (ordinal) -> ordinal } != rows.indices.map(Int::toLong)) failStore(SyncStoreFailure.CORRUPTION) }
            .map { (_, merged) -> merged }
    }

    suspend fun readStateRows(): List<StateRow> {
        return database.syncReplicaQueries
            .selectSyncReplicaState {
                singleton,
                workspaceId,
                transportEpochId,
                keyEpochId,
                revision,
                physical,
                logical,
                exhausted,
                progress,
                summaryRevision,
                contentRows,
                contentDigest,
                ->
                val context = restoreContext(workspaceId, transportEpochId, keyEpochId)
                    ?: failStore(SyncStoreFailure.CORRUPTION)
                if (singleton != 1L) {
                    failStore(SyncStoreFailure.CORRUPTION)
                }
                if (physical !in 0..SyncFormatLimits.MAX_PHYSICAL_MILLIS) {
                    failStore(SyncStoreFailure.CORRUPTION)
                }
                if (
                    revision < 0 ||
                    logical !in 0..SyncFormatLimits.MAX_LOGICAL_COUNTER.toLong() ||
                    exhausted !in 0..1
                ) {
                    failStore(SyncStoreFailure.CORRUPTION)
                }
                StateRow(
                    context = context,
                    revision = revision,
                    clockState = DurableClockState(HybridLogicalClock(physical, logical.toInt()), exhausted == 1L),
                    transportProgress = progress?.let { bytes ->
                        OpaqueTransportProgress.fromBytes(bytes) ?: failStore(SyncStoreFailure.CORRUPTION)
                    },
                    summaryRevision = summaryRevision,
                    summary = restoreSummary(contentRows, contentDigest),
                )
            }
            .awaitAsList()
    }

    private suspend fun readAcceptedBundles(): Map<BundleId, StoredAcceptedBundle> {
        val rows = database.syncReplicaQueries
            .selectAcceptedBundles { bundleId, bundleBytes, operationBytes, authorId, sequence, publicKey, physical, logical ->
                restoreStoredAccepted(bundleId, bundleBytes, operationBytes, authorId, sequence, publicKey, physical, logical)
                    ?: failStore(SyncStoreFailure.CORRUPTION)
            }
            .awaitAsList()

        return rows.associateBy { stored -> stored.operation.operationId }
    }

    private suspend fun readStagedBundles(): Map<BundleId, StoredStagedBundle> {
        val rows = database.syncReplicaQueries
            .selectStagedBundles { bundleId, bundleBytes, operationBytes, authorId, sequence, publicKey ->
                restoreStoredStaged(bundleId, bundleBytes, operationBytes, authorId, sequence, publicKey)
                    ?: failStore(SyncStoreFailure.CORRUPTION)
            }
            .awaitAsList()

        return rows.associateBy { stored -> stored.operation.operationId }
    }

    private suspend fun readPendingBundles(accepted: Map<BundleId, StoredAcceptedBundle>,): Map<BundleId, EncryptedBundle> {
        val rows = database.syncReplicaQueries
            .selectPendingBundles { bundleId, bundleBytes ->
                val id = SyncIdentifier.fromUuidV4Bytes(bundleId)?.let(::BundleId)
                    ?: failStore(SyncStoreFailure.CORRUPTION)
                val acceptedBundle = accepted[id] ?: failStore(SyncStoreFailure.CORRUPTION)
                val bundle = EncryptedBundle.fromBytes(bundleBytes) ?: failStore(SyncStoreFailure.CORRUPTION)
                if (bundle != acceptedBundle.bundle) {
                    failStore(SyncStoreFailure.CORRUPTION)
                }
                id to bundle
            }
            .awaitAsList()

        return rows.toMap()
    }

    private suspend fun readTerminalExpiryFacts(): Set<SessionId> {
        return database.syncReplicaQueries
            .selectTerminalExpirySessions()
            .awaitAsList()
            .map { bytes -> SyncIdentifier.fromUuidV4Bytes(bytes)?.let(::SessionId) ?: failStore(SyncStoreFailure.CORRUPTION) }
            .toSet()
    }
}

private data class StateRow(
    val context: SyncContext,
    val revision: Long,
    val clockState: DurableClockState,
    val transportProgress: OpaqueTransportProgress?,
    val summaryRevision: Long?,
    val summary: ReplicaContentSummary?,
) {
    override fun toString(): String {
        return "StateRow(redacted)"
    }
}

/** No summary while either column is missing; a negative count or a digest of another length is corruption. */
private fun restoreSummary(
    rows: Long?,
    digest: ByteArray?,
): ReplicaContentSummary? {
    if (rows == null || digest == null) return null
    if (rows < 0 || digest.size != ContentDigest.BYTES) failStore(SyncStoreFailure.CORRUPTION)
    return ReplicaContentSummary(rows, ContentDigest(digest))
}

private fun restoreContext(
    workspaceId: ByteArray,
    transportEpochId: ByteArray,
    keyEpochId: ByteArray,
): SyncContext? {
    val workspace = SyncIdentifier.fromUuidV4Bytes(workspaceId)?.let(::WorkspaceId)
    val transportEpoch = SyncIdentifier.fromUuidV4Bytes(transportEpochId)?.let(::TransportEpochId)
    val keyEpoch = SyncIdentifier.fromUuidV4Bytes(keyEpochId)?.let(::KeyEpochId)

    return if (workspace != null && transportEpoch != null && keyEpoch != null) {
        SyncContext(workspace, transportEpoch, keyEpoch)
    } else {
        null
    }
}

private fun restoreStoredAccepted(
    bundleId: ByteArray,
    bundleBytes: ByteArray,
    operationBytes: ByteArray,
    authorId: ByteArray,
    sequence: Long,
    publicKey: ByteArray,
    physical: Long,
    logical: Long,
): StoredAcceptedBundle? {
    val operation = restoreStoredOperation(bundleId, operationBytes, authorId, sequence, publicKey, physical, logical)
    val bundle = EncryptedBundle.fromBytes(bundleBytes)

    return if (operation != null && bundle != null) {
        StoredAcceptedBundle(bundle, ImmutableBytes(operationBytes), operation)
    } else {
        null
    }
}

private fun restoreStoredStaged(
    bundleId: ByteArray,
    bundleBytes: ByteArray,
    operationBytes: ByteArray,
    authorId: ByteArray,
    sequence: Long,
    publicKey: ByteArray,
): StoredStagedBundle? {
    val operation = SyncOperationCodec.decode(operationBytes)
    val expectedBundleId = SyncIdentifier.fromUuidV4Bytes(bundleId)?.let(::BundleId)
    val expectedAuthorId = SyncIdentifier.fromUuidV4Bytes(authorId)?.let(::AuthorId)
    val expectedPublicKey = PublicSigningKey.fromBytes(publicKey)
    val identityMatches = operation != null && operation.operationId == expectedBundleId && operation.authorId == expectedAuthorId
    val authorMatches = operation?.publicSigningKey == expectedPublicKey && operation?.authorSequence == sequence

    val bundle = EncryptedBundle.fromBytes(bundleBytes) ?: return null

    return operation
        ?.takeIf { identityMatches && authorMatches && sequence > 1 }
        ?.let { StoredStagedBundle(bundle, ImmutableBytes(operationBytes), it) }
}

private fun restoreStoredOperation(
    bundleId: ByteArray,
    operationBytes: ByteArray,
    authorId: ByteArray,
    sequence: Long,
    publicKey: ByteArray,
    physical: Long,
    logical: Long,
): app.posato.feature.sync.domain.SyncOperation? {
    val operation = SyncOperationCodec.decode(operationBytes)
    val expectedBundleId = SyncIdentifier.fromUuidV4Bytes(bundleId)?.let(::BundleId)
    val expectedAuthorId = SyncIdentifier.fromUuidV4Bytes(authorId)?.let(::AuthorId)
    val expectedPublicKey = PublicSigningKey.fromBytes(publicKey)
    val identityMatches = operation != null && operation.operationId == expectedBundleId && operation.authorId == expectedAuthorId
    val authorMatches = operation?.authorSequence == sequence && operation.publicSigningKey == expectedPublicKey
    val clockMatches = operation?.clock?.physicalMillis == physical && operation.clock.logicalCounter.toLong() == logical

    return operation?.takeIf { identityMatches && authorMatches && clockMatches }
}

private class SyncStoreException(
    val reason: SyncStoreFailure,
) : Exception()

private fun failStore(reason: SyncStoreFailure): Nothing {
    throw SyncStoreException(reason)
}

private suspend fun PosatoDatabase.insertAccepted(
    bundle: EncryptedBundle,
    operationBytes: ImmutableBytes,
    operation: app.posato.feature.sync.domain.SyncOperation,
) {
    syncReplicaQueries.insertAcceptedBundle(
        bundle_id = operation.operationId.value.copyBytes(),
        bundle_bytes = bundle.copyBytes(),
        operation_bytes = operationBytes.copyBytes(),
        author_id = operation.authorId.value.copyBytes(),
        author_sequence = operation.authorSequence,
        public_key = operation.publicSigningKey.copyBytes(),
        hlc_physical = operation.clock.physicalMillis,
        hlc_logical = operation.clock.logicalCounter.toLong(),
    )
}

/** The compacted base, or null; a row that does not decode is corruption (its MAC is checked by the writer). */
private suspend fun PosatoDatabase.readReplicaBase(): ReplicaBase? {
    val rows = syncReplicaQueries
        .selectReplicaBase { horizon, physical, logical, stateBytes, mac ->
            val valid = physical in 0..SyncFormatLimits.MAX_PHYSICAL_MILLIS &&
                logical in 0..SyncFormatLimits.MAX_LOGICAL_COUNTER.toLong() &&
                horizon in 0..SyncFormatLimits.MAX_PHYSICAL_MILLIS &&
                mac.size == REPLICA_BASE_MAC_BYTES
            if (!valid) failStore(SyncStoreFailure.CORRUPTION)
            val state = decodeStoredCheckpointState(stateBytes) ?: failStore(SyncStoreFailure.CORRUPTION)
            ReplicaBase(horizon, HybridLogicalClock(physical, logical.toInt()), state, ImmutableBytes(mac))
        }
        .awaitAsList()
    if (rows.size > 1) failStore(SyncStoreFailure.CORRUPTION)
    return rows.singleOrNull()
}

/** Reads and checks every row, then records their summary unless the state row holds it for this revision. */
private suspend fun SqlSnapshotReader.readVerified(
    database: PosatoDatabase,
    hasher: ReplicaContentHasher,
    context: SyncContext,
): LoadedReplica {
    rejectInvalidPersistedStorage()
    val state = readSingleStateRow()
    if (state.context != context) {
        failStore(SyncStoreFailure.WRONG_CONTEXT)
    }
    val snapshot = readSnapshot(state)
    val summary = hasher.summarize(snapshot)
    val summaryRevision = state.summaryRevision
    // A summary from a later revision than the rows cannot come from any release.
    if (summaryRevision != null && summaryRevision > state.revision) failStore(SyncStoreFailure.CORRUPTION)
    if (summaryRevision == state.revision) {
        if (state.summary != summary) failStore(SyncStoreFailure.CORRUPTION)
        return LoadedReplica(snapshot, state)
    }
    database.syncReplicaQueries.writeSyncReplicaSummary(
        content_rows = summary.rows,
        content_digest = summary.digest.copyBytes(),
    )
    return LoadedReplica(snapshot, state.copy(summaryRevision = state.revision, summary = summary))
}
