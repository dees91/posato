import DeviceActivity
import ManagedSettings
import os
import PosatoShared
import SwiftUI

@main
struct PosatoApp: App {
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
        // The notification delegate is set while the app launches, so a tap on another device's pause notice that
        // launched Posato is still reported to it (`SYNC-028`).
        _ = SessionNotificationCenter.shared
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

private struct ComposeRoot: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        let applicationMappingsProvider = IosFamilyControlsApplicationMappingsProvider()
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
        let folderPicker = FilesFolderPicker()
        let pauseSetPicker = FilesPauseSetPicker()
        let controller = MainViewControllerKt.mainViewController(
            cryptoProvider: CryptoKitSyncProvider(),
            applicationMappingsProvider: applicationMappingsProvider,
            enforcementProvider: IosManagedSettingsEnforcer(
                scheduleStore: { ManagedSettingsStore(named: ScheduleMonitor.storeName) },
                composeLock: .live()
            ),
            suspendedExpiryProvider: SuspendedExpiryScheduler(),
            keychainProvider: keychainProvider,
            mailboxProvider: mailboxProvider,
            notificationProvider: SessionNotificationCenter.shared,
            scheduleEnforcementProvider: IosManagedSettingsEnforcer(storeFactory: {
                ManagedSettingsStore(named: ScheduleMonitor.storeName)
            }),
            scheduleMonitorProvider: IosScheduleMonitorPublisher(),
            folderPicker: folderPicker,
            pauseSetFilePicker: pauseSetPicker
        )
        applicationMappingsProvider.presenter = controller
        folderPicker.presenter = controller
        pauseSetPicker.presenter = controller
        return controller
    }

    func updateUIViewController(
        _ uiViewController: UIViewController,
        context: Context
    ) {}
}
