package app.posato.feature.targets.ui

import app.posato.feature.sync.domain.PauseSetId
import app.posato.feature.targets.data.LocalApplicationMappingId
import app.posato.feature.targets.data.LocalApplicationMappingsAccess
import app.posato.feature.targets.data.LocalApplicationMappingsSnapshot
import app.posato.feature.targets.data.LocalPolicyFailure
import app.posato.feature.targets.data.LocalTargetPolicyState
import app.posato.feature.targets.domain.ApplicationPolicyNameFailure
import kotlinx.collections.immutable.toPersistentList
import kotlinx.collections.immutable.toPersistentMap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

internal data class TargetsPolicyState(
    val snapshot: LocalTargetPolicyState? = null,
    val isLoading: Boolean = false,
    val failure: TargetsOperationFailure? = null,
) {
    override fun toString(): String {
        return "TargetsPolicyState(redacted)"
    }
}

internal data class ExactDomainEditorState(
    val session: Long = 0,
    val editingDomain: String? = null,
    val failure: ExactDomainEntryFailure? = null,
    val batchReceipt: WebsiteBatchReceipt? = null,
) {
    override fun toString(): String {
        return "ExactDomainEditorState(redacted)"
    }
}

internal data class ApplicationPolicyEditorState(
    val session: Long = 0,
    val isEditing: Boolean = false,
    val originalName: String? = null,
    val failure: ApplicationPolicyEntryFailure? = null,
) {
    override fun toString(): String {
        return "ApplicationPolicyEditorState(redacted)"
    }
}

internal data class ApplicationMappingsState(
    val snapshot: LocalApplicationMappingsSnapshot? = null,
    val isLoading: Boolean = true,
    val hasLoaded: Boolean = false,
    val isAvailable: Boolean = false,
    val access: LocalApplicationMappingsAccess? = null,
    val failure: ApplicationMappingFailure? = null,
    val mutation: ApplicationMappingMutation? = null,
    /** The app a Remove is removing, so its row shows it. */
    val removing: LocalApplicationMappingId? = null,
    /** The change behind [failure], which Try again repeats, with [failedMapping] for a Remove. */
    val failedMutation: ApplicationMappingMutation? = null,
    val failedMapping: LocalApplicationMappingId? = null,
) {
    override fun toString(): String {
        return "ApplicationMappingsState(redacted)"
    }
}

internal sealed interface TargetsSubmissionState {
    data object Idle : TargetsSubmissionState

    /** [domain] is the website the change is about, when it is about one, so its row can show it. */
    data class Saving(
        val mutation: TargetMutation,
        val domain: String? = null,
    ) : TargetsSubmissionState

    data class Failed(
        val failure: TargetsOperationFailure
    ) : TargetsSubmissionState
}

internal fun MutableStateFlow<ExactDomainEditorState>.resetDomainEditor() {
    update { state -> ExactDomainEditorState(session = state.session + 1, batchReceipt = state.batchReceipt) }
}

internal fun MutableStateFlow<ApplicationPolicyEditorState>.resetApplicationEditor() {
    update { state -> ApplicationPolicyEditorState(session = state.session + 1) }
}

internal fun MutableStateFlow<ExactDomainEditorState>.reconcileDomainEditorWith(
    snapshot: LocalTargetPolicyState,
    setId: PauseSetId,
) {
    update { state ->
        val editingDomain = state.editingDomain
        val remainsPresent = editingDomain == null || snapshot.sets.domainsOf(setId).any { domain -> domain.canonicalValue == editingDomain }
        if (remainsPresent) state else ExactDomainEditorState(session = state.session + 1)
    }
}

internal fun MutableStateFlow<ApplicationPolicyEditorState>.reconcileApplicationEditorWith(snapshot: LocalTargetPolicyState) {
    update { state ->
        val storedName = snapshot.policy.applicationPolicyName?.canonicalValue
        if (!state.isEditing || storedName == state.originalName) state else ApplicationPolicyEditorState(session = state.session + 1)
    }
}

