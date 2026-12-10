import CloudKit
import Foundation
import os
import PosatoShared
import UIKit

/// The content-free pause signal (`SYNC-028`, ADR 0007 amendment), as the Mac companion writes it: a zone per kind,
/// each with one record of 16 random bytes and nothing else. Each iPhone subscribes to both zones, so a signal another
/// device writes shows that kind's generic notice here, with the texts of `Localizable.strings`. A query subscription
/// sent no push (`observed` 2026-12-10); a zone subscription does.
enum PauseSignalNames {
    static let startedZone = "PosatoPauseStartedV1"
    static let endedZone = "PosatoPauseEndedV1"
    static let startedType = "PosatoPauseStartedV1"
    static let endedType = "PosatoPauseEndedV1"
    static let startedName = "pause-started"
    static let endedName = "pause-ended"
    static let nonceField = "n"
    static let nonceBytes = 16
    static let startedSubscription = "posato-pause-started-zone-v1"
    static let endedSubscription = "posato-pause-ended-zone-v1"
    static let startedCategory = "app.posato.pause.started"
    static let endedCategory = "app.posato.pause.ended"
}

/// CloudKit operations on the signal zones. Each call, with all its operations, ends within `timeout`, as on the Mac,
/// because it runs inside a pass; an operation answers nil on success.
struct CloudKitPauseSignalStore: @unchecked Sendable {
    var database: CKDatabase = CKContainer(identifier: MailboxCloudLimits.containerIdentifier).privateCloudDatabase
    var startedZoneID = CKRecordZone.ID(zoneName: PauseSignalNames.startedZone, ownerName: CKCurrentUserDefaultName)
    var endedZoneID = CKRecordZone.ID(zoneName: PauseSignalNames.endedZone, ownerName: CKCurrentUserDefaultName)
    var timeout: TimeInterval = 15

    /// A first signal finds no zone, so the zone is created and the save tried once more.
    func save(started: Bool) -> Bool {
        let type = started ? PauseSignalNames.startedType : PauseSignalNames.endedType
        let name = started ? PauseSignalNames.startedName : PauseSignalNames.endedName
        let zoneID = started ? startedZoneID : endedZoneID
        let deadline = DispatchTime.now() + timeout
        guard let error = saveRecord(type: type, name: name, zoneID: zoneID, deadline: deadline) else {
            return true
        }
        guard Self.contains(error, .zoneNotFound) || Self.contains(error, .userDeletedZone),
            saveZones(deadline: deadline) == nil
        else {
            return false
        }
        return saveRecord(type: type, name: name, zoneID: zoneID, deadline: deadline) == nil
    }

    /// The zones and their two alert subscriptions; each fires when another device saves that zone's record.
    func subscribe() -> Bool {
        let deadline = DispatchTime.now() + timeout
        guard saveZones(deadline: deadline) == nil else {
            return false
        }
        let subscriptions = [
            subscription(
                zoneID: startedZoneID,
                id: PauseSignalNames.startedSubscription,
                category: PauseSignalNames.startedCategory,
                title: "POSATO_REMOTE_PAUSE_STARTED_TITLE",
                body: "POSATO_REMOTE_PAUSE_STARTED_BODY"
            ),
            subscription(
                zoneID: endedZoneID,
                id: PauseSignalNames.endedSubscription,
                category: PauseSignalNames.endedCategory,
                title: "POSATO_REMOTE_PAUSE_ENDED_TITLE",
                body: "POSATO_REMOTE_PAUSE_ENDED_BODY"
            ),
        ]
        let operation = CKModifySubscriptionsOperation(subscriptionsToSave: subscriptions, subscriptionIDsToDelete: nil)
        return run(operation, deadline: deadline) { operation.modifySubscriptionsResultBlock = $0 } == nil
    }

