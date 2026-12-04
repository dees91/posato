import Darwin

/// The app is started by launchd with a soft limit of 256 open files, which the helper inherits; the proxy's relay
/// limit needs more than that (MACOS-032).
enum OpenFileLimit {
  static let wanted: rlim_t = 4_096

  static func raise() {
    var limit = rlimit()
    guard getrlimit(RLIMIT_NOFILE, &limit) == 0 else {
      return
    }
    let target = min(wanted, limit.rlim_max)
    guard limit.rlim_cur < target else {
      return
    }
    limit.rlim_cur = target
    _ = setrlimit(RLIMIT_NOFILE, &limit)
  }
}
