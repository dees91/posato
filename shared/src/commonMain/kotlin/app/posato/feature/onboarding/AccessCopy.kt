package app.posato.feature.onboarding

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.posato.core.designsystem.PosatoButton
import app.posato.core.designsystem.PosatoButtonStyle
import app.posato.core.designsystem.PosatoCaption
import app.posato.core.designsystem.PosatoDevice
import app.posato.core.designsystem.PosatoHeading
import app.posato.core.designsystem.PosatoLayout
import app.posato.core.designsystem.PosatoNotice
import app.posato.core.designsystem.PosatoTone
import app.posato.core.designsystem.platformDevice
import app.posato.feature.targets.data.LocalApplicationMappingsAccess
import app.posato.generated.resources.Res
import app.posato.generated.resources.application_mapping_access_restricted
import app.posato.generated.resources.mac_setup_not_enabled
import app.posato.generated.resources.mac_setup_recovery
import app.posato.generated.resources.mac_setup_uncertain
import app.posato.generated.resources.mac_unified_body
import app.posato.generated.resources.mac_unified_defer
import app.posato.generated.resources.mac_unified_title
import app.posato.generated.resources.onboarding_action_continue
import app.posato.generated.resources.onboarding_action_not_now
import app.posato.generated.resources.onboarding_permission_android_action
import app.posato.generated.resources.onboarding_permission_android_body
import app.posato.generated.resources.onboarding_permission_android_body_full
import app.posato.generated.resources.onboarding_permission_android_denied
import app.posato.generated.resources.onboarding_permission_android_required
import app.posato.generated.resources.onboarding_permission_body_ipad
import app.posato.generated.resources.onboarding_permission_body_iphone
import app.posato.generated.resources.onboarding_permission_check_failed
import app.posato.generated.resources.onboarding_permission_control
import app.posato.generated.resources.onboarding_permission_defer
import app.posato.generated.resources.onboarding_permission_denied
import app.posato.generated.resources.onboarding_permission_ios_body
import app.posato.generated.resources.onboarding_permission_linux_action
import app.posato.generated.resources.onboarding_permission_linux_body
import app.posato.generated.resources.onboarding_permission_linux_body_full
import app.posato.generated.resources.onboarding_permission_linux_denied
import app.posato.generated.resources.onboarding_permission_linux_required
import app.posato.generated.resources.onboarding_permission_mac_action
import app.posato.generated.resources.onboarding_permission_mac_approval
import app.posato.generated.resources.onboarding_permission_mac_check_again
import app.posato.generated.resources.onboarding_permission_mac_open_settings
import app.posato.generated.resources.onboarding_permission_mac_unavailable
import app.posato.generated.resources.onboarding_permission_required
import app.posato.generated.resources.onboarding_permission_title
import app.posato.generated.resources.onboarding_permission_unavailable
import app.posato.generated.resources.onboarding_permission_windows_action
import app.posato.generated.resources.onboarding_permission_windows_body
import app.posato.generated.resources.onboarding_permission_windows_body_full
import app.posato.generated.resources.onboarding_permission_windows_denied
import app.posato.generated.resources.onboarding_permission_windows_required
import app.posato.generated.resources.onboarding_summary_access_off
import app.posato.generated.resources.onboarding_summary_access_on
import app.posato.generated.resources.onboarding_summary_access_unchecked
import app.posato.generated.resources.onboarding_summary_android_off
import app.posato.generated.resources.onboarding_summary_android_on
import app.posato.generated.resources.onboarding_summary_android_unchecked
import app.posato.generated.resources.onboarding_summary_helper_off
import app.posato.generated.resources.onboarding_summary_helper_on
import app.posato.generated.resources.onboarding_summary_linux_off
import app.posato.generated.resources.onboarding_summary_linux_on
import app.posato.generated.resources.onboarding_summary_linux_unchecked
import app.posato.generated.resources.onboarding_summary_windows_off
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** What the access step says on a host where one access grant, not the Mac helper, lets Posato pause. */
internal class AccessCopy(
    val body: StringResource,
    val action: StringResource,
    val on: StringResource,
    val off: StringResource,
    val unchecked: StringResource,
    val denied: StringResource,
    val required: StringResource,
)