    /// Remove workspace: the zones go with their records, then the subscriptions; already gone counts as done.
    func clear() -> Bool {
        let deadline = DispatchTime.now() + timeout
        let zone = CKModifyRecordZonesOperation(recordZonesToSave: nil, recordZoneIDsToDelete: [startedZoneID, endedZoneID])
        let zoneError = run(zone, deadline: deadline) { zone.modifyRecordZonesResultBlock = $0 }
        let subscriptions = CKModifySubscriptionsOperation(
            subscriptionsToSave: nil,
            subscriptionIDsToDelete: [PauseSignalNames.startedSubscription, PauseSignalNames.endedSubscription]
        )
        let subscriptionError = run(subscriptions, deadline: deadline) { subscriptions.modifySubscriptionsResultBlock = $0 }
        let zoneGone = zoneError.map { Self.contains($0, .zoneNotFound) || Self.contains($0, .userDeletedZone) } ?? true
        let subscriptionsGone = subscriptionError.map { Self.contains($0, .unknownItem) } ?? true
        return zoneGone && subscriptionsGone
    }

    private func subscription(zoneID: CKRecordZone.ID, id: String, category: String, title: String, body: String) -> CKSubscription {
        let subscription = CKRecordZoneSubscription(zoneID: zoneID, subscriptionID: id)
        let info = CKSubscription.NotificationInfo()
        info.titleLocalizationKey = title
        info.alertLocalizationKey = body
        info.soundName = "default"
        info.category = category
        subscription.notificationInfo = info
        return subscription
    }

    private func saveZones(deadline: DispatchTime) -> NSError? {
        let zones = [CKRecordZone(zoneID: startedZoneID), CKRecordZone(zoneID: endedZoneID)]
        let operation = CKModifyRecordZonesOperation(recordZonesToSave: zones, recordZoneIDsToDelete: nil)
        return run(operation, deadline: deadline) { operation.modifyRecordZonesResultBlock = $0 }
    }

    private func saveRecord(type: String, name: String, zoneID: CKRecordZone.ID, deadline: DispatchTime) -> NSError? {
        var nonce = Data(count: PauseSignalNames.nonceBytes)
        let generated = nonce.withUnsafeMutableBytes { bytes in
            SecRandomCopyBytes(kSecRandomDefault, PauseSignalNames.nonceBytes, bytes.baseAddress!)
        }
        guard generated == errSecSuccess else {
            return NSError(domain: CKError.errorDomain, code: CKError.internalError.rawValue)
        }
        let record = CKRecord(recordType: type, recordID: CKRecord.ID(recordName: name, zoneID: zoneID))
        record[PauseSignalNames.nonceField] = nonce as NSData
        let operation = CKModifyRecordsOperation(recordsToSave: [record], recordIDsToDelete: nil)
        // Two devices may save the same record; the newest save wins without a conflict.
        operation.savePolicy = .allKeys
        return run(operation, deadline: deadline) { operation.modifyRecordsResultBlock = $0 }
    }

    private func run(
        _ operation: CKDatabaseOperation,
        deadline: DispatchTime,
        completion: (@escaping (Result<Void, Error>) -> Void) -> Void
    ) -> NSError? {
        let box = MailboxBox<NSError?>(NSError(domain: CKError.errorDomain, code: CKError.internalError.rawValue))
        let done = DispatchSemaphore(value: 0)
        completion { result in
            switch result {
            case .success:
                box.set(nil)
            case .failure(let error):
                box.set(error as NSError)
            }
            done.signal()
        }
        database.add(operation)
        if done.wait(timeout: deadline) == .timedOut {
            operation.cancel()
            return NSError(domain: CKError.errorDomain, code: CKError.operationCancelled.rawValue)
        }
        return box.get()
    }

    /// The error itself, or every partial error of a partial failure, carries `code`.
    private static func contains(_ error: NSError, _ code: CKError.Code) -> Bool {
        guard error.domain == CKError.errorDomain else {
            return false
        }
        if error.code == code.rawValue {
            return true
        }
        guard error.code == CKError.partialFailure.rawValue,
            let partial = error.userInfo[CKPartialErrorsByItemIDKey] as? [AnyHashable: NSError],
            !partial.isEmpty
        else {
            return false
        }
        return partial.values.allSatisfy { $0.domain == CKError.errorDomain && $0.code == code.rawValue }
    }
}

/// Whether this iPhone receives the notices (`SYNC-028`). The subscriptions are account-wide, so each device chooses
/// for itself by registering for remote notifications only while its workspace is linked under the account binding
/// and the Posato pause notices are on, and unregistering when either stops. An account change is left to the next
/// pass: its binding checks end in action required, which unregisters. `CKAccountChanged` is not used, because iOS
/// posts it without a change, such as after a pass that adopted a pause (`observed` 2026-12-10).
final class PauseAlertRegistration: @unchecked Sendable {
    static let shared = PauseAlertRegistration()
    private static let log = Logger(subsystem: "app.posato", category: "push")

