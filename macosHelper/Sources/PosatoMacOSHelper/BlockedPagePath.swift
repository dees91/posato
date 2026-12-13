import Foundation

/// The two fixed, host-free forms of the daily limit page (ADR 0005 TARGETS-015 amendment): `/blocked/left/N` with
/// N from 1 to 120 in one to three ASCII digits and no leading zero, and `/blocked/used`. Anything else under
/// `/blocked/` stays rejected.
enum BlockedPagePath {
  static let leftPrefix = "/blocked/left/"
  static let used = "/blocked/used"
  static let maximumMinutes = 120

  /// The path for `minutes` left, or the used-up path for 0; the minutes come from the helper's own policy.
  static func budget(minutes: Int) -> String {
    minutes > 0 ? leftPrefix + String(min(minutes, maximumMinutes)) : used
  }

  /// The minutes a request path names, 0 for used up, or nil for any other form.
  static func budgetMinutes(path: String) -> Int? {
    if path == used {
      return 0
    }
    guard path.hasPrefix(leftPrefix) else {
      return nil
    }
    let digits = Array(path.utf8.dropFirst(leftPrefix.utf8.count))
    guard (1...3).contains(digits.count), digits.allSatisfy({ $0 >= 0x30 && $0 <= 0x39 }),
      digits[0] != 0x30
    else {
      return nil
    }
    let value = digits.reduce(0) { $0 * 10 + Int($1) - 0x30 }
    return value <= maximumMinutes ? value : nil
  }
}

/// Which page a blocked cleartext request receives, chosen as the adapter chooses: a daily limit's minutes first,
/// then the window's opening time, else the plain page.
struct BlockedPageChoice {
  let opening: (String) -> (hour: Int, minute: Int)?
  let minutesLeft: (String) -> Int?

  func blockedRoute(host: String) -> BoundedProxyRoute {
    if let minutes = minutesLeft(host) {
      return .blockedHTTPBudget(minutes: minutes)
    }
    if let time = opening(host) {
      return .blockedHTTPOpens(hour: time.hour, minute: time.minute)
    }
    return .blockedHTTP
  }
}
