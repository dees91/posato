package app.posato.feature.session.ui

import androidx.compose.runtime.Composable
import app.posato.core.designsystem.pluralStringResourceForDevice
import app.posato.feature.enforcement.DomainWindowPlan
import app.posato.feature.enforcement.EnforcementRequest
import app.posato.feature.enforcement.EnforcementState
import app.posato.feature.enforcement.PauseItems
import app.posato.feature.enforcement.PauseLimits
import app.posato.feature.enforcement.RunningPartItems
import app.posato.feature.enforcement.WebsiteBudget
import app.posato.feature.enforcement.WindowPart
import app.posato.feature.enforcement.devicePauseLimits
import app.posato.feature.enforcement.deviceRetainsPausedItems
import app.posato.feature.enforcement.pageMinutes
import app.posato.feature.enforcement.planPause
import app.posato.feature.enforcement.reconciliationId
import app.posato.feature.enforcement.websiteBudgets
import app.posato.feature.enforcement.windowPlans
import app.posato.feature.schedules.domain.ScheduleZone
import app.posato.feature.session.data.PART_SESSION
import app.posato.feature.session.data.PartRetentionStore
import app.posato.feature.session.data.RetainedItems
import app.posato.feature.session.data.RetainedPart
import app.posato.feature.session.data.SqlPartRetentionStore
import app.posato.feature.session.domain.LocalSessionStatus
import app.posato.feature.session.domain.SessionClock
import app.posato.feature.session.domain.SessionRecord
import app.posato.feature.sync.domain.PauseSetId
import app.posato.feature.sync.domain.SessionId
import app.posato.feature.targets.data.KeptApplication
import app.posato.feature.targets.data.LocalApplicationMapping
import app.posato.feature.targets.data.LocalApplicationMappingId
import app.posato.feature.targets.data.LocalApplicationMappings
import app.posato.feature.targets.data.LocalApplicationMappingsLoadResult
import app.posato.feature.targets.data.LocalApplicationMappingsSnapshot
import app.posato.feature.targets.data.LocalTargetPolicyStore
import app.posato.feature.targets.data.SqlBudgetWindowStore
import app.posato.feature.targets.data.admitted
import app.posato.feature.targets.domain.BudgetWindow
import app.posato.feature.targets.domain.TargetPolicy
import app.posato.feature.targets.domain.TargetPolicyValidationResult
import app.posato.generated.resources.Res
import app.posato.generated.resources.session_not_paused_yet_computer
import app.posato.generated.resources.session_not_paused_yet_ipad
import app.posato.generated.resources.session_not_paused_yet_iphone
import app.posato.generated.resources.session_not_paused_yet_mac
import app.posato.generated.resources.session_not_paused_yet_phone
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map

/**
 * The manual session as one running part: its set's websites now plus every website it already paused,
 * within the device's limits. What it pauses is recorded before it is applied, so a website removed from the
 * set while the session runs stays paused until the session ends.
 */