    private let lock = NSLock()
    private var linked: Bool?
    private var registered: Bool?
    private var observer: NSObjectProtocol?

    /// Registering again at each foreground also covers a permission granted later in Settings.
    private init() {
        observer = NotificationCenter.default.addObserver(
            forName: UIApplication.didBecomeActiveNotification,
            object: nil,
            queue: nil
        ) { [weak self] _ in
            self?.permissionGranted()
        }
    }

    /// Whether the last pass left this device linked; false before the first pass.
    var isLinked: Bool {
        lock.lock()
        defer { lock.unlock() }
        return linked == true
    }

    func setLinked(_ value: Bool) {
        lock.lock()
        linked = value
        lock.unlock()
        update()
    }

    /// iOS ignores Posato's push topic and keeps no token while notifications are not allowed, so a registration made
    /// before the permission is made again once it is granted, and at each foreground (`observed` 2026-12-10).
    func permissionGranted() {
        lock.lock()
        let active = registered == true
        lock.unlock()
        guard active else {
            return
        }
        DispatchQueue.main.async {
            UIApplication.shared.registerForRemoteNotifications()
        }
    }

    /// Applies the current state; called also when the pause notices are switched.
    func update() {
        lock.lock()
        let wanted = linked.map { $0 && SessionNotificationCenter.noticesEnabled() }
        let change = wanted != nil && wanted != registered
        if change {
            registered = wanted
        }
        lock.unlock()
        guard change, let wanted else {
            return
        }
        DispatchQueue.main.async {
            if wanted {
                UIApplication.shared.registerForRemoteNotifications()
            } else {
                UIApplication.shared.unregisterForRemoteNotifications()
            }
            Self.log.notice("Posato pause notices \(wanted ? "registered" : "unregistered", privacy: .public)")
        }
    }
}

/// The CloudKit provider also carries the pause signal, under the same account binding checks as the mailbox.
extension CloudKitMailboxProvider: IosPauseSignalProvider {
    private static let signalLog = Logger(subsystem: "app.posato", category: "push")

    func saveSignal(binding: Data, started: Bool) -> Bool {
        let saved = underAccountBinding(binding) { CloudKitPauseSignalStore().save(started: started) }
        Self.signalLog.notice("Posato pause signal \(started ? "started" : "ended", privacy: .public) saved=\(saved, privacy: .public)")
        return saved
    }

    func clearSignals(binding: Data) -> Bool {
        PauseSubscriptionMemo.shared.reset()
        return underAccountBinding(binding) { CloudKitPauseSignalStore().clear() }
    }

    /// Saves the subscriptions once per process, then registers while the pause notices are on. Kotlin calls it only
    /// after a pass completed under the binding, so a failed save, such as a throttled one, keeps the device linked:
    /// subscriptions saved before still deliver, and the next pass saves them again.
    func startAlerts(binding: Data) -> Bool {
        let subscribed = PauseSubscriptionMemo.shared.ensure(binding) {
            underAccountBinding(binding) { CloudKitPauseSignalStore().subscribe() }
        }
        PauseAlertRegistration.shared.setLinked(true)
        return subscribed
    }

    /// Another device's removal may have deleted the subscriptions, so the next link saves them again.
    func stopAlerts() {
        if PauseAlertRegistration.shared.isLinked {
            Self.signalLog.notice("Posato pause notices stopped: not linked")
        }
        PauseSubscriptionMemo.shared.reset()
        PauseAlertRegistration.shared.setLinked(false)
    }
}

/// The binding whose subscriptions this process already saved, so a completed pass saves them only once.
private final class PauseSubscriptionMemo: @unchecked Sendable {
    static let shared = PauseSubscriptionMemo()
    private let lock = NSLock()
    private var saved: Data?

    func ensure(_ binding: Data, save: () -> Bool) -> Bool {
        lock.lock()
        let already = saved == binding
        lock.unlock()
        if already {
            return true
        }
        guard save() else {
            return false
        }
        lock.lock()
        saved = binding
        lock.unlock()
        return true
    }

    func reset() {
        lock.lock()
        saved = nil
        lock.unlock()
    }
}
