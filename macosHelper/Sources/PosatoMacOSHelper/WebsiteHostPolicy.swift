import Foundation

/// Which names a listed website covers (ADR 0005, TARGETS-006 and TARGETS-014 amendments): a listed host and its
/// `www` name are one website, which also covers every name below it. Labels compare whole, so a suffix sibling such
/// as `badexample.com` never matches `example.com`, and an IP literal never matches.
enum WebsiteHostPolicy {
  static func matches(host: String, selectedHosts: Set<String>) -> Bool {
    guard !isIPLiteral(host) else {
      return false
    }
    let normalized = normalizedHost(host)
    guard !normalized.isEmpty else {
      return false
    }
    return selectedHosts.contains { covers(listed: $0, normalizedHost: normalized) }
  }

  /// Whether the listed entry covers an already normalized host.
  static func covers(listed: String, normalizedHost host: String) -> Bool {
    let base = website(normalizedHost(listed))
    return host == base || host.hasSuffix(".\(base)")
  }

  /// The listed host without its leading `www` label when at least two labels remain, else the host itself.
  private static func website(_ host: String) -> String {
    let labels = host.split(separator: ".", omittingEmptySubsequences: false)
    guard labels.first == "www", labels.count >= 3 else {
      return host
    }
    return labels.dropFirst().joined(separator: ".")
  }

  static func normalizedHost(_ host: String) -> String {
    let lowered = host.lowercased()
    if lowered.hasSuffix("."), !lowered.hasSuffix("..") {
      return String(lowered.dropLast())
    }
    return lowered
  }

  static func isIPLiteral(_ host: String) -> Bool {
    let normalized = normalizedHost(host)
    if normalized.contains(":") {
      return true
    }
    let labels = normalized.split(separator: ".", omittingEmptySubsequences: false)
    return labels.count == 4
      && labels.allSatisfy { label in
        label.count > 0 && label.count <= 3 && label.allSatisfy(\.isNumber)
      }
  }
}
