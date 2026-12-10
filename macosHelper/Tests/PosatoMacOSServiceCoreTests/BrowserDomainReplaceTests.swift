import Foundation
import PosatoMacOSServiceCore
import Testing

@testable import PosatoMacOSHelper

// MACOS-025: a replacement is its own helper-only operation, taken only on the listener of an owned Apply.

private final class RecordingSession: BrowserDomainReplacing, @unchecked Sendable {
  let port: UInt16
  var refusal: Error?
  private(set) var replaced: [BrowserDomainConfigurePayload] = []

  init(port: UInt16, refusal: Error? = nil) {
    self.port = port
    self.refusal = refusal
  }

  func replace(payload: BrowserDomainConfigurePayload) throws {
    if let refusal {
      throw refusal
    }
    replaced.append(payload)
  }
}

private func replaceRequest(payload: Data) throws -> WireMessage {
  try WireMessage(
    kind: .request,
    operation: .replaceBrowserDomains,
    sequence: 4,
    deadlineMilliseconds: WireLimits.maximumConfigureDeadlineMilliseconds,
    connectionIdentifier: Data(repeating: 1, count: 16),
    sessionIdentifier: Data(repeating: 2, count: 16),
    requestIdentifier: Data(repeating: 3, count: 16),
    payload: payload
  )
}

private func validPayload() throws -> BrowserDomainConfigurePayload {
  try BrowserDomainConfigurePayload(domains: ["example.org"], sessionEndEpochMilliseconds: 1_000)
}

private func handle(
  _ request: WireMessage,
  session: RecordingSession?,
  applyOwned: Bool
) throws -> BrowserDomainConfigureResponse {
  let response = try BrowserDomainRequestHandler.handleReplace(
    request: request,
    receivedAt: .now(),
    serviceState: .ready,
    existing: session,
    applyOwned: applyOwned
  )
  return try BrowserDomainConfigureResponse.decode(response.payload)
}

@Test func givenAnOwnedApplyWhenReplacedThenTheLiveSessionTakesItOnTheSamePort() throws {
  let session = RecordingSession(port: 50_001)
  let payload = try validPayload()

  let response = try handle(
    try replaceRequest(payload: payload.encode()), session: session, applyOwned: true)

  #expect(session.replaced == [payload])
  #expect(response.outcome.outcome == .success)
  #expect(response.outcome.ownershipPhase == .applied)
  #expect(response.port == 50_001)
}

@Test func givenNoOwnedApplyWhenReplacedThenItIsRefusedAndTheSessionIsUntouched() throws {
  let session = RecordingSession(port: 50_001)

  let response = try handle(
    try replaceRequest(payload: try validPayload().encode()), session: session, applyOwned: false)

  #expect(session.replaced.isEmpty)
  #expect(response.outcome.outcome == .failure)
  #expect(response.outcome.ownershipPhase == .idle)
  #expect(response.port == 0)
}

@Test func givenAnOwnedApplyWithoutASessionWhenAReplacementArrivesThenItIsRefused() throws {
  let response = try handle(
    try replaceRequest(payload: try validPayload().encode()), session: nil, applyOwned: true)

  #expect(response.outcome.outcome == .failure)
  #expect(response.port == 0)
}

@Test func givenAMalformedPayloadWhenAReplacementArrivesThenTheSessionIsNotAsked() throws {
  let session = RecordingSession(port: 50_001)

  let response = try handle(
    try replaceRequest(payload: Data([0, 1, 0])), session: session, applyOwned: true)

  #expect(session.replaced.isEmpty)
  #expect(response.outcome.outcome == .failure)
  #expect(response.outcome.ownershipPhase == .applied)
  #expect(response.port == 0)
}

@Test func givenTheSessionRefusesWhenReplacedThenItFailsWithoutAPortAndStaysApplied() throws {
  let session = RecordingSession(port: 50_001, refusal: BrowserDomainSessionFailure.incompatible)

  let response = try handle(
    try replaceRequest(payload: try validPayload().encode()), session: session, applyOwned: true)

  #expect(response.outcome.outcome == .failure)
  #expect(response.outcome.ownershipPhase == .applied)
  #expect(response.port == 0)
}

@Test func givenAReplaceFrameWhenDecodedForTheDaemonThenItIsRejected() throws {
  let encoded = try WireCodec.encode(try replaceRequest(payload: try validPayload().encode()))

  #expect(throws: WireProtocolFailure.invalidOperation) {
    try WireCodec.decode(encoded, maximumBytes: WireLimits.maximumFrameBytes)
  }
}
