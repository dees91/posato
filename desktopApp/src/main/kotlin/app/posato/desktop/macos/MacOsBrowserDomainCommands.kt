package app.posato.desktop.macos

import app.posato.feature.enforcement.DomainWindowPlan

internal interface MacOsBrowserDomainCommands {
    fun configureBrowserDomains(
        domains: List<String>,
        sessionEndEpochMilliseconds: Long?,
        windows: List<DomainWindowPlan> = emptyList(),
        pageMinutes: Map<String, Int> = emptyMap(),
    ): BrowserDomainConfigureResponse

    /** Replaces the websites of the listener an owned Apply points at (MACOS-025); not an Apply. */
    fun replaceBrowserDomains(
        domains: List<String>,
        sessionEndEpochMilliseconds: Long?,
        windows: List<DomainWindowPlan> = emptyList(),
        pageMinutes: Map<String, Int> = emptyMap(),
    ): BrowserDomainConfigureResponse

    fun apply(port: UShort): HelperResult

    fun applyWithGrant(port: UShort): HelperResult

    fun grantState(): HelperGrantState

    fun restore(): HelperResult

    fun reconcileUnknown(): HelperResult
}
