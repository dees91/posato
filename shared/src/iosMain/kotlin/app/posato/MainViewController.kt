package app.posato

import androidx.compose.ui.window.ComposeUIViewController
import app.posato.di.createIosApplicationRuntime
import app.posato.feature.enforcement.IosEnforcement
import app.posato.feature.enforcement.IosEnforcementProvider
import app.posato.feature.enforcement.IosSuspendedExpiryProvider
import app.posato.feature.notifications.SessionNotificationPlatform
import app.posato.feature.schedules.IosScheduleBridge
import app.posato.feature.schedules.IosScheduleMonitorProvider
import app.posato.feature.sync.data.IosCloudKitMailboxProvider
import app.posato.feature.sync.data.IosCryptoProvider
import app.posato.feature.sync.data.IosKeychainProvider
import app.posato.feature.sync.data.UnavailableIosKeychainProvider
import app.posato.feature.sync.folder.IosFolderPicker
import app.posato.feature.targets.data.IosApplicationMappingsProvider
import app.posato.feature.targets.ui.loadSetNameText
import app.posato.feature.transfer.IosPauseSetFilePicker
import kotlinx.coroutines.runBlocking
import platform.UIKit.UIViewController

fun posatoRuntime(
    cryptoProvider: IosCryptoProvider,
    applicationMappingsProvider: IosApplicationMappingsProvider,
    enforcementProvider: IosEnforcementProvider,
    suspendedExpiryProvider: IosSuspendedExpiryProvider,
    keychainProvider: IosKeychainProvider?,
    mailboxProvider: IosCloudKitMailboxProvider,
    notificationProvider: SessionNotificationPlatform,
    scheduleEnforcementProvider: IosEnforcementProvider,
    scheduleMonitorProvider: IosScheduleMonitorProvider,
    folderPicker: IosFolderPicker,
    pauseSetFilePicker: IosPauseSetFilePicker,
): PosatoRuntime {
    loadSetNameText()
    val runtime = createIosApplicationRuntime(
        cryptoProvider,
        applicationMappingsProvider,
        enforcementProvider,
        suspendedExpiryProvider,
        keychainProvider ?: UnavailableIosKeychainProvider,
        mailboxProvider,
        notificationProvider,
        IosScheduleBridge(IosEnforcement(scheduleEnforcementProvider), scheduleMonitorProvider),
        folderPicker,
        pauseSetFilePicker,
    )
    // The one-time pause set upgrade runs before any host starts; a failure stays pending for the next launch.
    runCatching { runBlocking { runtime.pauseSetPreparation.prepare { emptyList() } } }
    return PosatoRuntime(runtime)
}

fun mainViewController(runtime: PosatoRuntime): UIViewController {
    return ComposeUIViewController {
        runtime.runtime.applicationGraph.application.Content()
    }
}
