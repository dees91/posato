package app.posato.feature.schedules.host

import app.posato.feature.enforcement.EnforcementOutcome
import app.posato.feature.enforcement.EnforcementRequest
import app.posato.feature.enforcement.PauseItems
import app.posato.feature.enforcement.PauseLimits
import app.posato.feature.enforcement.ScheduleClaims
import app.posato.feature.enforcement.WebsiteBudget
import app.posato.feature.enforcement.nextBudgetChange
import app.posato.feature.schedules.data.LocalScheduleStore
import app.posato.feature.schedules.data.OccurrenceFact
import app.posato.feature.schedules.data.ScheduleHostUpdate
import app.posato.feature.schedules.data.ScheduleResult
import app.posato.feature.schedules.data.ScheduleSnapshot
import app.posato.feature.schedules.domain.OccurrenceKey
import app.posato.feature.schedules.domain.ScheduleBreak
import app.posato.feature.schedules.domain.ScheduleBreakRules
import app.posato.feature.schedules.domain.ScheduleOccurrence
import app.posato.feature.schedules.domain.ScheduleZone
import app.posato.feature.session.data.PartRetentionStore
import app.posato.feature.session.domain.SessionClock
import app.posato.feature.session.ui.SessionTargetsState
import app.posato.feature.session.ui.blocked
import app.posato.feature.session.ui.toFrozenStartSet
import app.posato.feature.sync.domain.PauseSetId
import app.posato.feature.targets.data.KeptApplication
import app.posato.feature.targets.data.LocalApplicationMappingsLoadResult
import app.posato.feature.targets.domain.BudgetWindow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.concurrent.Volatile

/** What the host needs besides the store; each piece is a port so the host is tested without a helper. */
internal class ScheduleHostPorts(
    val claims: ScheduleClaims,
    val gate: ScheduleStartGate,
    val hadConsent: () -> Boolean,
    /** The websites and this device's apps of a set; null is the default set. */
    val targets: suspend (PauseSetId?) -> SessionTargetsState,
    val maintenanceClosed: () -> Boolean,
    /** Paused-item changes, so a running pause restricts the current items within moments. */
    val targetChanges: Flow<Unit> = emptyFlow(),
    /** False where another process announces starts, such as the iPhone's monitor extension. */
    val announcesStarts: Boolean = true,
    /** Keys whose start another process already announced. */
    val announcedElsewhere: suspend () -> Set<OccurrenceKey> = { emptySet() },
    /** How much this device can pause at once. */
    val limits: PauseLimits = PauseLimits.MAC,
    /** What a running occurrence needs to keep pausing chosen apps after they leave every set (Mac only). */
    val keptApplications: suspend (Set<String>) -> List<KeptApplication> = { emptyList() },
    /** What a manual session pauses now, which the occurrences count toward the device's limits (Mac). */
    val occupied: () -> PauseItems = { PauseItems() },
    /** What each running occurrence has paused on this device; null keeps no retention. */
    val retention: PartRetentionStore? = null,
    /** True where the claims compose what each occurrence already holds themselves, so an empty request reaches them. */
    val claimsCompose: Boolean = false,
    /** Hands the plans, facts and running occurrences to whatever starts schedules while the app is closed. */
    val publish: suspend (ScheduleMonitorInput) -> Unit = {},
    /** Registers the return at a new break's end before the break is recorded (iPhone); false takes no break. */
    val armBreak: suspend (Long) -> Boolean = { true },
    /** The parts on a break that this device actually releases now; elsewhere every part on a break. */
    val coveredBreaks: suspend (Set<OccurrenceKey>) -> Set<OccurrenceKey> = { it },
    /** Records the history's days that became final by this instant; its failure never touches the pause. */
    val advanceHistory: suspend (Long) -> Unit = {},
    /** The budget windows this device keeps, admission decided (TARGETS-015). */
    val budgetWindows: suspend () -> List<BudgetWindow> = { emptyList() },
)

/**
 * Starts and ends scheduled pauses on this device while the process runs, with the window open or
 * closed. It evaluates at launch, every wall-clock minute, at the exact start and end of a break, and
 * whenever plans or facts change; the evaluations run one at a time, and each makes at most one attempt
 * to apply.
 */