internal fun createUiState(
    setId: PauseSetId,
    policyState: TargetsPolicyState,
    domainEditorState: ExactDomainEditorState,
    applicationEditorState: ApplicationPolicyEditorState,
    submissionState: TargetsSubmissionState,
    applicationMappingsState: ApplicationMappingsState,
): TargetsUiState {
    val policy = policyState.snapshot?.policy
    val domains = policyState.snapshot?.sets?.domainsOf(setId).orEmpty()

    return TargetsUiState(
        domains = domains.map { domain -> domain.canonicalValue }.toPersistentList(),
        domainEditorSession = domainEditorState.session,
        editingDomain = domainEditorState.editingDomain,
        domainInputFailure = domainEditorState.failure,
        websiteBatchReceipt = domainEditorState.batchReceipt,
        applicationPolicyName = policy?.applicationPolicyName?.canonicalValue,
        applicationEditorSession = applicationEditorState.session,
        isEditingApplicationPolicy = applicationEditorState.isEditing,
        applicationPolicyInputFailure = applicationEditorState.failure,
        operationFailure = (submissionState as? TargetsSubmissionState.Failed)?.failure ?: policyState.failure,
        savingMutation = (submissionState as? TargetsSubmissionState.Saving)?.mutation,
        savingDomain = (submissionState as? TargetsSubmissionState.Saving)?.domain,
        applicationMappings = applicationMappingsState.snapshot?.mappings.orEmpty().toPersistentList(),
        applicationMappingFailure = applicationMappingsState.failure,
        applicationMappingMutation = applicationMappingsState.mutation,
        removingApplicationMapping = applicationMappingsState.removing,
        failedApplicationMappingMutation = applicationMappingsState.failedMutation,
        isApplicationMappingLoading = applicationMappingsState.isLoading,
        hasLoadedApplicationMappings = applicationMappingsState.hasLoaded,
        isApplicationMappingAvailable = applicationMappingsState.isAvailable,
        applicationMappingsAccess = applicationMappingsState.access,
        isLoading = policyState.isLoading,
        hasLoaded = policyState.snapshot != null,
        setMissing = policyState.snapshot?.sets?.sets?.none { set -> set.id == setId } == true,
        windows = policyState.snapshot?.sets?.sets?.firstOrNull { set -> set.id == setId }?.windows.orEmpty()
            .mapKeys { (domain, _) -> domain.canonicalValue }.toPersistentMap(),
        limits = policyState.snapshot?.sets?.sets?.firstOrNull { set -> set.id == setId }?.budgets.orEmpty()
            .mapKeys { (domain, _) -> domain.canonicalValue }.toPersistentMap(),
    )
}

internal fun ApplicationPolicyNameFailure.toEntryFailure(): ApplicationPolicyEntryFailure {
    return when (this) {
        ApplicationPolicyNameFailure.EMPTY -> ApplicationPolicyEntryFailure.EMPTY
        ApplicationPolicyNameFailure.TOO_LONG -> ApplicationPolicyEntryFailure.TOO_LONG
        ApplicationPolicyNameFailure.INVALID_CHARACTERS -> ApplicationPolicyEntryFailure.INVALID_CHARACTERS
    }
}

internal fun LocalPolicyFailure.toLoadFailure(): TargetsOperationFailure {
    return if (this == LocalPolicyFailure.CORRUPTION) TargetsOperationFailure.CORRUPTED_POLICY else TargetsOperationFailure.LOAD_FAILED
}

internal fun LocalPolicyFailure.toSaveFailure(): TargetsOperationFailure {
    return when (this) {
        LocalPolicyFailure.REVISION_CONFLICT -> TargetsOperationFailure.REVISION_CONFLICT
        LocalPolicyFailure.CORRUPTION -> TargetsOperationFailure.CORRUPTED_POLICY
        else -> TargetsOperationFailure.SAVE_FAILED
    }
}

internal fun TargetsUiState.canMutatePolicy(): Boolean {
    return hasLoaded && !setMissing && !isLoading && !isSaving && !isMutatingApplicationMappings &&
        (operationFailure == null || operationFailure == TargetsOperationFailure.SAVE_FAILED)
}
