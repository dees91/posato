package app.posato.feature.targets.ui

import app.posato.feature.sync.domain.PauseSetId
import app.posato.feature.targets.data.LocalPolicyResult
import app.posato.feature.targets.data.LocalTargetPolicyStore
import app.posato.feature.targets.domain.ExactDomain
import app.posato.feature.targets.domain.WebsiteWindow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What asking to save a window rule did: started the save, found nothing to change, or could not save now. */
internal enum class WindowRuleSave { SAVING, UNCHANGED, REFUSED }

/** Which of the Open briefly dialog's two saves is running: a new rule, or Don't open. */
internal enum class WindowRulePending { SAVE, CLEAR }

/** Asks to save a website's window rule, or to clear it with null; the callback hears how a started save ended. */
internal typealias WindowRuleSetter = (String, WebsiteWindow?, (TargetsOperationFailure?) -> Unit) -> WindowRuleSave

/**
 * The set screen's window rules: saving one replaces this set's rules in the store, which authors it after the
 * website on a linked device. A rule saves as a website change, so the screen shows it saving as one.
 */
internal class TargetsWindowRules(
    private val store: LocalTargetPolicyStore,
    private val setId: PauseSetId,
    private val policyState: MutableStateFlow<TargetsPolicyState>,
    private val submissionState: MutableStateFlow<TargetsSubmissionState>,
    private val scope: CoroutineScope,
    private val canMutate: () -> Boolean,
) {
    /**
     * Sets [canonicalDomain]'s rule, or clears it when [window] is null; nothing changes for a website no longer in the
     * set. A request that cannot start now, as while another change saves, says so instead of being dropped; one that
     * starts calls [onSaved] when it ends, with the failure, if any.
     */
    fun set(
        canonicalDomain: String,
        window: WebsiteWindow?,
        onSaved: (TargetsOperationFailure?) -> Unit = {},
    ): WindowRuleSave {
        val snapshot = policyState.value.snapshot ?: return WindowRuleSave.REFUSED
        val domain = ExactDomain.restore(canonicalDomain) ?: return WindowRuleSave.UNCHANGED
        val sets = snapshot.sets.withWindow(setId, domain, window) ?: return WindowRuleSave.UNCHANGED
        if (sets == snapshot.sets) {
            return WindowRuleSave.UNCHANGED
        }
        if (!canMutate() || submissionState.value is TargetsSubmissionState.Saving) {
            return WindowRuleSave.REFUSED
        }
        submissionState.update { TargetsSubmissionState.Saving(TargetMutation.DOMAIN) }
        scope.launch {
            var failure: TargetsOperationFailure? = TargetsOperationFailure.SAVE_FAILED
            try {
                when (val result = store.replaceSets(snapshot.revision, sets)) {
                    is LocalPolicyResult.Success -> {
                        policyState.update { TargetsPolicyState(snapshot = result.value) }
                        submissionState.update { TargetsSubmissionState.Idle }
                        failure = null
                    }

                    is LocalPolicyResult.Failure -> {
                        failure = result.reason.toSaveFailure()
                        submissionState.update { TargetsSubmissionState.Failed(result.reason.toSaveFailure()) }
                    }
                }
            } catch (cancellationException: CancellationException) {
                throw cancellationException
            } catch (_: Exception) {
                submissionState.update { TargetsSubmissionState.Failed(TargetsOperationFailure.SAVE_FAILED) }
            } finally {
                submissionState.update { state -> if (state is TargetsSubmissionState.Saving) TargetsSubmissionState.Idle else state }
            }
            onSaved(failure)
        }
        return WindowRuleSave.SAVING
    }
}
