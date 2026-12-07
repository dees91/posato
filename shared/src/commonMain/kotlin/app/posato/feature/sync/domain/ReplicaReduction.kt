package app.posato.feature.sync.domain

import app.posato.feature.targets.domain.ApplicationPolicyName
import app.posato.feature.targets.domain.ExactDomain
import app.posato.feature.targets.domain.WebsiteWindow
import kotlinx.collections.immutable.mutate
import kotlinx.collections.immutable.persistentHashMapOf
import kotlinx.collections.immutable.persistentHashSetOf
import kotlinx.collections.immutable.persistentListOf

/**
 * The ADR 0006 reduction kept up to date one accepted operation at a time, in any arrival order (design
 * `sync-bounded-join-design.md`, section 2). Every rule but the domain cap keeps a per-key summary whose merge is
 * order-insensitive and idempotent, so [projection] equals [SyncReducer.reduce] over every operation applied so far.
 *
 * The domain cap is evaluated in total order, so a refusal depends on the history. A refusal needs 2,048 domains
 * already held and another one, so while at most 2,048 distinct domains have ever been present no delivery order
 * reaches it. Past that, and on a repeated (author, sequence), which a replica never stores, the state replays every
 * operation through [SyncReducer] for good.
 *
 * Not thread-safe: its owner serializes every call.
 */
internal class ReplicaReduction {
    private val operations = LinkedHashMap<BundleId, SyncOperation>()
    private val authors = HashMap<AuthorId, AuthorTrack>()
    private var replaying = false
    private val state = MergeableState()
    private var replayed: AuditedProjection? = null

    val size: Int
        get() {
            return operations.size
        }

    /** Adds one accepted operation; an operation already applied, by identifier, changes nothing. */
    fun apply(operation: SyncOperation) {
        if (operation.operationId in operations) return
        operations[operation.operationId] = operation
        replayed = null
        val track = authors.getOrPut(operation.authorId, ::AuthorTrack)
        if (operation.authorSequence in track.bySequence) {
            replaying = true
            return
        }
        track.bySequence[operation.authorSequence] = operation
        if (!replaying) releaseApplicable(track, operation)
    }

    fun projection(): SyncProjection {
        return if (replaying) replay().projection else state.projection()
    }

    /** Sessions with a start that is not behind its author's sequence gap, conflicted ones included. */
    fun applicableSessionStartIds(): Set<SessionId> {
        return if (replaying) replay().applicableSessionStartIds(operations.values) else state.applicableSessionIds
    }

    operator fun contains(operationId: BundleId): Boolean {
        return operationId in operations
    }

    /** Whether an accepted operation holds [sequence] of [authorId], applicable or behind a gap. */
    fun hasSequence(
        authorId: AuthorId,
        sequence: Long,
    ): Boolean {
        return authors[authorId]?.bySequence?.containsKey(sequence) == true
    }

    /** The author's accepted registration: its operation at sequence 1, when that is a registration. */
    fun registration(authorId: AuthorId): SyncOperation? {
        return authors[authorId]?.bySequence?.get(1L)?.takeIf { operation -> operation.payload == SyncOperationPayload.AuthorRegister }
    }

    override fun toString(): String {
        return "ReplicaReduction(redacted)"
    }

    /**
     * An author's operations apply from a registration at sequence 1 up to its first missing sequence, exactly as
     * [SyncReducer] selects them; a newly filled gap releases every operation it held.
     */
    private fun releaseApplicable(
        track: AuthorTrack,
        arrived: SyncOperation,
    ) {
        if (track.blocked || arrived.authorSequence != track.contiguous + 1) return
        var next: SyncOperation? = arrived
        while (next != null && !replaying) {
            if (next.authorSequence == 1L && next.payload != SyncOperationPayload.AuthorRegister) {
                track.blocked = true
                return
            }
            if (!state.apply(next)) replaying = true
            track.contiguous = next.authorSequence
            next = if (track.contiguous == Long.MAX_VALUE) null else track.bySequence[track.contiguous + 1]
        }
    }

    private fun replay(): AuditedProjection {
        return replayed ?: SyncReducer.reduceWithAudit(operations.values).also { replayed = it }
    }
}

