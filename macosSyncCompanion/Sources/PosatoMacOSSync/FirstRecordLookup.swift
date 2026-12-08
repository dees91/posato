import Foundation

extension CloudStore {
  /// The first of `identifiers`, in order, that names an existing bundle
  /// record (checkpoint head lookup, ADR 0007 amendment, phase 2a):
  /// existence in batches first, then the full record of the first hit. A
  /// hit that is not a valid bundle record is passed over. A missing zone
  /// answers not found: the change fetch that follows reports it.
  func fetchFirstRecord(identifiers: [Data], timeout: TimeInterval) -> FirstRecordNative {
    guard let names = Self.lookupNames(identifiers) else {
      return .integrityFailure
    }
    // One name, such as a checkpoint chunk: reading it answers whether it
    // exists, in one round trip instead of two.
    if names.count == 1 {
      return firstValidRecord(names, timeout: timeout) ?? .notFound
    }
    var start = 0
    while start < names.count {
      let batch = Array(names[start..<min(start + SyncLimits.lookupBatchSize, names.count)])
      start += batch.count
      let existing: Set<String>
      switch backend.fetchExisting(names: batch, timeout: timeout) {
      case .names(let found):
        existing = found
      case .zoneMissing:
        return .notFound
      case .failed(let fault):
        return fault == .retryable ? .retryable : .unknownOutcome
      }
      if let first = firstValidRecord(batch.filter(existing.contains), timeout: timeout) {
        return first
      }
    }
    return .notFound
  }

  private static func lookupNames(_ identifiers: [Data]) -> [String]? {
    guard !identifiers.isEmpty, identifiers.count <= SyncLimits.lookupNames else {
      return nil
    }
    var names: [String] = []
    for identifier in identifiers {
      guard identifier.count == SyncLimits.bundleIdentifierBytes,
        let name = RecordCodec.uuidText(from: identifier)
      else {
        return nil
      }
      names.append(name)
    }
    return names
  }

  /// The first of `names` that reads as a valid bundle record, a final
  /// outcome, or nil to go on with the next batch.
  private func firstValidRecord(_ names: [String], timeout: TimeInterval) -> FirstRecordNative? {
    for name in names {
      switch backend.fetchRecord(name: name, timeout: timeout) {
      case .found(let record):
        guard let validated = RecordCodec.validateBundle(record), record.name == name else {
          continue
        }
        return .found(identifier: validated.0, payload: validated.1)
      case .missing:
        continue
      case .zoneMissing:
        return .notFound
      case .failed(let fault):
        return fault == .retryable ? .retryable : .unknownOutcome
      }
    }
    return nil
  }
}
