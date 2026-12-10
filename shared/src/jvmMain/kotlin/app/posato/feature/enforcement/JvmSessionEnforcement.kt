package app.posato.feature.enforcement

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

public interface BrowserEnforcementLink {
    /** Applies [domains], all held; [windows] says when some of them may be left open (TARGETS-013). */
    public fun start(
        domains: List<String>,
        sessionEndEpochMillis: Long,
        windows: List<DomainWindowPlan>,
    ): Boolean

    /**
     * Applies only through the standing grant and never shows a password dialog. Reports
     * [EnforcementOutcome.APPLIED], [EnforcementOutcome.AUTHORIZATION_REQUIRED] when the grant is not
     * usable, or [EnforcementOutcome.FAILED].
     */
    public fun startWithGrant(
        domains: List<String>,
        sessionEndEpochMillis: Long,
        windows: List<DomainWindowPlan>,
    ): EnforcementOutcome {
        return EnforcementOutcome.AUTHORIZATION_REQUIRED
    }

    /**
     * Replaces the websites of a running pause on the listener the system proxy already points at, without a clear
     * (MACOS-025). True only when the helper took them; false leaves the earlier websites in force. May throw when
     * the helper cannot be reached.
     */
    public fun replace(
        domains: List<String>,
        sessionEndEpochMillis: Long,
        windows: List<DomainWindowPlan>,
    ): Boolean {
        return false
    }

    /**
     * Reports [EnforcementOutcome.CLEARED] when nothing remains enforced,
     * [EnforcementOutcome.UNAVAILABLE] when the helper service is not registered,
     * approved, or compatible (nothing can be owned there), and
     * [EnforcementOutcome.FAILED] otherwise. May throw when the helper cannot be reached.
     */
    public fun clear(): EnforcementOutcome

    public fun isApplied(): Boolean?
}

public interface ApplicationEnforcementLink {
    public suspend fun start(
        mappingIds: List<String>,
        sessionEndEpochMillis: Long,
    ): Boolean

    /**
     * Reports [EnforcementOutcome.CLEARED] when nothing remains enforced,
     * [EnforcementOutcome.UNAVAILABLE] when the helper service is not registered,
     * approved, or compatible (nothing can be owned there), and
     * [EnforcementOutcome.FAILED] otherwise. May throw when the helper cannot be reached.
     */
    public suspend fun clear(): EnforcementOutcome

    public suspend fun isServiceReady(): Boolean?
}