internal class ScheduleHost(
    private val store: LocalScheduleStore,
    private val zone: ScheduleZone,
    private val clock: SessionClock,
    private val ports: ScheduleHostPorts,
    private val ticks: Flow<Unit> = minuteTicks(clock),
) : ScheduledPauses {
    private val mutablePause = MutableStateFlow<ScheduledPause?>(null)
    private val triggers = Channel<Unit>(Channel.CONFLATED)
    private val announced = MutableStateFlow<Set<Pair<OccurrenceKey, Int>>>(emptySet())
    private var unknownReads = 0
    private var notPausedYet = 0

    /** Whether this device releases a part on a break now, whoever composes the claims. */
    private var breakRunning = false
    private val mutableBudgets = MutableStateFlow<List<WebsiteBudget>>(emptyList())

    override val budgets: StateFlow<List<WebsiteBudget>> = mutableBudgets.asStateFlow()

    /** What the claims hold for the running occurrences, as last applied, for Session's window rows. */
    private var appliedRequest: EnforcementRequest? = null
    private val breakChange = MutableStateFlow<Long?>(null)

    @Volatile
    private var armFailedAt: Long? = null

    @Volatile
    private var reserved = PauseItems()
        set(value) {
            field = value
            ports.claims.reservedForBreak = value
        }

    private val mutableAnyEnabled = MutableStateFlow(false)

    override val pause: StateFlow<ScheduledPause?> = mutablePause.asStateFlow()

    /** The next instant a running break starts or ends, so a platform can wake the process exactly then. */
    val nextBreakChange: StateFlow<Long?> = breakChange.asStateFlow()

    /** Whether any schedule can start here; Quit asks first while one can. */
    val anyEnabled: StateFlow<Boolean> = mutableAnyEnabled.asStateFlow()

    override suspend fun run() {
        coroutineScope {
            launch { store.changes.collect { triggers.trySend(Unit) } }
            launch { ticks.collect { triggers.trySend(Unit) } }
            launch { ports.targetChanges.collect { triggers.trySend(Unit) } }
            // A break starts and ends at its exact instant, not at the next minute tick.
            launch {
                breakChange.collectLatest { at ->
                    at ?: return@collectLatest
                    sleepUntil(clock, at)
                    triggers.trySend(Unit)
                }
            }
            // Session says what is left at a window's end and at midnight, not at the next minute tick.
            launch {
                mutableBudgets.collectLatest { budgets ->
                    val now = clock.currentEpochMillis()
                    val at = nextBudgetChange(budgets, now, zone.instantOf(zone.localAt(now).date.plusDays(1), 0)) ?: return@collectLatest
                    sleepUntil(clock, at)
                    triggers.trySend(Unit)
                }
            }
            triggers.trySend(Unit)
            for (ignored in triggers) {
                // One failed evaluation must never stop the resident process; the next trigger tries again.
                try {
                    evaluate()
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (_: Exception) {
                    mutablePause.update { pause -> pause?.copy(state = ScheduledPauseState.RETRYING) }
                }
            }
        }
    }

    override val ownsNotices: Boolean
        get() = ports.announcesStarts

    /** What running parts on a break still hold here: it counts toward the limits but is not applied. */
    val reservedDuringBreak: PauseItems
        get() {
            return reserved
        }

    override val breaks: ScheduledBreaks = HostBreaks()

    override fun refresh() {
        triggers.trySend(Unit)
    }

    /** Ends the manual session's partner here: every occurrence running on this device, on every device that runs the same one. */
    override suspend fun endEarly(): Boolean {
        val keys = mutablePause.value?.keys.orEmpty()
        if (keys.isEmpty()) {
            return false
        }
        val now = clock.currentEpochMillis()
        val ended = store.recordFact(keys, OccurrenceFact.End, zone.localAt(now).date, workspaceId = null)
        triggers.trySend(Unit)
        return ended is ScheduleResult.Success
    }

    override suspend fun markAnnounced(
        keys: Set<OccurrenceKey>,
        bit: Int,
    ) {
        if (keys.isEmpty()) {
            return
        }
        // Kept in memory first, so an evaluation that read the pins before this write cannot announce again.
        announced.update { marks -> marks + keys.map { it to bit } }
        store.recordHost(ScheduleHostUpdate(notices = keys.associateWith { bit }))
        mutablePause.update { pause -> pause?.withoutAnnounced(announced.value) }
    }

    internal suspend fun evaluate() {
        ports.recordHistory(clock.currentEpochMillis())
        val snapshot = (store.read() as? ScheduleResult.Success)?.value ?: return
        mutableAnyEnabled.value = snapshot.runnable.any { it.enabled }
        val now = clock.currentEpochMillis()
        val step = ScheduleHostPolicy.step(snapshot, now, zone)
        // A pin that could not be written must not be swept with the retention the next compose holds for it.
        if (!step.update.isEmpty && store.recordHost(step.update) !is ScheduleResult.Success) {
            return
        }
        if (step.update.released.isNotEmpty()) {
            // A run that stopped is announced again when it starts again.
            announced.update { marks -> marks.filterNot { it.first in step.update.released }.toSet() }
        }
        val observed = (snapshot.facts.expired.keys + step.update.expired.keys - step.update.forgotten).associateWith { key ->
            maxOf(snapshot.facts.expired[key] ?: Long.MIN_VALUE, step.update.expired[key] ?: Long.MIN_VALUE)
        }
        breakChange.value = step.nextBreakChange
        // The previous reservation stays until its replacement exists, so the room it holds is never seen free.
        val facts = snapshot.facts.copy(expired = observed, breaksOver = snapshot.facts.breaksOver + step.update.breaksOver)
        val published = ScheduleMonitorInput(
            snapshot.copy(facts = facts, pins = step.pins),
            step.running,
            now,
            budgetWindows = ports.budgetWindows(),
            targets = ports.targets,
        )
        if (step.running.isEmpty()) {
            // Idempotent: it clears only a held claim, and retries a clear that failed. It runs before the monitor
            // sees the new table, so a pause an edit stopped is not reported as over.
            ports.claims.releaseSchedule()
            reserved = PauseItems()
            appliedRequest = null
            mutableBudgets.value = emptyList()
            ports.publish(published)
            unknownReads = 0
            mutablePause.value = null
            return
        }
        ports.publish(published)
        recordAnnouncedElsewhere(step.running.map { it.key }.toSet())
        val hadConsent = ports.hadConsent()
        // Where the claims compose themselves (the iPhone's monitor), they also leave out the parts on a break.
        val onBreak = if (ports.claimsCompose) emptySet() else step.onBreak
        breakRunning = ports.coveredBreaks(step.onBreak).isNotEmpty()
        // A held claim is kept current: paused items and the latest end may have changed since it was applied.
        val state = when {
            step.running.all { it.key in onBreak } -> rest(step.running, snapshot, onBreak)
            holdsRestrictions() -> apply(step.running, snapshot, onBreak)
            else -> attempt(step.running, snapshot, onBreak)
        }
        val parts = step.running.map { occurrence ->
            val plan = snapshot.schedules.firstOrNull { stored -> stored.plan.id == occurrence.key.schedule }?.plan
            ScheduledPart(occurrence.name, plan?.setId, occurrence.endEpochMillis, occurrence.key)
        }
        val pause = ScheduleHostPolicy.pause(step.running, step.pins, state, hadConsent)
            ?.copy(parts = parts, notPausedYet = notPausedYet, request = appliedRequest.takeIf { state == ScheduledPauseState.APPLIED })
            ?.copy(restingDomains = reserved.domains)
            ?.withBreak(step, now)
            ?.withoutAnnounced(announced.value)
        mutablePause.value = if (ports.announcesStarts) pause else pause?.copy(unannounced = emptySet())
    }

    /** The break as this device applies it: only parts whose return is registered here show as on a break. */
    private suspend fun ScheduledPause.withBreak(
        step: HostStep,
        now: Long,
    ): ScheduledPause {
        val shownOnBreak = ports.coveredBreaks(step.onBreak)
        val armFailed = armFailedAt?.let { now - it < ARM_RETRY_MILLIS } ?: false
        return copy(
            onBreak = shownOnBreak,
            breakEndEpochMillis = step.breakEndEpochMillis.takeIf { shownOnBreak.isNotEmpty() },
            breakUsed = step.breakUsed,
            breakArmFailed = armFailed && !step.breakUsed,
        )
    }

    /** Starts another process announced are marked like the host's own, so a relaunch never announces them. */
    private suspend fun recordAnnouncedElsewhere(running: Set<OccurrenceKey>) {
        val elsewhere =
            ports.announcedElsewhere().intersect(running) - announced.value.filter { it.second == ScheduleNotices.STARTED }.map { it.first }.toSet()
        if (elsewhere.isNotEmpty()) {
            markAnnounced(elsewhere, ScheduleNotices.STARTED)
        }
    }

    /** A held claim is checked each minute; a helper that lost it, or twice gave no answer, is applied again. */
    private suspend fun holdsRestrictions(): Boolean {
        val status = ports.claims.scheduleStatus()
        unknownReads = if (status == EnforcementOutcome.UNKNOWN) unknownReads + 1 else 0
        if (unknownReads >= UNKNOWN_READS_BEFORE_RETRY) {
            // Restrictions may still hold, so the claim is dropped without clearing; the next apply replaces them.
            ports.claims.forgetSchedule()
            unknownReads = 0
            return false
        }
        return status == EnforcementOutcome.APPLIED || status == EnforcementOutcome.UNKNOWN
    }

    private suspend fun attempt(
        running: List<ScheduleOccurrence>,
        snapshot: ScheduleSnapshot,
        onBreak: Set<OccurrenceKey>,
    ): ScheduledPauseState {
        val gate = if (ports.maintenanceClosed()) null else ports.gate.check()
        if (gate != StartGate.READY && onBreak.isEmpty()) {
            // Nothing is on a break, so nothing waits to return; parts on a break keep their reservation.
            reserved = PauseItems()
        }
        return when (gate) {
            null -> ScheduledPauseState.WAITING
            StartGate.READY -> apply(running, snapshot, onBreak)
            else -> gate.toState()
        }
    }

    /**
     * Every running part is on a break: nothing is asked of the helper and the start gate is not run, so a break
     * never reports setup by itself. What the parts hold is kept, and returns at the break's end.
     */
    private suspend fun rest(
        running: List<ScheduleOccurrence>,
        snapshot: ScheduleSnapshot,
        onBreak: Set<OccurrenceKey>,
    ): ScheduledPauseState {
        val now = clock.currentEpochMillis()
        val composed = composeScheduledRequest(running, snapshot, ports, onBreak, now, zone.localAt(now).date.epochDay.toInt())
        notPausedYet = composed.notPausedYet
        mutableBudgets.value = composed.budgets
        reserved = composed.reserved
        appliedRequest = null
        ports.claims.releaseSchedule()
        return ScheduledPauseState.APPLIED
    }

    private suspend fun apply(
        running: List<ScheduleOccurrence>,
        snapshot: ScheduleSnapshot,
        onBreak: Set<OccurrenceKey> = emptySet(),
    ): ScheduledPauseState {
        val now = clock.currentEpochMillis()
        val composed = composeScheduledRequest(running, snapshot, ports, onBreak, now, zone.localAt(now).date.epochDay.toInt())
        // Both reservations count while the claim changes; only the new one once the helper holds the request.
        reserved += composed.reserved
        // Where the claims compose themselves (the iPhone's monitor), only they know what waits for room.
        notPausedYet = if (ports.claimsCompose) 0 else composed.notPausedYet
        // A break lets no window be asked for, also where the claims leave out its parts themselves.
        mutableBudgets.value = if (breakRunning) composed.budgets.map(WebsiteBudget::blocked) else composed.budgets
        val request = composed.request
        if (!ports.claimsCompose && request.domains.isEmpty() && request.mappingIds.isEmpty()) {
            ports.claims.releaseSchedule()
            reserved = composed.reserved
            appliedRequest = null
            return ScheduledPauseState.APPLIED
        }
        val outcome = ports.claims.updateSchedule(request).outcome
        reserved = composed.reserved
        appliedRequest = request.takeIf { outcome == EnforcementOutcome.APPLIED }
        return when (outcome) {
            EnforcementOutcome.APPLIED -> ScheduledPauseState.APPLIED

            // The daemon also refuses the grant while another account has the console or the grant read had no answer.
            EnforcementOutcome.AUTHORIZATION_REQUIRED -> ports.gate.check().toState().takeIf { it != ScheduledPauseState.APPLIED }
                ?: ScheduledPauseState.RETRYING

            else -> if (ports.maintenanceClosed()) ScheduledPauseState.WAITING else ScheduledPauseState.RETRYING
        }
    }

    /** Take a break and End break for the occurrences running on this device. */
    private inner class HostBreaks : ScheduledBreaks {
        /** Unavailable while any running occurrence already used its break; the caller checks for a manual session. */
        override suspend fun start(minutes: Int): BreakStart {
            val keys = mutablePause.value?.keys.orEmpty()
            if (minutes !in ScheduleBreakRules.MINUTES || keys.isEmpty()) {
                return BreakStart.UNAVAILABLE
            }
            val snapshot = (store.read() as? ScheduleResult.Success)?.value ?: return BreakStart.FAILED
            if (keys.any { it in snapshot.facts.breaks }) {
                return BreakStart.UNAVAILABLE
            }
            val now = clock.currentEpochMillis()
            val taken = ScheduleBreak(now, minutes)
            // The return is registered before anything is recorded: a phone that cannot arm it takes no break anywhere.
            if (!ports.armBreak(taken.endEpochMillis)) {
                armFailedAt = now
                mutablePause.update { pause -> pause?.copy(breakArmFailed = true) }
                return BreakStart.CANNOT_ARM
            }
            armFailedAt = null
            val recorded = store.recordFact(keys, OccurrenceFact.Break(taken), zone.localAt(now).date, workspaceId = null)
            triggers.trySend(Unit)
            return if (recorded is ScheduleResult.Success) BreakStart.STARTED else BreakStart.FAILED
        }

        override suspend fun end(): Boolean {
            val keys = mutablePause.value?.onBreak.orEmpty()
            if (keys.isEmpty()) {
                return false
            }
            val now = clock.currentEpochMillis()
            val ended = store.recordFact(keys, OccurrenceFact.BreakEnd, zone.localAt(now).date, workspaceId = null)
            triggers.trySend(Unit)
            return ended is ScheduleResult.Success
        }
    }
}

/** Every evaluation also records the days that became final; that check never changes the pause. */
private suspend fun ScheduleHostPorts.recordHistory(nowEpochMillis: Long) {
    try {
        advanceHistory(nowEpochMillis)
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (_: Exception) {
        // A refused history write is tried again at the next evaluation.
    }
}

/** Sleeps until [at] on [clock], so a break starts and ends at its exact instant. */
private suspend fun sleepUntil(
    clock: SessionClock,
    at: Long,
) {
    var remaining = at - clock.currentEpochMillis()
    while (remaining > 0) {
        delay(remaining)
        remaining = at - clock.currentEpochMillis()
    }
}

private fun StartGate.toState(): ScheduledPauseState {
    return when (this) {
        StartGate.READY -> ScheduledPauseState.APPLIED
        StartGate.SETUP_REQUIRED -> ScheduledPauseState.SETUP_REQUIRED
        StartGate.OTHER_ACCOUNT -> ScheduledPauseState.WAITING
        StartGate.TRANSIENT -> ScheduledPauseState.RETRYING
    }
}

private fun ScheduledPause.withoutAnnounced(marks: Set<Pair<OccurrenceKey, Int>>): ScheduledPause {
    return copy(
        unannounced = unannounced.filterNot { (it to ScheduleNotices.STARTED) in marks }.toSet(),
        setupUnannounced = setupUnannounced.filterNot { (it to ScheduleNotices.SETUP_REQUIRED) in marks }.toSet(),
    )
}

/** The paused items a scheduled pause restricts: the websites, and the apps while apps are paused. */
internal class ScheduleSelection(
    val domains: List<String>,
    val mappingIds: List<String>,
)

internal fun SessionTargetsState.scheduleSelection(): ScheduleSelection {
    val frozen = toFrozenStartSet()
    val mappingIds = if (frozen.applicationCount != null) {
        (mappings as? LocalApplicationMappingsLoadResult.Success)?.snapshot?.mappings?.map { it.id.canonicalValue }.orEmpty()
    } else {
        emptyList()
    }
    return ScheduleSelection(frozen.domains, mappingIds)
}

/** The earliest-started occurrence names the request; it ends at the latest end. */
internal fun List<ScheduleOccurrence>.toRequest(targets: SessionTargetsState): EnforcementRequest {
    val first = first()
    val selection = targets.scheduleSelection()
    val date = first.key.date
    return EnforcementRequest(
        domains = selection.domains,
        mappingIds = selection.mappingIds,
        sessionId = "schedule-${first.key.schedule.hex}-${date.year}-${date.month}-${date.day}",
        sessionStartEpochMillis = first.startEpochMillis,
        sessionEndEpochMillis = maxOf { it.endEpochMillis },
    )
}

/** Wakes at each wall-clock minute, sleeping at most a minute of monotonic time, so a wake or a clock change is seen within a minute. */
internal fun minuteTicks(clock: SessionClock): Flow<Unit> {
    return flow {
        while (true) {
            val now = clock.currentEpochMillis()
            delay(minOf(MINUTE_MILLIS - now.mod(MINUTE_MILLIS) + TICK_SLACK_MILLIS, MINUTE_MILLIS))
            emit(Unit)
        }
    }
}

private const val MINUTE_MILLIS: Long = 60_000L
private const val TICK_SLACK_MILLIS: Long = 250L
private const val UNKNOWN_READS_BEFORE_RETRY: Int = 2

/** How long Take a break stays unavailable after this device could not register the break's return. */
private const val ARM_RETRY_MILLIS: Long = 60_000L
