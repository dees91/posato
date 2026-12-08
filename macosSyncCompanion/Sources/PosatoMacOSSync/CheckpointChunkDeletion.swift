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
    let existing: [String]
    switch existingChunks(checkpointId: checkpointId, identifiers: identifiers, timeout: timeout) {
    case .names(let names):
      existing = names
    case .ended(let result):
      return result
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

  private enum ChunkScan {
    case names([String])
    case ended(ChunkDeleteNative)
  }

  /// The named records that exist, each checked to be a chunk of
  /// `checkpointId`; or the result that ends the deletion first.
  private func existingChunks(
    checkpointId: Data,
    identifiers: [Data],
    timeout: TimeInterval
  ) -> ChunkScan {
    var existing: [String] = []
    for identifier in identifiers {
      guard identifier.count == SyncLimits.bundleIdentifierBytes,
        let name = RecordCodec.uuidText(from: identifier), name != CloudNames.anchorName
      else {
        return .ended(.refused)
      }
      switch backend.fetchRecord(name: name, timeout: timeout) {
      case .found(let record):
        guard let validated = RecordCodec.validateBundle(record),
          Self.isChunk(validated.1, of: checkpointId)
        else {
          return .ended(.refused)
        }
        existing.append(name)
      case .missing:
        continue
      case .zoneMissing:
        return .ended(.deleted)
      case .failed(let fault):
        return .ended(fault == .retryable ? .retryable : .unknownOutcome)
      }
    }
    return .names(existing)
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
