import CloudKit
import Foundation

final class ChangesCollector: @unchecked Sendable {
  private let changed = LockedBox<[RawRecord]>([])
  private let deleted = LockedBox<[String]>([])
  private let latestToken = LockedBox<CKServerChangeToken?>(nil)
  private let moreComing = LockedBox<Bool>(false)
  private let failure = LockedBox<NSError?>(nil)

  func recordChanged(_ result: Result<CKRecord, Error>) {
    switch result {
    case .success(let record):
      changed.mutate { $0.append(RawRecord.from(record)) }
    case .failure(let error):
      if failure.get() == nil {
        failure.set(error as NSError)
      }
    }
  }

  func recordDeleted(_ recordName: String) {
    deleted.mutate { $0.append(recordName) }
  }

  func tokenUpdated(_ token: CKServerChangeToken?) {
    if let token {
      latestToken.set(token)
    }
  }

  func zoneToken(_ token: CKServerChangeToken, moreComing more: Bool) {
    latestToken.set(token)
    moreComing.set(more)
  }

  func zoneFailure(_ error: Error) {
    failure.set(error as NSError)
  }

  func operationFailure(_ error: Error) {
    if failure.get() == nil {
      failure.set(error as NSError)
    }
  }

  func drain() -> BackendChangesResult {
    if let error = failure.get() {
      if CloudErrorMapper.isTokenExpired(error) { return .tokenExpired }
      if CloudErrorMapper.isZoneAbsent(error) {
        return .zoneMissing
      }
      return CloudErrorMapper.isRetryable(error) ? .failed(.retryable) : .failed(.unknown)
    }
    guard let newToken = latestToken.get(), let archived = RecordCodec.archiveToken(newToken)
    else {
      return .failed(.unknown)
    }
    return .fetched(
      BackendChanges(
        changed: changed.get(),
        deletedNames: deleted.get(),
        token: archived,
        moreComing: moreComing.get()
      )
    )
  }
}

final class LockedBox<Value>: @unchecked Sendable {
  private let lock = NSLock()
  private var value: Value

  init(_ value: Value) {
    self.value = value
  }

  func set(_ value: Value) {
    lock.lock()
    defer { lock.unlock() }
    self.value = value
  }

  func get() -> Value {
    lock.lock()
    defer { lock.unlock() }
    return value
  }

  func mutate(_ transform: (inout Value) -> Void) {
    lock.lock()
    defer { lock.unlock() }
    transform(&value)
  }
}
