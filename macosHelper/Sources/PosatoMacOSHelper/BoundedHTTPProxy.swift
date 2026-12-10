import Foundation
import Network

enum BoundedHTTPProxyError: Error, Equatable, Sendable {
  case invalidPort
  case listenerFailed
  case listenerTimeout
}

final class BoundedHTTPProxy: @unchecked Sendable {
  /// Each relay holds a client and an upstream socket. Browsers keep many connections open, and 64 relays were
  /// not enough (MACOS-032, issue #235); a request past the limit is answered 503.
  static let maximumRelays = 512
  /// Clients still sending their request, beyond those of the relays; past this a connection is closed unread.
  static let maximumPendingClients = 64
  /// Loopback relays (ADR 0005, MACOS-024) have their own cap inside the relay limit, so stuck local streams
  /// cannot starve browser traffic.
  static let maximumLoopbackRelays = 32
  /// Keepalive probes start after a minute of silence rather than the system's two hours.
  static let keepaliveIdleSeconds = 60
  static let idleConnectionTimeout: TimeInterval = 30
  static let defaultHeaderTimeout: TimeInterval = 5
  static let receiveChunkLength = 16_384

  /// What the listener blocks; a running pause replaces it in place (MACOS-025), so it is read under a lock.
  private var policyStorage: ProxyPolicy
  let policyLock = NSLock()
  let resolveUpstream: (String, UInt16) -> (String, UInt16)
  let headerTimeout: TimeInterval
  let idleTimeout: TimeInterval
  let blockedRequestHandlerLock = NSLock()
  let queue = DispatchQueue(label: "app.posato.macos.helper.proxy")
  let startupCondition = NSCondition()
  var startupResult: Result<UInt16, BoundedHTTPProxyError>?
  var listener: NWListener?
  var connections: [ObjectIdentifier: NWConnection] = [:]
  var directConnections: [ObjectIdentifier: DirectTCPConnection] = [:]
  var requestTimeouts: [ObjectIdentifier: DispatchWorkItem] = [:]
  /// Upstreams of loopback relays, and those that are established and so no longer idle-limited.
  var loopbackUpstreams: Set<ObjectIdentifier> = []
  var establishedLoopbackUpstreams: Set<ObjectIdentifier> = []
  var blockedRequestHandler: (@Sendable () -> Void)?
  var boundPortStorage: UInt16?
  let clock: () -> Date
  let pageCalendar: () -> Calendar
  let pageLocale: Locale?
  /// The website each forwarded relay carries, so a window's close or a replacement that blocks it ends it (ADR 0005
  /// window page amendment, MACOS-025).
  var relayHosts: [ObjectIdentifier: (host: String, client: NWConnection)] = [:]
  var windowTimer: DispatchSourceTimer?

  init(
    selectedHosts: Set<String>,
    sessionEndEpochMilliseconds: UInt64? = nil,
    resolveUpstream: @escaping (String, UInt16) -> (String, UInt16) = { host, port in
      (host, port)
    },
    headerTimeout: TimeInterval = BoundedHTTPProxy.defaultHeaderTimeout,
    idleTimeout: TimeInterval = BoundedHTTPProxy.idleConnectionTimeout,
    blockedRequestHandler: (@Sendable () -> Void)? = nil,
    windows: HostWindowPolicy? = nil,
    clock: @escaping () -> Date = Date.init,
    pageCalendar: @escaping () -> Calendar = { Calendar.current },
    pageLocale: Locale? = nil
  ) {
    self.policyStorage = ProxyPolicy(
      selectedHosts: selectedHosts,
      sessionEndEpochMilliseconds: sessionEndEpochMilliseconds,
      windows: windows
    )
    self.resolveUpstream = resolveUpstream
    self.headerTimeout = headerTimeout
    self.idleTimeout = idleTimeout
    self.blockedRequestHandler = blockedRequestHandler
    self.clock = clock
    self.pageCalendar = pageCalendar
    self.pageLocale = pageLocale
  }

  var policy: ProxyPolicy {
    get { policyLock.withLock { policyStorage } }
    set { policyLock.withLock { policyStorage = newValue } }
  }

  var selectedHosts: Set<String> {
    policy.selectedHosts
  }

  var sessionEndEpochMilliseconds: UInt64? {
    policy.sessionEndEpochMilliseconds
  }

  var windows: HostWindowPolicy? {
    policy.windows
  }

  var boundPort: UInt16? {
    startupCondition.withLock { boundPortStorage }
  }

  func setBlockedRequestHandler(_ handler: (@Sendable () -> Void)?) {
    blockedRequestHandlerLock.lock()
    blockedRequestHandler = handler
    blockedRequestHandlerLock.unlock()
  }

