package app.posato.desktop.macos

import app.posato.feature.enforcement.DomainWindowPlan

internal sealed interface BrowserDomainEnforcementResult {
    data class Active(
        val port: UShort,
    ) : BrowserDomainEnforcementResult {
        override fun toString(): String {
            return "BrowserDomainEnforcementResult.Active(redacted)"
        }
    }

    data class Failed(
        val result: HelperResult,
    ) : BrowserDomainEnforcementResult {
        override fun toString(): String {
            return "BrowserDomainEnforcementResult.Failed(redacted)"
        }
    }
}

internal class MacOsBrowserDomainEnforcer(
    private val commands: MacOsBrowserDomainCommands,
) {
    fun start(
        domains: List<String>,
        sessionEndEpochMilliseconds: Long? = null,
        grantOnly: Boolean = false,
        windows: List<DomainWindowPlan> = emptyList(),
        pageMinutes: Map<String, Int> = emptyMap(),
    ): BrowserDomainEnforcementResult {
        if (domains.isEmpty() || domains.any { domain -> domain.isBlank() }) {
            return BrowserDomainEnforcementResult.Failed(
                HelperResult(
                    outcome = HelperResult.Outcome.Failure,
                    serviceState = HelperResult.State.Ready,
                    ownershipPhase = HelperResult.Phase.Idle,
                    requiredAction = HelperResult.RequiredAction.None,
                    failure = HelperResult.Failure.InvalidInput,
                ),
            )
        }
        val grantedWithoutPrompt = commands.grantState() == HelperGrantState.On
        if (grantOnly && !grantedWithoutPrompt) {
            return BrowserDomainEnforcementResult.Failed(grantUnavailable())
        }
        val configured = commands.configureBrowserDomains(domains, sessionEndEpochMilliseconds, windows, pageMinutes)
        // A new session is configured only on an idle helper; anything else is not a listener this start may apply.
        if (configured.result.outcome != HelperResult.Outcome.Success ||
            configured.result.ownershipPhase != HelperResult.Phase.Idle ||
            configured.port == 0.toUShort()
        ) {
            return BrowserDomainEnforcementResult.Failed(configured.result)
        }
        var applied = if (grantOnly) commands.applyWithGrant(configured.port) else applyAfterPersonAction(configured.port, grantedWithoutPrompt)
        if (applied.outcome == HelperResult.Outcome.UnknownOutcome) {
            applied = commands.reconcileUnknown()
        }
        val verifiedActive = applied.outcome == HelperResult.Outcome.Success &&
            applied.ownershipPhase == HelperResult.Phase.Applied
        if (!verifiedActive) {
            clear()
            return BrowserDomainEnforcementResult.Failed(applied)
        }
        return BrowserDomainEnforcementResult.Active(configured.port)
    }

    /**
     * Runs only for the person's own start or Resume. The grant state is read here rather than
     * cached, because a relaunch or a login launch leaves any earlier reading stale. A grant the
     * daemon no longer accepts falls back to the administrator prompt once.
     */
    private fun applyAfterPersonAction(
        port: UShort,
        grantedWithoutPrompt: Boolean,
    ): HelperResult {
        if (!grantedWithoutPrompt) {
            return commands.apply(port)
        }
        val granted = commands.applyWithGrant(port)
        if (granted.failure == HelperResult.Failure.StandingGrantUnavailable) {
            return commands.apply(port)
        }
        return granted
    }

    /**
     * Hands a running pause's websites to the listener the system proxy already points at (MACOS-025). It is not an
     * Apply: no grant is read and nothing can prompt. True only when the helper took them on its live listener; on
     * false the earlier websites stay, and the caller falls back to a clear and an apply.
     */
    fun replace(
        domains: List<String>,
        sessionEndEpochMilliseconds: Long,
        windows: List<DomainWindowPlan>,
        pageMinutes: Map<String, Int> = emptyMap(),
    ): Boolean {
        if (domains.isEmpty() || domains.any { domain -> domain.isBlank() }) {
            return false
        }
        val replaced = commands.replaceBrowserDomains(domains, sessionEndEpochMilliseconds, windows, pageMinutes)
        return replaced.result.outcome == HelperResult.Outcome.Success &&
            replaced.result.ownershipPhase == HelperResult.Phase.Applied &&
            replaced.port != 0.toUShort()
    }

    private fun grantUnavailable(): HelperResult {
        return HelperResult(
            outcome = HelperResult.Outcome.Failure,
            serviceState = HelperResult.State.Ready,
            ownershipPhase = HelperResult.Phase.Idle,
            requiredAction = HelperResult.RequiredAction.None,
            failure = HelperResult.Failure.StandingGrantUnavailable,
        )
    }

    fun clear(): HelperResult {
        var restored = commands.restore()
        if (restored.outcome == HelperResult.Outcome.UnknownOutcome) {
            restored = commands.reconcileUnknown()
        }
        return restored
    }
}
