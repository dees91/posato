import CloudKit
import Foundation

/// The content-free pause signal (`SYNC-028`, ADR 0007 amendment). Each kind has its own zone, apart from the
/// workspace zone, whose change feed refuses any record it does not know, and holds one record whose only field is 16
/// random bytes, so every save changes it and the iPhones' zone subscriptions raise that kind's notice. A query
/// subscription on one zone would have served both kinds, but CloudKit sent no push for it (`observed` 2026-12-10).
/// The iOS app uses the same names.
enum PauseSignalNames {
  static let startedZone = "PosatoPauseStartedV1"
  static let endedZone = "PosatoPauseEndedV1"
  static let startedType = "PosatoPauseStartedV1"
  static let endedType = "PosatoPauseEndedV1"
  static let startedName = "pause-started"
  static let endedName = "pause-ended"
  static let nonceField = "n"
  static let nonceBytes = 16
  static let subscriptionIDs = [
    "posato-pause-started-zone-v1", "posato-pause-ended-zone-v1",
  ]
}

enum PauseSignalAction: UInt8, Sendable {
  case started = 1
  case ended = 2
  case clear = 3
}

protocol PauseSignalStore: Sendable {
  /// Saves one signal, or deletes the zone and the subscriptions on it; true when CloudKit accepted it.
  func perform(_ action: PauseSignalAction, timeout: TimeInterval) -> Bool
}

struct UnavailablePauseSignals: PauseSignalStore {
  func perform(_ action: PauseSignalAction, timeout: TimeInterval) -> Bool {
    return false
  }
}

struct CKPauseSignals: PauseSignalStore, @unchecked Sendable {
  var database: CKDatabase = CKContainer(identifier: SyncLimits.containerIdentifier)
    .privateCloudDatabase
  var startedZoneID = CKRecordZone.ID(
    zoneName: PauseSignalNames.startedZone, ownerName: CKCurrentUserDefaultName)
  var endedZoneID = CKRecordZone.ID(
    zoneName: PauseSignalNames.endedZone, ownerName: CKCurrentUserDefaultName)

  func perform(_ action: PauseSignalAction, timeout: TimeInterval) -> Bool {
    let deadline = DispatchTime.now() + timeout
    switch action {
    case .started:
      return save(
        type: PauseSignalNames.startedType, name: PauseSignalNames.startedName,
        zoneID: startedZoneID, deadline: deadline)
    case .ended:
      return save(
        type: PauseSignalNames.endedType, name: PauseSignalNames.endedName,
        zoneID: endedZoneID, deadline: deadline)
    case .clear:
      return clear(deadline: deadline)
    }
  }

  /// A first signal finds no zone, so the zone is created and the save tried once more.
  private func save(
    type: String,
    name: String,
    zoneID: CKRecordZone.ID,
    deadline: DispatchTime
  ) -> Bool {
    switch saveRecord(type: type, name: name, zoneID: zoneID, deadline: deadline) {
    case .saved:
      return true
    case .failed:
      return false
    case .zoneMissing:
      let zone = CKModifyRecordZonesOperation(
        recordZonesToSave: [CKRecordZone(zoneID: zoneID)], recordZoneIDsToDelete: nil)
      guard
        run(zone, deadline: deadline, completion: { zone.modifyRecordZonesResultBlock = $0 }) == nil
      else {
        return false
      }
      return saveRecord(type: type, name: name, zoneID: zoneID, deadline: deadline) == .saved
    }
  }

  private enum RecordSave {
    case saved
    case zoneMissing
    case failed
  }

  private func saveRecord(
    type: String, name: String, zoneID: CKRecordZone.ID, deadline: DispatchTime
  ) -> RecordSave {
    var nonce = Data(count: PauseSignalNames.nonceBytes)
    let generated = nonce.withUnsafeMutableBytes { bytes in
      SecRandomCopyBytes(kSecRandomDefault, PauseSignalNames.nonceBytes, bytes.baseAddress!)
    }
    guard generated == errSecSuccess else {
      return .failed
    }
    let record = CKRecord(recordType: type, recordID: CKRecord.ID(recordName: name, zoneID: zoneID))
    record[PauseSignalNames.nonceField] = nonce as NSData
    let operation = CKModifyRecordsOperation(recordsToSave: [record], recordIDsToDelete: nil)
    // Two devices may save the same record; the newest save wins without a conflict.
    operation.savePolicy = .allKeys
    guard
      let error = run(
        operation, deadline: deadline, completion: { operation.modifyRecordsResultBlock = $0 })
    else {
      return .saved
    }
    return Self.isZoneMissing(error) ? .zoneMissing : .failed
  }

  /// Remove workspace: the zones go with their records, then the subscriptions; already gone counts as done.
  private func clear(deadline: DispatchTime) -> Bool {
    let zone = CKModifyRecordZonesOperation(
      recordZonesToSave: nil, recordZoneIDsToDelete: [startedZoneID, endedZoneID])
    let zoneError = run(
      zone, deadline: deadline, completion: { zone.modifyRecordZonesResultBlock = $0 })
    let subscriptions = CKModifySubscriptionsOperation(
      subscriptionsToSave: nil,
      subscriptionIDsToDelete: PauseSignalNames.subscriptionIDs
    )
    let subscriptionError = run(
      subscriptions,
      deadline: deadline,
      completion: { subscriptions.modifySubscriptionsResultBlock = $0 }
    )
    let zoneGone = zoneError.map(Self.isZoneMissing) ?? true
    let subscriptionsGone = subscriptionError.map(Self.isUnknownItem) ?? true
    return zoneGone && subscriptionsGone
  }

  /// Runs one operation until its result block or the deadline; nil on success.
  private func run(
    _ operation: CKDatabaseOperation,
    deadline: DispatchTime,
    completion: (@escaping (Result<Void, Error>) -> Void) -> Void
  ) -> NSError? {
    let box = LockedBox<NSError?>(
      NSError(domain: CKError.errorDomain, code: CKError.internalError.rawValue))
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

  private static func isZoneMissing(_ error: NSError) -> Bool {
    return contains(error, code: .zoneNotFound) || contains(error, code: .userDeletedZone)
  }

  private static func isUnknownItem(_ error: NSError) -> Bool {
    return contains(error, code: .unknownItem)
  }

  /// The error itself or every partial error of a partial failure carries `code`.
  private static func contains(_ error: NSError, code: CKError.Code) -> Bool {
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
    return partial.values.allSatisfy {
      $0.domain == CKError.errorDomain && $0.code == code.rawValue
    }
  }
}
