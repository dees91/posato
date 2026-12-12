package app.posato.feature.sync.domain

import app.posato.feature.sync.data.CHECKPOINT_HIGHEST_KIND
import app.posato.feature.sync.data.CheckpointState
import app.posato.feature.sync.data.ImmutableBytes
import app.posato.feature.sync.data.ReplicaBase
import app.posato.feature.sync.data.ReplicaBaseCodec
import app.posato.feature.sync.data.SyncCryptoProvider
import app.posato.feature.sync.data.SyncReplicaSnapshot
import app.posato.feature.targets.domain.spentMinutes

/**
 * When a replica compacts (bounded join phase 3): only rows whose clock's time is at most `H` minus [keepRecentMillis],
 * and only when at least [minimumRows] of them can go.
 */
internal data class CompactionPolicy(
    val keepRecentMillis: Long,
    val minimumRows: Int,
) {
    companion object {
        /**
         * Rows of the last 8 days stay, so the checkpoint writer's count of operations since the newest known
         * checkpoint, at most 7 days back, stays exact; 200 rows make a compaction worth its transaction.
         */
        val DEFAULT = CompactionPolicy(keepRecentMillis = 8 * DAY_MILLIS, minimumRows = 200)

        /** A verification build switched on compacts every droppable row, so a device run need not wait 8 days. */
        val VERIFICATION = CompactionPolicy(keepRecentMillis = 0, minimumRows = 1)

        /** The launch environment variable that switches a verification build to [VERIFICATION]. */
        const val VERIFICATION_SWITCH = "POSATO_VERIFICATION_COMPACTION"
    }
}

/** What one compaction step did; for tests and the verification log, never shown. */
internal enum class CompactionOutcome {
    COMPACTED,

    /** The writer is not active, a bundle is pending, or the reduction cannot be merged into a base. */
    NOT_READY,

    /** Fewer droppable rows than the policy's minimum. */
    NOT_DUE,

    /** The base would exceed the checkpoint state bound, or could not be authenticated. */
    OVER_BOUND,

    /** The compacted replica would evaluate differently; nothing was committed. */
    DIVERGED,

    /** The commit failed; the writer froze and the next pass reopens it. */
    FAILED,
}

/** A compaction ready to commit: the replica after it (revision unchanged), and the reduction that replica opens to. */
internal class CompactionPlan(
    val next: SyncReplicaSnapshot,
    val base: ReplicaBase,
    val dropped: Set<BundleId>,
    val droppedExpiry: Set<SessionId>,
    val reduction: ReplicaReduction,
)

/**
 * Plans the compaction of [snapshot], whose reduction is [reduction] (bounded join phase 3; ADR 0006 local compaction
 * amendment). `N` is the smaller of [wallMillis] and the greatest clock's time, and the base's horizon `H` is `N`
 * minus [PRUNING_MARGIN_MILLIS]. The base is the reduction's state pruned at `H` as a written checkpoint is, with every
 * applied author and no retirement of its own. Dropped: accepted rows that apply, are not of an optional kind, are
 * not pending, and whose clock's time is at most `N` minus the policy's window; and terminal-expiry rows of
 * sessions the compacted replica no longer holds. The plan is returned only when the compacted replica passes the open
 * check and evaluates like this one: every projection field but the session and occurrence history, the
 * session candidate at [wallMillis], and the occurrence facts dated from the UTC day of `H` minus 9.
 */
internal fun planCompaction(
    snapshot: SyncReplicaSnapshot,
    reduction: ReplicaReduction,
    cryptoProvider: SyncCryptoProvider,
    transportKey: TransportKey,
    wallMillis: Long,
    policy: CompactionPolicy,
): Pair<CompactionOutcome, CompactionPlan?> {
    if (snapshot.pendingBundles.isNotEmpty() || !reduction.isConsistent || reduction.isReplaying) return CompactionOutcome.NOT_READY to null
    val export = reduction.checkpointExport
    val authors = export.exportAuthors()
    val entries = export.exportEntries()
    val greatest = (entries.mapNotNull { entry -> entry.order?.clock } + authors.map(SyncOperation::clock)).maxOrNull()
        ?: return CompactionOutcome.NOT_DUE to null
    val newest = minOf(wallMillis, greatest.physicalMillis).coerceAtLeast(0)
    // Pruning lags the newest time by a margin, so a clock that ran up to that far ahead and is set back keeps its facts.
    val horizon = (newest - PRUNING_MARGIN_MILLIS).coerceAtLeast(0)
    val dropped = droppableRows(snapshot, reduction, newest - policy.keepRecentMillis)
    if (dropped.size < policy.minimumRows || dropped.isEmpty()) return CompactionOutcome.NOT_DUE to null
    val bundles = carriedBundles(snapshot)
    val authorBundles = authors.map { operation -> bundles[operation.operationId] ?: return CompactionOutcome.NOT_READY to null }
    val pruned = pruneCheckpointEntries(entries, horizon, windowCutMillis = newest)
    // Entries of a merged checkpoint may name authors it retired; they stay named, as in that checkpoint.
    val authorIds = authors.mapTo(HashSet(), SyncOperation::authorId)
    val retired = pruned.mapNotNullTo(HashSet()) { entry -> entry.order?.authorId?.takeIf { id -> id !in authorIds } }.sortedBy(AuthorId::value)
    val empty = ImmutableBytes(ByteArray(0))
    val state = CheckpointState(CHECKPOINT_HIGHEST_KIND, greatest, authorBundles, retired, pruned, emptyList(), emptyList(), empty)
    val base = ReplicaBaseCodec(cryptoProvider).seal(snapshot.context, transportKey, horizon, snapshot.clockState.last, state)
        ?: return CompactionOutcome.OVER_BOUND to null
    val withoutRows = snapshot.copy(acceptedBundles = dropped.fold(snapshot.acceptedBundles) { rows, id -> rows.removing(id) }, base = base)
    val compacted = withoutRows.reduction()
    val held = compacted.applicableSessionStartIds()
    val droppedExpiry = snapshot.terminalExpiryFacts.filterTo(HashSet()) { sessionId -> sessionId !in held }
    val next = withoutRows.copy(terminalExpiryFacts = droppedExpiry.fold(snapshot.terminalExpiryFacts) { facts, id -> facts.removing(id) })
    // The same check every writer open makes, so a compaction never leaves a replica that cannot open.
    val agrees = compacted.isConsistent && compacted.size == next.acceptedBundles.size &&
        next.isAuthenticatedBy(cryptoProvider, transportKey, compacted) &&
        evaluatesAlike(reduction.projection(), snapshot.terminalExpiryFacts, compacted.projection(), next.terminalExpiryFacts, wallMillis, horizon) &&
        windowsAlike(reduction.projection(), compacted.projection(), newest)
    if (!agrees) return CompactionOutcome.DIVERGED to null
    return CompactionOutcome.COMPACTED to CompactionPlan(next, base, dropped, droppedExpiry, compacted)
}

