package app.posato.feature.targets.data

import app.posato.feature.enforcement.BudgetStatus
import app.posato.feature.enforcement.WebsiteBudget
import app.posato.feature.enforcement.budgetWindowLength
import app.posato.feature.enforcement.openUntil
import app.posato.feature.schedules.domain.ScheduleZone
import app.posato.feature.session.domain.RandomSessionIdGenerator
import app.posato.feature.sync.domain.PauseSetId
import app.posato.feature.sync.domain.SyncIdentifier
import app.posato.feature.targets.domain.BudgetWindow
import app.posato.feature.targets.domain.DailyLimit
import app.posato.feature.targets.domain.ExactDomain
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow

/**
 * Registers this device's close of a budget window before the window is stored (TARGETS-015). The iPhone registers a
 * Device Activity for it, close before open; the other hosts close windows with their own clock and always accept.
 */
internal fun interface BudgetCloseRegistrar {
    /** Whether the close at [closeEpochMillis] is registered; false refuses the window and spends nothing. */
    suspend fun register(closeEpochMillis: Long): Boolean

    companion object {
        /** A host that closes windows with its own clock. */
        val ACCEPTING: BudgetCloseRegistrar = BudgetCloseRegistrar { true }
    }
}

/** What asking to save a daily limit did. */
internal enum class DailyLimitSave { SAVED, UNCHANGED, FAILED }

/** What asking for a window did: opened [windowId] until [untilEpochMillis], or nothing because none can open. */
internal sealed interface BudgetOpenResult {
    data class Opened(
        val windowId: SyncIdentifier,
        val untilEpochMillis: Long,
    ) : BudgetOpenResult

    data object Refused : BudgetOpenResult
}

/** A [window] asked for here, and the latest instant its close notice may be due, overlapping windows included. */
internal data class AskedBudgetWindow(
    val window: StoredBudgetWindow,
    val untilEpochMillis: Long,
) {
    override fun toString(): String {
        return "AskedBudgetWindow(redacted)"
    }
}

/**
 * The daily-limit actions of the application (TARGETS-015): set or clear a website's limit in a set, ask for a
 * window of a budgeted website, close one, and read the windows the plans and Session need. A window is asked for
 * with the status Session shows, which [app.posato.feature.enforcement.websiteBudgets] computed from the running
 * parts; it starts at the press, is dated by the device's date, and waits to be authored in the linked workspace.
 */