private class AuthorTrack {
    val bySequence = HashMap<Long, SyncOperation>()
    var contiguous = 0L
    var blocked = false
}

/** The latest write to one (set, domain), its greatest removal, and its greatest kind 22. */
private class DomainRegister {
    var lastWrite: OperationOrder? = null
    var present = false
    var greatestAbsent: OperationOrder? = null
    var greatestWindow: OperationOrder? = null
    var window: WebsiteWindow? = null
    var ruled = false

    /** The kind 22 winner applies only when it orders after the website's greatest removal. */
    fun rule(): WebsiteWindow? {
        val winner = greatestWindow ?: return null
        val removal = greatestAbsent
        return window?.takeIf { removal == null || winner > removal }
    }
}

private class SetPuts(
    var earliest: OperationOrder,
    var greatest: OperationOrder,
    var name: String,
)

private class SchedulePuts(
    var earliest: OperationOrder,
    var greatest: OperationOrder,
    var put: SyncOperationPayload.SchedulePut,
)

private class BreakRegister(
    val startEpochMillis: Long,
    val minutes: Int,
    val order: OperationOrder,
)

/**
 * The per-key summaries of design section 2 for applicable operations, and the projection built from them. The
 * collections a projection shares are persistent and updated per operation, so building a projection after an
 * operation copies nothing that grows with the history; a set's websites are rebuilt only after one of them changed.
 */
private class MergeableState {
    private val domains = HashMap<PauseSetId, HashMap<ExactDomain, DomainRegister>>()
    private val everPresentDomains = HashSet<ExactDomain>()
    private val setPuts = HashMap<PauseSetId, SetPuts>()
    private var removedSets = persistentHashSetOf<PauseSetId>()
    private var chosenDefault: Pair<OperationOrder, PauseSetId>? = null
    private var pauseSetsEnabled = false
    private var policy: Pair<OperationOrder, ApplicationPolicyName?>? = null
    private val sessions = SessionSummaries()
    private val schedulePuts = HashMap<ScheduleSyncId, SchedulePuts>()
    private val facts = ScheduleFacts()

    private var setsDirty = true
    private val dirtyDomainSets = HashSet<PauseSetId>()
    private var schedulesDirty = true
    private var projection: SyncProjection? = null

    private var liveness = Liveness(emptyList(), emptySet(), null)
    private val setEntries = HashMap<PauseSetId, SynchronizedPauseSet>()
    private var schedules = Schedules(emptyList(), emptyList())

    val applicableSessionIds: Set<SessionId>
        get() {
            return sessions.applicableIds
        }

    /** Applies one applicable operation; false once more than 2,048 distinct domains were ever present. */
    fun apply(operation: SyncOperation): Boolean {
        projection = null
        val order = operation.order()
        when (val payload = operation.payload) {
            is SyncOperationPayload.DomainPresent -> {
                writeDomain(payload.setId ?: PauseSetId.FIRST, payload.domain, order, present = true)
                everPresentDomains += payload.domain
            }

            is SyncOperationPayload.DomainAbsent -> {
                writeDomain(payload.setId ?: PauseSetId.FIRST, payload.domain, order, present = false)
            }

            is SyncOperationPayload.SetDomainWindow -> {
                applyWindow(payload, order)
            }

            is SyncOperationPayload.ApplicationPolicyPresent -> {
                applyPolicy(order, payload.name)
            }

            SyncOperationPayload.ApplicationPolicyAbsent -> {
                applyPolicy(order, null)
            }

            is SyncOperationPayload.SessionStart -> {
                sessions.start(operation, payload)
            }

            is SyncOperationPayload.SessionEnd -> {
                sessions.end(payload.sessionId)
            }

            is SyncOperationPayload.PauseSetPut,
            is SyncOperationPayload.PauseSetRemove,
            is SyncOperationPayload.PauseSetDefault,
            SyncOperationPayload.PauseSetsEnabled -> {
                applySet(payload, order)
            }

            // A registration and the optional kinds change no state.
            else -> {
                applySchedule(payload, order)
            }
        }
        return everPresentDomains.size <= SyncFormatLimits.MAX_SYNCHRONIZED_DOMAINS
    }

