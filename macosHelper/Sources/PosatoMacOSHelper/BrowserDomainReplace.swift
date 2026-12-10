import Foundation
import PosatoMacOSServiceCore

/// The live domain session a replacement is handed to (MACOS-025).
protocol BrowserDomainReplacing: AnyObject {
  var port: UInt16 { get }
  func replace(payload: BrowserDomainConfigurePayload) throws
}

extension BrowserDomainRequestHandler {
  /// Replace takes a running pause's new websites on the listener the system proxy already points at (MACOS-025,
  /// ADR 0004 amendment). It is not an Apply: nothing reaches the daemon, so the system proxy, the ownership record,
  /// and the lease stay as they are. It is taken only while this helper owns an applied Apply and runs a domain
  /// session; anything else, a malformed payload, or a failed check answers failure without a port and leaves the
  /// live session as it was, so the caller falls back to a clear and an apply.
  static func handleReplace(
    request: WireMessage,
    receivedAt: DispatchTime,
    serviceState: ServiceState,
    existing: BrowserDomainReplacing?,
    applyOwned: Bool
  ) throws -> WireMessage {
    let response = try replaceResponse(
      payload: request.payload, serviceState: serviceState, existing: existing,
      applyOwned: applyOwned)
    return try WireMessage(
      kind: .response,
      operation: request.operation,
      sequence: request.sequence,
      deadlineMilliseconds: try remainingDeadline(
        receivedAt: receivedAt, budgetMilliseconds: request.deadlineMilliseconds),
      connectionIdentifier: request.connectionIdentifier,
      sessionIdentifier: request.sessionIdentifier,
      requestIdentifier: request.requestIdentifier,
      payload: response.encode()
    )
  }

  private static func replaceResponse(
    payload: Data,
    serviceState: ServiceState,
    existing: BrowserDomainReplacing?,
    applyOwned: Bool
  ) throws -> BrowserDomainConfigureResponse {
    guard applyOwned, let existing, existing.port != 0,
      let replacement = try? BrowserDomainConfigurePayload.decode(payload)
    else {
      return try replaceRefused(
        serviceState: serviceState, applyOwned: applyOwned, failure: .invalidInput)
    }
    do {
      try existing.replace(payload: replacement)
    } catch {
      return try replaceRefused(serviceState: serviceState, applyOwned: true, failure: .unavailable)
    }
    return try BrowserDomainConfigureResponse(
      outcome: WireResponsePayload(
        outcome: .success, serviceState: serviceState, ownershipPhase: .applied),
      port: existing.port
    )
  }

  private static func replaceRefused(
    serviceState: ServiceState,
    applyOwned: Bool,
    failure: FailureCategory
  ) throws -> BrowserDomainConfigureResponse {
    return try BrowserDomainConfigureResponse(
      outcome: WireResponsePayload(
        outcome: .failure,
        serviceState: serviceState,
        ownershipPhase: applyOwned ? .applied : .idle,
        failure: failure
      ),
      port: 0
    )
  }
}