  func start(timeout: TimeInterval = 3) throws -> UInt16 {
    if let existing = takeExistingPort() {
      return existing
    }
    let listener = try buildListener()
    self.listener = listener
    attachHandlers(listener: listener)
    listener.start(queue: queue)
    let port = try awaitStartup(listener: listener, timeout: timeout)
    queue.sync { armWindowTimer() }
    return port
  }

  func stop() {
    queue.sync {
      windowTimer?.cancel()
      windowTimer = nil
      relayHosts.removeAll()
      listener?.cancel()
      listener = nil
      for connection in connections.values {
        connection.cancel()
      }
      connections.removeAll()
      for connection in directConnections.values {
        connection.cancel()
      }
      directConnections.removeAll()
      loopbackUpstreams.removeAll()
      establishedLoopbackUpstreams.removeAll()
      for timeout in requestTimeouts.values {
        timeout.cancel()
      }
      requestTimeouts.removeAll()
    }
    startupCondition.withLock {
      boundPortStorage = nil
      startupResult = nil
    }
  }

  func accept(_ connection: NWConnection) {
    guard connections.count < Self.maximumRelays + Self.maximumPendingClients else {
      connection.cancel()
      return
    }
    let identifier = ObjectIdentifier(connection)
    connections[identifier] = connection
    scheduleTimeout(after: headerTimeout, for: [connection])
    connection.stateUpdateHandler = { [weak self, weak connection] state in
      guard let self, let connection else {
        return
      }
      if case .failed = state {
        self.finish(connection)
      } else if case .cancelled = state {
        self.cancelRequestTimeout(for: connection)
        self.connections.removeValue(forKey: ObjectIdentifier(connection))
      }
    }
    connection.start(queue: queue)
    receiveRequest(on: connection, accumulated: Data())
  }

  func finishStartup(_ result: Result<UInt16, BoundedHTTPProxyError>) {
    startupCondition.withLock {
      guard startupResult == nil else {
        return
      }
      startupResult = result
      if case .success(let port) = result {
        boundPortStorage = port
      }
      startupCondition.broadcast()
    }
  }

  private func takeExistingPort() -> UInt16? {
    startupCondition.lock()
    defer { startupCondition.unlock() }
    if let existing = boundPortStorage {
      return existing
    }
    startupResult = nil
    return nil
  }

  private func buildListener() throws -> NWListener {
    let tcp = NWProtocolTCP.Options()
    tcp.enableKeepalive = true
    tcp.keepaliveIdle = Self.keepaliveIdleSeconds
    let parameters = NWParameters(tls: nil, tcp: tcp)
    parameters.requiredLocalEndpoint = .hostPort(host: "127.0.0.1", port: .any)
    do {
      return try NWListener(using: parameters)
    } catch {
      throw BoundedHTTPProxyError.listenerFailed
    }
  }

  private func attachHandlers(listener: NWListener) {
    listener.newConnectionHandler = { [weak self] connection in
      self?.accept(connection)
    }
    listener.stateUpdateHandler = { [weak self, weak listener] state in
      guard let self, let listener, self.listener === listener else {
        return
      }
      self.handleListenerState(state, listener: listener)
    }
  }

  private func handleListenerState(_ state: NWListener.State, listener: NWListener) {
    switch state {
    case .ready:
      guard let rawPort = listener.port?.rawValue else {
        finishStartup(.failure(.listenerFailed))
        return
      }
      finishStartup(.success(rawPort))
    case .failed:
      if boundPort == nil {
        finishStartup(.failure(.listenerFailed))
      } else {
        handleListenerFailure(listener)
      }
    default:
      break
    }
  }

  private func awaitStartup(listener: NWListener, timeout: TimeInterval) throws -> UInt16 {
    let deadline = Date().addingTimeInterval(timeout)
    startupCondition.lock()
    while startupResult == nil, startupCondition.wait(until: deadline) {}
    let result = startupResult
    startupCondition.unlock()
    guard let result else {
      listener.cancel()
      self.listener = nil
      startupCondition.withLock {
        boundPortStorage = nil
        startupResult = .failure(.listenerTimeout)
      }
      throw BoundedHTTPProxyError.listenerTimeout
    }
    return try result.get()
  }
}

/// One immutable reading of what the listener blocks: every held website, the request's end, and the window plans.
struct ProxyPolicy: Sendable {
  let selectedHosts: Set<String>
  let sessionEndEpochMilliseconds: UInt64?
  let windows: HostWindowPolicy?
}
