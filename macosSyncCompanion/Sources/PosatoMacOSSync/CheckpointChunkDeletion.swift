import Foundation

extension CloudStore {
  /// Deletes the chunks of a checkpoint its writer lost the day with (ADR
  /// 0007 amendment, phase 2b). Every named record is read first; the
  /// existing ones are deleted only when each is a `PSC1` chunk carrying
  /// `checkpointId`, otherwise nothing is. A name that is missing, or a
  /// missing zone, needs no deletion.
  func deleteCheckpointChunks(
    checkpointId: Data,
    identifiers: [Data],
    timeout: TimeInterval
  ) -> ChunkDeleteNative {
    guard checkpointId.count == SyncLimits.bundleIdentifierBytes,
      !identifiers.isEmpty, identifiers.count <= SyncLimits.checkpointChunks
    else {
      return .refused
    }
    var existing: [String] = []
    for identifier in identifiers {
      guard identifier.count == SyncLimits.bundleIdentifierBytes,
        let name = RecordCodec.uuidText(from: identifier), name != CloudNames.anchorName
      else {
        return .refused
      }
      switch backend.fetchRecord(name: name, timeout: timeout) {
      case .found(let record):
        guard let validated = RecordCodec.validateBundle(record),
          Self.isChunk(validated.1, of: checkpointId)
        else {
          return .refused
        }
        existing.append(name)
      case .missing:
        continue
      case .zoneMissing:
        return .deleted
      case .failed(let fault):
        return fault == .retryable ? .retryable : .unknownOutcome
      }
    }
    if existing.isEmpty {
      return .deleted
    }
    switch backend.deleteRecords(names: existing, timeout: timeout) {
    case .deleted:
      return .deleted
    case .failed(let fault):
      return fault == .retryable ? .retryable : .unknownOutcome
    }
  }

  /// A chunk header starts with the magic, format and suite (16 bits each),
  /// then the checkpoint identifier.
  private static func isChunk(_ payload: Data, of checkpointId: Data) -> Bool {
    let idStart = 8
    guard PageCodec.isCheckpointChunk(payload),
      payload.count >= idStart + SyncLimits.bundleIdentifierBytes
    else {
      return false
    }
    let start = payload.startIndex + idStart
    return payload[start..<(start + SyncLimits.bundleIdentifierBytes)] == checkpointId
  }
}
