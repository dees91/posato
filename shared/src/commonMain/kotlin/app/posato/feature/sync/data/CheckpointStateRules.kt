package app.posato.feature.sync.data

import app.posato.feature.sync.domain.HybridLogicalClock
import app.posato.feature.sync.domain.StateEntry
import app.posato.feature.sync.domain.SyncFormatLimits
import app.posato.feature.sync.domain.SyncIdentifier
import app.posato.feature.sync.domain.SyncOperationPayload
import app.posato.feature.sync.domain.startsBy

/** The structural rules a canonical encoding cannot express. */
internal fun checkpointStateFailure(state: CheckpointState): CheckpointFailure? {
    val clocks = state.entries.mapNotNull { entry -> entry.order?.clock } +
        (state.authors + state.carried + state.optional).map { carried -> carried.operation.clock }
    val wellFormed = hasWellFormedAuthorsAndEntries(state) && hasWellFormedBundles(state)
    return when {
        !wellFormed -> CheckpointFailure.INVALID_STATE
        state.highestKind > CHECKPOINT_HIGHEST_KIND -> CheckpointFailure.UNSUPPORTED_KIND
        state.token.copyBytes().size == 0 -> CheckpointFailure.MISSING_TOKEN
        clocks.maxOrNull() != state.greatestClock -> CheckpointFailure.CLOCK_MISMATCH
        else -> null
    }
}

/**
 * Whether [state] cannot be a compacted base (bounded join phase 3): a well-formed state of authors and entries
 * only, each retired author named by an entry, no carried or optional bundle or token, a highest kind at or below
 * this release's (a base an earlier release sealed stays authentic after the upgrade), its
 * greatest clock that of its entries and authors, [horizonMillis] not after that clock's time, and [clock] not
 * before it.
 */
internal fun replicaBaseStateFailure(
    state: CheckpointState,
    horizonMillis: Long,
    clock: HybridLogicalClock,
): Boolean {
    val clocks = state.entries.mapNotNull { entry -> entry.order?.clock } + state.authors.map { author -> author.operation.clock }
    val named = state.entries.mapNotNullTo(HashSet()) { entry -> entry.order?.authorId }
    return !hasWellFormedAuthorsAndEntries(state) ||
        !named.containsAll(state.retired) ||
        state.carried.isNotEmpty() ||
        state.optional.isNotEmpty() ||
        state.token.copyBytes().isNotEmpty() ||
        state.highestKind > CHECKPOINT_HIGHEST_KIND ||
        clocks.maxOrNull() != state.greatestClock ||
        horizonMillis !in 0..state.greatestClock.physicalMillis ||
        clock < state.greatestClock
}

internal fun checkpointHorizonFailure(
    horizonMillis: Long,
    greatestClock: HybridLogicalClock,
    readerNowMillis: Long,
): CheckpointFailure? {
    val valid = horizonMillis <= greatestClock.physicalMillis && horizonMillis <= readerNowMillis + MAX_HORIZON_LEAD_MILLIS
    return CheckpointFailure.INVALID_HORIZON.takeUnless { valid }
}

private fun hasWellFormedAuthorsAndEntries(state: CheckpointState): Boolean {
    val authorIds = state.authors.map { author -> author.operation.authorId }
    val orderedIds = state.entries.mapNotNull { entry -> entry.order?.operationId }
    return authorIds.isStrictlyAscending { id -> id.value } &&
        state.retired.isStrictlyAscending { id -> id.value } &&
        authorIds.none { id -> id in state.retired } &&
        orderedIds.toSet().size == orderedIds.size &&
        state.entries.all(::isValidEntry)
}

private fun hasWellFormedBundles(state: CheckpointState): Boolean {
    val optionalBytes = state.optional.sumOf { carried -> carried.bundle.copyBytes().size.toLong() }
    return state.carried.size <= SyncFormatLimits.MAX_STAGED_BUNDLES &&
        state.carried.isStrictlyAscending { carried -> carried.operation.operationId.value } &&
        state.optional.isStrictlyAscending { carried -> carried.operation.operationId.value } &&
        state.optional.all { carried -> carried.operation.payload is SyncOperationPayload.OptionalExtension } &&
        optionalBytes <= MAX_OPTIONAL_BYTES &&
        state.token.copyBytes().size <= MAX_TOKEN_BYTES
}

/** Kinds whose register needs the total order; the others are facts that hold whatever their order. */
private fun SyncOperationPayload.isOrderedEntry(): Boolean? {
    return when (this) {
        is SyncOperationPayload.DomainPresent,
        is SyncOperationPayload.DomainAbsent,
        is SyncOperationPayload.SetDomainWindow,
        is SyncOperationPayload.SetDomainBudget,
        is SyncOperationPayload.BudgetWindowOpen,
        is SyncOperationPayload.BudgetWindowClose,
        is SyncOperationPayload.PauseSetPut,
        is SyncOperationPayload.PauseSetDefault,
        is SyncOperationPayload.ApplicationPolicyPresent,
        SyncOperationPayload.ApplicationPolicyAbsent,
        is SyncOperationPayload.SessionStart,
        is SyncOperationPayload.SchedulePut,
        is SyncOperationPayload.ScheduleBreak -> true

        is SyncOperationPayload.PauseSetRemove,
        is SyncOperationPayload.ScheduleRemove,
        is SyncOperationPayload.SessionEnd,
        is SyncOperationPayload.ScheduleSkip,
        is SyncOperationPayload.ScheduleOccurrenceEnd,
        is SyncOperationPayload.ScheduleBreakEnd,
        SyncOperationPayload.PauseSetsEnabled -> false

        SyncOperationPayload.AuthorRegister,
        is SyncOperationPayload.OptionalExtension -> null
    }
}

private fun isValidEntry(entry: StateEntry): Boolean {
    val payload = entry.payload
    val explicitSet = when (payload) {
        is SyncOperationPayload.DomainPresent -> payload.setId != null
        is SyncOperationPayload.DomainAbsent -> payload.setId != null
        is SyncOperationPayload.SchedulePut -> payload.setId != null
        is SyncOperationPayload.SessionStart -> payload.setId != null
        else -> true
    }
    val startConsistent = entry.order?.let { order -> payload.startsBy(order.clock) } ?: true
    return explicitSet && startConsistent && payload.isOrderedEntry() == (entry.order != null)
}

private fun <T> List<T>.isStrictlyAscending(key: (T) -> SyncIdentifier): Boolean {
    return zipWithNext().all { (first, second) -> key(first) < key(second) }
}

private const val MAX_OPTIONAL_BYTES = 256L * 1_024
private const val MAX_TOKEN_BYTES = 16_384
private const val MAX_HORIZON_LEAD_MILLIS = 3_600_000L