    fun projection(): SyncProjection {
        projection?.let { return it }
        if (setsDirty) {
            liveness = liveness()
            setEntries.clear()
            dirtyDomainSets.clear()
            liveness.live.forEach { setId -> setEntries[setId] = setEntry(setId) }
            setsDirty = false
        }
        dirtyDomainSets.filter { setId -> setId in setEntries }.forEach { setId -> setEntries[setId] = setEntry(setId) }
        dirtyDomainSets.clear()
        if (schedulesDirty) {
            schedules = schedules()
            schedulesDirty = false
        }
        return SyncProjection(
            applicationPolicyName = policy?.second,
            eligibleSessionStarts = sessions.eligible,
            conflictedSessionIds = sessions.conflicted,
            schedules = schedules.live,
            removedScheduleIds = facts.removed,
            scheduleSkips = facts.skips,
            scheduleEnds = facts.ends,
            refusedSchedules = schedules.refused,
            scheduleBreaks = facts.breaks,
            scheduleBreakEnds = facts.breakEnds,
            pauseSets = liveness.live.sortedBy(PauseSetId::value).map(setEntries::getValue),
            removedPauseSetIds = removedSets,
            refusedPauseSetIds = liveness.refused,
            defaultPauseSetId = liveness.defaultSet,
            pauseSetsEnabled = pauseSetsEnabled,
            defaultChosen = chosenDefault != null,
        ).also { projection = it }
    }

    private fun writeDomain(
        setId: PauseSetId,
        domain: ExactDomain,
        order: OperationOrder,
        present: Boolean,
    ) {
        val register = domains.getOrPut(setId, ::HashMap).getOrPut(domain, ::DomainRegister)
        val last = register.lastWrite
        if (last == null || order > last) {
            register.lastWrite = order
            register.present = present
        }
        if (!present && register.greatestAbsent.let { it == null || order > it }) register.greatestAbsent = order
        dirtyDomainSets += setId
    }

    private fun applyWindow(
        payload: SyncOperationPayload.SetDomainWindow,
        order: OperationOrder,
    ) {
        val register = domains.getOrPut(payload.setId, ::HashMap).getOrPut(payload.domain, ::DomainRegister)
        if (register.greatestWindow.let { it == null || order > it }) {
            register.greatestWindow = order
            register.window = payload.window
        }
        register.ruled = true
        dirtyDomainSets += payload.setId
    }

    private fun applyPolicy(
        order: OperationOrder,
        name: ApplicationPolicyName?,
    ) {
        if (policy.let { it == null || order > it.first }) policy = order to name
    }

    private fun applySet(
        payload: SyncOperationPayload,
        order: OperationOrder,
    ) {
        when (payload) {
            is SyncOperationPayload.PauseSetPut -> {
                val puts = setPuts[payload.setId]
                if (puts == null) {
                    setPuts[payload.setId] = SetPuts(order, order, payload.name)
                } else {
                    if (order < puts.earliest) puts.earliest = order
                    if (order > puts.greatest) {
                        puts.greatest = order
                        puts.name = payload.name
                    }
                }
            }

            is SyncOperationPayload.PauseSetRemove -> {
                removedSets = removedSets.adding(payload.setId)
            }

            is SyncOperationPayload.PauseSetDefault -> {
                if (chosenDefault.let { it == null || order > it.first }) chosenDefault = order to payload.setId
            }

            else -> {
                pauseSetsEnabled = true
            }
        }
        setsDirty = true
    }

    private fun applySchedule(
        payload: SyncOperationPayload,
        order: OperationOrder,
    ) {
        when (payload) {
            is SyncOperationPayload.SchedulePut -> {
                val puts = schedulePuts[payload.scheduleId]
                if (puts == null) {
                    schedulePuts[payload.scheduleId] = SchedulePuts(order, order, payload)
                } else {
                    if (order < puts.earliest) puts.earliest = order
                    if (order > puts.greatest) {
                        puts.greatest = order
                        puts.put = payload
                    }
                }
                schedulesDirty = true
            }

            is SyncOperationPayload.ScheduleRemove -> {
                facts.remove(payload.scheduleId)
                schedulesDirty = true
            }

            else -> {
                facts.apply(payload, order)
            }
        }
    }

