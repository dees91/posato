package app.posato.feature.sync.domain

import app.posato.feature.targets.domain.ApplicationPolicyName
import app.posato.feature.targets.domain.BudgetWindow
import app.posato.feature.targets.domain.DailyLimit
import app.posato.feature.targets.domain.ExactDomain
import app.posato.feature.targets.domain.WebsiteWindow
import app.posato.feature.targets.domain.admitBudgetWindows
import app.posato.feature.targets.domain.websiteKey

internal enum class SyncAuditOutcome {
    AUTHOR_REGISTERED,
    APPLIED,
    NO_OP,
    DOMAIN_CAPACITY,
    SEQUENCE_GAP,
    SESSION_CONFLICT,
    SCHEDULE_CAPACITY,
    SET_CAPACITY,
}

internal enum class PauseSetStatus {
    LIVE,
    REMOVED,
    REFUSED,
    UNKNOWN,
}

/** A live set: its synchronized name, absent for the first set until someone names it, its domains, and their rules. */
internal data class SynchronizedPauseSet(
    val setId: PauseSetId,
    val name: String?,
    val domains: List<ExactDomain>,
    /** The window rule of each present domain that has one (kind 22). */
    val windows: Map<ExactDomain, WebsiteWindow> = emptyMap(),
    /**
     * Domains with any kind 22 or 23 in the workspace, a none winner and one before a removal included: the
     * workspace has ruled them, so first link publishes no local rule or limit for them.
     */
    val ruledDomains: Set<ExactDomain> = emptySet(),
    /** The daily limit of each present domain whose register a kind 23 limit wins (kind 23). */
    val budgets: Map<ExactDomain, DailyLimit> = emptyMap(),
) {
    override fun toString(): String {
        return "SynchronizedPauseSet(redacted)"
    }
}

/** The winning break of one occurrence. */
internal data class SynchronizedBreak(
    val startEpochMillis: Long,
    val minutes: Int,
) {
    override fun toString(): String {
        return "SynchronizedBreak(redacted)"
    }
}

/** The effective schedule for one identifier: its greatest total-order put. */
internal data class SynchronizedSchedule(
    val scheduleId: ScheduleSyncId,
    val name: String,
    val weekdays: Int,
    val startMinute: Int,
    val endMinute: Int,
    val enabled: Boolean,
    val setId: PauseSetId = PauseSetId.FIRST,
) {
    override fun toString(): String {
        return "SynchronizedSchedule(redacted)"
    }
}

internal data class SyncAuditEntry(
    val operationId: BundleId,
    val outcome: SyncAuditOutcome,
)

internal data class SynchronizedSessionStart(
    val operationId: BundleId,
    val sessionId: SessionId,
    val startEpochMillis: Long,
    val mandatoryEndEpochMillis: Long,
    val order: OperationOrder,
    val isEnded: Boolean,
    val setId: PauseSetId = PauseSetId.FIRST,
) {
    override fun toString(): String {
        return "SynchronizedSessionStart(redacted)"
    }
}

internal data class SyncProjection(
    val applicationPolicyName: ApplicationPolicyName?,
    val eligibleSessionStarts: List<SynchronizedSessionStart>,
    val conflictedSessionIds: Set<SessionId>,
    val schedules: List<SynchronizedSchedule> = emptyList(),
    val removedScheduleIds: Set<ScheduleSyncId> = emptySet(),
    val scheduleSkips: Set<ScheduleOccurrenceRef> = emptySet(),
    val scheduleEnds: Set<ScheduleOccurrenceRef> = emptySet(),
    val refusedSchedules: List<SynchronizedSchedule> = emptyList(),
    /** Each occurrence's winning break: the earliest start, ties by total order. */
    val scheduleBreaks: Map<ScheduleOccurrenceRef, SynchronizedBreak> = emptyMap(),
    val scheduleBreakEnds: Set<ScheduleOccurrenceRef> = emptySet(),
    val pauseSets: List<SynchronizedPauseSet> = emptyList(),
    val removedPauseSetIds: Set<PauseSetId> = emptySet(),
    val refusedPauseSetIds: Set<PauseSetId> = emptySet(),
    val defaultPauseSetId: PauseSetId? = null,
    val pauseSetsEnabled: Boolean = false,
    /** Whether any applicable `set-default` exists, even one naming a set that is no longer live. */
    val defaultChosen: Boolean = false,
    /** Whether the ordered reduction refused a website because the live sets already held 2,048 unique ones. */
    val domainCapacityRefused: Boolean = false,
    /** Every applicable kind 24 in total order, with its admission and whether a held kind 25 closed it. */
    val budgetWindows: List<BudgetWindow> = emptyList(),
) {
    fun pauseSetStatus(setId: PauseSetId): PauseSetStatus {
        return when {
            pauseSets.any { set -> set.setId == setId } -> PauseSetStatus.LIVE
            setId in removedPauseSetIds -> PauseSetStatus.REMOVED
            setId in refusedPauseSetIds -> PauseSetStatus.REFUSED
            else -> PauseSetStatus.UNKNOWN
        }
    }

    /** A set that is not live resolves to no domains. */
    fun pauseSetDomains(setId: PauseSetId): List<ExactDomain> {
        return pauseSets.firstOrNull { set -> set.setId == setId }?.domains.orEmpty()
    }

    override fun toString(): String {
        return "SyncProjection(redacted)"
    }
}