internal class DailyBudgets(
    private val policies: LocalTargetPolicyStore,
    private val windowStore: SqlBudgetWindowStore,
    private val zone: ScheduleZone,
    private val clock: () -> Long,
    private val workspaceId: suspend () -> ByteArray?,
    private val newWindowId: () -> SyncIdentifier = { RandomSessionIdGenerator.create().value },
    /** Asks the linked workspace for a pass, so a window or a close reaches the other devices at once. */
    private val onChanged: () -> Unit = {},
    /**
     * Registers this device's close of a window ending at the given instant before the window is stored; false
     * refuses the window and spends nothing. Only the iPhone registers anything (close before open); the other hosts
     * close a window with their own clock and always answer true.
     */
    private val reserveClose: suspend (Long) -> Boolean = { true },
) {
    /** Sets [canonicalDomain]'s limit in [setId], replacing its rule, or clears it with null. */
    suspend fun setLimit(
        setId: PauseSetId,
        canonicalDomain: String,
        limit: DailyLimit?,
    ): DailyLimitSave {
        val state = (policies.read() as? LocalPolicyResult.Success)?.value ?: return DailyLimitSave.FAILED
        val domain = ExactDomain.restore(canonicalDomain) ?: return DailyLimitSave.UNCHANGED
        val sets = state.sets.withBudget(setId, domain, limit) ?: return DailyLimitSave.UNCHANGED
        if (sets == state.sets) {
            return DailyLimitSave.UNCHANGED
        }
        return when (policies.replaceSets(state.revision, sets)) {
            is LocalPolicyResult.Success -> DailyLimitSave.SAVED
            is LocalPolicyResult.Failure -> DailyLimitSave.FAILED
        }
    }

    /** Asks for [askedMinutes] of [budget]'s website, or the rest with null, when its status lets a window open. */
    suspend fun open(
        budget: WebsiteBudget,
        askedMinutes: Int?,
    ): BudgetOpenResult {
        val left = (budget.status as? BudgetStatus.MinutesLeft)?.minutes ?: return BudgetOpenResult.Refused
        val length = budgetWindowLength(askedMinutes, left) ?: return BudgetOpenResult.Refused
        val now = clock()
        val until = now + length * MINUTE_MILLIS
        if (!reserveClose(until)) {
            return BudgetOpenResult.Refused
        }
        val window = StoredBudgetWindow(
            newWindowId(),
            budget.domain,
            now,
            zone.localAt(now).date.epochDay.toInt(),
            length,
            budget.limit,
            workspaceId = workspaceId(),
        )
        prune()
        windowStore.open(window)
        onChanged()
        return BudgetOpenResult.Opened(window.id, until)
    }

    /** Closes [windowId] when it is open now; the close reaches the workspace's other devices after the next pass. */
    suspend fun close(windowId: SyncIdentifier): Boolean {
        val open = windows().any { window -> window.id == windowId && window.isOpenAt(clock()) }
        if (open) {
            windowStore.close(windowId, workspaceId())
            onChanged()
        }
        return open
    }

    /** Close now: closes every window that holds the website [key] open now, on every device once it syncs. */
    suspend fun closeWebsite(key: String): Boolean {
        val now = clock()
        val open = windows().filter { window -> window.key == key && window.isOpenAt(now) }
        val workspace = workspaceId()
        open.forEach { window -> windowStore.close(window.id, workspace) }
        if (open.isNotEmpty()) {
            onChanged()
        }
        return open.isNotEmpty()
    }

    /** Every window this device keeps, admission decided, once those past retention are deleted. */
    suspend fun windows(): List<BudgetWindow> {
        prune()
        return windowStore.read().admitted()
    }

    /**
     * [windows] at each change and at each new local date, so a process that keeps running or resumes deletes what is
     * past retention without another window.
     */
    fun current(): Flow<List<BudgetWindow>> {
        return combine(windowStore.revision, localDates()) { _, _ -> windows() }
    }

    /**
     * The windows asked for here whose close notice may still be due, also those of an earlier run of the application.
     * Another device's overlapping window moves the notice to its own end, so each lasts until the end of the whole
     * interval. Closed and ignored windows count too: an earlier run may have scheduled the notice before it knew.
     */
    suspend fun askedHere(): List<AskedBudgetWindow> {
        val now = clock()
        val kept = windowStore.read().admitted().map { window -> window.copy(admitted = true, closed = false) }
        val ends = kept.associate { window -> window.id to openUntil(kept, window) }
        return windowStore.askedHere().mapNotNull { window ->
            ends[window.id]?.takeIf { until -> until > now }?.let { until -> AskedBudgetWindow(window, until) }
        }
    }

    private fun localDates(): Flow<Int> {
        return flow {
            while (true) {
                emit(zone.localAt(clock()).date.epochDay.toInt())
                delay(DATE_CHECK_MILLIS)
            }
        }.distinctUntilChanged()
    }

    /**
     * Deletes the windows dated before the local date minus two (ADR 0006 TARGETS-015 amendment, **Pruning**), also
     * while no workspace is linked and no sync pass runs.
     */
    private suspend fun prune() {
        windowStore.prune(zone.localAt(clock()).date.epochDay.toInt() - DAYS_KEPT)
    }
}

private const val MINUTE_MILLIS: Long = 60_000L

/** The longest monotonic sleep before the local date is read again, so a resumed process notices it within a minute. */
private const val DATE_CHECK_MILLIS: Long = 60_000L

/** Windows dated this many days before the local date are kept (ADR 0006 TARGETS-015 amendment, **Retention**). */
internal const val DAYS_KEPT: Int = 2