@SingleIn(AppScope::class)
internal class SessionComposition(
    private val retention: PartRetentionStore?,
    private val limits: PauseLimits,
    private val loadTargets: suspend (PauseSetId) -> SessionTargetsState,
    private val keep: suspend (Set<String>) -> List<KeptApplication> = { emptyList() },
    /** The budget windows this device keeps, admission decided (TARGETS-015). */
    private val budgetWindows: suspend () -> List<BudgetWindow> = { emptyList() },
    private val clock: () -> Long = { Long.MIN_VALUE },
    /** The device's local date at an instant, as an epoch day. */
    private val localDate: (Long) -> Int = { epochMillis -> epochMillis.floorDiv(DAY_MILLIS).toInt() },
    /** Emits when a window is asked for, closed, or received, so a running session applies it. */
    val budgetWindowChanges: Flow<Unit> = emptyFlow(),
) {
    @Inject
    constructor(
        retention: SqlPartRetentionStore,
        policyStore: LocalTargetPolicyStore,
        applicationMappings: LocalApplicationMappings,
        budgetWindowStore: SqlBudgetWindowStore,
        clock: SessionClock,
        zone: ScheduleZone,
    ) : this(
        // On iPhone the manual store itself is what the session holds; a record of planned items there would
        // also keep items the monitor's budget never paused.
        retention.takeIf { deviceRetainsPausedItems },
        devicePauseLimits,
        { setId -> loadSessionTargets(policyStore, applicationMappings, setId) },
        applicationMappings::keptApplications,
        { budgetWindowStore.read().admitted() },
        clock::currentEpochMillis,
        { epochMillis -> zone.localAt(epochMillis).date.epochDay.toInt() },
        budgetWindowStore.revision.drop(1).map {},
    )

    private var last: Composed? = null

    /** What the other running parts pause now; the session counts it toward the device's limits. */
    var occupied: () -> PauseItems = { PauseItems() }
    private val mutableNotPausedYet = MutableStateFlow(0)

    /** How many items an edit added that this device's limits leave unpaused for now; each compose tries again. */
    val notPausedYet: StateFlow<Int> = mutableNotPausedYet.asStateFlow()
    private val mutableComposed = MutableStateFlow<EnforcementRequest?>(null)
    private val mutableBudgets = MutableStateFlow<List<WebsiteBudget>>(emptyList())

    /** Each budgeted website the running session holds, with what Session says about it (TARGETS-015). */
    val budgets: StateFlow<List<WebsiteBudget>> = mutableBudgets.asStateFlow()

    /** The running session's websites as last composed, with their window plans, for Session's rows. */
    val composed: StateFlow<EnforcementRequest?> = mutableComposed.asStateFlow()

    /** Whether the session's websites, apps, or window rules changed since it was last applied, such as after a set edit. */
    suspend fun differs(record: SessionRecord): Boolean {
        val previous = last ?: return false
        compose(record)
        return previous != last
    }

    suspend fun compose(record: SessionRecord): SessionTargetsState {
        val targets = loadTargets(record.setId)
        val policy = targets.policy ?: return targets
        val part = RetainedPart(PART_SESSION, record.sessionId.value.copyBytes())
        val retained = retention?.read(part) ?: RetainedItems()
        val loaded = targets.mappings as? LocalApplicationMappingsLoadResult.Success
        val chosen = loaded?.snapshot?.mappings.orEmpty()
        val keptIds = retained.applications.mapTo(mutableSetOf()) { kept -> kept.mappingId.toHex() }
        val plan = planPause(
            listOf(
                RunningPartItems(
                    partId = PART_SESSION,
                    startEpochMillis = record.startEpochMillis,
                    endEpochMillis = record.endEpochMillis,
                    current = PauseItems(
                        policy.domains.mapTo(mutableSetOf()) { domain -> domain.canonicalValue },
                        chosen.mapTo(mutableSetOf()) { mapping -> mapping.id.canonicalValue },
                    ),
                    retained = PauseItems(retained.domains, keptIds),
                ),
            ),
            limits,
            occupied(),
        )
        retention?.hold(part, RetainedItems(plan.items.domains, keep(plan.items.appIds - keptIds)))
        // The iPhone's monitor applies its own budget, so only the Mac knows what waits for room.
        mutableNotPausedYet.value = if (limits === PauseLimits.MAC) plan.deferred[PART_SESSION] ?: 0 else 0
        val domains = plan.items.domains.sorted()
        // Only what the set holds now has its rule; a website kept by retention alone stays blocked.
        val current = policy.domains.mapTo(mutableSetOf()) { domain -> domain.canonicalValue }
        val windowPart = WindowPart(
            record.endEpochMillis,
            plan.items.domains,
            targets.windowRules().filterKeys { domain -> domain in current },
            targets.dailyLimits().filterKeys { domain -> domain in current },
        )
        val websites = composeWebsites(record, plan.items, windowPart)
        val composed = TargetPolicy.fromStoredValues(domains, policy.applicationPolicyName?.canonicalValue)
        val applications = chosen.filter { mapping -> mapping.id.canonicalValue in plan.items.appIds } +
            retained.applications.filter { kept -> kept.mappingId.toHex() !in chosen.map { mapping -> mapping.id.canonicalValue } }
                .mapNotNull(KeptApplication::toMapping)
        val mappings = loaded?.let { result ->
            LocalApplicationMappingsSnapshot.restore(applications)?.let { snapshot -> result.copy(snapshot = snapshot) }
        } ?: targets.mappings
        return targets.copy(
            policy = (composed as? TargetPolicyValidationResult.Success)?.policy ?: policy,
            mappings = mappings,
            windows = websites.windows,
            pageMinutes = websites.pageMinutes,
        )
    }

    /** The session's window plans, budgets, and page minutes at this instant, recorded as what was last composed. */
    private suspend fun composeWebsites(
        record: SessionRecord,
        items: PauseItems,
        windowPart: WindowPart,
    ): Composed {
        val domains = items.domains.sorted()
        val now = clock()
        val budgetWindows = budgetWindows()
        val windows = windowPlans(domains, listOf(windowPart), budgetWindows, now)
        val budgets = websiteBudgets(listOf(windowPart), budgetWindows, now, localDate(now), breakRunning = false)
        mutableBudgets.value = budgets
        // The page minutes change by themselves at midnight, so they count as a change of the session's targets.
        val composed = Composed(record.sessionId, items, windows, pageMinutes(domains, budgets))
        last = composed
        mutableComposed.value = EnforcementRequest(
            domains,
            emptyList(),
            record.sessionId.reconciliationId(),
            record.startEpochMillis,
            record.endEpochMillis,
            windows = windows,
            pageMinutes = composed.pageMinutes,
        )
        return composed
    }
}

