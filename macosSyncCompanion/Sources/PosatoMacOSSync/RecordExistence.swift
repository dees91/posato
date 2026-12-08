import CloudKit
import Foundation

extension CKCloudDatabase {
  func fetchExisting(names: [String], timeout: TimeInterval) -> BackendExistence {
    guard timeout > 0 else {
      return .failed(.unknown)
    }
    let found = LockedBox<Set<String>>([])
    let failure = LockedBox<BackendExistence?>(nil)
    let done = DispatchSemaphore(value: 0)
    let operation = CKFetchRecordsOperation(
      recordIDs: names.map { CKRecord.ID(recordName: $0, zoneID: zoneID) }
    )
    operation.desiredKeys = []
    operation.perRecordResultBlock = { id, result in
      switch result {
      case .success:
        found.set(found.get().union([id.recordName]))
      case .failure(let error):
        if failure.get() == nil, let fault = Self.existenceFault(error as NSError) {
          failure.set(fault)
        }
      }
    }
    operation.fetchRecordsResultBlock = { result in
      // A partial failure of only missing records is the expected answer.
      if case .failure(let error) = result, failure.get() == nil {
        failure.set(Self.operationFault(error as NSError))
      }
      done.signal()
    }
    database.add(operation)
    if done.wait(timeout: .now() + timeout) == .timedOut {
      operation.cancel()
      return .failed(.unknown)
    }
    return failure.get() ?? .names(found.get())
  }

  /// Nil for a missing record, which is part of the answer.
  private static func existenceFault(_ error: NSError) -> BackendExistence? {
    switch CloudErrorMapper.recordLookup(from: error) {
    case .missing, .found:
      return nil
    case .zoneMissing:
      return .zoneMissing
    case .failed(let fault):
      return .failed(fault)
    }
  }

  private static func operationFault(_ error: NSError) -> BackendExistence? {
    if CloudErrorMapper.isZoneAbsent(error) {
      return .zoneMissing
    }
    switch CloudErrorMapper.recordDelete(from: error) {
    case .deleted:
      return nil
    case .failed(let fault):
      return .failed(fault)
    }
  }
}