/** A full reduction with the outcome of each operation, which only the ordered replay can give. */
internal class AuditedProjection(
    val projection: SyncProjection,
    val audit: List<SyncAuditEntry>,
) {
    /** Sessions with a start that is not behind its author's sequence gap, conflicted ones included. */
    fun applicableSessionStartIds(operations: Collection<SyncOperation>): Set<SessionId> {
        val applicable = audit
            .filterNot { entry -> entry.outcome == SyncAuditOutcome.SEQUENCE_GAP }
            .mapTo(mutableSetOf(), SyncAuditEntry::operationId)
        return operations.mapNotNullTo(mutableSetOf()) { operation ->
            (operation.payload as? SyncOperationPayload.SessionStart)?.takeIf { operation.operationId in applicable }?.sessionId
        }
    }

    override fun toString(): String {
        return "AuditedProjection(redacted)"
    }
}

internal sealed interface EffectiveSession {
    data object Inactive : EffectiveSession

    data class Active(
        val sessionId: SessionId,
        val mandatoryEndEpochMillis: Long,
    ) : EffectiveSession {
        override fun toString(): String {
            return "EffectiveSession.Active(redacted)"
        }
    }
}

internal enum class SessionConclusionKind {
    ENDED,
    EXPIRED,
}

internal sealed interface SessionCandidate {
    data object None : SessionCandidate

    data class Current(
        val start: SynchronizedSessionStart,
    ) : SessionCandidate {
        override fun toString(): String {
            return "SessionCandidate.Current(redacted)"
        }
    }

    data class Future(
        val start: SynchronizedSessionStart,
    ) : SessionCandidate {
        override fun toString(): String {
            return "SessionCandidate.Future(redacted)"
        }
    }

    data class Concluded(
        val sessionId: SessionId,
        val kind: SessionConclusionKind,
    ) : SessionCandidate
}

internal object SyncReducer {
    fun reduce(operations: Collection<SyncOperation>): SyncProjection {
        return reduceWithAudit(operations).projection
    }

    fun reduceWithAudit(operations: Collection<SyncOperation>): AuditedProjection {
        val uniqueOperations = operations.distinctBy(SyncOperation::operationId)
        val applicable = applicableOperations(uniqueOperations)
        val orderedBusinessOperations = applicable
            .filterNot { operation -> operation.payload == SyncOperationPayload.AuthorRegister }
            .sortedBy(SyncOperation::order)
        val accumulator = ProjectionAccumulator(uniqueOperations, applicable)
        orderedBusinessOperations.forEach(accumulator::apply)

        return accumulator.build()
    }

    fun evaluateSession(
        projection: SyncProjection,
        evaluationEpochMillis: Long,
        terminalExpiryFacts: Set<SessionId>,
    ): EffectiveSession {
        return when (val candidate = describeSession(projection, evaluationEpochMillis, terminalExpiryFacts)) {
            is SessionCandidate.Current -> {
                EffectiveSession.Active(candidate.start.sessionId, candidate.start.mandatoryEndEpochMillis)
            }

            else -> {
                EffectiveSession.Inactive
            }
        }
    }