internal fun OnboardingPermissionPlatform.accessCopy(): AccessCopy {
    return when (this) {
        OnboardingPermissionPlatform.LINUX -> AccessCopy(
            Res.string.onboarding_permission_linux_body,
            Res.string.onboarding_permission_linux_action,
            Res.string.onboarding_summary_linux_on,
            Res.string.onboarding_summary_linux_off,
            Res.string.onboarding_summary_linux_unchecked,
            Res.string.onboarding_permission_linux_denied,
            Res.string.onboarding_permission_linux_required,
        )

        OnboardingPermissionPlatform.WINDOWS -> AccessCopy(
            Res.string.onboarding_permission_windows_body,
            Res.string.onboarding_permission_windows_action,
            Res.string.onboarding_summary_linux_on,
            Res.string.onboarding_summary_windows_off,
            Res.string.onboarding_summary_linux_unchecked,
            Res.string.onboarding_permission_windows_denied,
            Res.string.onboarding_permission_windows_required,
        )

        OnboardingPermissionPlatform.ANDROID -> AccessCopy(
            Res.string.onboarding_permission_android_body,
            Res.string.onboarding_permission_android_action,
            Res.string.onboarding_summary_android_on,
            Res.string.onboarding_summary_android_off,
            Res.string.onboarding_summary_android_unchecked,
            Res.string.onboarding_permission_android_denied,
            Res.string.onboarding_permission_android_required,
        )

        OnboardingPermissionPlatform.IOS, OnboardingPermissionPlatform.MAC -> AccessCopy(
            Res.string.onboarding_permission_ios_body,
            Res.string.onboarding_action_continue,
            Res.string.onboarding_summary_access_on,
            Res.string.onboarding_summary_access_off,
            Res.string.onboarding_summary_access_unchecked,
            Res.string.onboarding_permission_denied,
            Res.string.onboarding_permission_required,
        )
    }
}

@Composable
internal fun permissionDescription(platform: OnboardingPermissionPlatform): String {
    val mac = stringResource(Res.string.mac_unified_body)
    val linux = stringResource(Res.string.onboarding_permission_linux_body_full)
    val windows = stringResource(Res.string.onboarding_permission_windows_body_full)
    val android = stringResource(Res.string.onboarding_permission_android_body_full)
    val iphone = stringResource(Res.string.onboarding_permission_body_iphone)
    val ipad = stringResource(Res.string.onboarding_permission_body_ipad)
    return when (platform) {
        OnboardingPermissionPlatform.MAC -> mac
        OnboardingPermissionPlatform.LINUX -> linux
        OnboardingPermissionPlatform.WINDOWS -> windows
        OnboardingPermissionPlatform.ANDROID -> android
        OnboardingPermissionPlatform.IOS -> if (platformDevice() == PosatoDevice.IPad) ipad else iphone
    }
}

internal fun OnboardingPermissionPlatform.accessActionControlId(): String {
    return when (this) {
        OnboardingPermissionPlatform.LINUX -> "onboarding_permission_linux_action"
        OnboardingPermissionPlatform.WINDOWS -> "onboarding_permission_windows_action"
        OnboardingPermissionPlatform.ANDROID -> "onboarding_permission_android_action"
        OnboardingPermissionPlatform.IOS, OnboardingPermissionPlatform.MAC -> "onboarding_permission_ios_action"
    }
}

/** Asks for this host's access; busy while the request runs, such as the Linux password prompt and install. */
@Composable
internal fun AccessAction(
    state: OnboardingViewState,
    platform: OnboardingPermissionPlatform,
    layout: PosatoLayout,
    onRequestAccess: () -> Unit,
) {
    OnboardingPrimaryAction(
        stringResource(platform.accessCopy().action),
        layout,
        onRequestAccess,
        enabled = !state.permissionRunning,
        busy = state.permissionRunning,
        controlId = platform.accessActionControlId(),
    )
}

/**
 * App Review guideline 5.1.1(iv): on iPhone and iPad the message before the Screen Time request has one way
 * forward, Continue, which always opens the system request. Once it has answered, Continue moves on whatever
 * the answer was.
 */
@Composable
internal fun IosPermissionAction(
    state: OnboardingViewState,
    layout: PosatoLayout,
    onRequestAccess: () -> Unit,
    onContinue: () -> Unit,
) {
    if (state.accessRequested || state.accessResult == ApplicationAccessResult.Unavailable) {
        OnboardingPrimaryAction(
            stringResource(Res.string.onboarding_action_continue),
            layout,
            onContinue,
            controlId = "onboarding_action_continue",
        )
    } else {
        AccessAction(state, OnboardingPermissionPlatform.IOS, layout, onRequestAccess)
    }
}

/**
 * Whether the permission step may say that setup goes on without access. On iPhone and iPad nothing suggests putting
 * the Screen Time request off before it has answered (guideline 5.1.1(iv)).
 */
internal fun OnboardingViewState.offersPermissionDeferral(platform: OnboardingPermissionPlatform): Boolean {
    return accessResult != ApplicationAccessResult.Unavailable &&
        (platform != OnboardingPermissionPlatform.IOS || accessRequested)
}
