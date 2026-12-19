package app.posato.feature.onboarding

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.posato.core.designsystem.PosatoButton
import app.posato.core.designsystem.PosatoButtonStyle
import app.posato.core.designsystem.PosatoCaption
import app.posato.core.designsystem.PosatoHeading
import app.posato.core.designsystem.PosatoLayout
import app.posato.core.designsystem.PosatoNotice
import app.posato.core.designsystem.PosatoTone
import app.posato.feature.targets.data.LocalApplicationMappingsAccess
import app.posato.generated.resources.Res
import app.posato.generated.resources.application_mapping_access_restricted
import app.posato.generated.resources.mac_setup_not_enabled
import app.posato.generated.resources.mac_setup_recovery
import app.posato.generated.resources.mac_setup_uncertain
import app.posato.generated.resources.mac_unified_defer
import app.posato.generated.resources.mac_unified_title
import app.posato.generated.resources.onboarding_action_continue
import app.posato.generated.resources.onboarding_action_not_now
import app.posato.generated.resources.onboarding_permission_android_action
import app.posato.generated.resources.onboarding_permission_android_body
import app.posato.generated.resources.onboarding_permission_android_denied
import app.posato.generated.resources.onboarding_permission_android_required
import app.posato.generated.resources.onboarding_permission_check_failed
import app.posato.generated.resources.onboarding_permission_control
import app.posato.generated.resources.onboarding_permission_defer
import app.posato.generated.resources.onboarding_permission_denied
import app.posato.generated.resources.onboarding_permission_ios_body
import app.posato.generated.resources.onboarding_permission_linux_action
import app.posato.generated.resources.onboarding_permission_linux_body
import app.posato.generated.resources.onboarding_permission_linux_denied
import app.posato.generated.resources.onboarding_permission_linux_install_failed
import app.posato.generated.resources.onboarding_permission_linux_installing
import app.posato.generated.resources.onboarding_permission_linux_required
import app.posato.generated.resources.onboarding_permission_mac_action
import app.posato.generated.resources.onboarding_permission_mac_approval
import app.posato.generated.resources.onboarding_permission_mac_check_again
import app.posato.generated.resources.onboarding_permission_mac_open_settings
import app.posato.generated.resources.onboarding_permission_mac_unavailable
import app.posato.generated.resources.onboarding_permission_required
import app.posato.generated.resources.onboarding_permission_title
import app.posato.generated.resources.onboarding_permission_unavailable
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
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ApplicationAccessResult.accessMessage(platform: OnboardingPermissionPlatform = OnboardingPermissionPlatform.IOS): String {
    return when (this) {
        is ApplicationAccessResult.Determined -> {
            when (access) {
                LocalApplicationMappingsAccess.READY -> {
                    stringResource(platform.accessCopy().on)
                }

                LocalApplicationMappingsAccess.AUTHORIZATION_REQUIRED -> {
                    stringResource(platform.accessCopy().required)
                }

                LocalApplicationMappingsAccess.AUTHORIZATION_DENIED -> {
                    stringResource(platform.accessCopy().denied)
                }

                LocalApplicationMappingsAccess.RESTRICTED -> {
                    stringResource(Res.string.application_mapping_access_restricted)
                }
            }
        }

        ApplicationAccessResult.Unavailable -> {
            stringResource(Res.string.onboarding_permission_unavailable)
        }

        ApplicationAccessResult.Failed -> {
            if (platform == OnboardingPermissionPlatform.LINUX) {
                stringResource(Res.string.onboarding_permission_linux_install_failed)
            } else {
                stringResource(Res.string.onboarding_permission_check_failed)
            }
        }
    }
}

@Composable
internal fun OnboardingViewState.permissionSummary(permissionPlatform: OnboardingPermissionPlatform): String {
    val copy = permissionPlatform.accessCopy()
    return when (permissionPlatform) {
        OnboardingPermissionPlatform.IOS,
        OnboardingPermissionPlatform.LINUX,
        OnboardingPermissionPlatform.ANDROID,
        OnboardingPermissionPlatform.WINDOWS -> {
            when (val result = accessResult) {
                is ApplicationAccessResult.Determined -> {
                    if (result.access == LocalApplicationMappingsAccess.READY) {
                        stringResource(copy.on)
                    } else {
                        stringResource(copy.off)
                    }
                }

                ApplicationAccessResult.Unavailable -> {
                    stringResource(Res.string.onboarding_permission_unavailable)
                }

                ApplicationAccessResult.Failed -> {
                    stringResource(copy.unchecked)
                }

                null -> {
                    stringResource(copy.off)
                }
            }
        }

        OnboardingPermissionPlatform.MAC -> {
            when (helperReadiness) {
                MacHelperReadiness.READY -> {
                    stringResource(Res.string.onboarding_summary_helper_on)
                }

                else -> {
                    stringResource(Res.string.onboarding_summary_helper_off)
                }
            }
        }
    }
}

