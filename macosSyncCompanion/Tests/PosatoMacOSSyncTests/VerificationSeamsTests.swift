#if POSATO_VERIFICATION
  import Foundation
  import Testing

  @testable import PosatoMacOSSync

  // The zone deletion is a verification-only seam (ADR 0007 amendment of
  // 2026-10-09). A wrong refusal deletes a real zone, and E2E cannot run it
  // against Production or a Developer ID build on purpose, so each refusal is
  // proved here.

  struct FakeVerificationEnvironment: VerificationEnvironment {
    var environment: String?
    var development = true

    func containerEnvironment() -> String? {
      return environment
    }

    func signedForDevelopment() -> Bool {
      return development
    }
  }

  final class FakeZones: ZoneDeleting, @unchecked Sendable {
    var fault: BackendFault?
    private(set) var deleteCalls = 0

    func deleteZone(timeout: TimeInterval) -> BackendFault? {
      deleteCalls += 1
      return fault
    }
  }

  private func verificationDependencies(
    backend: FakeCloudBackend,
    zones: FakeZones,
    environment: FakeVerificationEnvironment = FakeVerificationEnvironment()
  ) -> VerificationDependencies {
    return VerificationDependencies(
      entitlements: FakeEntitlements(value: provisionedEntitlements()),
      environment: environment,
      accounts: FakeAccounts(.available(syntheticBinding)),
      clouds: CloudStore(backend: backend),
      zones: zones,
    )
  }

  private func deleteZoneRequest() -> SyncMessage {
    return cloudRequest(operation: .fetchZone, payload: syntheticBinding)
  }

  @Test func givenAnchorPresentWhenDeletingZoneThenItIsRefused() {
    let backend = FakeCloudBackend()
    backend.records[CloudNames.anchorName] = testAnchorRecord()
    let zones = FakeZones()

    let response = VerificationHandler.deleteZone(
      deleteZoneRequest(),
      dependencies: verificationDependencies(backend: backend, zones: zones)
    )

    #expect(response.outcome == .anchorPresent)
    #expect(zones.deleteCalls == 0)
  }

  @Test func givenProductionEnvironmentWhenDeletingZoneThenItIsRefused() {
    let zones = FakeZones()

    let response = VerificationHandler.deleteZone(
      deleteZoneRequest(),
      dependencies: verificationDependencies(
        backend: FakeCloudBackend(),
        zones: zones,
        environment: FakeVerificationEnvironment(environment: "Production")
      )
    )

    #expect(response.outcome == .restricted)
    #expect(zones.deleteCalls == 0)
  }

  @Test func givenDeveloperIdSignatureWhenDeletingZoneThenItIsRefused() {
    let backend = FakeCloudBackend()
    let zones = FakeZones()

    let response = VerificationHandler.deleteZone(
      deleteZoneRequest(),
      dependencies: verificationDependencies(
        backend: backend,
        zones: zones,
        environment: FakeVerificationEnvironment(development: false)
      )
    )

    #expect(response.outcome == .restricted)
    #expect(zones.deleteCalls == 0)
    #expect(backend.fetchRecordCalls == 0)
  }

  @Test func givenAnchorMissingInDevelopmentWhenDeletingZoneThenTheZoneIsDeleted() {
    let zones = FakeZones()

    let response = VerificationHandler.deleteZone(
      deleteZoneRequest(),
      dependencies: verificationDependencies(backend: FakeCloudBackend(), zones: zones)
    )

    #expect(response.outcome == .deletedAndAbsent)
    #expect(zones.deleteCalls == 1)
    #expect(response.payload == VerificationSeams.marker)
  }

  @Test func givenZoneAlreadyAbsentWhenDeletingZoneThenNothingIsDeleted() {
    let backend = FakeCloudBackend()
    backend.zoneAbsentRecords = true
    let zones = FakeZones()

    let response = VerificationHandler.deleteZone(
      deleteZoneRequest(),
      dependencies: verificationDependencies(backend: backend, zones: zones)
    )

    #expect(response.outcome == .missing)
    #expect(zones.deleteCalls == 0)
  }

  @Test func givenVerificationFrameWhenDecodingThenOnlyItsCodeIsAccepted() throws {
    var request = deleteZoneRequest()
    request.requestIdentifier = testIdentifier(4)
    var frame = try SyncCodec.encode(request)
    #expect(try VerificationCodec.decode(frame) == nil)
    frame[VerificationSeams.operationOffset] = VerificationSeams.deleteZoneCode
    #expect(try VerificationCodec.decode(frame)?.payload == syntheticBinding)
    #expect(throws: SyncProtocolFailure.invalidOperation) { try SyncCodec.decode(frame) }
  }

  // The zone statistics seam reads one change page per request. It is
  // verification-only too, so its environment refusal and its counts are
  // proved here; the driver sums the pages against the real zone.

  private func zoneStatsRequest(cursor: Data = Data()) -> SyncMessage {
    return cloudRequest(
      operation: .fetchChanges,
      payload: cursorPayload(binding: syntheticBinding, cursor: cursor)
    )
  }

  @Test func givenAPageWithChangesAndDeletionsWhenCountingThenEachKindIsCounted() {
    let backend = FakeCloudBackend()
    backend.changes = .fetched(
      BackendChanges(
        changed: [
          testAnchorRecord(), testBundleRecord(identifier: 1), testBundleRecord(identifier: 2),
        ],
        deletedNames: [testBundleName(3), testBundleName(4), testBundleName(5)],
        token: Data([4, 2]),
        moreComing: true
      )
    )
    let zones = FakeZones()

    let response = VerificationHandler.zoneStats(
      zoneStatsRequest(cursor: Data([1])),
      dependencies: verificationDependencies(backend: backend, zones: zones)
    )

    #expect(response.outcome == .found)
    #expect(backend.requestedTokens == [Data([1])])
    #expect(zones.deleteCalls == 0)
    #expect(
      ZoneStatsPage.decode(response.payload)
        == ZoneStatsPage(
          anchors: 1, bundles: 2, others: 0, deleted: 3, moreComing: true, token: Data([4, 2]))
    )
  }

  @Test func givenAnEmptyCursorWhenCountingThenTheFetchStartsFromNoToken() {
    let backend = FakeCloudBackend()

    let response = VerificationHandler.zoneStats(
      zoneStatsRequest(),
      dependencies: verificationDependencies(backend: backend, zones: FakeZones())
    )

    #expect(response.outcome == .found)
    #expect(backend.requestedTokens == [nil])
  }

  @Test func givenProductionEnvironmentWhenCountingThenNothingIsRead() {
    let backend = FakeCloudBackend()

    let response = VerificationHandler.zoneStats(
      zoneStatsRequest(),
      dependencies: verificationDependencies(
        backend: backend,
        zones: FakeZones(),
        environment: FakeVerificationEnvironment(environment: "Production")
      )
    )

    #expect(response.outcome == .restricted)
    #expect(backend.changesCalls == 0)
  }

  @Test func givenNoZoneWhenCountingThenItReadsAsMissing() {
    let backend = FakeCloudBackend()
    backend.changes = .zoneMissing

    let response = VerificationHandler.zoneStats(
      zoneStatsRequest(),
      dependencies: verificationDependencies(backend: backend, zones: FakeZones())
    )

    #expect(response.outcome == .missing)
    #expect(response.payload == VerificationSeams.marker)
  }

  @Test func givenZoneStatsFrameWhenDecodingThenItBecomesAChangesRequest() throws {
    var frame = try SyncCodec.encode(zoneStatsRequest())
    frame[VerificationSeams.operationOffset] = VerificationSeams.zoneStatsCode
    let decoded = try VerificationCodec.decode(frame)
    #expect(decoded?.operation == .fetchChanges)
    #expect(
      try VerificationCodec.encode(decoded!.respond(outcome: .found))[
        VerificationSeams.operationOffset]
        == VerificationSeams.zoneStatsCode)
  }

  // The checkpoint seal of the Mac app (ADR 0007 amendment, phase 2a) asks
  // this before any write; a wrong answer lets a release build write
  // checkpoints, so each refusal is proved here.

  private func environmentCheckRequest() -> SyncMessage {
    return cloudRequest(operation: .readAnchor, payload: syntheticBinding)
  }

  @Test func givenADevelopmentCompanionWhenCheckingThenItAnswersFound() {
    let backend = FakeCloudBackend()
    let response = VerificationHandler.environmentCheck(
      environmentCheckRequest(),
      dependencies: verificationDependencies(backend: backend, zones: FakeZones())
    )

    #expect(response.outcome == .found)
    #expect(response.payload == VerificationSeams.marker)
    #expect(backend.fetchRecordCalls == 0)
  }

  @Test func givenProductionOrDeveloperIDWhenCheckingThenItIsRestricted() {
    for environment in [
      FakeVerificationEnvironment(environment: "Production"),
      FakeVerificationEnvironment(environment: nil, development: false),
    ] {
      let response = VerificationHandler.environmentCheck(
        environmentCheckRequest(),
        dependencies: verificationDependencies(
          backend: FakeCloudBackend(), zones: FakeZones(), environment: environment)
      )
      #expect(response.outcome == .restricted)
    }
  }

  @Test func givenAnotherAccountWhenCheckingThenItIsRefused() {
    var dependencies = verificationDependencies(backend: FakeCloudBackend(), zones: FakeZones())
    dependencies.accounts = FakeAccounts(
      .available(Data(repeating: 3, count: SyncLimits.bindingBytes)))

    let response = VerificationHandler.environmentCheck(
      environmentCheckRequest(), dependencies: dependencies)

    #expect(response.outcome == .accountChanged)
  }

  @Test func givenEnvironmentCheckFrameWhenDecodingThenItRoundTrips() throws {
    var frame = try SyncCodec.encode(environmentCheckRequest())
    frame[VerificationSeams.operationOffset] = VerificationSeams.environmentCheckCode
    let decoded = try VerificationCodec.decode(frame)
    #expect(decoded?.operation == .readAnchor)
    #expect(
      try VerificationCodec.encode(decoded!.respond(outcome: .found))[
        VerificationSeams.operationOffset]
        == VerificationSeams.environmentCheckCode)
  }
#endif
