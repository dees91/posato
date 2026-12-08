import Foundation
import Testing

@testable import PosatoMacOSSync

/// The checkpoint head lookup (ADR 0007 amendment, phase 2a): the first
/// existing bundle record of a list of names, in list order.

@Test func givenSeveralExistingNamesWhenLookingUpThenTheEarliestListedIsReturned() {
  let backend = FakeCloudBackend()
  backend.records = [
    testBundleName(30): testBundleRecord(identifier: 30, byte: 3),
    testBundleName(20): testBundleRecord(identifier: 20, byte: 2),
  ]
  let store = CloudStore(backend: backend)

  let result = store.fetchFirstRecord(
    identifiers: [10, 20, 30].map { testBundleIdentifier($0) }, timeout: 5)

  #expect(
    result == .found(identifier: testBundleIdentifier(20), payload: Data(repeating: 2, count: 8)))
  #expect(backend.fetchRecordCalls == 1)
}

@Test func givenMoreNamesThanOneBatchWhenLookingUpThenExistenceIsAskedInBatchesUntilAHit() {
  let backend = FakeCloudBackend()
  backend.records = [testBundleName(250): testBundleRecord(identifier: 250)]
  let store = CloudStore(backend: backend)
  let names = (0..<255).map { testBundleIdentifier(UInt8($0)) }

  let result = store.fetchFirstRecord(identifiers: names, timeout: 5)

  #expect(
    result == .found(identifier: testBundleIdentifier(250), payload: Data(repeating: 11, count: 8)))
  #expect(backend.existenceBatches.map(\.count) == [200, 55])
}

@Test func givenAHitThatIsNotABundleRecordWhenLookingUpThenTheNextIsReturned() {
  let backend = FakeCloudBackend()
  var forged = testBundleRecord(identifier: 10)
  forged.type = "Forged"
  backend.records = [
    testBundleName(10): forged, testBundleName(20): testBundleRecord(identifier: 20),
  ]
  let store = CloudStore(backend: backend)

  let result = store.fetchFirstRecord(
    identifiers: [10, 20].map { testBundleIdentifier($0) }, timeout: 5)

  #expect(
    result == .found(identifier: testBundleIdentifier(20), payload: Data(repeating: 11, count: 8)))
}

@Test func givenNoRecordOrNoZoneWhenLookingUpThenNotFoundAndFaultsMap() {
  let backend = FakeCloudBackend()
  let store = CloudStore(backend: backend)
  let names = [testBundleIdentifier(1)]

  #expect(store.fetchFirstRecord(identifiers: names, timeout: 5) == .notFound)
  backend.zoneAbsentRecords = true
  #expect(store.fetchFirstRecord(identifiers: names, timeout: 5) == .notFound)
  backend.zoneAbsentRecords = false
  backend.recordFault = .retryable
  #expect(store.fetchFirstRecord(identifiers: names, timeout: 5) == .retryable)
}

@Test func givenALookupRequestWhenHandledThenTheRecordIsFramedAfterItsName() {
  let backend = FakeCloudBackend()
  backend.records = [testBundleName(20): testBundleRecord(identifier: 20, byte: 2)]
  let response = RequestHandler.handle(
    cloudRequest(
      operation: .fetchFirstRecord,
      payload: lookupPayload(binding: syntheticBinding, names: [10, 20])),
    dependencies: cloudDependencies(backend: backend)
  )

  #expect(response.outcome == .found)
  #expect(response.payload == testBundleIdentifier(20) + Data(repeating: 2, count: 8))
}

@Test func givenAMalformedLookupRequestWhenHandledThenNothingIsAsked() {
  let backend = FakeCloudBackend()
  for payload in [
    syntheticBinding, syntheticBinding + Data([1]),
    lookupPayload(binding: syntheticBinding, names: Array(repeating: 1, count: 733)),
  ] {
    let response = RequestHandler.handle(
      cloudRequest(operation: .fetchFirstRecord, payload: payload),
      dependencies: cloudDependencies(backend: backend)
    )
    #expect(response.outcome == .integrityFailure)
  }
  #expect(backend.existenceBatches.isEmpty)
}

@Test func givenAnotherAccountWhenLookingUpThenNothingIsAsked() {
  let backend = FakeCloudBackend()
  let response = RequestHandler.handle(
    cloudRequest(
      operation: .fetchFirstRecord, payload: lookupPayload(binding: syntheticBinding, names: [1])),
    dependencies: cloudDependencies(
      backend: backend,
      accounts: FakeAccounts(.available(Data(repeating: 3, count: SyncLimits.bindingBytes))))
  )

  #expect(response.outcome == .accountChanged)
  #expect(backend.existenceBatches.isEmpty)
}

/// A joiner fetches each checkpoint chunk by its one name: asking whether it
/// exists first doubled the round trips of a Mac join (phase 2b measurement).
@Test func givenOneNameWhenLookingUpThenTheRecordIsReadWithoutAnExistenceQuery() {
  let backend = FakeCloudBackend()
  backend.records = [testBundleName(20): testBundleRecord(identifier: 20, byte: 2)]
  let store = CloudStore(backend: backend)

  let found = store.fetchFirstRecord(identifiers: [testBundleIdentifier(20)], timeout: 5)
  let missing = store.fetchFirstRecord(identifiers: [testBundleIdentifier(30)], timeout: 5)

  #expect(
    found == .found(identifier: testBundleIdentifier(20), payload: Data(repeating: 2, count: 8)))
  #expect(missing == .notFound)
  #expect(backend.existenceBatches.isEmpty)
  #expect(backend.fetchRecordCalls == 2)
}