/** Accepted rows that apply, are not of an optional kind, and whose clock's time is at most [latestMillis]. */
private fun droppableRows(
    snapshot: SyncReplicaSnapshot,
    reduction: ReplicaReduction,
    latestMillis: Long,
): Set<BundleId> {
    val export = reduction.checkpointExport
    val kept = (export.heldOperations() + export.optionalOperations()).mapTo(HashSet(), SyncOperation::operationId)
    return snapshot.acceptedBundles.values.map { stored -> stored.operation }
        .filter { operation -> operation.operationId !in kept && operation.clock.physicalMillis <= latestMillis }
        .mapTo(HashSet(), SyncOperation::operationId)
}

/** The self-check of [planCompaction]: what an evaluation at or after `H - 24 h` reads is the same. */
private fun evaluatesAlike(
    before: SyncProjection,
    beforeExpiry: Set<SessionId>,
    after: SyncProjection,
    afterExpiry: Set<SessionId>,
    wallMillis: Long,
    horizon: Long,
): Boolean {
    val firstDay = horizon.floorDiv(DAY_MILLIS) - OCCURRENCE_DAYS_KEPT
    return before.withoutHistory() == after.withoutHistory() &&
        before.recentStarts(horizon) == after.recentStarts(horizon) &&
        SyncReducer.describeSession(before, wallMillis, beforeExpiry) == SyncReducer.describeSession(after, wallMillis, afterExpiry) &&
        before.occurrenceFactsFrom(firstDay) == after.occurrenceFactsFrom(firstDay)
}

private fun SyncProjection.withoutHistory(): SyncProjection {
    return copy(
        eligibleSessionStarts = emptyList(),
        conflictedSessionIds = emptySet(),
        scheduleSkips = emptySet(),
        scheduleEnds = emptySet(),
        scheduleBreaks = emptyMap(),
        scheduleBreakEnds = emptySet(),
        budgetWindows = emptyList(),
    )
}

/** Per key and date from the base's window cut on: the same windows, admitted and closed alike, and the same minutes spent. */
private fun windowsAlike(
    before: SyncProjection,
    after: SyncProjection,
    newest: Long,
): Boolean {
    val firstDay = newest.floorDiv(DAY_MILLIS) - BUDGET_DAYS_COMPARED
    val kept = before.budgetWindows.filter { window -> window.date >= firstDay }
    val compacted = after.budgetWindows.filter { window -> window.date >= firstDay }
    val days = kept.map { window -> window.key to window.date }.toSet()
    return kept == compacted && days.all { (key, date) -> kept.spentMinutes(key, date) == compacted.spentMinutes(key, date) }
}

/** The eligible starts whose mandatory end is after `H - 72 h`, which pruning never leaves out. */
private fun SyncProjection.recentStarts(horizon: Long): Set<SynchronizedSessionStart> {
    return eligibleSessionStarts.filterTo(HashSet()) { start -> start.mandatoryEndEpochMillis > horizon - RECENT_SESSION_MILLIS }
}

private fun SyncProjection.occurrenceFactsFrom(firstDay: Long): List<Any> {
    fun ScheduleOccurrenceRef.kept(): Boolean = date.epochDay >= firstDay
    return listOf(
        scheduleSkips.filterTo(HashSet()) { it.kept() },
        scheduleEnds.filterTo(HashSet()) { it.kept() },
        scheduleBreaks.filterKeys { it.kept() },
        scheduleBreakEnds.filterTo(HashSet()) { it.kept() },
    )
}

private const val DAY_MILLIS = 86_400_000L
private const val RECENT_SESSION_MILLIS = 3 * DAY_MILLIS
private const val BUDGET_DAYS_COMPARED = 2

/** How far the base's horizon lags the newer of the wall clock and the greatest clock. */
internal const val PRUNING_MARGIN_MILLIS = 30 * DAY_MILLIS
