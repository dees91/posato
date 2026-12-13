package app.posato.feature.sync.domain

import app.posato.feature.targets.domain.ApplicationPolicyName
import app.posato.feature.targets.domain.BudgetWindow
import app.posato.feature.targets.domain.DailyLimit
import app.posato.feature.targets.domain.ExactDomain
import app.posato.feature.targets.domain.WebsiteWindow
import app.posato.feature.targets.domain.admitBudgetWindows
import kotlinx.collections.immutable.mutate
import kotlinx.collections.immutable.persistentHashMapOf
import kotlinx.collections.immutable.persistentHashSetOf
import kotlinx.collections.immutable.persistentListOf

/**
 * One representative of a replica's state in a checkpoint (ADR 0006 checkpoint amendment): an operation payload with
 * its total order, or without one for a payload whose effect does not depend on order. Applying a state's entries to
 * an empty state rebuilds it exactly.
 */
internal data class StateEntry(
    val order: OperationOrder?,
    val payload: SyncOperationPayload,
) {
    override fun toString(): String {
        return "StateEntry(redacted)"
    }
}

/**
 * The ADR 0006 reduction kept up to date one accepted operation at a time, in any arrival order (design
 * `sync-bounded-join-design.md`, section 2). Every rule keeps a per-key summary whose merge is order-insensitive and
 * idempotent, so [projection] equals [SyncReducer.reduce] over every operation applied so far; the domain cap uses
 * reduction version 2, which depends on the final state alone.
 *
 * A merged checkpoint adds its entries and, per author, a covered sequence and key: operations up to it apply, and
 * the release of later ones starts above it. A repeated (author, sequence), which a replica never stores, makes a
 * replica without a checkpoint replay every operation through [SyncReducer] for good; with a checkpoint no replay is
 * possible, so the reduction reports itself inconsistent and the writer fails closed.
 *
 * Not thread-safe: its owner serializes every call.
 */
internal class ReplicaReduction {
    private val operations = LinkedHashMap<BundleId, SyncOperation>()
    private val authors = HashMap<AuthorId, AuthorTrack>()
    private var replaying = false
    private var merged = false
    private val state = MergeableState()
    private var replayed: AuditedProjection? = null

    /** The entries and operations a checkpoint of this reduction carries. */
    val checkpointExport = CheckpointExport()

    /** Whether a repeated (author, sequence) made this reduction replay every operation through [SyncReducer]. */
    val isReplaying: Boolean
        get() {
            return replaying
        }

