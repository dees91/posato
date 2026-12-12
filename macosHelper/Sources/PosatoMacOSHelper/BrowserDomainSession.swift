import Darwin
import Foundation
import PosatoMacOSServiceCore

final class BrowserDomainSession: @unchecked Sendable {
  /// Read and replaced only on the pipe queue; the presentation reads the proxy's own policy.
  private var payload: BrowserDomainConfigurePayload
  private var proxy: BoundedHTTPProxy?
  private var presentation = BrowserPresentationAdapter()
  private let presentationLock = NSLock()
  private let presentationQueue = DispatchQueue.main
  private let chain = ProxyChainValidator()
  private let compatibility = NetworkCompatibility(reader: SystemNetworkCompatibilityReader())
  private(set) var port: UInt16 = 0
  private let effectiveChainSettleMilliseconds = 2_000
  private let effectiveChainPollSeconds: TimeInterval = 0.1

  init(payload: BrowserDomainConfigurePayload) {
    self.payload = payload
  }

  func start() throws -> UInt16 {
    guard compatibility.activationIsAllowed() else {
      throw BrowserDomainSessionFailure.incompatible
    }
    let selected = Set(payload.domains)
    OpenFileLimit.raise()
    let proxy = BoundedHTTPProxy(
      selectedHosts: selected,
      sessionEndEpochMilliseconds: payload.sessionEndEpochMilliseconds,
      blockedRequestHandler: { [weak self] in
        // Apple Events round trips and the Automation prompt must not stall the proxy queue.
        guard let session = self else {
          return
        }
        session.presentationQueue.async { session.presentBlockedPage() }
      },
      windows: Self.windowPolicy(payload, held: selected)
    )
    let port = try proxy.start()
    self.proxy = proxy
    self.port = port
    do {
      try selfTest(port: port)
      try validateCandidateChain(port: port, selected: selected)
    } catch {
      stop()
      throw error
    }
    return port
  }

  /// The daemon commits the proxy tuples through SCPreferences; configd republishes them to the
  /// dynamic store that CFNetwork resolves against a moment later, so the effective check polls for a
  /// bounded settle window before it treats another route as a failure.
  func validateEffectiveChain() -> Bool {
    let deadline = DispatchTime.now() + .milliseconds(effectiveChainSettleMilliseconds)
    while true {
      let settings = CFNetworkCopySystemProxySettings()?.takeRetainedValue()
      let onlyLoopback = chain.containsOnlyLoopback(
        selectedHosts: Set(payload.domains),
        port: port,
        settings: settings
      )
      if onlyLoopback || DispatchTime.now() >= deadline {
        return onlyLoopback
      }
      Thread.sleep(forTimeInterval: effectiveChainPollSeconds)
    }
  }

  /// Terminal for the session: only the port is cleared under the lock, so a stop from the pipe
  /// thread never waits behind an Apple Events call or the Automation prompt.
  func stop() {
    presentationLock.lock()
    port = 0
    presentationLock.unlock()
    proxy?.stop()
    proxy = nil
  }

  /// Runs on the main queue for AppKit and NSAppleScript; the lock protects
  /// only the port read, so the Apple Events round trips happen outside it.
  private func presentBlockedPage() {
    presentationLock.lock()
    let activePort = port
    let activeProxy = proxy
    presentationLock.unlock()
    guard activePort != 0, let activeProxy else {
      return
    }
    // Membership is what is blocked now, so a blocked resource inside an open website never replaces its tab.
    let blocked = activeProxy.blockedHosts()
    autoreleasepool {
      _ = presentation.presentBlockedPage(
        port: activePort,
        selectedHosts: blocked,
        opensAt: { host in activeProxy.openingTime(for: host) },
        minutesLeft: { host in activeProxy.windows?.pageMinutes(host: host) }
      )
    }
  }

  private func validateCandidateChain(port: UInt16, selected: Set<String>) throws {
    let live = CFNetworkCopySystemProxySettings()?.takeRetainedValue()
    let overlay = chain.overlayLoopbackSettings(live, port: port)
    guard chain.containsOnlyLoopback(selectedHosts: selected, port: port, settings: overlay)
    else {
      throw BrowserDomainSessionFailure.incompatible
    }
  }

