package app.posato.feature.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import app.posato.core.designsystem.PosatoButton
import app.posato.core.designsystem.PosatoButtonStyle
import app.posato.core.designsystem.PosatoCaption
import app.posato.core.designsystem.PosatoHeading
import app.posato.core.designsystem.PosatoIcon
import app.posato.core.designsystem.PosatoIcons
import app.posato.core.designsystem.PosatoIntervalArtwork
import app.posato.core.designsystem.PosatoLayout
import app.posato.core.designsystem.PosatoNotice
import app.posato.core.designsystem.PosatoPrivacyPoint
import app.posato.core.designsystem.PosatoSpace
import app.posato.core.designsystem.PosatoTone
import app.posato.core.designsystem.stringResourceForDevice
import app.posato.feature.sync.bootstrap.AppleSyncState
import app.posato.feature.sync.bootstrap.SyncStatus
import app.posato.feature.sync.ui.SyncActivity
import app.posato.feature.sync.ui.SyncNotice
import app.posato.feature.sync.ui.statusMessage
import app.posato.feature.sync.ui.summary
import app.posato.feature.targets.ui.TargetsBrowserState
import app.posato.feature.targets.ui.WebsiteEntry
import app.posato.generated.resources.Res
import app.posato.generated.resources.action_check_again
import app.posato.generated.resources.action_sync_now
import app.posato.generated.resources.action_sync_with_icloud
import app.posato.generated.resources.count_websites_saved
import app.posato.generated.resources.onboarding_action_begin
import app.posato.generated.resources.onboarding_action_continue
import app.posato.generated.resources.onboarding_action_not_now
import app.posato.generated.resources.onboarding_action_open_session
import app.posato.generated.resources.onboarding_finish_failed
import app.posato.generated.resources.onboarding_icloud_body
import app.posato.generated.resources.onboarding_icloud_linking_websites
import app.posato.generated.resources.onboarding_icloud_optional
import app.posato.generated.resources.onboarding_icloud_title
import app.posato.generated.resources.onboarding_permission_control
import app.posato.generated.resources.onboarding_privacy_collection
import app.posato.generated.resources.onboarding_privacy_collection_detail
import app.posato.generated.resources.onboarding_privacy_encryption
import app.posato.generated.resources.onboarding_privacy_encryption_detail
import app.posato.generated.resources.onboarding_privacy_intro
import app.posato.generated.resources.onboarding_privacy_local_apps
import app.posato.generated.resources.onboarding_privacy_local_apps_detail
import app.posato.generated.resources.onboarding_privacy_title
import app.posato.generated.resources.onboarding_purpose_body
import app.posato.generated.resources.onboarding_purpose_title
import app.posato.generated.resources.onboarding_saved_on_computer
import app.posato.generated.resources.onboarding_saved_on_ipad
import app.posato.generated.resources.onboarding_saved_on_iphone
import app.posato.generated.resources.onboarding_saved_on_mac
import app.posato.generated.resources.onboarding_saved_on_phone
import app.posato.generated.resources.onboarding_summary_access_note
import app.posato.generated.resources.onboarding_summary_body
import app.posato.generated.resources.onboarding_summary_empty_body
import app.posato.generated.resources.onboarding_summary_helper_note
import app.posato.generated.resources.onboarding_summary_local_only
import app.posato.generated.resources.onboarding_summary_no_websites
import app.posato.generated.resources.onboarding_summary_one_website
import app.posato.generated.resources.onboarding_summary_scope
import app.posato.generated.resources.onboarding_summary_sync_on
import app.posato.generated.resources.onboarding_summary_title
import app.posato.generated.resources.onboarding_summary_websites
import app.posato.generated.resources.onboarding_waiting_continue
import app.posato.generated.resources.onboarding_website_body
import app.posato.generated.resources.onboarding_website_title
import app.posato.generated.resources.sync_checking_key
import app.posato.generated.resources.sync_finished_now
import app.posato.generated.resources.sync_icloud_connecting
import app.posato.generated.resources.sync_now_running
import app.posato.generated.resources.sync_waiting_explanation
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun PurposeStep(
    onContinue: () -> Unit,
    layout: PosatoLayout,
) {
    OnboardingPage(
        layout = layout,
        actions = {
            OnboardingPrimaryAction(stringResource(Res.string.onboarding_action_begin), layout, onContinue, controlId = "onboarding_action_begin")
        },
    ) {
        PosatoIntervalArtwork()
        PosatoHeading(
            stringResource(Res.string.onboarding_purpose_title),
            description = stringResource(Res.string.onboarding_purpose_body),
            layout = layout,
        )
        PosatoCaption(stringResource(Res.string.onboarding_permission_control))
    }
}