    /** False once a repeated (author, sequence) or a conflicting checkpoint author met a merged checkpoint. */
    var isConsistent: Boolean = true
        private set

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
            if (merged) isConsistent = false else replaying = true
            return
        }
        track.bySequence[operation.authorSequence] = operation
        when {
            replaying -> return
            operation.authorSequence <= track.contiguous -> state.apply(operation.order(), operation.payload)
            else -> track.release(state)
        }
    }

    /**
     * Merges a checkpoint: its [entries], and per author the signed operation at its highest covered sequence
     * ([covered]). Callers reject an author whose key differs from one this reduction holds before merging.
     */
    fun merge(
        covered: List<SyncOperation>,
        entries: List<StateEntry>,
    ) {
        if (replaying) isConsistent = false
        merged = true
        replayed = null
        entries.forEach { entry -> state.apply(entry.order ?: UNORDERED, entry.payload) }
        covered.forEach(::mergeCovered)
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

    /** The author's key: its accepted registration's, or a merged checkpoint's. */
    fun authorKey(authorId: AuthorId): PublicSigningKey? {
        return authors[authorId]?.key()
    }

    /** The highest sequence of [authorId] a merged checkpoint covers; zero when none does. */
    fun coveredSequence(authorId: AuthorId): Long {
        return authors[authorId]?.covered?.authorSequence ?: 0L
    }

    override fun toString(): String {
        return "ReplicaReduction(redacted)"
    }

    /** Merges one covered author operation of a checkpoint: its key and covered sequence, and the operations it covers. */
    private fun mergeCovered(operation: SyncOperation) {
        val track = authors.getOrPut(operation.authorId, ::AuthorTrack)
        val key = track.key()
        val heldAtCovered = track.bySequence[operation.authorSequence]
        val conflicting = heldAtCovered != null && heldAtCovered.operationId != operation.operationId
        val keyDiffers = key != null && key != operation.publicSigningKey
        if (track.blocked || conflicting || keyDiffers) isConsistent = false
        if (track.covered.let { it == null || operation.authorSequence > it.authorSequence }) track.covered = operation
        if (operation.authorSequence > track.contiguous) {
            track.bySequence.filterKeys { sequence -> sequence > track.contiguous && sequence <= operation.authorSequence }
                .values
                .forEach { held -> state.apply(held.order(), held.payload) }
            track.contiguous = operation.authorSequence
            track.release(state)
        }
    }

    private fun replay(): AuditedProjection {
        return replayed ?: SyncReducer.reduceWithAudit(operations.values).also { replayed = it }
    }

    /** What a checkpoint of this reduction carries: its entries and, per author, the operations it holds. */
    inner class CheckpointExport {
        /** The entries that rebuild this state. */
        fun exportEntries(): List<StateEntry> {
            return state.export()
        }

        /** Per author with an applied prefix, the operation at its end: from the rows, or a merged checkpoint's. */
        fun exportAuthors(): List<SyncOperation> {
            return authors.values.filter { track -> !track.blocked && track.contiguous > 0 }.map { track ->
                track.bySequence[track.contiguous] ?: checkNotNull(track.covered).also { check(it.authorSequence == track.contiguous) }
            }
        }

        /** Accepted operations that do not apply: behind a sequence gap, or of an author whose first operation is not a registration. */
        fun heldOperations(): List<SyncOperation> {
            return authors.values.flatMap { track ->
                track.bySequence.values.filter { operation -> track.blocked || operation.authorSequence > track.contiguous }
            }
        }

        /** Applied operations of an optional kind, which no projection reads. */
        fun optionalOperations(): List<SyncOperation> {
            return authors.values.flatMap { track ->
                track.bySequence.values.filter { operation ->
                    !track.blocked && operation.authorSequence <= track.contiguous && operation.payload is SyncOperationPayload.OptionalExtension
                }
            }
        }
    }

    private companion object {
        /** The order given to entries whose effect does not depend on order; no rule compares it. */
        val UNORDERED = OperationOrder(HybridLogicalClock(0, 0), AuthorId(SyncIdentifier.zero()), BundleId(SyncIdentifier.zero()))
    }
}

private class AuthorTrack {
    val bySequence = HashMap<Long, SyncOperation>()
    var contiguous = 0L
    var blocked = false
    var covered: SyncOperation? = null

    fun key(): PublicSigningKey? {
        val registration = bySequence[1L]?.takeIf { operation -> operation.payload == SyncOperationPayload.AuthorRegister }
        return registration?.publicSigningKey ?: covered?.publicSigningKey
    }

    /**
     * An author's operations apply from a registration at sequence 1, or from a merged checkpoint's covered
     * sequence, up to the first missing sequence, exactly as [SyncReducer] selects them; a newly filled gap releases
     * every operation it held.
     */
    fun release(state: MergeableState) {
        if (blocked) return
        while (contiguous < Long.MAX_VALUE) {
            val next = bySequence[contiguous + 1] ?: return
            if (next.authorSequence == 1L && next.payload != SyncOperationPayload.AuthorRegister) {
                blocked = true
                return
            }
            state.apply(next.order(), next.payload)
            contiguous = next.authorSequence
        }
    }
}

/** The latest write to one (set, domain), its greatest removal, and the greatest of its kinds 22 and 23 (one register). */
private class DomainRegister {
    var lastWrite: OperationOrder? = null
    var present = false
    var greatestAbsent: OperationOrder? = null
    var greatestRule: OperationOrder? = null
    var rule: SyncOperationPayload? = null
    var ruled = false

    /** Its last write, its greatest removal, and its register's winner, each once. */
    fun entries(
        setId: PauseSetId,
        domain: ExactDomain,
    ): List<StateEntry> {
        val entries = mutableListOf<StateEntry>()
        lastWrite?.let { order ->
            val payload = if (present) SyncOperationPayload.DomainPresent(domain, setId) else SyncOperationPayload.DomainAbsent(domain, setId)
            entries += StateEntry(order, payload)
        }
        greatestAbsent?.takeIf { order -> order != lastWrite }?.let { order ->
            entries += StateEntry(order, SyncOperationPayload.DomainAbsent(domain, setId))
        }
        greatestRule?.let { order -> rule?.let { payload -> entries += StateEntry(order, payload) } }
        return entries
    }

