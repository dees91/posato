package app.posato.feature.session.ui

import androidx.compose.runtime.Immutable
import app.posato.feature.enforcement.DomainWindowPlan
import app.posato.feature.enforcement.EnforcedSet
import app.posato.feature.enforcement.EnforcementActionKind
import app.posato.feature.enforcement.EnforcementState
import app.posato.feature.schedules.domain.ScheduleZone
import app.posato.feature.session.domain.LocalSessionStatus
import app.posato.feature.session.domain.LocalSessionStatus.Active
import app.posato.feature.session.domain.LocalSessionStatus.Ended
import app.posato.feature.session.domain.SessionReview
import app.posato.feature.session.domain.SessionReviewDerivation
import app.posato.feature.session.domain.SessionSetupFailure
import app.posato.feature.session.domain.SessionTimeFormat
import app.posato.feature.sync.domain.PauseSetId
import app.posato.feature.targets.data.LocalApplicationMapping
import app.posato.feature.targets.data.LocalApplicationMappingsAccess
import app.posato.feature.targets.data.LocalApplicationMappingsLoadResult
import app.posato.feature.targets.domain.PauseSets
import app.posato.feature.targets.domain.TargetPolicy
import app.posato.feature.targets.ui.PauseSetRow
import kotlinx.collections.immutable.PersistentList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentList

internal enum class SessionOperationFailure { LOAD_FAILED, CORRUPTED_SESSION, START_FAILED, END_FAILED }

internal const val DEFAULT_SETUP_MINUTES: Int = 25

@Immutable
internal data class SessionUiState(
    val status: LocalSessionStatus? = null,
    val operationFailure: SessionOperationFailure? = null,
    val isSettingUp: Boolean = false,
    val durationMinutes: Int = DEFAULT_SETUP_MINUTES,
    val untilEndOfDay: Boolean = false,
    val formattedEndOfDay: String? = null,
    val setupFailure: SessionSetupFailure? = null,
    val isReviewing: Boolean = false,
    val isReviewReady: Boolean = false,
    val review: SessionReview = SessionReview(),
    val mappingsAccess: LocalApplicationMappingsAccess? = null,
    val applicationMappings: PersistentList<LocalApplicationMapping> = persistentListOf(),
    val confirmingEarlyEnd: Boolean = false,
    val isStarting: Boolean = false,
    val isEnding: Boolean = false,
    val remainingMillis: Long? = null,
    val formattedPreviewEnd: String? = null,
    val formattedReviewEnd: String? = null,
    val formattedActiveEnd: String? = null,
    val enforcement: EnforcementState = EnforcementState.Inactive,
    val enforced: EnforcedSet = EnforcedSet(),
    val enforcementBusy: Boolean = false,
    val enforcementRecovering: Boolean = false,
    val setId: PauseSetId? = null,
    val setName: String? = null,
    val pauseSets: PersistentList<PauseSetRow> = persistentListOf(),
    /** The paused websites a window opens in the running pause, soonest first (TARGETS-013). */
    val windowRows: List<SessionWindowRow> = emptyList(),
    /** The paused websites with a daily limit in the running pause (TARGETS-015). */
    val budgetRows: List<SessionBudgetRow> = emptyList(),
    /** How many times Retry or Resume restrictions ran for the notice on screen; it stays 0 until one ends unresolved. */
    val enforcementRetries: Int = 0,
    /** The session changed while End early was asking, so nothing was ended. */
    val earlyEndChanged: Boolean = false,
    /** The menu's Start a session arrived while a pause was already running, so no setup opened. */
    val startRefused: Boolean = false,
) {
    override fun toString(): String {
        return "SessionUiState(redacted)"
    }
}

internal data class EnforcementViewState(
    val state: EnforcementState = EnforcementState.Inactive,
    val enforced: EnforcedSet = EnforcedSet(),
    val busy: Boolean = false,
    /** The Mac is applying a running pause again by itself; Session shows a quiet caption, not the notice. */
    val recovering: Boolean = false,
) {
    override fun toString(): String {
        return "EnforcementViewState(redacted)"
    }
}

internal fun SessionUiState.displayDomains(): PersistentList<String> {
    val active = status as? Active ?: return review.domains
    return active.frozenStartSet?.domains ?: if (enforced.hasContent()) enforced.domains else review.domains
}

internal fun SessionUiState.displayApplicationCount(): Int? {
    val active = status as? Active ?: return review.selectedMappingCount
    active.frozenStartSet?.let { return it.applicationCount }
    return if (enforced.hasContent()) enforced.applicationCount else review.selectedMappingCount
}

internal fun SessionUiState.showsFrozenSet(): Boolean {
    return showsPersistedStartSet() ||
        (status is Active && enforcement !is EnforcementState.Inactive && enforced.hasContent())
}

internal fun SessionUiState.showsPersistedStartSet(): Boolean {
    return (status as? Active)?.frozenStartSet != null
}

