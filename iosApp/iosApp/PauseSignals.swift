import CloudKit
import Foundation
import os
import PosatoShared
import UIKit

/// The content-free pause signal (`SYNC-028`, ADR 0007 amendment), as the Mac companion writes it: its own zone, one
/// record per kind with 16 random bytes and nothing else. Each iPhone subscribes to both record types, so a signal
/// another device writes shows a generic notice here, with the texts of `Localizable.strings`.
enum PauseSignalNames {
    static let zoneName = "PosatoSignalV1"
    static let startedType = "PosatoPauseStartedV1"
    static let endedType = "PosatoPauseEndedV1"
    static let startedName = "pause-started"
    static let endedName = "pause-ended"
    static let nonceField = "n"
    static let nonceBytes = 16
    static let startedSubscription = "posato-pause-started-v1"
    static let endedSubscription = "posato-pause-ended-v1"
    static let startedCategory = "app.posato.pause.started"
    static let endedCategory = "app.posato.pause.ended"
}

/// CloudKit operations on the signal zone, each bounded by `timeout` and answered nil on success.
struct CloudKitPauseSignalStore: @unchecked Sendable {
    var database: CKDatabase = CKContainer(identifier: MailboxCloudLimits.containerIdentifier).privateCloudDatabase
    var zoneID = CKRecordZone.ID(zoneName: PauseSignalNames.zoneName, ownerName: CKCurrentUserDefaultName)
    var timeout: TimeInterval = MailboxCloudLimits.operationTimeout

    /// A first signal finds no zone, so the zone is created and the save tried once more.
    func save(started: Bool) -> Bool {
        let type = started ? PauseSignalNames.startedType : PauseSignalNames.endedType
        let name = started ? PauseSignalNames.startedName : PauseSignalNames.endedName
        guard let error = saveRecord(type: type, name: name) else {
            return true
        }
        guard Self.contains(error, .zoneNotFound) || Self.contains(error, .userDeletedZone), saveZone() == nil else {
            return false
        }
        return saveRecord(type: type, name: name) == nil
    }

    /// The zone and the two alert subscriptions. A query subscription carries the alert; it fires when another
    /// device creates or saves either record.
    func subscribe() -> Bool {
        guard saveZone() == nil else {
            return false
        }
        let subscriptions = [
            subscription(
                type: PauseSignalNames.startedType,
                id: PauseSignalNames.startedSubscription,
                category: PauseSignalNames.startedCategory,
                title: "POSATO_REMOTE_PAUSE_STARTED_TITLE",
                body: "POSATO_REMOTE_PAUSE_STARTED_BODY"
            ),
            subscription(
                type: PauseSignalNames.endedType,
                id: PauseSignalNames.endedSubscription,
                category: PauseSignalNames.endedCategory,
                title: "POSATO_REMOTE_PAUSE_ENDED_TITLE",
                body: "POSATO_REMOTE_PAUSE_ENDED_BODY"
            ),
        ]
        let operation = CKModifySubscriptionsOperation(subscriptionsToSave: subscriptions, subscriptionIDsToDelete: nil)
        return run(operation) { operation.modifySubscriptionsResultBlock = $0 } == nil
    }

    /// Remove workspace: the zone goes with its records, then the subscriptions; both already gone count as done.
    func clear() -> Bool {
        let zone = CKModifyRecordZonesOperation(recordZonesToSave: nil, recordZoneIDsToDelete: [zoneID])
        let zoneError = run(zone) { zone.modifyRecordZonesResultBlock = $0 }
        let subscriptions = CKModifySubscriptionsOperation(
            subscriptionsToSave: nil,
            subscriptionIDsToDelete: [PauseSignalNames.startedSubscription, PauseSignalNames.endedSubscription]
        )
        let subscriptionError = run(subscriptions) { subscriptions.modifySubscriptionsResultBlock = $0 }
        let zoneGone = zoneError.map { Self.contains($0, .zoneNotFound) || Self.contains($0, .userDeletedZone) } ?? true
        let subscriptionsGone = subscriptionError.map { Self.contains($0, .unknownItem) } ?? true
        return zoneGone && subscriptionsGone
    }

    private func subscription(type: String, id: String, category: String, title: String, body: String) -> CKSubscription {
        let subscription = CKQuerySubscription(
            recordType: type,
            predicate: NSPredicate(value: true),
            subscriptionID: id,
            options: [.firesOnRecordCreation, .firesOnRecordUpdate]
        )
        subscription.zoneID = zoneID
        let info = CKSubscription.NotificationInfo()
        info.titleLocalizationKey = title
        info.alertLocalizationKey = body
        info.soundName = "default"
        info.category = category
        subscription.notificationInfo = info
        return subscription
    }

    private func saveZone() -> NSError? {
        let operation = CKModifyRecordZonesOperation(recordZonesToSave: [CKRecordZone(zoneID: zoneID)], recordZoneIDsToDelete: nil)
        return run(operation) { operation.modifyRecordZonesResultBlock = $0 }
    }

    private func saveRecord(type: String, name: String) -> NSError? {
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
        return run(operation) { operation.modifyRecordsResultBlock = $0 }
    }

    private func run(
        _ operation: CKDatabaseOperation,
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
        if done.wait(timeout: .now() + timeout) == .timedOut {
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
/// and the Posato pause notices are on, and unregistering when either stops. An account change stops it until the
/// next completed pass.
final class PauseAlertRegistration: @unchecked Sendable {
    static let shared = PauseAlertRegistration()
    private static let log = Logger(subsystem: "app.posato", category: "push")

    private let lock = NSLock()
    private var linked: Bool?
    private var registered: Bool?
    private var observer: NSObjectProtocol?

    private init() {
        observer = NotificationCenter.default.addObserver(forName: .CKAccountChanged, object: nil, queue: nil) { [weak self] _ in
            self?.setLinked(false)
        }
    }

    func setLinked(_ value: Bool) {
        lock.lock()
        linked = value
        lock.unlock()
        update()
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