    /** The kind 22 winner applies only when it orders after the website's greatest removal. */
    fun window(): WebsiteWindow? {
        return (applicableRule() as? SyncOperationPayload.SetDomainWindow)?.window
    }

    /** The kind 23 winner, under the same removal rule. */
    fun limit(): DailyLimit? {
        return (applicableRule() as? SyncOperationPayload.SetDomainBudget)?.limit
    }

    private fun applicableRule(): SyncOperationPayload? {
        val winner = greatestRule ?: return null
        val removal = greatestAbsent
        return rule?.takeIf { removal == null || winner > removal }
    }
}

/**
 * Kinds 24 and 25 as grow-only sets: every window by its operation, and per window the greatest close naming it,
 * held while its window has not arrived. Admission reads the windows alone, in total order.
 */
private class BudgetFacts {
    private val opens = HashMap<BundleId, Pair<OperationOrder, SyncOperationPayload.BudgetWindowOpen>>()
    private val closes = HashMap<BundleId, OperationOrder>()
    private var windows: List<BudgetWindow>? = emptyList()

    fun apply(
        order: OperationOrder,
        payload: SyncOperationPayload,
    ) {
        when (payload) {
            is SyncOperationPayload.BudgetWindowOpen -> open(order, payload)
            is SyncOperationPayload.BudgetWindowClose -> close(order, payload.windowId)
            else -> return
        }
    }

    private fun open(
        order: OperationOrder,
        payload: SyncOperationPayload.BudgetWindowOpen,
    ) {
        if (order.operationId in opens) return
        opens[order.operationId] = order to payload
        windows = null
    }

    private fun close(
        order: OperationOrder,
        windowId: BundleId,
    ) {
        val held = closes[windowId]
        if (held != null && held >= order) return
        closes[windowId] = order
        windows = null
    }

    fun windows(): List<BudgetWindow> {
        windows?.let { return it }
        val ordered = opens.values.sortedBy { (order) -> order }.map { (order, payload) ->
            payload.toBudgetWindow(order.operationId, order.operationId in closes)
        }
        return admitBudgetWindows(ordered).also { windows = it }
    }

