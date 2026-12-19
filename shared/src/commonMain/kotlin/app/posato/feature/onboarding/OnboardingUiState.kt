package app.posato.feature.onboarding

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.posato.feature.onboarding.data.LocalSetupResult
import app.posato.feature.onboarding.data.LocalSetupStore
import app.posato.feature.onboarding.data.SetupCompletion
import app.posato.feature.sync.domain.PauseSetId
import app.posato.feature.targets.data.LocalPolicyResult
import app.posato.feature.targets.data.LocalTargetPolicyStore
import app.posato.feature.targets.domain.ExactDomain
import app.posato.feature.targets.domain.TargetPolicy
import app.posato.feature.targets.domain.TargetPolicyValidationResult
import app.posato.feature.targets.ui.WebsiteBatchReceipt
import app.posato.feature.targets.ui.WebsiteBatchSubmission
import app.posato.feature.targets.ui.createWebsiteBatchSubmission
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch

internal enum class OnboardingStep {
    PURPOSE,
    PRIVACY,
    ICLOUD,
    PERMISSION,
    WEBSITE,
    SUMMARY
}

public enum class OnboardingPermissionPlatform {
    IOS,
    MAC,
    LINUX,
    ANDROID,
    WINDOWS,
}

internal data class OnboardingViewState(
    val step: OnboardingStep,
    val accessResult: ApplicationAccessResult?,
    val helperReadiness: MacHelperReadiness?,
    val savedWebsites: Int,
    val permissionRunning: Boolean,
    val websiteSaving: Boolean,
    val accessRequested: Boolean = false,
    val helperActivity: MacSetupActivity? = null,
    val macSetup: MacSetupPresentation? = null,
    val finishing: Boolean = false,
    val finishFailed: Boolean = false,
)

