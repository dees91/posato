import Foundation

/// A running pause takes a new configuration on the listener the system proxy already points at (MACOS-025, ADR 0004
/// amendment), so nothing passes between a clear and an apply.
extension BoundedHTTPProxy {
  /// Swaps what the listener blocks and ends the relays of every website the new policy blocks in one step on the
  /// proxy queue, so no request is decided between the two; the window timer follows the new plans. The port, the
  /// listener, and every relay to a website the new policy still allows stay as they are.
  func replacePolicy(
    selectedHosts: Set<String>,
    sessionEndEpochMilliseconds: UInt64?,
    windows: HostWindowPolicy?
  ) {
    queue.sync {
      policy = ProxyPolicy(
        selectedHosts: selectedHosts,
        sessionEndEpochMilliseconds: sessionEndEpochMilliseconds,
        windows: windows
      )
      endBlockedRelays()
      windowTimer?.cancel()
      windowTimer = nil
      if listener != nil {
        armWindowTimer()
      }
    }
  }
}