    fun export(): List<StateEntry> {
        return opens.values.map { (order, payload) -> StateEntry(order, payload) } +
            closes.map { (windowId, order) -> StateEntry(order, SyncOperationPayload.BudgetWindowClose(windowId)) }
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
    private val setPuts = HashMap<PauseSetId, SetPuts>()
    private var removedSets = persistentHashSetOf<PauseSetId>()
    private var chosenDefault: Pair<OperationOrder, PauseSetId>? = null
    private var pauseSetsEnabled = false
    private var policy: Pair<OperationOrder, ApplicationPolicyName?>? = null
    private val sessions = SessionSummaries()
    private val schedulePuts = HashMap<ScheduleSyncId, SchedulePuts>()
    private val facts = ScheduleFacts()
    private val budgets = BudgetFacts()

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

    /** Applies one applicable operation, or one checkpoint entry; applying the same one again changes nothing. */
    fun apply(
        order: OperationOrder,
        payload: SyncOperationPayload,
    ) {
        projection = null
        when (payload) {
            is SyncOperationPayload.DomainPresent -> {
                writeDomain(payload.setId ?: PauseSetId.FIRST, payload.domain, order, present = true)
            }

            is SyncOperationPayload.DomainAbsent -> {
                writeDomain(payload.setId ?: PauseSetId.FIRST, payload.domain, order, present = false)
            }

            is SyncOperationPayload.SetDomainWindow,
            is SyncOperationPayload.SetDomainBudget -> {
                applyRule(payload, order)
            }

            is SyncOperationPayload.BudgetWindowOpen,
            is SyncOperationPayload.BudgetWindowClose -> {
                budgets.apply(order, payload)
            }

            is SyncOperationPayload.ApplicationPolicyPresent -> {
                applyPolicy(order, payload.name)
            }

            SyncOperationPayload.ApplicationPolicyAbsent -> {
                applyPolicy(order, null)
            }

            is SyncOperationPayload.SessionStart -> {
                sessions.start(order, payload)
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
    }

    /** The smallest set of entries whose application to an empty state rebuilds this one. */
    fun export(): List<StateEntry> {
        val entries = mutableListOf<StateEntry>()
        domains.forEach { (setId, registers) ->
            registers.forEach { (domain, register) -> entries += register.entries(setId, domain) }
        }
        setPuts.forEach { (setId, puts) ->
            val put = SyncOperationPayload.PauseSetPut(setId, puts.name)
            entries += StateEntry(puts.greatest, put)
            if (puts.earliest != puts.greatest) entries += StateEntry(puts.earliest, put)
        }
        removedSets.forEach { setId -> entries += StateEntry(null, SyncOperationPayload.PauseSetRemove(setId)) }
        chosenDefault?.let { (order, setId) -> entries += StateEntry(order, SyncOperationPayload.PauseSetDefault(setId)) }
        if (pauseSetsEnabled) entries += StateEntry(null, SyncOperationPayload.PauseSetsEnabled)
        policy?.let { (order, name) ->
            entries += StateEntry(order, name?.let(SyncOperationPayload::ApplicationPolicyPresent) ?: SyncOperationPayload.ApplicationPolicyAbsent)
        }
        schedulePuts.forEach { (_, puts) ->
            entries += StateEntry(puts.greatest, puts.put)
            if (puts.earliest != puts.greatest) entries += StateEntry(puts.earliest, puts.put)
        }
        entries += sessions.export()
        entries += facts.export()
        entries += budgets.export()
        return entries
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
        val capacity = domainCapacity(liveness.live, domains)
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
            pauseSets = liveness.live.sortedBy(PauseSetId::value).map { setId -> setEntries.getValue(setId).without(capacity) },
            removedPauseSetIds = removedSets,
            refusedPauseSetIds = liveness.refused,
            defaultPauseSetId = liveness.defaultSet,
            pauseSetsEnabled = pauseSetsEnabled,
            defaultChosen = chosenDefault != null,
            domainCapacityRefused = capacity.isNotEmpty(),
            budgetWindows = budgets.windows(),
        ).also { projection = it }
    }

    private fun writeDomain(
        setId: PauseSetId,
        domain: ExactDomain,
        order: OperationOrder,
        present: Boolean,
    ) {
        // A removed set never comes back, so its websites can change no projection.
        if (setId in removedSets) return
        val register = domains.getOrPut(setId, ::HashMap).getOrPut(domain, ::DomainRegister)
        val last = register.lastWrite
        if (last == null || order > last) {
            register.lastWrite = order
            register.present = present
        }
        if (!present && register.greatestAbsent.let { it == null || order > it }) register.greatestAbsent = order
        dirtyDomainSets += setId
    }

    private fun applyRule(
        payload: SyncOperationPayload,
        order: OperationOrder,
    ) {
        val (setId, domain) = when (payload) {
            is SyncOperationPayload.SetDomainWindow -> payload.setId to payload.domain
            is SyncOperationPayload.SetDomainBudget -> payload.setId to payload.domain
            else -> return
        }
        if (setId in removedSets) return
        val register = domains.getOrPut(setId, ::HashMap).getOrPut(domain, ::DomainRegister)
        if (register.greatestRule.let { it == null || order > it }) {
            register.greatestRule = order
            register.rule = payload
        }
        register.ruled = true
        dirtyDomainSets += setId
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
                if (payload.setId in removedSets) return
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

            // Removal wins whatever the order and a removed set takes no slot, so its puts and websites go with it.
            is SyncOperationPayload.PauseSetRemove -> {
                removedSets = removedSets.adding(payload.setId)
                setPuts.remove(payload.setId)
                domains.remove(payload.setId)
                dirtyDomainSets.remove(payload.setId)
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
                if (payload.scheduleId in facts.removed) return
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

            // A removed schedule takes no slot and shows nowhere, so its puts go with it.
            is SyncOperationPayload.ScheduleRemove -> {
                facts.remove(payload.scheduleId)
                schedulePuts.remove(payload.scheduleId)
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
        val windows = present.mapNotNull { domain -> registers.getValue(domain).window()?.let { window -> domain to window } }.toMap()
        val limits = present.mapNotNull { domain -> registers.getValue(domain).limit()?.let { limit -> domain to limit } }.toMap()
        val ruled = registers.filterValues(DomainRegister::ruled).keys.toSet()
        val name = setPuts[setId]?.name
        return SynchronizedPauseSet(setId, name, present, windows, ruled, limits)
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
    private val firstStarts = HashMap<SessionId, Pair<OperationOrder, SyncOperationPayload.SessionStart>>()
    private val secondStarts = HashMap<SessionId, Pair<OperationOrder, SyncOperationPayload.SessionStart>>()
    private val ended = HashSet<SessionId>()
    var applicableIds = persistentHashSetOf<SessionId>()
        private set
    var conflicted = persistentHashSetOf<SessionId>()
        private set
    var eligible = persistentListOf<SynchronizedSessionStart>()
        private set

    /** A start already held, by operation identifier, changes nothing. */
    fun start(
        order: OperationOrder,
        payload: SyncOperationPayload.SessionStart,
    ) {
        val sessionId = payload.sessionId
        applicableIds = applicableIds.adding(sessionId)
        val first = firstStarts[sessionId]
        when {
            first?.first?.operationId == order.operationId || secondStarts[sessionId]?.first?.operationId == order.operationId -> {
                return
            }

            sessionId in conflicted -> {
                return
            }

            first != null -> {
                conflicted = conflicted.adding(sessionId)
                secondStarts[sessionId] = order to payload
                eligible = eligible.removingAt(indexOf(first.first))
            }

            else -> {
                firstStarts[sessionId] = order to payload
                val start = SynchronizedSessionStart(
                    order.operationId,
                    sessionId,
                    payload.startEpochMillis,
                    payload.mandatoryEndEpochMillis,
                    order,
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
            val index = indexOf(first.first)
            eligible = eligible.replacingAt(index, eligible[index].copy(isEnded = true))
        }
    }

    /** Every held start, two for a quarantined session, and every end. */
    fun export(): List<StateEntry> {
        val starts = (firstStarts.values + secondStarts.values).map { (order, payload) -> StateEntry(order, payload) }
        return starts + ended.map { sessionId -> StateEntry(null, SyncOperationPayload.SessionEnd(sessionId)) }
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

    /** Removals, skips, ends, and break ends without order; each occurrence's winning break with its order. */
    fun export(): List<StateEntry> {
        val unordered = removed.map(SyncOperationPayload::ScheduleRemove) +
            skips.map(SyncOperationPayload::ScheduleSkip) +
            ends.map(SyncOperationPayload::ScheduleOccurrenceEnd) +
            breakEnds.map(SyncOperationPayload::ScheduleBreakEnd)
        val ordered = breakOrders.filterKeys { occurrence -> occurrence in breaks }.map { (occurrence, register) ->
            StateEntry(register.order, SyncOperationPayload.ScheduleBreak(occurrence, register.startEpochMillis, register.minutes))
        }
        return unordered.map { payload -> StateEntry(null, payload) } + ordered
    }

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

/** Reduction version 2: the domains past the first 2,048 by their smallest present last write in [live] sets. */
private fun domainCapacity(
    live: List<PauseSetId>,
    domains: Map<PauseSetId, Map<ExactDomain, DomainRegister>>,
): Set<ExactDomain> {
    val firstWrites = HashMap<ExactDomain, OperationOrder>()
    live.forEach { setId ->
        domains[setId]?.forEach { (domain, register) ->
            val write = register.lastWrite
            if (register.present && write != null) firstWrites[domain] = firstWrites[domain]?.let { held -> minOf(held, write) } ?: write
        }
    }
    if (firstWrites.size <= SyncFormatLimits.MAX_SYNCHRONIZED_DOMAINS) return emptySet()
    return firstWrites.entries.sortedBy { (_, order) -> order }
        .drop(SyncFormatLimits.MAX_SYNCHRONIZED_DOMAINS)
        .mapTo(HashSet()) { (domain) -> domain }
}

private fun SynchronizedPauseSet.without(refused: Set<ExactDomain>): SynchronizedPauseSet {
    if (refused.isEmpty() || domains.none { domain -> domain in refused }) return this
    return copy(
        domains = domains.filterNot { domain -> domain in refused },
        windows = windows.filterKeys { domain -> domain !in refused },
        budgets = budgets.filterKeys { domain -> domain !in refused },
    )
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