    fun describeSession(
        projection: SyncProjection,
        evaluationEpochMillis: Long,
        terminalExpiryFacts: Set<SessionId>,
    ): SessionCandidate {
        val current = projection.eligibleSessionStarts
            .asSequence()
            .filter { start -> start.startEpochMillis <= evaluationEpochMillis }
            .maxByOrNull(SynchronizedSessionStart::order)
        if (current != null) {
            val live = !current.isEnded &&
                current.sessionId !in terminalExpiryFacts &&
                evaluationEpochMillis < current.mandatoryEndEpochMillis
            val kind = if (current.isEnded) SessionConclusionKind.ENDED else SessionConclusionKind.EXPIRED
            return if (live) SessionCandidate.Current(current) else SessionCandidate.Concluded(current.sessionId, kind)
        }
        val future = projection.eligibleSessionStarts
            .asSequence()
            .filter { start -> start.startEpochMillis > evaluationEpochMillis }
            .maxByOrNull(SynchronizedSessionStart::order)
        return if (future == null) SessionCandidate.None else SessionCandidate.Future(future)
    }

    private fun applicableOperations(operations: Collection<SyncOperation>): List<SyncOperation> {
        return operations
            .groupBy(SyncOperation::authorId)
            .values
            .flatMap(::contiguousAuthorOperations)
    }

    private fun contiguousAuthorOperations(authorOperations: List<SyncOperation>): List<SyncOperation> {
        val bySequence = authorOperations.sortedWith(
            compareBy<SyncOperation>(SyncOperation::authorSequence).thenBy { operation -> operation.operationId.value },
        )
        val registration = bySequence.firstOrNull()
        if (registration?.authorSequence != 1L || registration.payload != SyncOperationPayload.AuthorRegister) {
            return emptyList()
        }
        val result = mutableListOf<SyncOperation>()
        var expectedSequence = 1L
        var index = 0
        while (index < bySequence.size && bySequence[index].authorSequence == expectedSequence) {
            val operation = bySequence[index]
            result += operation
            if (expectedSequence < Long.MAX_VALUE) {
                expectedSequence += 1
                index += 1
            } else {
                index = bySequence.size
            }
        }

        return result
    }
}

