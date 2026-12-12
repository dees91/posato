package app.posato.feature.session.ui

import app.posato.feature.enforcement.BudgetStatus
import app.posato.feature.enforcement.WebsiteBudget
import app.posato.feature.enforcement.nextBudgetChange
import app.posato.feature.enforcement.reconciliationId
import app.posato.feature.notifications.OpenedWindow
import app.posato.feature.schedules.domain.ScheduleZone
import app.posato.feature.schedules.host.ScheduledPauses
import app.posato.feature.session.domain.LocalSessionStatus
import app.posato.feature.session.domain.SessionClock
import app.posato.feature.targets.data.BudgetOpenResult
import app.posato.feature.targets.data.DailyBudgets
import app.posato.feature.targets.domain.BudgetWindow
import app.posato.feature.targets.domain.websiteKey
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * Session's daily limits (TARGETS-015): what each budgeted website of the running pause says now, across a manual
 * session and a scheduled pause that may run together, and the actions that ask for a window or close one. A window
 * opened here is announced through [opened], so its close notice is scheduled at once.
 */
@Inject
@SingleIn(AppScope::class)
internal class SessionBudgets(
    private val daily: DailyBudgets,
    private val composition: SessionComposition,
    private val owner: SessionTransitionOwner,
    private val scheduled: ScheduledPauses,
    private val clock: SessionClock,
    private val zone: ScheduleZone,
) {
    private val mutableOpened = MutableSharedFlow<OpenedWindow>(extraBufferCapacity = OPENED_BUFFER)

    /** The windows asked for on this device, as they open. */
    val opened: SharedFlow<OpenedWindow> = mutableOpened.asSharedFlow()

    /** Each budgeted website of the running pause, one per website key; empty while no pause runs. */
    val budgets: Flow<List<WebsiteBudget>> = combine(
        owner.status,
        composition.composed,
        composition.budgets,
        scheduled.pause,
        scheduled.budgets,
    ) { status, composed, manual, pause, scheduledBudgets ->
        val session = (status as? LocalSessionStatus.Active)?.record?.sessionId?.reconciliationId()
        val manualRequest = composed?.takeIf { request -> session != null && request.sessionId == session }
        combinedBudgets(
            if (manualRequest != null) manual else emptyList(),
            manualRequest?.domains.orEmpty().toSet(),
            if (pause != null) scheduledBudgets else emptyList(),
            pause?.request?.domains.orEmpty().toSet(),
        )
    }.distinctUntilChanged()

    /** The windows this device keeps, admission decided, read again at each change and each new local date. */
    val windows: Flow<List<BudgetWindow>> = daily.current()

    /** The windows asked for here that have not ended, so a relaunch finds the notices it scheduled before. */
    suspend fun askedHere(): List<OpenedWindow> {
        return daily.askedHere().map { window ->
            val until = window.startEpochMillis + window.lengthMinutes * MINUTE_MILLIS
            OpenedWindow(window.id, websiteKey(window.domain), until, window.date, minutesLeft = 0)
        }
    }

    /** When what [budgets] says next changes by itself: an open window's end, or the next local midnight. */
    fun nextChange(budgets: List<WebsiteBudget>): Long? {
        val now = clock.currentEpochMillis()
        return nextBudgetChange(budgets, now, zone.instantOf(zone.localAt(now).date.plusDays(1), 0))
    }

    /**
     * Asks for [minutes] of [budget]'s website, or the rest with null. A window that opens is announced through
     * [opened] with the minutes left after it.
     */
    suspend fun open(
        budget: WebsiteBudget,
        minutes: Int?,
    ): BudgetOpenResult {
        val result = daily.open(budget, minutes)
        if (result is BudgetOpenResult.Opened) {
            val left = (budget.status as? BudgetStatus.MinutesLeft)?.minutes ?: 0
            // The rest asks for everything that is left; the window is dated by the instant it started.
            val length = minutes ?: left
            val date = zone.localAt(result.untilEpochMillis - length * MINUTE_MILLIS).date.epochDay.toInt()
            mutableOpened.emit(OpenedWindow(result.windowId, budget.key, result.untilEpochMillis, date, (left - length).coerceAtLeast(0)))
        }
        return result
    }

    /** Close now: the website's open window closes here and, once it syncs, on every device. */
    suspend fun close(key: String): Boolean {
        return daily.closeWebsite(key)
    }
}

/**
 * Applies the running session again at each instant what [budgets] says changes by itself, an open window's end or
 * midnight, so the helper receives the new plans and page minutes through Replace and Session refreshes (ADR 0004
 * TARGETS-015 amendment, **Evaluation triggers**). Runs while the session is hosted. It sleeps at most a minute of
 * monotonic time at once and reads the wall clock again, so a Mac that slept, or a clock or zone change, is caught
 * within a minute instead of after the time left before it.
 */
internal suspend fun SessionTransitionOwner.recomposeAtBudgetChanges(
    composition: SessionComposition,
    budgets: SessionBudgets,
    clock: SessionClock,
) {
    composition.budgets.collectLatest { current ->
        var at = budgets.nextChange(current) ?: return@collectLatest
        while (true) {
            val left = at - clock.currentEpochMillis()
            if (left > 0) {
                delay(left.coerceIn(BUDGET_REFRESH_MIN_MILLIS, BUDGET_RECHECK_MAX_MILLIS))
                continue
            }
            recompose(composition)
            delay(BUDGET_REFRESH_MIN_MILLIS)
            at = budgets.nextChange(composition.budgets.value) ?: return@collectLatest
        }
    }
}

/** A refresh that changed nothing, such as while the session applies, tries again after this long. */
private const val BUDGET_REFRESH_MIN_MILLIS: Long = 1_000L

/** The longest monotonic sleep before the wall clock is read again. */
private const val BUDGET_RECHECK_MAX_MILLIS: Long = 60_000L
private const val MINUTE_MILLIS: Long = 60_000L
private const val OPENED_BUFFER: Int = 8
