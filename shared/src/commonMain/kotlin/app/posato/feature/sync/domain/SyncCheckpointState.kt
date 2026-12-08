package app.posato.feature.sync.domain

import app.posato.feature.sync.data.CHECKPOINT_HIGHEST_KIND
import app.posato.feature.sync.data.CheckpointBundle
import app.posato.feature.sync.data.CheckpointState
import app.posato.feature.sync.data.DurableClockState
import app.posato.feature.sync.data.ImmutableBytes
import app.posato.feature.sync.data.StoredStagedBundle
import app.posato.feature.sync.data.SyncReplicaSnapshot

/** Every operation a checkpoint of [snapshot] carries as a signed bundle, by id: rows, staging, merged checkpoints, base. */
internal fun carriedBundles(snapshot: SyncReplicaSnapshot): Map<BundleId, CheckpointBundle> {
    val merged = snapshot.checkpoints.flatMap { checkpoint -> with(checkpoint.state) { authors + carried + optional } } +
        snapshot.base?.state?.authors.orEmpty()
    val rows = snapshot.acceptedBundles.values.map { stored -> CheckpointBundle(stored.bundle, stored.operation) } +
        snapshot.stagedBundles.values.map { stored -> CheckpointBundle(stored.bundle, stored.operation) }
    return (merged + rows).associateBy { carried -> carried.operation.operationId }
}

/** A sealable checkpoint state and its horizon `H`. */
internal class SealableCheckpoint(
    val state: CheckpointState,
    val horizonMillis: Long,
)

/**
 * The state of [reduction] as a written checkpoint (ADR 0006 checkpoint amendment), or null past a format bound.
 *
 * Retirement: this device's earlier incarnations ([ownEarlier]) that the reduction holds, that are not [signer], and
 * that have no held or staged operation, and the retired ids of merged checkpoints that the reduction holds no author
 * of, leave the authors; each is listed as retired only while an entry still names it (an unnamed id changes nothing
 * for a reader). `H` is the smaller of [wallMillis] and the greatest clock's time; the entries are then pruned at `H`.
 */
internal fun checkpointState(
    snapshot: SyncReplicaSnapshot,
    reduction: ReplicaReduction,
    token: ByteArray,
    signer: AuthorId? = null,
    ownEarlier: Set<AuthorId> = emptySet(),
    wallMillis: Long? = null,
): SealableCheckpoint? {
    val bundles = carriedBundles(snapshot)
    val exported = reduction.checkpointExport.exportAuthors()
    val heldOperations = reduction.checkpointExport.heldOperations()
    val staged = snapshot.stagedBundles.values.map(StoredStagedBundle::operation)
    val busy = (heldOperations + staged).mapTo(HashSet(), SyncOperation::authorId)
    val exportedIds = exported.mapTo(HashSet(), SyncOperation::authorId)
    val ownRetiring = ownEarlier.filterTo(HashSet()) { id -> id in exportedIds && id != signer && id !in busy }
    val mergedRetired = snapshot.checkpoints.flatMap { merged -> merged.state.retired }
        .filterTo(HashSet()) { id -> reduction.authorKey(id) == null && id != signer }
    val authors = exported.filter { operation -> operation.authorId !in ownRetiring }
        .map { operation -> bundles[operation.operationId] ?: return null }
        .sortedBy { it.operation.authorId.value }
    val held = (heldOperations + staged)
        .map { operation -> bundles[operation.operationId] ?: return null }.sortedBy { it.operation.operationId.value }
    val optional = reduction.checkpointExport.optionalOperations().map { operation -> bundles[operation.operationId] ?: return null }
        .sortedBy { it.operation.operationId.value }
    if (held.size > SyncFormatLimits.MAX_STAGED_BUNDLES) return null
    val unpruned = reduction.checkpointExport.exportEntries()
    val clocks = unpruned.mapNotNull { entry -> entry.order?.clock } + (authors + held + optional).map { it.operation.clock }
    val greatest = clocks.maxOrNull() ?: return null
    val horizon = minOf(wallMillis ?: greatest.physicalMillis, greatest.physicalMillis)
    // Pruning keeps every entry at the greatest entry clock, so the greatest clock does not move.
    val entries = if (wallMillis == null) unpruned else pruneCheckpointEntries(unpruned, horizon)
    val named = entries.mapNotNullTo(HashSet()) { entry -> entry.order?.authorId }
    val retired = (ownRetiring + mergedRetired).filter { id -> id in named }.sortedBy(AuthorId::value)
    val state = CheckpointState(CHECKPOINT_HIGHEST_KIND, greatest, authors, retired, entries, held, optional, ImmutableBytes(token))
    return SealableCheckpoint(state, horizon)
}

/** The receive rule for one remote clock: past both the current clock and [clock]. */
internal fun advancePast(
    current: DurableClockState,
    clock: HybridLogicalClock,
): DurableClockState {
    if (current.isExhausted) return current
    val greater = maxOf(current.last, clock)
    val successor = greater.successor()
    return when {
        successor == null -> DurableClockState(greater, true)
        successor.successor() == null -> DurableClockState(successor, true)
        else -> DurableClockState(successor, false)
    }
}
