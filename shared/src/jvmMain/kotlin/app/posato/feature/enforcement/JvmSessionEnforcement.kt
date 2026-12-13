package app.posato.feature.enforcement

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

public interface BrowserEnforcementLink {
    /**
     * Applies [domains], all held; [windows] says when some of them may be left open (TARGETS-013), and
     * [pageMinutes] what the pause page says about a budgeted one (TARGETS-015).
     */
    public fun start(
        domains: List<String>,
        sessionEndEpochMillis: Long,
        windows: List<DomainWindowPlan>,
        pageMinutes: Map<String, Int> = emptyMap(),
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
        pageMinutes: Map<String, Int> = emptyMap(),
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
        pageMinutes: Map<String, Int> = emptyMap(),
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
     * failure of the applications after the websites changed clears both, as a failed apply does, except that
     * applications that could not be lifted stay held and the earlier request is reported as still in force.
     */
    override suspend fun replace(request: EnforcementRequest): EnforcementApplyReport? {
        if (!appliedBrowsers || request.domains.isEmpty()) {
            return super.replace(request)
        }
        val replaced = withContext(ioDispatcher) {
            try {
                browser.replace(request.domains, request.sessionEndEpochMillis, request.windows, request.pageMinutes)
            } catch (_: Exception) {
                false
            }
        }
        if (!replaced) {
            return super.replace(request)
        }
        return when (replaceApplications(request)) {
            ApplicationsReplaced.DONE -> {
                EnforcementApplyReport(EnforcementOutcome.APPLIED, false, false)
            }

            // Applications still held block more than asked, never less; the next change replaces them again.
            ApplicationsReplaced.STILL_HELD -> {
                null
            }

            ApplicationsReplaced.FAILED -> {
                clear()
                EnforcementApplyReport(EnforcementOutcome.FAILED, false, true)
            }
        }
    }

    private enum class ApplicationsReplaced { DONE, STILL_HELD, FAILED }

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

    private suspend fun replaceApplications(request: EnforcementRequest): ApplicationsReplaced {
        return withContext(ioDispatcher) {
            try {
                when {
                    request.mappingIds.isNotEmpty() -> {
                        val started = applications.start(request.mappingIds, request.sessionEndEpochMillis)
                        if (started) ApplicationsReplaced.DONE else ApplicationsReplaced.FAILED
                    }

                    appliedApplications -> {
                        val cleared = applications.clear() == EnforcementOutcome.CLEARED
                        if (cleared) ApplicationsReplaced.DONE else ApplicationsReplaced.STILL_HELD
                    }

                    else -> {
                        ApplicationsReplaced.DONE
                    }
                }
            } catch (_: Exception) {
                if (request.mappingIds.isEmpty() && appliedApplications) ApplicationsReplaced.STILL_HELD else ApplicationsReplaced.FAILED
            }
        }.also { outcome ->
            appliedApplications = when (outcome) {
                ApplicationsReplaced.DONE -> request.mappingIds.isNotEmpty()
                ApplicationsReplaced.STILL_HELD -> true
                ApplicationsReplaced.FAILED -> false
            }
        }
    }

    private suspend fun applyBoth(request: EnforcementRequest): EnforcementApplyReport {
        if (request.domains.isNotEmpty()) {
            val browsers = if (request.grantOnly) {
                browser.startWithGrant(request.domains, request.sessionEndEpochMillis, request.windows, request.pageMinutes)
            } else if (browser.start(request.domains, request.sessionEndEpochMillis, request.windows, request.pageMinutes)) {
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