private class ProjectionAccumulator(
    private val uniqueOperations: List<SyncOperation>,
    applicable: List<SyncOperation>,
) {
    private val audit = uniqueOperations.associateTo(linkedMapOf()) { it.operationId to SyncAuditOutcome.SEQUENCE_GAP }
    private val sets = PauseSetLiveness(applicable)
    private val setDomains = sets.liveIds.associateWith { linkedSetOf<ExactDomain>() }
    private val lastWrites = mutableMapOf<Pair<PauseSetId, ExactDomain>, SyncOperation>()

    private val rules = RulesAndWindows()
    private val appliedSetRemoves = mutableSetOf<PauseSetId>()
    private var chosenDefault: PauseSetId? = null
    private var pauseSetsEnabled = false
    private var applicationPolicyName: ApplicationPolicyName? = null
    private val sessionStarts = mutableListOf<Pair<SyncOperation, SyncOperationPayload.SessionStart>>()
    private val endedSessionIds = mutableSetOf<SessionId>()

    // A remove wins whatever the order, so every applicable (gap-free) remove is known before any put.
    private val removedScheduleIds = applicable.mapNotNullTo(mutableSetOf()) { operation ->
        (operation.payload as? SyncOperationPayload.ScheduleRemove)?.scheduleId
    }
    private val appliedRemoves = mutableSetOf<ScheduleSyncId>()
    private val schedules = mutableMapOf<ScheduleSyncId, SyncOperationPayload.SchedulePut>()
    private val refusedSchedules = mutableMapOf<ScheduleSyncId, SyncOperationPayload.SchedulePut>()
    private val scheduleSkips = mutableSetOf<ScheduleOccurrenceRef>()
    private val scheduleEnds = mutableSetOf<ScheduleOccurrenceRef>()
    private val scheduleBreaks = mutableMapOf<ScheduleOccurrenceRef, SynchronizedBreak>()
    private val scheduleBreakEnds = mutableSetOf<ScheduleOccurrenceRef>()

    init {
        applicable
            .filter { it.payload == SyncOperationPayload.AuthorRegister }
            .forEach { audit[it.operationId] = SyncAuditOutcome.AUTHOR_REGISTERED }
    }

    fun apply(operation: SyncOperation) {
        audit[operation.operationId] = when (val payload = operation.payload) {
            SyncOperationPayload.AuthorRegister -> {
                SyncAuditOutcome.AUTHOR_REGISTERED
            }

            is SyncOperationPayload.DomainPresent -> {
                applyDomainWrite(operation, payload.setId ?: PauseSetId.FIRST, payload.domain, present = true)
            }

            is SyncOperationPayload.DomainAbsent -> {
                applyDomainWrite(operation, payload.setId ?: PauseSetId.FIRST, payload.domain, present = false)
            }

            is SyncOperationPayload.ApplicationPolicyPresent -> {
                applicationPolicyName = payload.name
                SyncAuditOutcome.APPLIED
            }

            SyncOperationPayload.ApplicationPolicyAbsent -> {
                clearApplicationPolicy()
            }

            is SyncOperationPayload.SessionStart -> {
                sessionStarts += operation to payload
                SyncAuditOutcome.APPLIED
            }

            is SyncOperationPayload.SessionEnd -> {
                outcome(endedSessionIds.add(payload.sessionId))
            }

            is SyncOperationPayload.SchedulePut,
            is SyncOperationPayload.ScheduleRemove,
            is SyncOperationPayload.ScheduleSkip,
            is SyncOperationPayload.ScheduleOccurrenceEnd,
            is SyncOperationPayload.ScheduleBreak,
            is SyncOperationPayload.ScheduleBreakEnd,
            is SyncOperationPayload.OptionalExtension -> {
                applySchedule(payload)
            }

            is SyncOperationPayload.PauseSetPut,
            is SyncOperationPayload.PauseSetRemove,
            is SyncOperationPayload.PauseSetDefault,
            SyncOperationPayload.PauseSetsEnabled -> {
                applyPauseSet(operation)
            }

            is SyncOperationPayload.SetDomainWindow,
            is SyncOperationPayload.SetDomainBudget,
            is SyncOperationPayload.BudgetWindowOpen,
            is SyncOperationPayload.BudgetWindowClose -> {
                outcome(rules.apply(operation, sets.liveIds))
            }
        }
    }

    private fun applyPauseSet(operation: SyncOperation): SyncAuditOutcome = when (val payload = operation.payload) {
        is SyncOperationPayload.PauseSetRemove -> {
            outcome(appliedSetRemoves.add(payload.setId))
        }

        is SyncOperationPayload.PauseSetDefault -> {
            chosenDefault = payload.setId
            SyncAuditOutcome.APPLIED
        }

        SyncOperationPayload.PauseSetsEnabled -> {
            outcome(!pauseSetsEnabled).also { pauseSetsEnabled = true }
        }

        else -> {
            sets.putOutcome(operation.operationId)
        }
    }

    fun build(): AuditedProjection {
        val refusedDomains = refuseDomainsOverCapacity()
        val startsBySession = sessionStarts.groupBy { (_, payload) -> payload.sessionId }
        val conflicted = startsBySession.filterValues { starts -> starts.size > 1 }.keys
        val eligible = startsBySession.flatMap { (sessionId, starts) -> eligibleStarts(sessionId, starts, conflicted) }
        val auditEntries = uniqueOperations.sortedBy(SyncOperation::order).map { operation ->
            SyncAuditEntry(operation.operationId, checkNotNull(audit[operation.operationId]))
        }
        val pauseSets = sets.liveIds.sortedBy(PauseSetId::value).map { setId ->
            val domains = setDomains.getValue(setId).filterNot { domain -> domain in refusedDomains }.sortedBy(ExactDomain::canonicalValue)
            val windows = rules.windowsOf(setId, domains)
            SynchronizedPauseSet(setId, sets.nameOf(setId), domains, windows, rules.ruledIn(setId), rules.limitsOf(setId, domains))
        }
        val projection = SyncProjection(
            applicationPolicyName,
            eligible.sortedBy(SynchronizedSessionStart::order),
            conflicted,
            schedules = schedules.values.sortedBy { put -> put.scheduleId.value }.map(SyncOperationPayload.SchedulePut::toSynchronized),
            removedScheduleIds = removedScheduleIds.toSet(),
            scheduleSkips = scheduleSkips.toSet(),
            scheduleEnds = scheduleEnds.toSet(),
            refusedSchedules = refusedSchedules.values.sortedBy { put -> put.scheduleId.value }.map(SyncOperationPayload.SchedulePut::toSynchronized),
            scheduleBreaks = scheduleBreaks.toMap(),
            scheduleBreakEnds = scheduleBreakEnds.toSet(),
            pauseSets = pauseSets,
            removedPauseSetIds = sets.removedIds,
            refusedPauseSetIds = sets.refusedIds.toSet(),
            defaultPauseSetId = sets.defaultFor(chosenDefault),
            pauseSetsEnabled = pauseSetsEnabled,
            defaultChosen = chosenDefault != null,
            domainCapacityRefused = refusedDomains.isNotEmpty(),
            budgetWindows = rules.windows(),
        )
        return AuditedProjection(projection, auditEntries)
    }

    /**
     * A present or a removal of [domain] in [setId]. Operations for a set that is not live are left out; the cap is
     * applied to the final state.
     */
    private fun applyDomainWrite(
        operation: SyncOperation,
        setId: PauseSetId,
        domain: ExactDomain,
        present: Boolean,
    ): SyncAuditOutcome {
        // A removal clears the website's rule whatever authored it, so adding it again starts with none.
        if (!present) rules.remove(setId, domain)
        if (setId in setDomains) lastWrites[setId to domain] = operation
        val domains = setDomains[setId]
        return if (present) outcome(domains != null && domains.add(domain)) else outcome(domains?.remove(domain) == true)
    }

    /**
     * Reduction version 2 (ADR 0006 checkpoint amendment): among the domains present in live sets, ordered by the
     * smallest last write that left one present, the first 2,048 stay and the rest are refused. The present that
     * left a refused domain in a set reports the capacity outcome.
     */
    private fun refuseDomainsOverCapacity(): Set<ExactDomain> {
        val firstWrites = mutableMapOf<ExactDomain, OperationOrder>()
        setDomains.forEach { (setId, domains) ->
            domains.forEach { domain ->
                val order = lastWrites.getValue(setId to domain).order()
                firstWrites[domain] = firstWrites[domain]?.let { held -> minOf(held, order) } ?: order
            }
        }
        if (firstWrites.size <= SyncFormatLimits.MAX_SYNCHRONIZED_DOMAINS) return emptySet()
        val refused = firstWrites.entries.sortedBy { (_, order) -> order }
            .drop(SyncFormatLimits.MAX_SYNCHRONIZED_DOMAINS)
            .mapTo(mutableSetOf()) { (domain) -> domain }
        setDomains.forEach { (setId, domains) ->
            domains.filter { domain -> domain in refused }.forEach { domain ->
                audit[lastWrites.getValue(setId to domain).operationId] = SyncAuditOutcome.DOMAIN_CAPACITY
            }
        }
        return refused
    }

    private fun applySchedule(payload: SyncOperationPayload): SyncAuditOutcome = when (payload) {
        is SyncOperationPayload.SchedulePut -> {
            applySchedulePut(payload)
        }

        is SyncOperationPayload.ScheduleRemove -> {
            outcome(appliedRemoves.add(payload.scheduleId))
        }

        is SyncOperationPayload.ScheduleSkip -> {
            outcome(payload.occurrence.scheduleId !in removedScheduleIds && scheduleSkips.add(payload.occurrence))
        }

        is SyncOperationPayload.ScheduleOccurrenceEnd -> {
            outcome(payload.occurrence.scheduleId !in removedScheduleIds && scheduleEnds.add(payload.occurrence))
        }

        is SyncOperationPayload.ScheduleBreak -> {
            outcome(payload.occurrence.scheduleId !in removedScheduleIds && applyBreak(payload))
        }

        is SyncOperationPayload.ScheduleBreakEnd -> {
            outcome(payload.occurrence.scheduleId !in removedScheduleIds && scheduleBreakEnds.add(payload.occurrence))
        }

        // Optional kinds are retained and advance their author's sequence, but never change state.
        else -> {
            SyncAuditOutcome.NO_OP
        }
    }

    /** Operations arrive in total order, so an equal start keeps the earlier operation's break. */
    private fun applyBreak(taken: SyncOperationPayload.ScheduleBreak): Boolean {
        val current = scheduleBreaks[taken.occurrence]
        if (current != null && current.startEpochMillis <= taken.startEpochMillis) {
            return false
        }
        scheduleBreaks[taken.occurrence] = SynchronizedBreak(taken.startEpochMillis, taken.minutes)
        return true
    }

    /** Operations arrive in total order, so a put for a live identifier is always the newer one. */
    private fun applySchedulePut(put: SyncOperationPayload.SchedulePut): SyncAuditOutcome = when {
        put.scheduleId in removedScheduleIds -> {
            SyncAuditOutcome.NO_OP
        }

        put.scheduleId in schedules -> {
            schedules[put.scheduleId] = put
            SyncAuditOutcome.APPLIED
        }

        schedules.size >= SyncFormatLimits.MAX_SYNCHRONIZED_SCHEDULES -> {
            // Kept, never evicting: its author sees it as refused, and it becomes live once a slot frees.
            refusedSchedules[put.scheduleId] = put
            SyncAuditOutcome.SCHEDULE_CAPACITY
        }

        else -> {
            schedules[put.scheduleId] = put
            SyncAuditOutcome.APPLIED
        }
    }

    private fun clearApplicationPolicy(): SyncAuditOutcome {
        val changed = applicationPolicyName != null
        applicationPolicyName = null
        return outcome(changed)
    }

    private fun eligibleStarts(
        sessionId: SessionId,
        starts: List<Pair<SyncOperation, SyncOperationPayload.SessionStart>>,
        conflicted: Set<SessionId>,
    ): List<SynchronizedSessionStart> {
        if (sessionId in conflicted) {
            starts.forEach { (operation) -> audit[operation.operationId] = SyncAuditOutcome.SESSION_CONFLICT }
            return emptyList()
        }
        val (operation, payload) = starts.single()
        return listOf(
            SynchronizedSessionStart(
                operation.operationId,
                sessionId,
                payload.startEpochMillis,
                payload.mandatoryEndEpochMillis,
                operation.order(),
                sessionId in endedSessionIds,
                payload.setId ?: PauseSetId.FIRST,
            ),
        )
    }

    private fun outcome(changed: Boolean): SyncAuditOutcome = if (changed) SyncAuditOutcome.APPLIED else SyncAuditOutcome.NO_OP
}

