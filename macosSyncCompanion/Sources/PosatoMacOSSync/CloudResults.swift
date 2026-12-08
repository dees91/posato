import Foundation

enum ZoneFetchNative: Equatable, Sendable {
  case found
  case missing
  case retryable
  case unknownOutcome
}

enum ZoneSaveNative: Equatable, Sendable {
  case created
  case alreadyExists
  case retryable
  case unknownOutcome
}

enum AnchorReadNative: Equatable, Sendable {
  case found(Data)
  case missing
  case retryable
  case unknownOutcome
  case integrityFailure
}

enum AnchorCreateNative: Equatable, Sendable {
  case created
  case conflict
  case retryable
  case unknownOutcome
  case integrityFailure
}

enum BundleSaveNative: Equatable, Sendable {
  case created
  case identical
  case conflict
  case retryable
  case unknownOutcome
  case integrityFailure
}

struct ChangePageNative: Equatable, Sendable {
  var bundles: [PageBundle]
  var moreComing: Bool
  var cursor: Data
}

enum FirstRecordNative: Equatable, Sendable {
  case found(identifier: Data, payload: Data)
  case notFound
  case retryable
  case unknownOutcome
  case integrityFailure
}

/// A decoded chunk deletion request (operation 14).
struct ChunkDeleteRequest: Equatable, Sendable {
  let binding: Data
  let checkpointId: Data
  let identifiers: [Data]
}

enum ChunkDeleteNative: Equatable, Sendable {
  case deleted
  case refused
  case retryable
  case unknownOutcome
}

enum ChangeFetchNative: Equatable, Sendable {
  case tokenExpired
  case page(ChangePageNative)
  case zoneMissing
  case retryable
  case unknownOutcome
  case integrityFailure
}

enum RecordDeleteNative: Equatable, Sendable {
  case deletedAndAbsent
  case retryable
  case unknownOutcome
  case integrityFailure
  case incomplete(cursor: Data)
}

enum BundleSweepNative: Equatable, Sendable {
  case swept
  case anchorPresent
  case retryable
  case unknownOutcome
  case incomplete(cursor: Data)
}
