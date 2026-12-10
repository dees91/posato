import CloudKit
import DeviceActivity
import ManagedSettings
import os
import PosatoShared
import SwiftUI
import UIKit

@main
struct PosatoApp: App {
    @UIApplicationDelegateAdaptor(PosatoAppDelegate.self) private var appDelegate

    init() {
        // The sync diagnostic line carries only outcomes and counters, so it stays readable in the system log.
        let syncLog = Logger(subsystem: "app.posato", category: "sync")
        IosCheckpointWritingGateKt.syncDiagnosticLog = { line in
            syncLog.notice("Posato sync \(line, privacy: .public)")
        }
        // TARGETS-013 G13: opening Posato repairs the windows to the clock, also after a missed callback; the stale
        // window activities are stopped after the compose lock is released.
        let stale = ScheduleMonitorEvents.handleWindowCallback(
            activity: nil,
            callback: .evaluation,
            store: ManagedSettingsStore(named: ScheduleMonitor.storeName),
            sessionStore: ManagedSettingsStore(named: PosatoManagedSettingsStore.name),
            manualFilter: ManagedSettingsStore(named: PosatoManagedSettingsStore.name),
            files: ScheduleMonitorFileStore.live(),
            center: DeviceActivityCenter()
        )
        ScheduleMonitorEvents.stopStale(stale, center: DeviceActivityCenter())
    }

    var body: some Scene {
        WindowGroup {
            ComposeRoot()
                .ignoresSafeArea(.all)
                // A scanned or shared pairing link fills the code in the folder sync section (ADR 0010).
                .onOpenURL { url in _ = PosatoLinksKt.openPosatoLink(url: url.absoluteString) }
        }
    }
}

/// The providers and the Kotlin runtime of this process. The application delegate creates them at launch, before any
/// scene, so a CloudKit push that wakes Posato in the background reaches the sync (`SYNC-028`); the first scene's view
/// controller uses the same runtime.
@MainActor
final class PosatoProcess {
    static let shared = PosatoProcess()

    let applicationMappingsProvider = IosFamilyControlsApplicationMappingsProvider()
    let folderPicker = FilesFolderPicker()
    let pauseSetPicker = FilesPauseSetPicker()
    let runtime: PosatoRuntime

    private init() {
        let accountSource = CloudKitAccountSource()
        let keychainProvider = SynchronizableKeychainProvider(
            accountSource: accountSource,
            backend: SystemSecItemBackend(),
            bundle: .main
        )
        let mailboxProvider = CloudKitMailboxProvider(
            accountSource: accountSource,
            backend: DeferredCloudKitMailboxBackend { CloudKitMailboxLiveBackend() }
        )
        runtime = MainViewControllerKt.posatoRuntime(
            cryptoProvider: CryptoKitSyncProvider(),
            applicationMappingsProvider: applicationMappingsProvider,
            enforcementProvider: IosManagedSettingsEnforcer(
                scheduleStore: { ManagedSettingsStore(named: ScheduleMonitor.storeName) },
                composeLock: .live()
            ),
            suspendedExpiryProvider: SuspendedExpiryScheduler(),
            keychainProvider: keychainProvider,
            mailboxProvider: mailboxProvider,
            notificationProvider: SessionNotificationCenter(),
            scheduleEnforcementProvider: IosManagedSettingsEnforcer(storeFactory: {
                ManagedSettingsStore(named: ScheduleMonitor.storeName)
            }),
            scheduleMonitorProvider: IosScheduleMonitorPublisher(),
            folderPicker: folderPicker,
            pauseSetFilePicker: pauseSetPicker
        )
    }
}

/// Registers for the silent pushes of the workspace zone's CloudKit subscription and answers each with one exchange
/// (`SYNC-028`). Silent pushes need no permission and show nothing; the pause notices stay the local ones.
final class PosatoAppDelegate: NSObject, UIApplicationDelegate {
    private static let log = Logger(subsystem: "app.posato", category: "push")

    func application(
        _ application: UIApplication,
        didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil
    ) -> Bool {
        _ = PosatoProcess.shared
        application.registerForRemoteNotifications()
        return true
    }

    func application(_ application: UIApplication, didRegisterForRemoteNotificationsWithDeviceToken deviceToken: Data) {
        // iOS wakes a background app for a silent push only while Background App Refresh is available to it.
        let refresh: String
        switch application.backgroundRefreshStatus {
        case .available:
            refresh = "available"
        case .denied:
            refresh = "denied"
        case .restricted:
            refresh = "restricted"
        @unknown default:
            refresh = "unknown"
        }
        let lowPower = ProcessInfo.processInfo.isLowPowerModeEnabled
        Self.log.notice("Posato push registered refresh=\(refresh, privacy: .public) lowPower=\(lowPower, privacy: .public)")
    }

    func application(_ application: UIApplication, didFailToRegisterForRemoteNotificationsWithError error: Error) {
        Self.log.notice("Posato push registration failed")
    }

    func application(
        _ application: UIApplication,
        didReceiveRemoteNotification userInfo: [AnyHashable: Any],
        fetchCompletionHandler completionHandler: @escaping (UIBackgroundFetchResult) -> Void
    ) {
        guard CKNotification(fromRemoteNotificationDictionary: userInfo)?.subscriptionID == MailboxCloudLimits.zoneSubscriptionIdentifier else {
            completionHandler(.noData)
            return
        }
        let state = application.applicationState == .active ? "active" : "background"
        Self.log.notice("Posato push received state=\(state, privacy: .public)")
        IosSyncPushKt.onSyncZoneChanged(runtime: PosatoProcess.shared.runtime) { result in
            Self.log.notice("Posato push answered result=\(result.name, privacy: .public)")
            switch result {
            case .newdata:
                completionHandler(.newData)
            case .failed:
                completionHandler(.failed)
            default:
                completionHandler(.noData)
            }
        }
    }
}

private struct ComposeRoot: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        let process = PosatoProcess.shared
        let controller = MainViewControllerKt.mainViewController(runtime: process.runtime)
        process.applicationMappingsProvider.presenter = controller
        process.folderPicker.presenter = controller
        process.pauseSetPicker.presenter = controller
        return controller
    }

    func updateUIViewController(
        _ uiViewController: UIViewController,
        context: Context
    ) {}
}
