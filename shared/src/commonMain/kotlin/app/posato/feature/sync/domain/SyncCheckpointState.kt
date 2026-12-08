package app.posato.feature.sync.domain

import app.posato.feature.sync.data.CHECKPOINT_HIGHEST_KIND
import app.posato.feature.sync.data.CheckpointBundle
import app.posato.feature.sync.data.CheckpointState
import app.posato.feature.sync.data.DurableClockState
import app.posato.feature.sync.data.ImmutableBytes
import app.posato.feature.sync.data.StoredStagedBundle
import app.posato.feature.sync.data.SyncReplicaSnapshot

/** Every operation a checkpoint of [snapshot] carries as a signed bundle, by id: rows, staging, merged checkpoints. */
private fun carriedBundles(snapshot: SyncReplicaSnapshot): Map<BundleId, CheckpointBundle> {
    val merged = snapshot.checkpoints.flatMap { checkpoint -> with(checkpoint.state) { authors + carried + optional } }
    val rows = snapshot.acceptedBundles.values.map { stored -> CheckpointBundle(stored.bundle, stored.operation) } +
        snapshot.stagedBundles.values.map { stored -> CheckpointBundle(stored.bundle, stored.operation) }
    return (merged + rows).associateBy { carried -> carried.operation.operationId }
}

/** The state of [reduction] with every author, held and staged operation carried, or null past a format bound. */
internal fun checkpointState(
    snapshot: SyncReplicaSnapshot,
    reduction: ReplicaReduction,
    token: ByteArray,
): CheckpointState? {
    val bundles = carriedBundles(snapshot)
    val authors = reduction.checkpointExport.exportAuthors().map { operation -> bundles[operation.operationId] ?: return null }
        .sortedBy { it.operation.authorId.value }
    val held = (reduction.checkpointExport.heldOperations() + snapshot.stagedBundles.values.map(StoredStagedBundle::operation))
        .map { operation -> bundles[operation.operationId] ?: return null }.sortedBy { it.operation.operationId.value }
    val optional = reduction.checkpointExport.optionalOperations().map { operation -> bundles[operation.operationId] ?: return null }
        .sortedBy { it.operation.operationId.value }
    if (held.size > SyncFormatLimits.MAX_STAGED_BUNDLES) return null
    val entries = reduction.checkpointExport.exportEntries()
    val clocks = entries.mapNotNull { entry -> entry.order?.clock } + (authors + held + optional).map { it.operation.clock }
    val greatest = clocks.maxOrNull() ?: return null
    return CheckpointState(CHECKPOINT_HIGHEST_KIND, greatest, authors, emptyList(), entries, held, optional, ImmutableBytes(token))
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