    /**
     * The first set holds a slot unless removed; every other set that is not removed takes a slot in the order of its
     * earliest put until the cap, and the rest are refused, as puts in total order would leave them.
     */
    private fun liveness(): Liveness {
        val firstLive = PauseSetId.FIRST !in removedSets
        val candidates = setPuts.entries
            .filter { (setId) -> setId != PauseSetId.FIRST && setId !in removedSets }
            .sortedBy { (_, puts) -> puts.earliest }
        val slots = SyncFormatLimits.MAX_PAUSE_SETS - if (firstLive) 1 else 0
        val admitted = candidates.take(slots.coerceAtLeast(0))
        val live = (if (firstLive) listOf(PauseSetId.FIRST) else emptyList()) + admitted.map { (setId) -> setId }
        val refused = candidates.drop(admitted.size).mapTo(mutableSetOf()) { (setId) -> setId }
        val chosen = chosenDefault?.second
        val defaultSet = when {
            chosen != null && chosen in live -> chosen
            firstLive -> PauseSetId.FIRST
            else -> admitted.firstOrNull()?.key
        }
        return Liveness(live, refused, defaultSet)
    }

    private fun setEntry(setId: PauseSetId): SynchronizedPauseSet {
        val registers = domains[setId].orEmpty()
        val present = registers.filterValues(DomainRegister::present).keys.sortedBy(ExactDomain::canonicalValue)
        val rules = present.mapNotNull { domain -> registers.getValue(domain).rule()?.let { window -> domain to window } }.toMap()
        val ruled = registers.filterValues(DomainRegister::ruled).keys.toSet()
        val name = setPuts[setId]?.name
        return SynchronizedPauseSet(setId, name, present, rules, ruled)
    }

    /** The first schedules by earliest put take the slots; each shows its greatest put. */
    private fun schedules(): Schedules {
        val candidates = schedulePuts.entries
            .filter { (scheduleId) -> scheduleId !in facts.removed }
            .sortedBy { (_, puts) -> puts.earliest }
        val live = candidates.take(SyncFormatLimits.MAX_SYNCHRONIZED_SCHEDULES)
        val refused = candidates.drop(live.size)
        return Schedules(live.toSynchronized(), refused.toSynchronized())
    }
}

/**
 * Session starts grouped by session: one start is eligible, two distinct operations quarantine the session, and an
 * end marks it whenever it arrives. The eligible list stays sorted by total order.
 */
private class SessionSummaries {
    private val firstStarts = HashMap<SessionId, SyncOperation>()
    private val ended = HashSet<SessionId>()
    var applicableIds = persistentHashSetOf<SessionId>()
        private set
    var conflicted = persistentHashSetOf<SessionId>()
        private set
    var eligible = persistentListOf<SynchronizedSessionStart>()
        private set

    fun start(
        operation: SyncOperation,
        payload: SyncOperationPayload.SessionStart,
    ) {
        val sessionId = payload.sessionId
        applicableIds = applicableIds.adding(sessionId)
        val first = firstStarts[sessionId]
        when {
            sessionId in conflicted -> {
                return
            }

            first != null -> {
                conflicted = conflicted.adding(sessionId)
                eligible = eligible.removingAt(indexOf(first.order()))
            }

            else -> {
                firstStarts[sessionId] = operation
                val start = SynchronizedSessionStart(
                    operation.operationId,
                    sessionId,
                    payload.startEpochMillis,
                    payload.mandatoryEndEpochMillis,
                    operation.order(),
                    sessionId in ended,
                    payload.setId ?: PauseSetId.FIRST,
                )
                val position = eligible.binarySearch { candidate -> candidate.order.compareTo(start.order) }
                eligible = eligible.addingAt(-(position + 1), start)
            }
        }
    }