/** A kind 24 as a window named by its operation, before admission. */
internal fun SyncOperationPayload.BudgetWindowOpen.toBudgetWindow(
    windowId: BundleId,
    closed: Boolean,
): BudgetWindow {
    val key = websiteKey(domain.canonicalValue)
    return BudgetWindow(windowId.value, key, startEpochMillis, date, lengthMinutes, appliedLimit.minutes, admitted = false, closed = closed)
}

/**
 * Kinds 22-25 in total order: each (set, domain) keeps the latest kind 22 or 23 since its latest removal (one
 * register), every key ever ruled stays known through removals, and windows and closes are grow-only.
 */
private class RulesAndWindows {
    private val rules = mutableMapOf<Pair<PauseSetId, ExactDomain>, SyncOperationPayload>()
    private val ruledKeys = mutableSetOf<Pair<PauseSetId, ExactDomain>>()
    private val opens = mutableListOf<Pair<SyncOperation, SyncOperationPayload.BudgetWindowOpen>>()
    private val closes = mutableSetOf<BundleId>()

    /** Whether the operation changed what a live set or the windows show. */
    fun apply(
        operation: SyncOperation,
        liveIds: Set<PauseSetId>,
    ): Boolean {
        return when (val payload = operation.payload) {
            is SyncOperationPayload.SetDomainWindow -> rule(payload.setId, payload.domain, payload) && payload.setId in liveIds
            is SyncOperationPayload.SetDomainBudget -> rule(payload.setId, payload.domain, payload) && payload.setId in liveIds
            is SyncOperationPayload.BudgetWindowOpen -> opens.add(operation to payload)
            is SyncOperationPayload.BudgetWindowClose -> closes.add(payload.windowId)
            else -> false
        }
    }