@Composable
internal fun PrivacyStep(
    onContinue: () -> Unit,
    layout: PosatoLayout,
) {
    OnboardingPage(
        layout = layout,
        actions = {
            OnboardingPrimaryAction(
                stringResource(Res.string.onboarding_action_continue),
                layout,
                onContinue,
                controlId = "onboarding_action_continue",
            )
        },
    ) {
        PosatoHeading(
            stringResource(Res.string.onboarding_privacy_title),
            description = stringResource(Res.string.onboarding_privacy_intro),
            layout = layout,
        )
        Column {
            PosatoPrivacyPoint(
                headlineContent = { Text(stringResource(Res.string.onboarding_privacy_collection)) },
                leadingContent = { PosatoIcon(PosatoIcons.Check, null) },
                supportingContent = { PosatoCaption(stringResource(Res.string.onboarding_privacy_collection_detail)) },
            )
            PosatoPrivacyPoint(
                headlineContent = { Text(stringResource(Res.string.onboarding_privacy_encryption)) },
                leadingContent = { PosatoIcon(PosatoIcons.Cloud, null) },
                supportingContent = { PosatoCaption(stringResource(Res.string.onboarding_privacy_encryption_detail)) },
            )
            PosatoPrivacyPoint(
                headlineContent = { Text(stringResource(Res.string.onboarding_privacy_local_apps)) },
                leadingContent = { PosatoIcon(PosatoIcons.Apps, null) },
                supportingContent = { PosatoCaption(stringResource(Res.string.onboarding_privacy_local_apps_detail)) },
            )
        }
    }
}

@Composable
internal fun IcloudStep(
    syncSnapshot: AppleSyncState,
    syncRunning: Boolean,
    onSync: () -> Unit,
    onDefer: () -> Unit,
    layout: PosatoLayout,
    syncActivity: SyncActivity? = null,
    syncNotice: SyncNotice? = null,
) {
    val running = syncRunning || syncSnapshot.checkingJoin || syncSnapshot.status == SyncStatus.SYNCING
    OnboardingPage(
        layout = layout,
        actions = { IcloudActions(syncSnapshot, running, syncActivity, layout, onSync, onDefer) },
    ) {
        PosatoHeading(
            stringResource(Res.string.onboarding_icloud_title),
            description = stringResource(Res.string.onboarding_icloud_body),
            layout = layout,
        )
        PosatoPrivacyPoint(
            headlineContent = { Text(stringResource(Res.string.onboarding_privacy_local_apps)) },
            leadingContent = { PosatoIcon(PosatoIcons.Apps, null) },
            supportingContent = { PosatoCaption(stringResource(Res.string.onboarding_privacy_local_apps_detail)) },
        )
        if (syncActivity == SyncActivity.CONNECTING || syncSnapshot.linked || syncSnapshot.status != SyncStatus.LOCAL_ONLY) {
            PosatoNotice(announceChanges = true) {
                Text(stringResource(icloudStepMessage(syncSnapshot, syncRunning, syncActivity, syncNotice)))
            }
        }
        if (!syncSnapshot.linked) {
            PosatoCaption(stringResource(Res.string.onboarding_icloud_linking_websites))
        }
        if (syncSnapshot.status == SyncStatus.WAITING_FOR_KEY) {
            PosatoCaption(stringResource(Res.string.sync_waiting_explanation))
        }
        PosatoCaption(
            stringResource(if (syncSnapshot.joinPending) Res.string.onboarding_waiting_continue else Res.string.onboarding_icloud_optional),
        )
    }
}

