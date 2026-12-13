package app.posato.feature.enforcement

import app.posato.feature.schedules.domain.ScheduleLimits
import app.posato.feature.targets.domain.WebsiteWindow

/**
 * The most segments a valid plan holds: one cut per running part that can cover a website (a manual session
 * and, per schedule, yesterday's and today's occurrence), plus one (ADR 0004 amendment), and two per open budget
 * interval (ADR 0004 TARGETS-015 amendment).
 */
internal const val MAX_WINDOW_SEGMENTS: Int = 2 * ScheduleLimits.MAX_SCHEDULES + 1 + 1 + 2 * MAX_OPEN_INTERVALS

/** What a segment holds: the website blocked, open for the whole segment, or open in a rule's windows. */
internal sealed interface SegmentState {
    data object Blocked : SegmentState

    data object Open : SegmentState

    data class Ruled(
        val rule: WebsiteWindow,
    ) : SegmentState

    /** Open only where both are: blocked wins, a rule narrows an open segment, and two rules intersect. */
    fun intersect(other: SegmentState): SegmentState {
        return when {
            this == Blocked || other == Blocked -> Blocked
            this is Ruled && other is Ruled -> Ruled(rule.intersect(other.rule))
            this is Ruled -> this
            else -> other
        }
    }
}

/** The segment's state; codes outside the fixed choices block. */
internal fun WindowSegment.state(): SegmentState {
    return when {
        isOpen() -> SegmentState.Open
        else -> rule()?.let(SegmentState::Ruled) ?: SegmentState.Blocked
    }
}

/** Whether the segment carries the pair 1/1: open for its whole length. */
internal fun WindowSegment.isOpen(): Boolean {
    return periodMinutes == OPEN_CODE && lengthMinutes == OPEN_CODE
}

/** The segment's rule, or null when it is open whole or keeps the website blocked. */
internal fun WindowSegment.rule(): WebsiteWindow? {
    return WebsiteWindow.of(periodMinutes, lengthMinutes)
}

private fun WindowSegment.hasValidCodes(): Boolean {
    return (periodMinutes == 0 && lengthMinutes == 0) || isOpen() || rule() != null
}

/** A segment that holds [rule] until [untilEpochMillis]; null blocks. */
internal fun windowSegment(
    untilEpochMillis: Long,
    rule: WebsiteWindow?,
): WindowSegment {
    return windowSegment(untilEpochMillis, rule?.let(SegmentState::Ruled) ?: SegmentState.Blocked)
}

/** A segment that holds [state] until [untilEpochMillis]. */
internal fun windowSegment(
    untilEpochMillis: Long,
    state: SegmentState,
): WindowSegment {
    return when (state) {
        SegmentState.Blocked -> WindowSegment(untilEpochMillis, 0, 0)
        SegmentState.Open -> WindowSegment(untilEpochMillis, OPEN_CODE, OPEN_CODE)
        is SegmentState.Ruled -> WindowSegment(untilEpochMillis, state.rule.periodMinutes, state.rule.lengthMinutes)
    }
}

private const val OPEN_CODE: Int = 1

/**
 * Whether the plan is well formed for a request ending at [requestEndEpochMillis]: at least one and at most
 * [MAX_WINDOW_SEGMENTS] segments, strictly increasing ends, the last no later than the request's end, and every
 * code either a rule from the fixed choices or 0 and 0. A plan that has merely aged is still valid.
 */
internal fun DomainWindowPlan.isValid(requestEndEpochMillis: Long): Boolean {
    val ends = segments.map(WindowSegment::untilEpochMillis)
    return segments.size in 1..MAX_WINDOW_SEGMENTS &&
        ends.zipWithNext().all { (earlier, later) -> earlier < later } &&
        ends.last() <= requestEndEpochMillis &&
        segments.all(WindowSegment::hasValidCodes)
}

/** What Session says about one website with a window in the running pause. */
internal sealed interface WindowStatus {
    /** Blocked now; its next window in this pause opens at [epochMillis]. */
    data class OpensAt(
        val epochMillis: Long,
    ) : WindowStatus

    /** Open now, until [epochMillis]. */
    data class OpenUntil(
        val epochMillis: Long,
    ) : WindowStatus
}