@Composable
internal fun PermissionStep(
    state: OnboardingViewState,
    platform: OnboardingPermissionPlatform,
    layout: PosatoLayout,
    onRequestAccess: () -> Unit,
    onEnableHelper: () -> Unit,
    onRecheckHelper: () -> Unit,
    onOpenHelperSettings: () -> Unit,
    onContinue: () -> Unit,
    onSetUpMac: () -> Unit = {},
) {
    val macSetup = state.macSetup
    val ready = macSetup?.takeIf { platform == OnboardingPermissionPlatform.MAC }?.setupComplete ?: state.hasDeviceAccess(platform)
    OnboardingPage(
        layout = layout,
        actions = {
            if (platform == OnboardingPermissionPlatform.MAC && macSetup != null) {
                MacSetupStepActions(state, macSetup, layout, onSetUpMac, onContinue)
            } else if (ready) {
                OnboardingPrimaryAction(
                    stringResource(Res.string.onboarding_action_continue),
                    layout,
                    onContinue,
                    controlId = "onboarding_action_continue",
                )
            } else {
                OnboardingActions(layout) {
                    if (platform == OnboardingPermissionPlatform.MAC) {
                        MacPermissionActions(state, layout, onEnableHelper, onRecheckHelper, onOpenHelperSettings)
                    } else if (platform == OnboardingPermissionPlatform.IOS) {
                        IosPermissionAction(state, layout, onRequestAccess, onContinue)
                    } else if (state.accessResult != ApplicationAccessResult.Unavailable) {
                        AccessAction(state, platform, layout, onRequestAccess)
                    }
                    if (platform != OnboardingPermissionPlatform.IOS) {
                        PosatoButton(
                            onClick = onContinue,
                            style = PosatoButtonStyle.Quiet,
                            enabled = state.canDeferPermission(platform),
                            controlId = "onboarding_action_not_now",
                        ) {
                            Text(stringResource(Res.string.onboarding_action_not_now))
                        }
                    }
                }
            }
        },
    ) {
        PermissionHeading(platform, layout)
        PosatoNotice {
            Text(stringResource(Res.string.onboarding_permission_control))
        }
        if (platform == OnboardingPermissionPlatform.MAC) {
            MacPermissionContent(state, layout, onEnableHelper, onRecheckHelper, onOpenHelperSettings)
        } else {
            PermissionStatus(state, platform)
        }
        if (!ready && state.accessResult != ApplicationAccessResult.Unavailable) {
            PosatoCaption(
                if (platform == OnboardingPermissionPlatform.MAC) {
                    stringResource(Res.string.mac_unified_defer)
                } else {
                    stringResource(Res.string.onboarding_permission_defer)
                },
            )
        }
    }
}

@Composable
internal fun PermissionStatus(
    state: OnboardingViewState,
    platform: OnboardingPermissionPlatform,
) {
    when (platform) {
        OnboardingPermissionPlatform.IOS,
        OnboardingPermissionPlatform.LINUX,
        OnboardingPermissionPlatform.ANDROID,
        OnboardingPermissionPlatform.WINDOWS -> {
            val message = state.accessResult?.accessMessage(platform)
            if (state.permissionRunning && platform == OnboardingPermissionPlatform.LINUX) {
                // Installing the service asks for the password and then waits for the service, which takes a while.
                PosatoNotice(tone = PosatoTone.Neutral, announceChanges = true) {
                    Text(stringResource(Res.string.onboarding_permission_linux_installing))
                }
            } else if (message != null) {
                PosatoNotice(
                    tone = if (state.hasDeviceAccess(platform)) PosatoTone.Positive else PosatoTone.Caution,
                    announceChanges = true,
                ) { Text(message) }
            }
        }

        OnboardingPermissionPlatform.MAC -> {
            val activity = state.helperActivity
            if (activity != null) {
                PosatoNotice(tone = PosatoTone.Neutral, announceChanges = true) {
                    Text(stringResource(activity.label()))
                }
            } else {
                state.helperReadiness?.let { readiness ->
                    MacHelperReadinessNotice(readiness, Res.string.onboarding_permission_mac_unavailable)
                }
            }
        }
    }
}