/** The iCloud step's sentence: the running press first, then a sync confirmed just now, then the latest state. */
private fun icloudStepMessage(
    syncSnapshot: AppleSyncState,
    syncRunning: Boolean,
    syncActivity: SyncActivity?,
    syncNotice: SyncNotice?,
): StringResource {
    return when {
        syncRunning && syncSnapshot.joinPending -> Res.string.sync_checking_key
        syncActivity == SyncActivity.CONNECTING -> Res.string.sync_icloud_connecting
        syncNotice == SyncNotice.SYNCED && syncSnapshot.status == SyncStatus.COMPLETED -> Res.string.sync_finished_now
        syncSnapshot.status == SyncStatus.LOCAL_ONLY -> Res.string.onboarding_summary_sync_on
        else -> syncSnapshot.statusMessage(folderMode = false)
    }
}

@Composable
private fun IcloudActions(
    syncSnapshot: AppleSyncState,
    running: Boolean,
    activity: SyncActivity?,
    layout: PosatoLayout,
    onSync: () -> Unit,
    onDefer: () -> Unit,
) {
    OnboardingActions(layout) {
        if (syncSnapshot.joinPending) {
            OnboardingPrimaryAction(stringResource(Res.string.onboarding_action_continue), layout, onDefer, controlId = "onboarding_action_continue")
            PosatoButton(
                onClick = onSync,
                style = PosatoButtonStyle.Secondary,
                enabled = !running,
                busy = running,
                controlId = "action_check_again",
            ) {
                Text(stringResource(Res.string.action_check_again))
            }
        } else if (syncSnapshot.linked) {
            OnboardingPrimaryAction(
                stringResource(Res.string.onboarding_action_continue),
                layout,
                onDefer,
                enabled = !running,
                controlId = "onboarding_action_continue",
            )
            val syncing = activity == SyncActivity.SYNCING
            PosatoButton(
                onClick = onSync,
                style = PosatoButtonStyle.Quiet,
                enabled = !running,
                busy = syncing,
                controlId = "action_sync_now",
            ) {
                Text(stringResource(if (syncing) Res.string.sync_now_running else Res.string.action_sync_now))
            }
        } else {
            OnboardingPrimaryAction(
                stringResource(Res.string.action_sync_with_icloud),
                layout,
                onSync,
                enabled = !running,
                busy = activity == SyncActivity.CONNECTING,
                controlId = "action_sync_with_icloud",
            )
            PosatoButton(onClick = onDefer, style = PosatoButtonStyle.Quiet, enabled = !running, controlId = "onboarding_action_not_now") {
                Text(stringResource(Res.string.onboarding_action_not_now))
            }
        }
    }
}

