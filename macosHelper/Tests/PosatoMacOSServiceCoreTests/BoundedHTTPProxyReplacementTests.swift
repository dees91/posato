import Darwin
import Foundation
import PosatoMacOSServiceCore
import Testing

@testable import PosatoMacOSHelper

// MACOS-025: a running pause takes a new configuration on the listener the system proxy already points at, so
// nothing passes between a clear and an apply.

@Test func givenAReplacedPolicyThenTheSameListenerBlocksAddedAndForwardsRemoved() async throws {
  let origin = try await LocalHTTPOrigin()
  defer { origin.stop() }
  let proxy = BoundedHTTPProxy(
    selectedHosts: ["example.com"],
    resolveUpstream: { _, _ in ("127.0.0.1", origin.port) }
  )
  let port = try await runBlockingTestOperation { try proxy.start() }
  defer { proxy.stop() }

  proxy.replacePolicy(
    selectedHosts: ["example.org"], sessionEndEpochMilliseconds: nil, windows: nil)
  let added = try await sendLoopbackRequest(
    port: port,
    request: "GET http://example.org/ HTTP/1.1\r\nHost: example.org\r\nConnection: close\r\n\r\n"
  )
  let removed = try await sendLoopbackRequest(
    port: port,
    request: "GET http://example.com/ HTTP/1.1\r\nHost: example.com\r\nConnection: close\r\n\r\n"
  )

  #expect(proxy.boundPort == port)
  #expect(added.contains(PauseCopy.pageMarker))
  #expect(removed.hasSuffix("allowed-control"))
  #expect(origin.receivedHosts() == ["example.com"])
}

@Test func givenAnOpenTunnelToAWebsiteWhenTheReplacementBlocksItThenTheHelperEndsIt() async throws {
  let origin = try await LocalHTTPOrigin()
  defer { origin.stop() }
  let proxy = BoundedHTTPProxy(
    selectedHosts: ["example.com"],
    resolveUpstream: { _, _ in ("127.0.0.1", origin.port) }
  )
  let port = try await runBlockingTestOperation { try proxy.start() }
  defer { proxy.stop() }
  let descriptor = try await connectedLoopbackSocket(port: port)
  defer { Darwin.close(descriptor) }
  try await send(
    "CONNECT example.org:443 HTTP/1.1\r\nHost: example.org:443\r\n\r\n", to: descriptor)
  let established = try await receiveLine(from: descriptor)
  _ = try await receiveLine(from: descriptor)

  proxy.replacePolicy(
    selectedHosts: ["example.com", "example.org"], sessionEndEpochMilliseconds: nil, windows: nil)
  let started = Date()
  let rest = try await receiveToEnd(from: descriptor)

  #expect(established == "HTTP/1.1 200 Connection Established\r\n")
  #expect(rest.isEmpty)
  #expect(Date().timeIntervalSince(started) < 2)
}

@Test func givenATunnelTheReplacementStillAllowsWhenReplacedThenItKeepsRelaying() async throws {
  let origin = try await LocalHTTPOrigin()
  defer { origin.stop() }
  let proxy = BoundedHTTPProxy(
    selectedHosts: ["example.com"],
    resolveUpstream: { _, _ in ("127.0.0.1", origin.port) }
  )
  let port = try await runBlockingTestOperation { try proxy.start() }
  defer { proxy.stop() }
  let descriptor = try await connectedLoopbackSocket(port: port)
  defer { Darwin.close(descriptor) }
  try await send(
    "CONNECT example.org:443 HTTP/1.1\r\nHost: example.org:443\r\n\r\n", to: descriptor)
  _ = try await receiveLine(from: descriptor)
  _ = try await receiveLine(from: descriptor)

  proxy.replacePolicy(
    selectedHosts: ["example.com", "example.net"], sessionEndEpochMilliseconds: nil, windows: nil)
  try await send(
    "GET /tunnelled HTTP/1.1\r\nHost: example.org\r\nConnection: close\r\n\r\n", to: descriptor)
  let relayed = try await receiveToEnd(from: descriptor)

  #expect(relayed.hasSuffix("allowed-control"))
}