@Stable
internal class OnboardingUiState(
    private val setupStore: LocalSetupStore,
    private val policyStore: LocalTargetPolicyStore,
    private val applicationAccess: ApplicationAccessPort,
    val helperSetup: MacHelperSetupUiState,
    private val scope: CoroutineScope,
    private val offersIcloud: Boolean = true,
) {
    var step by mutableStateOf(OnboardingStep.PURPOSE)
        private set
    var completion by mutableStateOf<SetupCompletion?>(null)
        private set
    var permissionRunning by mutableStateOf(false)
        private set
    var websiteSaving by mutableStateOf(false)
        private set
    var finishing by mutableStateOf(false)
        private set
    var finishFailed by mutableStateOf(false)
        private set
    var accessResult by mutableStateOf<ApplicationAccessResult?>(null)
        private set

    /** The system request has answered once in this flow, so the iPhone step continues instead of asking again. */
    var accessRequested by mutableStateOf(false)
        private set
    val helperReadiness: MacHelperReadiness?
        get() {
            return helperSetup.readiness
        }
    var savedWebsites by mutableIntStateOf(0)
        private set

    fun snapshot(): OnboardingViewState {
        return OnboardingViewState(
            step = step,
            accessResult = accessResult,
            helperReadiness = helperReadiness,
            savedWebsites = savedWebsites,
            permissionRunning = permissionRunning || helperSetup.activity != null,
            websiteSaving = websiteSaving,
            accessRequested = accessRequested,
            helperActivity = helperSetup.activity,
            macSetup = helperSetup.presentation(),
            finishing = finishing,
            finishFailed = finishFailed,
        )
    }

    fun loadCompletion() {
        scope.launch {
            completion = when (val result = setupStore.read()) {
                is LocalSetupResult.Success -> result.value
                is LocalSetupResult.Failure -> SetupCompletion.UNKNOWN
            }
        }
    }

    fun advance() {
        // Leaving the Mac step stops a running setup before its next approval or password step.
        if (step == OnboardingStep.PERMISSION) {
            helperSetup.deferSetup()
        }
        step = when (step) {
            OnboardingStep.PURPOSE -> OnboardingStep.PRIVACY
            OnboardingStep.PRIVACY -> if (offersIcloud) OnboardingStep.ICLOUD else OnboardingStep.PERMISSION
            OnboardingStep.ICLOUD -> OnboardingStep.PERMISSION
            OnboardingStep.PERMISSION -> OnboardingStep.WEBSITE
            OnboardingStep.WEBSITE, OnboardingStep.SUMMARY -> OnboardingStep.SUMMARY
        }
        if (step == OnboardingStep.PERMISSION && accessResult == null) {
            scope.launch { applicationAccess.currentAccess()?.let { current -> if (accessResult == null) accessResult = current } }
        }
    }

    fun requestAccess() {
        if (permissionRunning) {
            return
        }
        permissionRunning = true
        scope.launch {
            try {
                accessResult = applicationAccess.requestAuthorization()
            } finally {
                accessRequested = true
                permissionRunning = false
            }
        }
    }

    fun enableHelper() {
        if (permissionRunning) {
            return
        }
        helperSetup.enable()
    }

    fun recheckHelper() {
        if (permissionRunning) {
            return
        }
        helperSetup.check()
    }

    fun openHelperSettings() {
        helperSetup.openSettings()
    }

    fun submitWebsites(
        input: String,
        submissionId: Long,
        onReceipt: (WebsiteBatchReceipt?) -> Unit,
    ) {
        if (websiteSaving) {
            return
        }
        websiteSaving = true
        scope.launch {
            try {
                onReceipt(persistWebsites(input, submissionId))
            } finally {
                websiteSaving = false
            }
        }
    }

    suspend fun refreshSavedWebsites(observeChanges: Boolean = false) {
        channelFlow {
            if (observeChanges) {
                launch(start = CoroutineStart.UNDISPATCHED) {
                    policyStore.policyChanges.collect { send(Unit) }
                }
            }
            send(Unit)
        }.conflate().collect {
            when (val read = policyStore.read()) {
                is LocalPolicyResult.Success -> savedWebsites = read.value.policy.domains.size
                is LocalPolicyResult.Failure -> Unit
            }
        }
    }

    /**
     * Saves that setup is finished, then closes the flow. A failed save is shown and keeps the summary open; the
     * next press tries again and closes the flow whatever the store answers, so a failing store never traps anyone.
     */
    fun finish(onFinished: () -> Unit) {
        if (finishing) {
            return
        }
        finishing = true
        val retried = finishFailed
        scope.launch {
            val saved = setupStore.markComplete() is LocalSetupResult.Success
            finishFailed = !saved
            if (saved || retried) {
                onFinished()
            } else {
                finishing = false
            }
        }
    }

    private suspend fun persistWebsites(
        input: String,
        submissionId: Long,
    ): WebsiteBatchReceipt? {
        val snapshot = when (val read = policyStore.read()) {
            is LocalPolicyResult.Success -> read.value
            is LocalPolicyResult.Failure -> return WebsiteBatchReceipt(submissionId, saved = false)
        }
        val target = snapshot.sets.resolvedDefault() ?: return WebsiteBatchReceipt(submissionId, saved = false)
        val held = snapshot.sets.domainsOf(target)
        val submission = createWebsiteBatchSubmission(input, held.map { domain -> domain.canonicalValue }, snapshot.domainsOutside(target))
        if (submission is WebsiteBatchSubmission.TooLong) {
            return WebsiteBatchReceipt(submissionId, saved = false, tooLong = true)
        }
        val ready = submission as WebsiteBatchSubmission.Ready
        if (ready.addedCount == 0) {
            savedWebsites = held.size
            return ready.toReceipt(submissionId, saved = true)
        }
        val domains = ready.canonicalDomains.map { value -> ExactDomain.restore(value) ?: return WebsiteBatchReceipt(submissionId, saved = false) }
        val sets = snapshot.sets.withDomains(target, domains) ?: return WebsiteBatchReceipt(submissionId, saved = false)
        return when (val replaced = policyStore.replaceSets(snapshot.revision, sets)) {
            is LocalPolicyResult.Success -> {
                savedWebsites = replaced.value.sets.domainsOf(target).size
                ready.toReceipt(submissionId, saved = true)
            }

            is LocalPolicyResult.Failure -> {
                WebsiteBatchReceipt(submissionId, saved = false)
            }
        }
    }
}

private fun WebsiteBatchSubmission.Ready.toReceipt(
    submissionId: Long,
    saved: Boolean,
): WebsiteBatchReceipt {
    return WebsiteBatchReceipt(
        submissionId = submissionId,
        saved = saved,
        addedCount = addedCount,
        duplicateCount = duplicateCount,
        rejectedIndices = rejectedIndices.toPersistentList(),
    )
}