@Composable
internal fun MacHelperReadiness.message(unavailable: StringResource): String {
    return when (this) {
        MacHelperReadiness.READY -> stringResource(Res.string.onboarding_summary_helper_on)
        MacHelperReadiness.APPROVAL_REQUIRED -> stringResource(Res.string.onboarding_permission_mac_approval)
        MacHelperReadiness.NOT_ENABLED -> stringResource(Res.string.mac_setup_not_enabled)
        MacHelperReadiness.UNCERTAIN -> stringResource(Res.string.mac_setup_uncertain)
        MacHelperReadiness.RECOVERY_REQUIRED -> stringResource(Res.string.mac_setup_recovery)
        MacHelperReadiness.UNAVAILABLE -> stringResource(unavailable)
    }
}

@Composable
internal fun MacHelperReadinessNotice(
    readiness: MacHelperReadiness,
    unavailable: StringResource,
    modifier: Modifier = Modifier,
    announceChanges: Boolean = true,
) {
    PosatoNotice(
        modifier = modifier,
        tone = if (readiness == MacHelperReadiness.READY) PosatoTone.Positive else PosatoTone.Caution,
        announceChanges = announceChanges,
    ) { Text(readiness.message(unavailable)) }
}

@Composable
private fun MacHelperApprovalActions(
    layout: PosatoLayout,
    running: Boolean,
    activity: MacSetupActivity?,
    onOpenSettings: () -> Unit,
    onRecheck: () -> Unit,
) {
    OnboardingPrimaryAction(
        stringResource(Res.string.onboarding_permission_mac_open_settings),
        layout,
        onOpenSettings,
        enabled = !running,
        controlId = "onboarding_permission_mac_open_settings",
    )
    PosatoButton(
        onClick = onRecheck,
        style = PosatoButtonStyle.Secondary,
        enabled = !running,
        busy = activity == MacSetupActivity.CHECKING,
        controlId = "onboarding_permission_mac_check_again",
    ) { Text(stringResource(Res.string.onboarding_permission_mac_check_again)) }
}

internal fun OnboardingViewState.hasDeviceAccess(platform: OnboardingPermissionPlatform): Boolean {
    return when (platform) {
        OnboardingPermissionPlatform.IOS,
        OnboardingPermissionPlatform.LINUX,
        OnboardingPermissionPlatform.ANDROID,
        OnboardingPermissionPlatform.WINDOWS -> {
            (accessResult as? ApplicationAccessResult.Determined)?.access == LocalApplicationMappingsAccess.READY
        }

        OnboardingPermissionPlatform.MAC -> {
            helperReadiness == MacHelperReadiness.READY
        }
    }
}

internal fun OnboardingViewState.canDeferPermission(platform: OnboardingPermissionPlatform): Boolean {
    return when (platform) {
        OnboardingPermissionPlatform.IOS,
        OnboardingPermissionPlatform.LINUX,
        OnboardingPermissionPlatform.ANDROID,
        OnboardingPermissionPlatform.WINDOWS -> !permissionRunning

        OnboardingPermissionPlatform.MAC -> true
    }
}

@Composable
internal fun MacPermissionActions(
    state: OnboardingViewState,
    layout: PosatoLayout,
    onEnableHelper: () -> Unit,
    onRecheckHelper: () -> Unit,
    onOpenHelperSettings: () -> Unit,
) {
    when (state.helperReadiness) {
        MacHelperReadiness.APPROVAL_REQUIRED -> {
            MacHelperApprovalActions(layout, state.permissionRunning, state.helperActivity, onOpenHelperSettings, onRecheckHelper)
        }

        MacHelperReadiness.UNCERTAIN,
        MacHelperReadiness.RECOVERY_REQUIRED,
        MacHelperReadiness.UNAVAILABLE -> {
            OnboardingPrimaryAction(
                stringResource(Res.string.onboarding_permission_mac_check_again),
                layout,
                onRecheckHelper,
                enabled = !state.permissionRunning,
                busy = state.helperActivity == MacSetupActivity.CHECKING,
                controlId = "onboarding_permission_mac_check_again",
            )
        }

        MacHelperReadiness.NOT_ENABLED, MacHelperReadiness.READY, null -> {
            OnboardingPrimaryAction(
                stringResource(Res.string.onboarding_permission_mac_action),
                layout,
                onEnableHelper,
                enabled = !state.permissionRunning,
                busy = state.helperActivity == MacSetupActivity.ENABLING,
                controlId = "onboarding_permission_mac_action",
            )
        }
    }
}

@Composable
private fun PermissionHeading(
    platform: OnboardingPermissionPlatform,
    layout: PosatoLayout,
) {
    val macTitle = stringResource(Res.string.mac_unified_title)
    val roomTitle = stringResource(Res.string.onboarding_permission_title)
    PosatoHeading(
        if (platform == OnboardingPermissionPlatform.MAC) macTitle else roomTitle,
        description = permissionDescription(platform),
        layout = layout,
    )
}
