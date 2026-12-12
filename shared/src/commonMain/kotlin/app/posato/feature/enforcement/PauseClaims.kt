package app.posato.feature.enforcement

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.concurrent.Volatile

/**
 * One helper, two reasons to restrict: a manual session and the running scheduled occurrences. Each
 * holds a claim, and restrictions are cleared only when neither does, so a manual session that ends
 * inside a schedule, or a schedule that ends inside a session, never lifts the other's restrictions.
 * It remembers whose request the helper actually holds and that request's targets and end, so a claim
 * that only joined never touches it and every comparison is made against what the helper enforces.
 */
internal class PauseClaims(
    private val delegate: EnforcementPort,
) : ScheduleClaims {
    private enum class Holder { NONE, MANUAL, SCHEDULE }

    private val mutex = Mutex()
    private var manualRequest: EnforcementRequest? = null
    private var scheduleRequest: EnforcementRequest? = null
    private var holder = Holder.NONE
    private var held: EnforcementRequest? = null
    private var clearPending = false

    @Volatile
    override var reservedForBreak = PauseItems()

    /** The view the session owner uses; it sees only its own claim. */
    val manual: EnforcementPort = ManualView()

    /**
     * Restricts for the running occurrences through the standing grant only. Joining applied manual
     * restrictions replaces the helper's request with the union until the later end; when that manual
     * session ends first, its clear hands the helper this request again.
     */
    override suspend fun claimSchedule(request: EnforcementRequest): EnforcementApplyReport {
        return mutex.withLock {
            val manual = manualRequest
            val joined = manual != null && delegate.status() == EnforcementOutcome.APPLIED
            val combined = manual?.unionWith(request)
            val report = when {
                !joined || combined == null -> take(request.withGrantOnly(), Holder.SCHEDULE)
                held?.sameTargets(combined) == true -> EnforcementApplyReport(EnforcementOutcome.APPLIED, false, false)
                else -> replace(combined.withGrantOnly(), Holder.MANUAL)
            }
            if (joined && report.outcome != EnforcementOutcome.APPLIED) {
                // A failed apply cleared the helper, or a closed gate kept its earlier request; the manual owner sees either through its status.
                manualRequest = null
            }
            scheduleRequest = request.takeIf { report.outcome == EnforcementOutcome.APPLIED }
            if (scheduleRequest != null) {
                clearPending = false
            }
            report
        }
    }

    /**
     * Keeps a held claim current: when the paused items or the combined pause's latest end changed, the
     * helper gets the new request through the grant. The helper refuses a new configuration while it
     * holds one, so the change is a clear and an apply back to back.
     * A joined manual session keeps its later end. A claim not held yet is claimed.
     */
    override suspend fun updateSchedule(request: EnforcementRequest): EnforcementApplyReport {
        val claimed = mutex.withLock { scheduleRequest }
        if (claimed == null) {
            return claimSchedule(request)
        }
        return mutex.withLock {
            val effective = manualRequest?.let(request::unionWith) ?: request
            // Compared with what the helper enforces, whoever applied it, so a joined manual session's
            // later end or changed paused items are never hidden behind an unchanged schedule request.
            if (held?.sameEffect(effective) == true) {
                scheduleRequest = request
                EnforcementApplyReport(EnforcementOutcome.APPLIED, false, false)
            } else {
                val report = replace(effective.withGrantOnly(), Holder.SCHEDULE)
                scheduleRequest = request.takeIf { report.outcome == EnforcementOutcome.APPLIED }
                if (report.outcome != EnforcementOutcome.APPLIED) {
                    // A failed apply cleared the helper, or a closed gate kept its earlier request; the manual owner sees either through its status.
                    manualRequest = null
                }
                report
            }
        }
    }

    /**
     * Lifts the schedule's claim; nothing happens when it holds none and no clear is pending. The helper
     * is cleared only when no manual claim remains, and a clear that failed is retried on the next call.
     * A manual session that outlasts the schedule gets its own request and end again when the helper
     * held the schedule's or the union; the helper still holds that one, so it is replaced.
     */
    override suspend fun releaseSchedule(): EnforcementOutcome {
        return mutex.withLock {
            val released = scheduleRequest
            if (released == null && !clearPending) {
                return@withLock EnforcementOutcome.CLEARED
            }
            scheduleRequest = null
            val manual = manualRequest
            when {
                manual == null -> {
                    clearHelper()
                }

                holder == Holder.SCHEDULE || held?.sameTargets(manual) == false -> {
                    val report = replace(manual.withGrantOnly(), Holder.MANUAL)
                    if (report.outcome != EnforcementOutcome.APPLIED) {
                        manualRequest = null
                    }
                    EnforcementOutcome.CLEARED
                }

                else -> {
                    EnforcementOutcome.CLEARED
                }
            }
        }
    }

    /** What the manual session pauses now; a schedule's composition counts it toward the device's limits. */
    fun manualItems(): PauseItems {
        return manualRequest.items()
    }

    /**
     * What the running occurrences pause now, and what those on a break hold to apply again at its end; the manual
     * session's composition counts both toward the limits.
     */
    fun scheduleItems(): PauseItems {
        return scheduleRequest.items() + reservedForBreak
    }

    /** Whether a failed clear still waits; the host retries it each minute. */
    val hasPendingClear: Boolean
        get() {
            return clearPending
        }

    /** Whether the schedule's restrictions still hold; a helper that lost them drops the claim so the next attempt applies again. */
    override suspend fun scheduleStatus(): EnforcementOutcome {
        return mutex.withLock {
            if (scheduleRequest == null) {
                EnforcementOutcome.CLEARED
            } else {
                delegate.status().also { status ->
                    if (status == EnforcementOutcome.CLEARED) {
                        scheduleRequest = null
                        holder = Holder.NONE
                        held = null
                    }
                }
            }
        }
    }

    /** Drops the claim after repeated unanswered reads without clearing, so the next attempt's apply replaces the helper's state. */
    override suspend fun forgetSchedule() {
        mutex.withLock { scheduleRequest = null }
    }

    private suspend fun clearHelper(): EnforcementOutcome {
        val outcome = delegate.clear()
        clearPending = outcome != EnforcementOutcome.CLEARED
        if (!clearPending) {
            holder = Holder.NONE
            held = null
        }
        return outcome
    }

    /**
     * The helper takes a new configuration only when idle, so it is cleared and applied again within the
     * lock the caller holds: nothing reads the moment between the two, and the port keeps an update out of it.
     */
    private suspend fun replace(
        request: EnforcementRequest,
        applying: Holder,
    ): EnforcementApplyReport {
        // Null: the helper keeps its earlier request in force; the next apply replaces it again.
        val report = delegate.replace(request) ?: return EnforcementApplyReport(EnforcementOutcome.FAILED, false, false)
        return record(report, request, applying)
    }

    /** Records what the helper holds after applying [request] for [applying]; a failed apply leaves it holding nothing. */
    private fun record(
        report: EnforcementApplyReport,
        request: EnforcementRequest,
        applying: Holder,
    ): EnforcementApplyReport {
        val applied = report.outcome == EnforcementOutcome.APPLIED
        holder = if (applied) applying else Holder.NONE
        held = request.takeIf { applied }
        return report
    }

    /** Applies [request] on an idle helper, or replaces what the helper still holds. */
    private suspend fun take(
        request: EnforcementRequest,
        applying: Holder,
    ): EnforcementApplyReport {
        return if (holder == Holder.NONE) record(delegate.apply(request), request, applying) else replace(request, applying)
    }

    private inner class ManualView : EnforcementPort {
        override val reapplyRequiresPrompt: Boolean
            get() {
                return delegate.reapplyRequiresPrompt
            }

        /**
         * A manual start or Resume while the schedule's restrictions hold joins them. The helper is left
         * alone unless the manual session ends later or pauses other items than it enforces; then it takes
         * the manual request through the grant, so its deadline is the combined pause's latest end.
         */
        override suspend fun apply(request: EnforcementRequest): EnforcementApplyReport {
            return mutex.withLock {
                val schedule = scheduleRequest
                val joined = schedule != null && delegate.status() == EnforcementOutcome.APPLIED
                val combined = schedule?.let(request::unionWith) ?: request
                val current = held
                val report = when {
                    // A running session applied again, such as after a set edit, finds the helper holding its
                    // earlier request; the helper refuses a new configuration until that one is cleared.
                    !joined -> {
                        take(request, Holder.MANUAL)
                    }

                    current != null && current.sameTargets(combined) && current.sessionEndEpochMillis >= request.sessionEndEpochMillis -> {
                        EnforcementApplyReport(EnforcementOutcome.APPLIED, false, false)
                    }

                    else -> {
                        replace(combined.withGrantOnly(), Holder.MANUAL)
                    }
                }
                manualRequest = request.takeIf { report.outcome == EnforcementOutcome.APPLIED }
                if (report.outcome != EnforcementOutcome.APPLIED) {
                    // A failed apply clears the helper, so the schedule's claim no longer holds either.
                    scheduleRequest = null
                }
                report
            }
        }

        /**
         * Ending a manual session inside a schedule hands the helper back to the schedule's own request
         * and end when it held the manual one or the union, which it still holds until the later end, so
         * it is replaced; if that fails, it is cleared and the host applies again.
         */
        override suspend fun clear(): EnforcementOutcome {
            return mutex.withLock {
                manualRequest = null
                val schedule = scheduleRequest
                when {
                    schedule == null -> {
                        clearHelper()
                    }

                    holder == Holder.MANUAL || held?.sameTargets(schedule) == false -> {
                        val report = replace(schedule.withGrantOnly(), Holder.SCHEDULE)
                        if (report.outcome != EnforcementOutcome.APPLIED) {
                            scheduleRequest = null
                            clearHelper()
                        }
                        EnforcementOutcome.CLEARED
                    }

                    else -> {
                        EnforcementOutcome.CLEARED
                    }
                }
            }
        }

        override suspend fun status(): EnforcementOutcome {
            return mutex.withLock {
                if (manualRequest == null && scheduleRequest != null) EnforcementOutcome.CLEARED else delegate.status()
            }
        }

        override suspend fun holdsSession(sessionId: String): Boolean {
            return delegate.holdsSession(sessionId)
        }

        /** After a relaunch the helper still holds the manual session; a schedule that joins then adds to it. */
        override suspend fun adopt(request: EnforcementRequest) {
            mutex.withLock {
                manualRequest = request
                if (holder == Holder.NONE) {
                    holder = Holder.MANUAL
                    held = request
                }
            }
        }

        override suspend fun peekSuspendedExpiry(sessionId: String): Boolean {
            return delegate.peekSuspendedExpiry(sessionId)
        }

        override suspend fun acknowledgeSuspendedExpiry(sessionId: String): Boolean {
            return delegate.acknowledgeSuspendedExpiry(sessionId)
        }

        override suspend fun displacedSuspendedExpiry(currentSessionId: String): ExpiryDisplacement {
            return delegate.displacedSuspendedExpiry(currentSessionId)
        }
    }
}