    /** A removal clears the website's rule or limit whatever authored it, so adding it again starts with none. */
    fun remove(
        setId: PauseSetId,
        domain: ExactDomain,
    ) {
        rules.remove(setId to domain)
    }

    fun windowsOf(
        setId: PauseSetId,
        domains: List<ExactDomain>,
    ): Map<ExactDomain, WebsiteWindow> {
        return domains.mapNotNull { domain ->
            (rules[setId to domain] as? SyncOperationPayload.SetDomainWindow)?.window?.let { window -> domain to window }
        }.toMap()
    }

    fun limitsOf(
        setId: PauseSetId,
        domains: List<ExactDomain>,
    ): Map<ExactDomain, DailyLimit> {
        return domains.mapNotNull { domain ->
            (rules[setId to domain] as? SyncOperationPayload.SetDomainBudget)?.limit?.let { limit -> domain to limit }
        }.toMap()
    }

    fun ruledIn(setId: PauseSetId): Set<ExactDomain> {
        return ruledKeys.filter { (ruledSet, _) -> ruledSet == setId }.mapTo(mutableSetOf()) { (_, domain) -> domain }
    }

    fun windows(): List<BudgetWindow> {
        val ordered = opens.map { (operation, open) -> open.toBudgetWindow(operation.operationId, operation.operationId in closes) }
        return admitBudgetWindows(ordered)
    }

