import Foundation
import Testing

@testable import PosatoMacOSSync

/// A writer that lost the day deletes its own chunks (ADR 0007 amendment,
/// phase 2b). A wrong name must never delete an operation bundle, so the
/// companion reads every named record first and deletes only chunks of the
/// named checkpoint.
private let checkpoint = Data(repeating: 0xC1, count: 16)

private func chunk(_ value: UInt8, of checkpointId: Data = checkpoint) -> RawRecord {
  var payload = Data("PSC1".utf8) + Data([0, 1, 0, 1]) + checkpointId
  payload += Data(repeating: value, count: 40)
  return RawRecord(
    name: testBundleName(value),
    type: CloudNames.bundleType,
    fields: [CloudNames.bundlePayloadField: payload],
    allKeys: [CloudNames.bundlePayloadField]
  )
}

@Test func givenChunksOfTheCheckpointWhenDeletingThenTheExistingOnesAreDeleted() {
  let backend = FakeCloudBackend()
  backend.records = [testBundleName(1): chunk(1), testBundleName(2): chunk(2)]

  let result = CloudStore(backend: backend).deleteCheckpointChunks(
    checkpointId: checkpoint,
    identifiers: [testBundleIdentifier(1), testBundleIdentifier(2), testBundleIdentifier(3)],
    timeout: 5
  )

  #expect(result == .deleted)
  #expect(backend.deleteRecordCalls == [[testBundleName(1), testBundleName(2)]])
}

@Test func givenAnOperationBundleOrAnotherCheckpointAmongTheNamesWhenDeletingThenNothingIsDeleted()
{
  for other in [testBundleRecord(identifier: 2), chunk(2, of: Data(repeating: 0xC2, count: 16))] {
    let backend = FakeCloudBackend()
    backend.records = [testBundleName(1): chunk(1), testBundleName(2): other]

    let result = CloudStore(backend: backend).deleteCheckpointChunks(
      checkpointId: checkpoint,
      identifiers: [testBundleIdentifier(1), testBundleIdentifier(2)],
      timeout: 5
    )

    #expect(result == .refused)
    #expect(backend.deleteRecordCalls.isEmpty)
  }
}

@Test func givenTooManyNamesOrAMalformedCheckpointWhenDeletingThenItIsRefused() {
  let backend = FakeCloudBackend()
  let store = CloudStore(backend: backend)

  #expect(
    store.deleteCheckpointChunks(
      checkpointId: checkpoint, identifiers: (1...10).map { testBundleIdentifier($0) }, timeout: 5)
      == .refused)
  #expect(
    store.deleteCheckpointChunks(
      checkpointId: Data(count: 4), identifiers: [testBundleIdentifier(1)], timeout: 5) == .refused)
  #expect(backend.deleteRecordCalls.isEmpty)
}