    fun end(sessionId: SessionId) {
        if (!ended.add(sessionId)) return
        val first = firstStarts[sessionId]
        if (first != null && sessionId !in conflicted) {
            val index = indexOf(first.order())
            eligible = eligible.replacingAt(index, eligible[index].copy(isEnded = true))
        }
    }

    private fun indexOf(order: OperationOrder): Int {
        return eligible.binarySearch { candidate -> candidate.order.compareTo(order) }.also { index -> check(index >= 0) }
    }
}

/** Skips, ends, breaks, and break ends of schedules that are not removed; a removal drops a schedule's facts for good. */
private class ScheduleFacts {
    private val breakOrders = HashMap<ScheduleOccurrenceRef, BreakRegister>()
    var removed = persistentHashSetOf<ScheduleSyncId>()
        private set
    var skips = persistentHashSetOf<ScheduleOccurrenceRef>()
        private set
    var ends = persistentHashSetOf<ScheduleOccurrenceRef>()
        private set
    var breakEnds = persistentHashSetOf<ScheduleOccurrenceRef>()
        private set
    var breaks = persistentHashMapOf<ScheduleOccurrenceRef, SynchronizedBreak>()
        private set

    fun remove(scheduleId: ScheduleSyncId) {
        if (scheduleId in removed) return
        removed = removed.adding(scheduleId)
        skips = skips.removingAll { occurrence -> occurrence.scheduleId == scheduleId }
        ends = ends.removingAll { occurrence -> occurrence.scheduleId == scheduleId }
        breakEnds = breakEnds.removingAll { occurrence -> occurrence.scheduleId == scheduleId }
        breaks = breaks.mutate { map -> map.keys.removeAll { occurrence -> occurrence.scheduleId == scheduleId } }
    }

    fun apply(
        payload: SyncOperationPayload,
        order: OperationOrder,
    ) {
        val occurrence = payload.occurrence() ?: return
        if (occurrence.scheduleId in removed) return
        when (payload) {
            is SyncOperationPayload.ScheduleSkip -> skips = skips.adding(occurrence)
            is SyncOperationPayload.ScheduleOccurrenceEnd -> ends = ends.adding(occurrence)
            is SyncOperationPayload.ScheduleBreakEnd -> breakEnds = breakEnds.adding(occurrence)
            is SyncOperationPayload.ScheduleBreak -> applyBreak(payload, order)
            else -> return
        }
    }

    /** The earliest start wins, ties by total order. */
    private fun applyBreak(
        taken: SyncOperationPayload.ScheduleBreak,
        order: OperationOrder,
    ) {
        val current = breakOrders[taken.occurrence]
        val wins = current == null ||
            taken.startEpochMillis < current.startEpochMillis ||
            (taken.startEpochMillis == current.startEpochMillis && order < current.order)
        if (wins) {
            breakOrders[taken.occurrence] = BreakRegister(taken.startEpochMillis, taken.minutes, order)
            breaks = breaks.putting(taken.occurrence, SynchronizedBreak(taken.startEpochMillis, taken.minutes))
        }
    }
}

private fun SyncOperationPayload.occurrence(): ScheduleOccurrenceRef? {
    return when (this) {
        is SyncOperationPayload.ScheduleSkip -> occurrence
        is SyncOperationPayload.ScheduleOccurrenceEnd -> occurrence
        is SyncOperationPayload.ScheduleBreak -> occurrence
        is SyncOperationPayload.ScheduleBreakEnd -> occurrence
        else -> null
    }
}

private fun List<Map.Entry<ScheduleSyncId, SchedulePuts>>.toSynchronized(): List<SynchronizedSchedule> {
    return map { (_, puts) -> puts.put }
        .sortedBy { put -> put.scheduleId.value }
        .map { put ->
            SynchronizedSchedule(put.scheduleId, put.name, put.weekdays, put.startMinute, put.endMinute, put.enabled, put.setId ?: PauseSetId.FIRST)
        }
}

private class Liveness(
    val live: List<PauseSetId>,
    val refused: Set<PauseSetId>,
    val defaultSet: PauseSetId?,
)

private class Schedules(
    val live: List<SynchronizedSchedule>,
    val refused: List<SynchronizedSchedule>,
)
