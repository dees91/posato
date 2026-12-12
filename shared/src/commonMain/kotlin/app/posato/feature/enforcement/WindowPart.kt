package app.posato.feature.enforcement

import app.posato.feature.targets.domain.BudgetWindow
import app.posato.feature.targets.domain.DailyLimit
import app.posato.feature.targets.domain.WebsiteWindow
import app.posato.feature.targets.domain.websiteKey

/**
 * One running part as windows see it: the websites it holds, the rules and daily limits its set has for those it
 * holds through the set now (an item kept only by retention has neither), and its end.
 */
internal class WindowPart(
    val endEpochMillis: Long,
    val held: Set<String>,
    val rules: Map<String, WebsiteWindow>,
    val limits: Map<String, DailyLimit> = emptyMap(),
) {
    override fun toString(): String {
        return "WindowPart(redacted)"
    }
}

/**
 * The plans for [domains] across [parts]: for each website and its `www` form, segments cut at every covering
 * part's end and at the start and end of its key's open budget windows; in each, the intersection over the
 * covering parts and their entries, blocked when any keeps the website blocked (ADR 0004 TARGETS-015 amendment).
 * An entry with a limit is open inside an admitted, unclosed window of its key that ends after [nowEpochMillis],
 * at most [MAX_OPEN_INTERVALS] merged intervals of them. A website that never opens gets no plan.
 */
internal fun windowPlans(
    domains: Collection<String>,
    parts: List<WindowPart>,
    budgetWindows: List<BudgetWindow> = emptyList(),
    nowEpochMillis: Long = Long.MIN_VALUE,
): List<DomainWindowPlan> {
    return domains.distinct().sorted().mapNotNull { domain ->
        val website = setOfNotNull(domain, wwwCounterpart(domain))
        val intervals = openIntervals(budgetWindows, websiteKey(domain), nowEpochMillis)
        val coverages = parts.mapNotNull { part ->
            val entries = website intersect part.held
            entries.takeIf { it.isNotEmpty() }?.let { part.coverage(it, intervals, nowEpochMillis) }
        }
        combinedPlan(domain, coverages)
    }
}

/**
 * The part's hold on [entries] as segments through its end, cut at [intervals]' bounds between [nowEpochMillis] and
 * that end. Each entry is ruled, open inside the intervals when it has a limit, or blocked; the part is their
 * intersection.
 */
private fun WindowPart.coverage(
    entries: Set<String>,
    intervals: List<LongRange>,
    nowEpochMillis: Long,
): List<WindowSegment> {
    val bounds = intervals.flatMap { interval -> listOf(interval.first, interval.last + 1) }
    val cuts = (bounds.filter { cut -> cut in (nowEpochMillis + 1) until endEpochMillis } + endEpochMillis).distinct().sorted()
    return cuts.map { cut ->
        val open = intervals.any { interval -> cut - 1 in interval }
        val state = entries.map { entry -> entryState(entry, open) }.reduce(SegmentState::intersect)
        windowSegment(cut, state)
    }
}

private fun WindowPart.entryState(
    entry: String,
    open: Boolean,
): SegmentState {
    return when {
        entry in rules -> SegmentState.Ruled(rules.getValue(entry))
        entry in limits && open -> SegmentState.Open
        else -> SegmentState.Blocked
    }
}

/**
 * One plan from several coverages, each a list of segments through its own end: cut at every end, in each cut
 * the intersection of the coverages still running, blocked when any of them blocks. Equal neighbours merge,
 * blocked segments after the last opening are dropped (a website after its plan is blocked), and a plan that
 * never opens is no plan.
 */
private fun combinedPlan(
    domain: String,
    coverages: List<List<WindowSegment>>,
): DomainWindowPlan? {
    val cuts = coverages.flatMap { coverage -> coverage.map(WindowSegment::untilEpochMillis) }.distinct().sorted()
    val segments = cuts.map { cut ->
        val running = coverages.mapNotNull { coverage -> coverage.firstOrNull { segment -> segment.untilEpochMillis >= cut } }
        val state = running.map(WindowSegment::state).reduceOrNull(SegmentState::intersect) ?: SegmentState.Blocked
        windowSegment(cut, state)
    }
    val merged = segments.fold(mutableListOf<WindowSegment>()) { kept, segment ->
        if (kept.isNotEmpty() && kept.last().state() == segment.state()) kept[kept.lastIndex] = segment else kept += segment
        kept
    }
    val trimmed = merged.dropLastWhile { segment -> segment.state() == SegmentState.Blocked }
    return trimmed.takeIf { it.isNotEmpty() }?.let { DomainWindowPlan(domain, it) }
}

/**
 * Both requests' plans for every website either holds, as one plan through the later end: open only while each
 * request that still holds the website or its `www` form is open for it, so both stored forms share one plan.
 */
internal fun EnforcementRequest.unionWindows(other: EnforcementRequest): List<DomainWindowPlan> {
    val requests = listOf(this, other)
    return (domains + other.domains).distinct().sorted().mapNotNull { domain ->
        val website = setOfNotNull(domain, wwwCounterpart(domain))
        val coverages = requests.flatMap { request ->
            request.domains.filter { entry -> entry in website }.distinct().map { entry -> request.coverageOf(entry) }
        }
        combinedPlan(domain, coverages)
    }
}

/** A request's hold on [domain] as segments through its end: its valid plan, then blocked until the end. */
private fun EnforcementRequest.coverageOf(domain: String): List<WindowSegment> {
    val planned = validPlans().firstOrNull { plan -> plan.domain == domain }?.segments.orEmpty()
    val tail = windowSegment(sessionEndEpochMillis, null).takeIf { planned.lastOrNull()?.untilEpochMillis != sessionEndEpochMillis }
    return planned + listOfNotNull(tail)
}
