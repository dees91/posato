import Foundation
import Testing

@testable import PosatoMacOSSync

@Test func givenAPageTooLargeForTheResponseFrameWhenFetchingThenItIsReadOnceMoreShorter() {
  let backend = FakeCloudBackend()
  let large = (0..<3).map { index in
    RawRecord(
      name: testBundleName(UInt8(index + 1)),
      type: CloudNames.bundleType,
      fields: [CloudNames.bundlePayloadField: Data(repeating: UInt8(index), count: 30_000)],
      allKeys: [CloudNames.bundlePayloadField]
    )
  }
  backend.changesScript = [
    .fetched(BackendChanges(changed: large, deletedNames: [], token: Data([4]), moreComing: false)),
    .fetched(
      BackendChanges(
        changed: Array(large.prefix(2)), deletedNames: [], token: Data([3]), moreComing: true)),
  ]
  let store = CloudStore(backend: backend)

  let result = store.fetchChanges(cursor: Data(), timeout: 5)

  #expect(backend.requestedLimits == [SyncLimits.applyingResultsLimit, 2])
  #expect(backend.requestedTokens == [nil, nil])
  guard case .page(let page) = result else {
    Issue.record("expected a page")
    return
  }
  #expect(page.bundles.count == 2)
  #expect(page.cursor == Data([3]))
  #expect(
    PageCodec.encode(
      ChangePageFields(moreComing: page.moreComing, cursor: page.cursor, bundles: page.bundles))
      != nil
  )
}

/// CloudKit does not keep the order of a zone's changes between reads with
/// different limits (`observed` 2026-12-07: a shorter read began with the
/// three 64 KiB checkpoint chunks the first read had placed later), so a
/// shorter read can still overflow the frame and must shrink again.
@Test func givenAShorterReadThatStillDoesNotFitWhenFetchingThenItIsReadShorterUntilItFits() {
  let backend = FakeCloudBackend()
  let sizes = [1_000, 60_000, 60_000]
  let records = sizes.enumerated().map { index, size in
    RawRecord(
      name: testBundleName(UInt8(index + 1)),
      type: CloudNames.bundleType,
      fields: [CloudNames.bundlePayloadField: Data(repeating: UInt8(index + 1), count: size)],
      allKeys: [CloudNames.bundlePayloadField]
    )
  }
  backend.changesScript = [
    .fetched(
      BackendChanges(changed: records, deletedNames: [], token: Data([4]), moreComing: false)),
    .fetched(
      BackendChanges(
        changed: [records[1], records[2]], deletedNames: [], token: Data([3]), moreComing: true)),
    .fetched(
      BackendChanges(changed: [records[1]], deletedNames: [], token: Data([2]), moreComing: true)),
  ]
  let store = CloudStore(backend: backend)

  let result = store.fetchChanges(cursor: Data(), timeout: 5)

  #expect(backend.requestedLimits == [SyncLimits.applyingResultsLimit, 2, 1])
  guard case .page(let page) = result else {
    Issue.record("expected a page")
    return
  }
  #expect(page.bundles.count == 1)
  #expect(page.cursor == Data([2]))
  #expect(
    PageCodec.encode(
      ChangePageFields(moreComing: page.moreComing, cursor: page.cursor, bundles: page.bundles))
      != nil
  )
}

@Test func givenAPageThatFitsWhenFetchingThenItIsReadOnce() {
  let backend = FakeCloudBackend()
  backend.changes = .fetched(
    BackendChanges(
      changed: [testBundleRecord()], deletedNames: [], token: Data([4]), moreComing: false)
  )

  _ = CloudStore(backend: backend).fetchChanges(cursor: Data(), timeout: 5)

  #expect(backend.requestedLimits == [SyncLimits.applyingResultsLimit])
}

/// Checkpoint chunks (`PSC1`) are skipped by every reader of the feed, so the
/// companion leaves them out of the page instead of spending a read per
/// 64 KiB chunk on the response frame (bounded join, phase 2b: a fresh Mac
/// read a five-chunk checkpoint in 19 page reads).
@Test func givenCheckpointChunksInTheFeedWhenFetchingThenThePageLeavesThemOutInOneRead() {
  let backend = FakeCloudBackend()
  let chunks = (1...5).map { index in
    let payload = Data("PSC1".utf8) + Data(repeating: UInt8(index), count: 65_000)
    return RawRecord(
      name: testBundleName(UInt8(index)),
      type: CloudNames.bundleType,
      fields: [CloudNames.bundlePayloadField: payload],
      allKeys: [CloudNames.bundlePayloadField]
    )
  }
  let operation = testBundleRecord(identifier: 9, byte: 11)
  let page = BackendChanges(
    changed: [chunks[0], chunks[1], operation, chunks[2], chunks[3], chunks[4]],
    deletedNames: [], token: Data([7]), moreComing: false)
  backend.changesScript = [.fetched(page)]

  let result = CloudStore(backend: backend).fetchChanges(cursor: Data(), timeout: 5)

  #expect(backend.requestedLimits == [SyncLimits.applyingResultsLimit])
  guard case .page(let page) = result else {
    Issue.record("expected a page")
    return
  }
  #expect(page.bundles.map(\.identifier) == [testBundleIdentifier(9)])
  #expect(page.cursor == Data([7]))
}