    private fun rule(
        setId: PauseSetId,
        domain: ExactDomain,
        payload: SyncOperationPayload,
    ): Boolean {
        rules[setId to domain] = payload
        ruledKeys += setId to domain
        return true
    }
}

private fun SyncOperationPayload.SchedulePut.toSynchronized(): SynchronizedSchedule {
    return SynchronizedSchedule(scheduleId, name, weekdays, startMinute, endMinute, enabled, setId ?: PauseSetId.FIRST)
}

/**
 * Set liveness from the complete applicable operation set, decided before any domain is reduced. A remove
 * wins whatever the order, the first set holds a slot unless removed, and a put for a new set at the cap is
 * refused without eviction. Removed sets never take a slot, so a set refused here stays refused.
 */
private class PauseSetLiveness(
    applicable: List<SyncOperation>,
) {
    val removedIds: Set<PauseSetId> = applicable.mapNotNullTo(mutableSetOf()) { operation ->
        (operation.payload as? SyncOperationPayload.PauseSetRemove)?.setId
    }
    val refusedIds = mutableSetOf<PauseSetId>()
    private val names = linkedMapOf<PauseSetId, String?>()
    private val firstPuts = mutableMapOf<PauseSetId, OperationOrder>()
    private val putOutcomes = mutableMapOf<BundleId, SyncAuditOutcome>()

    val liveIds: Set<PauseSetId>
        get() {
            return names.keys
        }

    init {
        if (PauseSetId.FIRST !in removedIds) {
            names[PauseSetId.FIRST] = null
        }
        applicable
            .filter { operation -> operation.payload is SyncOperationPayload.PauseSetPut }
            .sortedBy(SyncOperation::order)
            .forEach { operation -> putOutcomes[operation.operationId] = applyPut(operation) }
    }

    fun putOutcome(operationId: BundleId): SyncAuditOutcome {
        return putOutcomes.getValue(operationId)
    }

    fun nameOf(setId: PauseSetId): String? {
        return names[setId]
    }

    /** The chosen default when it is live, otherwise the first set, otherwise the live set whose earliest put is first. */
    fun defaultFor(chosen: PauseSetId?): PauseSetId? {
        return when {
            chosen != null && chosen in names -> chosen
            PauseSetId.FIRST in names -> PauseSetId.FIRST
            else -> firstPuts.filterKeys { setId -> setId in names }.minByOrNull { (_, order) -> order }?.key
        }
    }

    private fun applyPut(operation: SyncOperation): SyncAuditOutcome {
        val put = operation.payload as SyncOperationPayload.PauseSetPut
        return when {
            put.setId in removedIds -> {
                SyncAuditOutcome.NO_OP
            }

            put.setId in names -> {
                names[put.setId] = put.name
                SyncAuditOutcome.APPLIED
            }

            names.size >= SyncFormatLimits.MAX_PAUSE_SETS -> {
                refusedIds += put.setId
                SyncAuditOutcome.SET_CAPACITY
            }

            else -> {
                names[put.setId] = put.name
                firstPuts[put.setId] = operation.order()
                SyncAuditOutcome.APPLIED
            }
        }
    }
}
