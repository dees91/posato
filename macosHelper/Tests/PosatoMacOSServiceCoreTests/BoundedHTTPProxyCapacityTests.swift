import Darwin
import Foundation
import Testing

@testable import PosatoMacOSHelper

// MACOS-032 (issue #235): the proxy relayed at most 64 connections and closed the next one without an answer, which
// browsers show as an empty response. The VM run owns the helper's real open-file limit; these tests own the relay
// limit and the answer past it, which need hundreds of held tunnels and a local upstream.

private let tunnelRequest = "CONNECT example.org:443 HTTP/1.1\r\nHost: example.org:443\r\n\r\n"
private let established = "HTTP/1.1 200 Connection Established\r\n"

@Test func givenHundredTunnelsWhenAnotherOpensThenItIsEstablished() async throws {
  try raiseTestOpenFileLimit()
  let origin = try await LocalHTTPOrigin()
  defer { origin.stop() }
  let proxy = BoundedHTTPProxy(selectedHosts: ["example.com"]) { host, port in
    host == "example.org" ? ("127.0.0.1", origin.port) : (host, port)
  }
  let proxyPort = try await runBlockingTestOperation { try proxy.start() }
  defer { proxy.stop() }
  var tunnels: [Int32] = []
  defer {
    for tunnel in tunnels {
      Darwin.close(tunnel)
    }
  }

  for _ in 0..<100 {
    let descriptor = try await connectedLoopbackSocket(port: proxyPort)
    tunnels.append(descriptor)
    try await send(tunnelRequest, to: descriptor)
    #expect(try await receiveLine(from: descriptor) == established)
  }
  let fresh = try await connectedLoopbackSocket(port: proxyPort)
  defer { Darwin.close(fresh) }
  try await send(tunnelRequest, to: fresh)

  #expect(try await receiveLine(from: fresh) == established)
}

@Test func givenFullProxyWhenAnotherTunnelOpensThenItIsAnsweredUnavailable() async throws {
  try raiseTestOpenFileLimit()
  let origin = try await LocalHTTPOrigin()
  defer { origin.stop() }
  let proxy = BoundedHTTPProxy(selectedHosts: ["example.com"]) { host, port in
    host == "example.org" ? ("127.0.0.1", origin.port) : (host, port)
  }
  let proxyPort = try await runBlockingTestOperation { try proxy.start() }
  defer { proxy.stop() }
  var tunnels: [Int32] = []
  defer {
    for tunnel in tunnels {
      Darwin.close(tunnel)
    }
  }

  var refusal: String?
  for _ in 0..<2_000 {
    let descriptor = try await connectedLoopbackSocket(port: proxyPort)
    tunnels.append(descriptor)
    try await send(tunnelRequest, to: descriptor)
    let line = (try? await receiveLine(from: descriptor)) ?? ""
    if line != established {
      refusal = line
      break
    }
  }

  #expect(refusal == "HTTP/1.1 503 Service Unavailable\r\n")
}

/// Each held tunnel costs four descriptors in this process: the test's socket, the proxy's client and upstream,
/// and the origin's side.
private func raiseTestOpenFileLimit() throws {
  var limit = rlimit()
  guard getrlimit(RLIMIT_NOFILE, &limit) == 0 else {
    throw POSIXError(.EPERM)
  }
  let wanted = min(rlim_t(10_240), limit.rlim_max)
  if limit.rlim_cur < wanted {
    limit.rlim_cur = wanted
    guard setrlimit(RLIMIT_NOFILE, &limit) == 0 else {
      throw POSIXError(.EPERM)
    }
  }
}