@Composable
internal fun WebsiteStep(
    state: OnboardingViewState,
    browser: TargetsBrowserState,
    onSubmitWebsites: (String, Long) -> Unit,
    onContinue: () -> Unit,
    onDefer: () -> Unit,
    layout: PosatoLayout,
) {
    val entryArea = remember { BringIntoViewRequester() }
    val keyboardHeight = WindowInsets.ime.getBottom(LocalDensity.current)
    LaunchedEffect(keyboardHeight) {
        if (keyboardHeight > 0) {
            entryArea.bringIntoView()
        }
    }
    OnboardingPage(
        layout = layout,
        actions = {
            if (state.savedWebsites > 0) {
                OnboardingPrimaryAction(
                    stringResource(Res.string.onboarding_action_continue),
                    layout,
                    onContinue,
                    controlId = "onboarding_action_continue",
                )
            } else {
                PosatoButton(onClick = onDefer, style = PosatoButtonStyle.Quiet, controlId = "onboarding_action_not_now") {
                    Text(stringResource(Res.string.onboarding_action_not_now))
                }
            }
        },
    ) {
        PosatoHeading(
            stringResource(Res.string.onboarding_website_title),
            description = stringResource(Res.string.onboarding_website_body),
            layout = layout,
        )
        Column(
            modifier = Modifier.bringIntoViewRequester(entryArea),
            verticalArrangement = Arrangement.spacedBy(PosatoSpace.Section),
        ) {
            WebsiteEntry(browser = browser, enabled = !state.websiteSaving, onSubmit = onSubmitWebsites)
            if (state.savedWebsites > 0) {
                PosatoCaption(state.websiteSummary(), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
        }
        PosatoCaption(stringResource(Res.string.onboarding_permission_control))
    }
}

@Composable
internal fun SummaryStep(
    state: OnboardingViewState,
    permissionPlatform: OnboardingPermissionPlatform,
    syncSnapshot: AppleSyncState,
    onFinish: () -> Unit,
    layout: PosatoLayout,
) {
    OnboardingPage(
        layout = layout,
        actions = {
            OnboardingPrimaryAction(
                stringResource(Res.string.onboarding_action_open_session),
                layout,
                onFinish,
                busy = state.finishing,
                controlId = "onboarding_action_open_session",
            )
            PosatoCaption(stringResource(Res.string.onboarding_summary_scope))
        },
    ) {
        PosatoHeading(
            stringResource(Res.string.onboarding_summary_title),
            description = stringResource(
                if (state.savedWebsites > 0) Res.string.onboarding_summary_body else Res.string.onboarding_summary_empty_body,
            ),
            layout = layout,
        )
        Column(verticalArrangement = Arrangement.spacedBy(PosatoSpace.Small)) {
            PosatoPrivacyPoint(
                headlineContent = { Text(state.websiteSummary()) },
                leadingContent = { PosatoIcon(PosatoIcons.Globe, null) },
            )
            PosatoPrivacyPoint(
                headlineContent = { Text(state.permissionSummary(permissionPlatform)) },
                leadingContent = { PosatoIcon(PosatoIcons.Pause, null) },
            )
            PosatoPrivacyPoint(
                headlineContent = { Text(summarySyncLabel(syncSnapshot)) },
                leadingContent = {
                    PosatoIcon(if (syncSnapshot.linked || syncSnapshot.joinPending) PosatoIcons.Cloud else PosatoIcons.Items, null)
                },
            )
        }
        if (state.finishFailed) {
            PosatoNotice(tone = PosatoTone.Caution, announceChanges = true) { Text(stringResource(Res.string.onboarding_finish_failed)) }
        }
        if (!state.hasDeviceAccess(permissionPlatform) && state.accessResult != ApplicationAccessResult.Unavailable) {
            PosatoNotice(tone = PosatoTone.Caution) {
                Text(
                    stringResource(
                        when (permissionPlatform) {
                            OnboardingPermissionPlatform.IOS -> Res.string.onboarding_summary_access_note

                            OnboardingPermissionPlatform.MAC -> Res.string.onboarding_summary_helper_note

                            OnboardingPermissionPlatform.LINUX,
                            OnboardingPermissionPlatform.ANDROID,
                            OnboardingPermissionPlatform.WINDOWS -> permissionPlatform.accessCopy().required
                        },
                    ),
                )
            }
        }
    }
}

@Composable
private fun summarySyncLabel(syncSnapshot: AppleSyncState): String {
    val pending = stringResource(syncSnapshot.status.summary(syncSnapshot.linked))
    val synced = stringResource(Res.string.onboarding_summary_sync_on)
    val savedOnDevice = stringResourceForDevice(
        Res.string.onboarding_saved_on_mac,
        Res.string.onboarding_saved_on_iphone,
        Res.string.onboarding_saved_on_ipad,
        Res.string.onboarding_saved_on_computer,
        Res.string.onboarding_saved_on_phone,
    )
    return when {
        syncSnapshot.joinPending -> pending
        syncSnapshot.linked -> synced
        else -> savedOnDevice
    }
}

@Composable
private fun OnboardingViewState.websiteSummary(): String {
    val none = stringResource(Res.string.onboarding_summary_no_websites)
    val saved = pluralStringResource(Res.plurals.count_websites_saved, savedWebsites.coerceAtLeast(0), savedWebsites.coerceAtLeast(0))
    return if (savedWebsites <= 0) none else saved
}
