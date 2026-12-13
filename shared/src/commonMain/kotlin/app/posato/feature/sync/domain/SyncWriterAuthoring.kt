package app.posato.feature.sync.domain

/**
 * A break starts at the earlier of the press and the reserved clock's physical time, so a clock set back between
 * the press and the drain never yields a start that every decoder rejects. An earlier start only releases less. A
 * window never needs it: it is authored only when it starts by the reading the reserved clock is never before.
 */
internal fun SyncOperationPayload.clampedTo(clock: HybridLogicalClock): SyncOperationPayload {
    return if (this is SyncOperationPayload.ScheduleBreak && startEpochMillis > clock.physicalMillis) {
        copy(startEpochMillis = clock.physicalMillis)
    } else {
        this
    }
}

/** The identifier the caller chose for the operation: a window's, which names it everywhere. */
internal val LocalSyncMutation.chosenOperationId: SyncIdentifier?
    get() {
        return (this as? LocalSyncMutation.OpenBudgetWindow)?.windowId
    }

/** The payload of this mutation when the writer may author it at [nowEpochMillis], under an identifier it holds no operation of. */
internal fun LocalSyncMutation.authorablePayload(
    projection: SyncProjection,
    nowEpochMillis: Long,
    reduction: ReplicaReduction,
): SyncOperationPayload? {
    val operationId = chosenOperationId
    val payload = toPayload()?.takeIf { authored -> authored.isAuthorableIn(projection, nowEpochMillis) }
    return payload?.takeIf { operationId == null || BundleId(operationId) !in reduction }
}

/**
 * A window rule or a limit, or its clearing, is authored only for a website present in a live set of the writer's
 * projection, a window only when it starts by [nowEpochMillis], and a close only for a window open then.
 */
private fun SyncOperationPayload.isAuthorableIn(
    projection: SyncProjection,
    nowEpochMillis: Long,
): Boolean {
    return when (this) {
        is SyncOperationPayload.SetDomainWindow -> domain in projection.pauseSetDomains(setId)

        is SyncOperationPayload.SetDomainBudget -> domain in projection.pauseSetDomains(setId)

        is SyncOperationPayload.BudgetWindowOpen -> startEpochMillis <= nowEpochMillis

        is SyncOperationPayload.BudgetWindowClose -> projection.budgetWindows.any { window ->
            window.id == windowId.value &&
                window.isOpenAt(nowEpochMillis)
        }

        else -> true
    }
}