internal fun SessionUiState.nothingIsRestricted(): Boolean {
    val action = enforcement as? EnforcementState.ActionRequired ?: return false
    return status is Active && action.kind == EnforcementActionKind.APPLY_FAILED
}

private fun EnforcedSet.hasContent(): Boolean {
    return domains.isNotEmpty() || applicationCount != null
}

internal data class SessionLoadState(
    val status: LocalSessionStatus? = null,
    val failure: SessionOperationFailure? = null,
) {
    override fun toString(): String {
        return "SessionLoadState(redacted)"
    }
}

internal data class SessionSetupDraft(
    val durationMinutes: Int = DEFAULT_SETUP_MINUTES,
    val chosenEndOfDay: Long? = null,
    val failure: SessionSetupFailure? = null,
    val isSettingUp: Boolean = false,
    val isReviewing: Boolean = false,
    val resolvedReviewEnd: Long? = null,
    val setId: PauseSetId? = null,
)

internal data class SessionTargetsState(
    val policy: TargetPolicy? = null,
    val mappings: LocalApplicationMappingsLoadResult? = null,
    val setId: PauseSetId? = null,
    val sets: PauseSets? = null,
    /** How many apps each set has chosen on this device; null where the choices could not be read. */
    val applicationCounts: Map<PauseSetId, Int?> = emptyMap(),
    /** When a composed pause may leave some of its websites unblocked (TARGETS-013); empty for a set's own items. */
    val windows: List<DomainWindowPlan> = emptyList(),
    /** The minutes left of each budgeted held entry for the Mac page (TARGETS-015); empty for a set's own items. */
    val pageMinutes: Map<String, Int> = emptyMap(),
) {
    override fun toString(): String {
        return "SessionTargetsState(redacted)"
    }
}

internal enum class SessionCommand { STARTING, ENDING }

internal fun SessionUiState.canEnterSetup(): Boolean {
    return status != null && status !is LocalSessionStatus.Active && operationFailure == null && !isSettingUp
}

internal fun SessionUiState.canStart(): Boolean {
    return isReviewing && isReviewReady && review.actionRequired?.blocksStart != true && !isStarting &&
        (status is LocalSessionStatus.Inactive || status is LocalSessionStatus.Ended)
}

internal fun SessionUiState.canRequestEarlyEnd(): Boolean {
    return status is LocalSessionStatus.Active && !isEnding && !confirmingEarlyEnd
}

internal fun createSessionUiState(
    load: SessionLoadState,
    draft: SessionSetupDraft,
    targets: SessionTargetsState,
    activeCommand: SessionCommand?,
    confirming: Boolean,
    nowMillis: Long,
    timeFormat: SessionTimeFormat,
    enforcementView: EnforcementViewState = EnforcementViewState(),
    zone: ScheduleZone? = null,
): SessionUiState {
    val policy = targets.policy
    val mappings = targets.mappings
    val review = if (policy != null && mappings != null) SessionReviewDerivation.derive(policy, mappings) else SessionReview()
    val active = load.status as? Active
    val lastRecord = when (val status = load.status) {
        is Active -> status.record
        is Ended -> status.record
        else -> null
    }
    val times = sessionSetupTimes(draft, nowMillis, timeFormat, zone)

    return SessionUiState(
        status = load.status,
        operationFailure = load.failure,
        isSettingUp = draft.isSettingUp,
        durationMinutes = times.durationMinutes,
        untilEndOfDay = times.untilEndOfDay,
        formattedEndOfDay = times.formattedEndOfDay,
        setupFailure = draft.failure,
        isReviewing = draft.isReviewing,
        isReviewReady = policy != null && mappings != null,
        review = review,
        mappingsAccess = (mappings as? LocalApplicationMappingsLoadResult.Success)?.access,
        applicationMappings = mappings.selectedApplications(),
        confirmingEarlyEnd = confirming,
        isStarting = activeCommand == SessionCommand.STARTING,
        isEnding = activeCommand == SessionCommand.ENDING,
        remainingMillis = active?.let { (it.record.endEpochMillis - nowMillis).coerceAtLeast(0) },
        formattedPreviewEnd = times.formattedPreviewEnd,
        formattedReviewEnd = times.formattedReviewEnd,
        formattedActiveEnd = lastRecord?.let { timeFormat.formatTime(it.endEpochMillis, nowMillis) },
        enforcement = enforcementView.state,
        enforced = enforcementView.enforced,
        enforcementBusy = enforcementView.busy,
        enforcementRecovering = enforcementView.recovering,
        setId = targets.partSet(active),
        setName = targets.nameOf(targets.partSet(active)),
        pauseSets = targets.sets.choices(targets.applicationCounts),
    )
}

private fun LocalApplicationMappingsLoadResult?.selectedApplications(): PersistentList<LocalApplicationMapping> {
    return when (this) {
        is LocalApplicationMappingsLoadResult.Success -> snapshot.mappings.toPersistentList()
        is LocalApplicationMappingsLoadResult.Unavailable -> snapshot.mappings.toPersistentList()
        is LocalApplicationMappingsLoadResult.Failure, null -> persistentListOf()
    }
}