/** What a composition compares to tell whether the running session's targets changed. */
private data class Composed(
    val sessionId: SessionId,
    val items: PauseItems,
    val windows: List<DomainWindowPlan>,
    val pageMinutes: Map<String, Int>,
)

private fun KeptApplication.toMapping(): LocalApplicationMapping? {
    val id = LocalApplicationMappingId.restore(mappingId.toHex()) ?: return null
    return LocalApplicationMapping.restore(id, displayName.decodeToString())
}

private fun ByteArray.toHex(): String {
    return joinToString("") { byte -> (byte.toInt() and BYTE_MASK).toString(HEX_RADIX).padStart(2, '0') }
}

private const val BYTE_MASK: Int = 0xFF
private const val HEX_RADIX: Int = 16

/** Says how many added items wait for room under this device's limits, and that they pause once it frees up. */
@Composable
internal fun notPausedYetText(count: Int): String {
    return pluralStringResourceForDevice(
        count,
        Res.plurals.session_not_paused_yet_mac,
        Res.plurals.session_not_paused_yet_iphone,
        Res.plurals.session_not_paused_yet_ipad,
        Res.plurals.session_not_paused_yet_computer,
        Res.plurals.session_not_paused_yet_phone,
        count,
    )
}

/** The session's targets: composed with what it already paused when a composition is set, else its set's. */
internal suspend fun SessionComposition?.targetsFor(
    record: SessionRecord,
    loadTargets: suspend (PauseSetId) -> SessionTargetsState,
): SessionTargetsState {
    return this?.compose(record) ?: loadTargets(record.setId)
}

/** Applies the running session again when a set edit changed what it pauses; an unchanged edit touches nothing. */
internal suspend fun SessionTransitionOwner.recompose(composition: SessionComposition) {
    val active = status.value as? LocalSessionStatus.Active ?: return
    if (view.value.busy || view.value.state !is EnforcementState.Active) {
        return
    }
    if (composition.differs(active.record)) {
        retry(clearFirst = false)
    }
}

private const val DAY_MILLIS: Long = 86_400_000L