public class JvmSessionEnforcement(
    private val browser: BrowserEnforcementLink,
    private val applications: ApplicationEnforcementLink,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : EnforcementPort {
    override val reapplyRequiresPrompt: Boolean = true

    private var appliedBrowsers: Boolean = false
    private var appliedApplications: Boolean = false

    override suspend fun apply(request: EnforcementRequest): EnforcementApplyReport {
        return withContext(ioDispatcher) {
            if (request.domains.isEmpty() && request.mappingIds.isEmpty()) {
                EnforcementApplyReport(EnforcementOutcome.NOTHING_TO_ENFORCE, false, false)
            } else {
                applyBoth(request)
            }
        }
    }

    override suspend fun clear(): EnforcementOutcome {
        return withContext(ioDispatcher) {
            try {
                val browserOutcome = browser.clear()
                val applicationsOutcome = applications.clear()
                appliedBrowsers = false
                appliedApplications = false
                combineClearOutcomes(browserOutcome, applicationsOutcome)
            } catch (_: Exception) {
                val owned = appliedBrowsers || appliedApplications
                appliedBrowsers = false
                appliedApplications = false
                if (owned) {
                    EnforcementOutcome.FAILED
                } else {
                    EnforcementOutcome.UNAVAILABLE
                }
            }
        }
    }

    /**
     * A running pause that still blocks websites takes the new ones on the helper's live listener, so the system
     * proxy never turns off between a clear and an apply (MACOS-025); applications are configured in place, as their
     * configure already replaces without a gap. A replacement is not an Apply and asks for no authorization. A
     * refusal, or a helper that cannot be reached, falls back to the clear and apply that every other change uses; a
     * failure of the applications after the websites changed clears both, as a failed apply does.
     */
    override suspend fun replace(request: EnforcementRequest): EnforcementApplyReport? {
        if (!appliedBrowsers || request.domains.isEmpty()) {
            return super.replace(request)
        }
        val replaced = withContext(ioDispatcher) {
            try {
                browser.replace(request.domains, request.sessionEndEpochMillis, request.windows)
            } catch (_: Exception) {
                false
            }
        }
        if (!replaced) {
            return super.replace(request)
        }
        if (!replaceApplications(request)) {
            clear()
            return EnforcementApplyReport(EnforcementOutcome.FAILED, false, true)
        }
        return EnforcementApplyReport(EnforcementOutcome.APPLIED, false, false)
    }

    override suspend fun status(): EnforcementOutcome {
        return withContext(ioDispatcher) {
            if (!appliedBrowsers && !appliedApplications) {
                EnforcementOutcome.CLEARED
            } else if (appliedBrowsers) {
                when (browser.isApplied()) {
                    true -> EnforcementOutcome.APPLIED
                    false -> EnforcementOutcome.CLEARED
                    null -> EnforcementOutcome.UNKNOWN
                }
            } else {
                when (applications.isServiceReady()) {
                    true -> EnforcementOutcome.APPLIED
                    false -> EnforcementOutcome.CLEARED
                    null -> EnforcementOutcome.UNKNOWN
                }
            }
        }
    }

    private suspend fun replaceApplications(request: EnforcementRequest): Boolean {
        return withContext(ioDispatcher) {
            try {
                when {
                    request.mappingIds.isNotEmpty() -> applications.start(request.mappingIds, request.sessionEndEpochMillis)
                    appliedApplications -> applications.clear() == EnforcementOutcome.CLEARED
                    else -> true
                }
            } catch (_: Exception) {
                false
            }
        }.also { ok -> appliedApplications = ok && request.mappingIds.isNotEmpty() }
    }

    private suspend fun applyBoth(request: EnforcementRequest): EnforcementApplyReport {
        if (request.domains.isNotEmpty()) {
            val browsers = if (request.grantOnly) {
                browser.startWithGrant(request.domains, request.sessionEndEpochMillis, request.windows)
            } else if (browser.start(request.domains, request.sessionEndEpochMillis, request.windows)) {
                EnforcementOutcome.APPLIED
            } else {
                EnforcementOutcome.FAILED
            }
            if (browsers != EnforcementOutcome.APPLIED) {
                appliedBrowsers = false
                appliedApplications = false
                return EnforcementApplyReport(browsers, false, !request.grantOnly)
            }
            appliedBrowsers = true
        } else {
            appliedBrowsers = false
        }
        if (request.mappingIds.isNotEmpty()) {
            if (!applications.start(request.mappingIds, request.sessionEndEpochMillis)) {
                browser.clear()
                appliedBrowsers = false
                appliedApplications = false
                return EnforcementApplyReport(EnforcementOutcome.FAILED, false, true)
            }
            appliedApplications = true
        } else {
            appliedApplications = false
        }
        return EnforcementApplyReport(EnforcementOutcome.APPLIED, false, false)
    }

    private fun combineClearOutcomes(
        browserOutcome: EnforcementOutcome,
        applicationsOutcome: EnforcementOutcome,
    ): EnforcementOutcome {
        return if (browserOutcome == EnforcementOutcome.CLEARED && applicationsOutcome == EnforcementOutcome.CLEARED) {
            EnforcementOutcome.CLEARED
        } else if (browserOutcome == EnforcementOutcome.FAILED || applicationsOutcome == EnforcementOutcome.FAILED) {
            EnforcementOutcome.FAILED
        } else {
            EnforcementOutcome.UNAVAILABLE
        }
    }
}
