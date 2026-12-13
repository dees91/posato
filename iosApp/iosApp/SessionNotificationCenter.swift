import Foundation
import PosatoShared
import UserNotifications

/// Posts and schedules Posato's local pause notices. Nothing leaves the iPhone: the notices are
/// local, and the preference lives in the app's own defaults.
final class SessionNotificationCenter: NSObject, SessionNotificationPlatform, UNUserNotificationCenterDelegate {
    /// The one delegate of the app's notification center, created at launch.
    static let shared = SessionNotificationCenter()

    private static let endIdentifier = "app.posato.ios.session.end"
    private static let enabledKey = "PosatoPauseNotificationsEnabled"
    private static let askedKey = "PosatoPauseNotificationsAsked"
    /// When another device's push notice of a pause start was tapped or dismissed (`SYNC-028`), newest last.
    private static let remoteStartsKey = "PosatoRemoteStartNotices"
    private static let remoteStartsKept = 8
    private static let pushCategories: Set<String> = [PauseSignalNames.startedCategory, PauseSignalNames.endedCategory]

    /// Whether the person keeps the pause notices on; the push notices follow the same switch.
    static func noticesEnabled(_ defaults: UserDefaults = .standard) -> Bool {
        defaults.object(forKey: enabledKey) as? Bool ?? true
    }

    private let center: UNUserNotificationCenter
    private let defaults: UserDefaults

    init(center: UNUserNotificationCenter = .current(), defaults: UserDefaults = .standard) {
        self.center = center
        self.defaults = defaults
        super.init()
        center.delegate = self
        // A custom dismiss reports a push notice the person cleared, so its pause is not announced again.
        center.setNotificationCategories(
            Set(Self.pushCategories.map { identifier in
                UNNotificationCategory(identifier: identifier, actions: [], intentIdentifiers: [], options: [.customDismissAction])
            })
        )
    }

    var receivedPauseNeedsResume: Bool { false }

    func permission(handler: @escaping (NotificationPermission) -> Void) {
        center.getNotificationSettings { settings in
            handler(Self.permission(settings.authorizationStatus))
        }
    }

    func requestPermission(handler: @escaping (NotificationPermission) -> Void) {
        center.requestAuthorization(options: [.alert, .sound]) { granted, _ in
            if granted {
                // A registration made before the permission gets no push token (`SYNC-028`, `observed` 2026-12-10).
                PauseAlertRegistration.shared.permissionGranted()
            }
            self.permission(handler: handler)
        }
    }

    func scheduleEnd(atEpochMillis: Int64, title: String, body: String) {
        let seconds = Double(atEpochMillis) / 1000 - Date().timeIntervalSince1970
        guard seconds > 0 else { return }
        let content = UNMutableNotificationContent()
        content.title = title
        content.body = body
        content.sound = .default
        let trigger = UNTimeIntervalNotificationTrigger(timeInterval: seconds, repeats: false)
        center.add(UNNotificationRequest(identifier: Self.endIdentifier, content: content, trigger: trigger))
    }

    func cancelEnd() {
        center.removePendingNotificationRequests(withIdentifiers: [Self.endIdentifier])
    }

    /// The daily-limit close notices (TARGETS-015).
    var windowCloses: WindowCloseNotifications? { windowCloseCenter }

    private lazy var windowCloseCenter = WindowCloseCenter(center: center)

    func post(title: String, body: String) {
        let content = UNMutableNotificationContent()
        content.title = title
        content.body = body
        content.sound = .default
        center.add(UNNotificationRequest(identifier: UUID().uuidString, content: content, trigger: nil))
    }

    func isEnabled() -> Bool {
        Self.noticesEnabled(defaults)
    }

    func setEnabled(enabled: Bool) {
        defaults.set(enabled, forKey: Self.enabledKey)
        PauseAlertRegistration.shared.update()
    }

    /// A push notice of a pause start shown at or after `sinceEpochMillis`: still listed, or tapped or dismissed.
    func remoteStartNoticeShown(sinceEpochMillis: Int64, handler: @escaping (KotlinBoolean) -> Void) {
        let since = Date(timeIntervalSince1970: Double(sinceEpochMillis) / 1000)
        let answered = (defaults.array(forKey: Self.remoteStartsKey) as? [Double] ?? []).contains { $0 >= since.timeIntervalSince1970 }
        if answered {
            handler(KotlinBoolean(value: true))
            return
        }
        center.getDeliveredNotifications { delivered in
            let listed = delivered.contains { notice in
                notice.request.content.categoryIdentifier == PauseSignalNames.startedCategory && notice.date >= since
            }
            handler(KotlinBoolean(value: listed))
        }
    }

    func wasPermissionAsked() -> Bool {
        defaults.bool(forKey: Self.askedKey)
    }

    func markPermissionAsked() {
        defaults.set(true, forKey: Self.askedKey)
    }

    /// In the front, another device's push notice is not shown: the in-use check applies the change within seconds and
    /// the pause's own notice announces it (`SYNC-028`).
    func userNotificationCenter(
        _ center: UNUserNotificationCenter,
        willPresent notification: UNNotification,
        withCompletionHandler completionHandler: @escaping (UNNotificationPresentationOptions) -> Void
    ) {
        if Self.pushCategories.contains(notification.request.content.categoryIdentifier) {
            completionHandler([])
            return
        }
        completionHandler([.banner, .sound])
    }

    func userNotificationCenter(
        _ center: UNUserNotificationCenter,
        didReceive response: UNNotificationResponse,
        withCompletionHandler completionHandler: @escaping () -> Void
    ) {
        let notice = response.notification
        if notice.request.content.categoryIdentifier == PauseSignalNames.startedCategory {
            var shown = defaults.array(forKey: Self.remoteStartsKey) as? [Double] ?? []
            shown.append(notice.date.timeIntervalSince1970)
            defaults.set(Array(shown.suffix(Self.remoteStartsKept)), forKey: Self.remoteStartsKey)
        }
        completionHandler()
    }

    private static func permission(_ status: UNAuthorizationStatus) -> NotificationPermission {
        switch status {
        case .notDetermined:
            return .notDetermined
        case .denied:
            return .denied
        default:
            return .allowed
        }
    }
}

/// A daily-limit window's close notice (TARGETS-015), under an identifier that names the window, never the website.
final class WindowCloseCenter: NSObject, WindowCloseNotifications {
    private let center: UNUserNotificationCenter

    init(center: UNUserNotificationCenter) {
        self.center = center
        super.init()
    }

    /// The app is suspended long before most windows close, so the notice names no amount it could not keep current.
    var readsAmount: Bool { false }

    func schedule(identifier: String, atEpochMillis: Int64, title: String, body: String) {
        let seconds = Double(atEpochMillis) / 1000 - Date().timeIntervalSince1970
        guard seconds > 0 else { return }
        let content = UNMutableNotificationContent()
        content.title = title
        content.body = body
        content.sound = .default
        let trigger = UNTimeIntervalNotificationTrigger(timeInterval: seconds, repeats: false)
        center.add(UNNotificationRequest(identifier: identifier, content: content, trigger: trigger))
    }

    func cancel(identifier: String) {
        center.removePendingNotificationRequests(withIdentifiers: [identifier])
    }
}