  private func selfTest(port: UInt16) throws {
    let descriptor = try connectLoopback(port: port)
    defer { Darwin.close(descriptor) }
    try sendBlockedProbe(descriptor: descriptor, port: port)
    let response = receiveResponse(descriptor: descriptor)
    try verifyBlockedResponse(response)
  }

  private func connectLoopback(port: UInt16) throws -> Int32 {
    let descriptor = socket(AF_INET, SOCK_STREAM, 0)
    guard descriptor >= 0 else {
      throw BrowserDomainSessionFailure.unavailable
    }
    var timeout = timeval(tv_sec: 2, tv_usec: 0)
    setsockopt(
      descriptor,
      SOL_SOCKET,
      SO_RCVTIMEO,
      &timeout,
      socklen_t(MemoryLayout.size(ofValue: timeout))
    )
    var address = sockaddr_in()
    address.sin_len = UInt8(MemoryLayout<sockaddr_in>.size)
    address.sin_family = sa_family_t(AF_INET)
    address.sin_port = port.bigEndian
    address.sin_addr = in_addr(s_addr: inet_addr("127.0.0.1"))
    let connected = withUnsafePointer(to: &address) { pointer in
      pointer.withMemoryRebound(to: sockaddr.self, capacity: 1) { sockaddrPointer in
        Darwin.connect(descriptor, sockaddrPointer, socklen_t(MemoryLayout<sockaddr_in>.size))
      }
    }
    guard connected == 0 else {
      Darwin.close(descriptor)
      throw BrowserDomainSessionFailure.unavailable
    }
    return descriptor
  }

  private func sendBlockedProbe(descriptor: Int32, port: UInt16) throws {
    let request = Data(
      "GET /blocked HTTP/1.1\r\nHost: 127.0.0.1:\(port)\r\nConnection: close\r\n\r\n".utf8
    )
    guard
      request.withUnsafeBytes({ bytes in
        Darwin.send(descriptor, bytes.baseAddress, bytes.count, 0)
      }) == request.count
    else {
      throw BrowserDomainSessionFailure.unavailable
    }
  }

  private func receiveResponse(descriptor: Int32) -> Data {
    var response = Data()
    var buffer = [UInt8](repeating: 0, count: 4_096)
    while true {
      let count = Darwin.recv(descriptor, &buffer, buffer.count, 0)
      if count <= 0 {
        break
      }
      response.append(buffer, count: count)
    }
    return response
  }

  private func verifyBlockedResponse(_ response: Data) throws {
    guard let text = String(bytes: response, encoding: .utf8),
      text.hasPrefix("HTTP/1.1 200 OK\r\n"),
      text.contains("Cache-Control: no-store"),
      text.contains(PauseCopy.pageMarker)
    else {
      throw BrowserDomainSessionFailure.unavailable
    }
  }
}

enum BrowserDomainSessionFailure: Error {
  case incompatible
  case unavailable
}

extension BrowserDomainSession: BrowserDomainReplacing {
  /// Takes a running pause's new websites on the live listener (MACOS-025): the checks a new session passes,
  /// except that its own proxy is no overlay, against the live settings that already point at this listener,
  /// then one swap. A failed check throws before
  /// anything changes, so the earlier websites stay blocked.
  func replace(payload replacement: BrowserDomainConfigurePayload) throws {
    guard let proxy, port != 0 else {
      throw BrowserDomainSessionFailure.unavailable
    }
    guard compatibility.replacementIsAllowed() else {
      throw BrowserDomainSessionFailure.incompatible
    }
    let selected = Set(replacement.domains)
    let live = CFNetworkCopySystemProxySettings()?.takeRetainedValue()
    guard chain.containsOnlyLoopback(selectedHosts: selected, port: port, settings: live) else {
      throw BrowserDomainSessionFailure.incompatible
    }
    proxy.replacePolicy(
      selectedHosts: selected,
      sessionEndEpochMilliseconds: replacement.sessionEndEpochMilliseconds,
      windows: Self.windowPolicy(replacement, held: selected)
    )
    payload = replacement
  }

  fileprivate static func windowPolicy(
    _ payload: BrowserDomainConfigurePayload,
    held: Set<String>
  ) -> HostWindowPolicy? {
    payload.windows.isEmpty && payload.remainingMinutes.isEmpty
      ? nil
      : HostWindowPolicy(
        held: held,
        plans: payload.windows,
        endEpochMilliseconds: payload.sessionEndEpochMilliseconds,
        remaining: payload.remainingMinutes
      )
  }
}
