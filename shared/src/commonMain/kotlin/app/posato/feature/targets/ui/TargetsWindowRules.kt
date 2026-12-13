package app.posato.feature.targets.ui

import app.posato.feature.sync.domain.PauseSetId
import app.posato.feature.targets.data.LocalPolicyResult
import app.posato.feature.targets.data.LocalTargetPolicyStore
import app.posato.feature.targets.domain.DailyLimit
import app.posato.feature.targets.domain.ExactDomain
import app.posato.feature.targets.domain.PauseSets
import app.posato.feature.targets.domain.WebsiteWindow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A website's rule as its row's dialogs set it: an Open briefly rule (TARGETS-013) or a daily limit (TARGETS-015), null to clear. */
internal sealed interface WebsiteRule {
    data class Window(
        val window: WebsiteWindow?,
    ) : WebsiteRule

    data class Limit(
        val limit: DailyLimit?,
    ) : WebsiteRule
}

/** What asking to save a window rule did: started the save, found nothing to change, or could not save now. */
internal enum class WindowRuleSave { SAVING, UNCHANGED, REFUSED }

/** Which of a rule dialog's two saves is running: a new rule or limit, or Don't open and No limit. */
internal enum class WindowRulePending { SAVE, CLEAR }

/** Asks to save or clear a website's rule; the callback hears how a started save ended. */
internal typealias WindowRuleSetter = (String, WebsiteRule, (TargetsOperationFailure?) -> Unit) -> WindowRuleSave

/**
 * The set screen's window rules and daily limits: saving one replaces this set's rules in the store, which authors it
 * after the website on a linked device. A website has a rule or a limit, never both, so saving one clears the other. A
 * rule saves as a website change, so the screen shows it saving as one.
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
     * Sets [canonicalDomain]'s rule or limit, or clears it when [rule] holds null; nothing changes for a website no
     * longer in the set. A request that cannot start now, as while another change saves, says so instead of being dropped; one that
     * starts calls [onSaved] when it ends, with the failure, if any.
     */
    fun set(
        canonicalDomain: String,
        rule: WebsiteRule,
        onSaved: (TargetsOperationFailure?) -> Unit = {},
    ): WindowRuleSave {
        val snapshot = policyState.value.snapshot ?: return WindowRuleSave.REFUSED
        val domain = ExactDomain.restore(canonicalDomain) ?: return WindowRuleSave.UNCHANGED
        val sets = snapshot.sets.withRule(domain, rule) ?: return WindowRuleSave.UNCHANGED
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

    private fun PauseSets.withRule(
        domain: ExactDomain,
        rule: WebsiteRule,
    ): PauseSets? {
        return when (rule) {
            is WebsiteRule.Window -> withWindow(setId, domain, rule.window)
            is WebsiteRule.Limit -> withBudget(setId, domain, rule.limit)
        }
    }
}