private fun EnforcementRequest?.items(): PauseItems {
    return this?.let { request -> PauseItems(request.domains.toSet(), request.mappingIds.toSet()) } ?: PauseItems()
}

/**
 * The same items, window plans, and page minutes, so an edited rule is never hidden behind unchanged websites and the
 * Mac page renews at midnight.
 */
private fun EnforcementRequest.sameTargets(other: EnforcementRequest): Boolean {
    return domains.toSet() == other.domains.toSet() &&
        mappingIds.toSet() == other.mappingIds.toSet() &&
        windows.toSet() == other.windows.toSet() &&
        pageMinutes == other.pageMinutes
}

/**
 * Both claims' items until the later end, named by this request, so the helper's held session stays the one
 * this request's owner reconciles. Items are sorted so the same union always compares equal. A website opens
 * only while every claim that holds it is in its window, and stays blocked after its last claim ends.
 */
private fun EnforcementRequest.unionWith(other: EnforcementRequest): EnforcementRequest {
    return EnforcementRequest(
        (domains + other.domains).distinct().sorted(),
        (mappingIds + other.mappingIds).distinct().sorted(),
        sessionId,
        sessionStartEpochMillis,
        maxOf(sessionEndEpochMillis, other.sessionEndEpochMillis),
        grantOnly,
        unionWindows(other),
        unionPageMinutes(other),
    )
}

/**
 * A held entry keeps page minutes only when every request that holds it has them, the smallest; a request that holds
 * it without them keeps it blocked whatever its limit says.
 */
private fun EnforcementRequest.unionPageMinutes(other: EnforcementRequest): Map<String, Int> {
    val requests = listOf(this, other)
    return (domains + other.domains).distinct().sorted().mapNotNull { domain ->
        val values = requests.filter { request -> domain in request.domains }.map { request -> request.pageMinutes[domain] }
        values.takeIf { it.all { value -> value != null } }?.filterNotNull()?.minOrNull()?.let { minutes -> domain to minutes }
    }.toMap()
}

private fun EnforcementRequest.sameEffect(other: EnforcementRequest): Boolean {
    return sameTargets(other) && sessionEndEpochMillis == other.sessionEndEpochMillis
}

private fun EnforcementRequest.withEnd(end: Long): EnforcementRequest {
    return EnforcementRequest(domains, mappingIds, sessionId, sessionStartEpochMillis, end, grantOnly, windows, pageMinutes)
}
