import Darwin
import Foundation
import PosatoMacOSServiceCore
import Testing

@testable import PosatoMacOSHelper

// TARGETS-015: a budget window reaches the helper as an open segment (pair 1/1), the remaining minutes as an optional
// section after the window section, and the page says what is left (ADR 0004 and ADR 0005 amendments). These tests pin
// what the VM run cannot sample: the bytes the desktop app writes, the frames the helper must refuse, the instant an
// open segment closes, and every path form the listener must refuse. Instants and helpers are WebsiteWindowTests'.

private let budgeted = "example.com"

/// Open from now until 10:40 (a budget window), then blocked.
private let openUntil1040 = DomainWindowPlanWire(
  domain: budgeted, segments: [segment(until: at(10, 40), 1, 1)])

private func budgetPolicy(
  plans: [DomainWindowPlanWire] = [openUntil1040],
  remaining: [RemainingMinutesWire] = [],
  held: Set<String> = ["example.com", "example.org"]
) -> HostWindowPolicy {
  HostWindowPolicy(
    held: held, plans: plans, endEpochMilliseconds: millis(at(11, 0)), calendar: { utc },
    remaining: remaining)
}

// MARK: - Open segments

@Test func givenAnOpenSegmentWhenInsideItThenTheWebsiteIsOpenUntilItsEnd() {
  let windows = budgetPolicy()

  #expect(windows.blockedNow(at: at(10, 25, 30)) == ["example.org"])
  #expect(windows.blockedNow(at: at(10, 39, 59.999)) == ["example.org"])
  #expect(windows.blockedNow(at: at(10, 40)) == ["example.com", "example.org"])
  #expect(windows.nextBoundary(after: at(10, 25, 30)) == at(10, 40))
}

@Test func givenAnOpenSegmentBetweenBlockedOnesWhenTheClockPassesThenItOpensAndClosesOnTime() {
  let segments = [
    segment(until: at(10, 30), 0, 0), segment(until: at(10, 35), 1, 1),
    segment(until: at(10, 50), 0, 0), segment(until: at(10, 55), 1, 1),
  ]
  let windows = budgetPolicy(plans: [DomainWindowPlanWire(domain: budgeted, segments: segments)])

  #expect(windows.blockedNow(at: at(10, 29, 59.999)).contains(budgeted))
  #expect(!windows.blockedNow(at: at(10, 30)).contains(budgeted))
  #expect(windows.blockedNow(at: at(10, 35)).contains(budgeted))
  #expect(!windows.blockedNow(at: at(10, 50)).contains(budgeted))
  #expect(windows.blockedNow(at: at(10, 55)).contains(budgeted))
  #expect(windows.nextBoundary(after: at(10, 31)) == at(10, 35))
  #expect(windows.nextOpening(host: "www.example.com", after: at(10, 36)) == at(10, 50))
}

@Test func givenAPairOutsideTheFixedChoicesWhenOnlyOneSideIsOneThenThePlanIsIgnored() {
  for (period, length): (UInt8, UInt8) in [(1, 5), (30, 1), (1, 0), (0, 1), (2, 2)] {
    let windows = budgetPolicy(plans: [
      DomainWindowPlanWire(domain: budgeted, segments: [segment(until: at(10, 40), period, length)])
    ])
    #expect(windows.blockedNow(at: at(10, 30)) == ["example.com", "example.org"])
  }
}

/// 22 part segments and 8 open intervals, each cut on both sides, give at most 38 segments; one more is invalid.
@Test func givenThirtyEightSegmentsWhenValidatedThenThePlanHoldsAndOneMoreIsIgnored() {
  func alternating(_ count: Int) -> [WindowSegmentWire] {
    (1...count).map { index in
      segment(
        until: at(10, 0).addingTimeInterval(TimeInterval(index * 60)),
        index.isMultiple(of: 2) ? 1 : 0,
        index.isMultiple(of: 2) ? 1 : 0)
    }
  }
  let atCap = budgetPolicy(plans: [
    DomainWindowPlanWire(domain: budgeted, segments: alternating(38))
  ])
  let overCap = budgetPolicy(plans: [
    DomainWindowPlanWire(domain: budgeted, segments: alternating(39))
  ])

  #expect(!atCap.blockedNow(at: at(10, 1, 30)).contains(budgeted))
  #expect(overCap.blockedNow(at: at(10, 1, 30)).contains(budgeted))
}

@Test func givenAnOpenTunnelWhenItsBudgetWindowEndsThenTheHelperEndsIt() async throws {
  let origin = try await LocalHTTPOrigin()
  defer { origin.stop() }
  let clock = BudgetClock(at(10, 35))
  let proxy = BoundedHTTPProxy(
    selectedHosts: ["example.com", "example.org"],
    sessionEndEpochMilliseconds: millis(at(11, 0)),
    resolveUpstream: { _, _ in ("127.0.0.1", origin.port) },
    windows: budgetPolicy(),
    clock: { clock.now }
  )
  let port = try await runBlockingTestOperation { try proxy.start() }
  defer { proxy.stop() }
  let descriptor = try await connectedLoopbackSocket(port: port)
  defer { Darwin.close(descriptor) }
  try await send(
    "CONNECT www.example.com:443 HTTP/1.1\r\nHost: www.example.com:443\r\n\r\n", to: descriptor)
  let established = try await receiveLine(from: descriptor)
  _ = try await receiveLine(from: descriptor)

  clock.set(at(10, 40))
  proxy.evaluateWindows()
  let started = Date()
  let rest = try await receiveToEnd(from: descriptor)

  #expect(established == "HTTP/1.1 200 Connection Established\r\n")
  #expect(rest.isEmpty)
  #expect(Date().timeIntervalSince(started) < 2)
}

// MARK: - Remaining minutes for the page

@Test func givenRemainingMinutesWhenAHostIsCoveredThenThePageUsesTheSmallestValidValue() {
  let windows = budgetPolicy(
    plans: [],
    remaining: [
      RemainingMinutesWire(domain: "example.com", minutes: 25),
      RemainingMinutesWire(domain: "news.example.com", minutes: 10),
      RemainingMinutesWire(domain: "example.org", minutes: 121),
    ],
    held: ["example.com", "news.example.com", "example.org", "example.net"]
  )

  #expect(windows.pageMinutes(host: "www.example.com") == 25)
  #expect(windows.pageMinutes(host: "a.news.example.com") == 10)
  // Out of range drops the entry; a website without an entry keeps the earlier page.
  #expect(windows.pageMinutes(host: "example.org") == nil)
  #expect(windows.pageMinutes(host: "example.net") == nil)
  #expect(windows.blockedNow(at: at(10, 30)).count == 4)
}

@Test func givenACoveringEntryWithoutMinutesWhenAskedThenThePageSaysNothingAboutTheLimit() {
  let windows = budgetPolicy(
    plans: [],
    remaining: [RemainingMinutesWire(domain: "news.example.com", minutes: 0)],
    held: ["example.com", "news.example.com"]
  )

  #expect(windows.pageMinutes(host: "news.example.com") == nil)
  #expect(windows.pageMinutes(host: "example.com") == nil)
}

// MARK: - Wire

@Test func givenRemainingMinutesWhenEncodedThenTheBytesMatchTheDesktopVector() throws {
  let unruled = WindowSegmentWire(untilEpochMilliseconds: 1_793_527_800_000, period: 0, length: 0)
  let ruled = WindowSegmentWire(untilEpochMilliseconds: 1_793_530_800_000, period: 30, length: 5)
  let payload = try BrowserDomainConfigurePayload(
    domains: ["example.com", "example.org"],
    sessionEndEpochMilliseconds: 1_793_530_800_000,
    windows: [DomainWindowPlanWire(domain: "example.com", segments: [unruled, ruled])],
    remainingMinutes: [RemainingMinutesWire(domain: "example.com", minutes: 25)]
  )
  let encoded = try payload.encode()

  // The same bytes the desktop app's encoder writes (BrowserDomainConfigureProtocolTest).
  #expect(encoded.map { String(format: "%02x", $0) }.joined() == remainingPayloadVector)
  #expect(try BrowserDomainConfigurePayload.decode(encoded) == payload)
}

@Test func givenOnlyRemainingMinutesWhenDecodedThenThereAreNoPlans() throws {
  let decoded = try BrowserDomainConfigurePayload.decode(hexData(minutesOnlyVector))

  #expect(decoded.windows.isEmpty)
  #expect(decoded.remainingMinutes == [RemainingMinutesWire(domain: "example.com", minutes: 0)])
}

@Test func givenAMalformedRemainingSectionWhenDecodedThenTheFrameIsRejected() throws {
  let head = "0001" + "0b6578616d706c652e636f6d" + "00"
  let entry = "0b6578616d706c652e636f6d" + "05"
  let malformed = [
    // A marker other than 2, or the window marker after the remaining section.
    head + "03" + "0001" + entry,
    head + "02" + "0001" + entry + "01" + "0001" + "0b6578616d706c652e636f6d" + "00",
    // No entry, or more entries than held websites.
    head + "02" + "0000",
    head + "02" + "0002" + entry + entry,
    // A website the request does not hold.
    head + "02" + "0001" + "0b6578616d706c652e6f7267" + "05",
    // Truncated, and a trailing byte.
    head + "02" + "0001" + "0b6578616d706c652e636f6d",
    head + "02" + "0001" + entry + "00",
  ]
  for vector in malformed {
    #expect(throws: WireProtocolFailure.invalidFrame) {
      try BrowserDomainConfigurePayload.decode(hexData(vector))
    }
  }
  let duplicate =
    try BrowserDomainConfigurePayload(
      domains: ["example.com", "example.org"], sessionEndEpochMilliseconds: nil
    ).encode().map { String(format: "%02x", $0) }.joined() + "02" + "0002" + entry + entry
  #expect(throws: WireProtocolFailure.invalidFrame) {
    try BrowserDomainConfigurePayload.decode(hexData(duplicate))
  }
}

@Test func givenAParentWithoutTheBudgetBitWhenCheckedThenItIsNotPaired() {
  let replaceOnly: UInt64 =
    WireLimits.requiredCapabilities | WireLimits.applicationSelectionCapability
    | WireLimits.browserDomainConfigureCapability | WireLimits.applicationEnforcementCapability
    | WireLimits.browserDomainReplaceCapability

  #expect(WireLimits.budgetWindowCapability == 32)
  #expect(
    !WireCapabilities.supports(replaceOnly, required: WireLimits.requiredParentHelperCapabilities))
  #expect(
    WireCapabilities.supports(
      WireLimits.requiredParentHelperCapabilities, required: WireLimits.budgetWindowCapability))
}

// MARK: - The page forms

@Test func givenTheDailyLimitPathsWhenRequestedThenOnlyTheFixedFormsServeThePage() async throws {
  let proxy = BoundedHTTPProxy(
    selectedHosts: ["example.com"], pageLocale: Locale(identifier: "en_GB"))
  let port = try await runBlockingTestOperation { try proxy.start() }
  defer { proxy.stop() }
  func get(_ path: String) async throws -> String {
    try await sendLoopbackRequest(
      port: port,
      request: "GET \(path) HTTP/1.1\r\nHost: 127.0.0.1:\(port)\r\nConnection: close\r\n\r\n")
  }

  let left = try await get("/blocked/left/25")
  #expect(left.hasPrefix("HTTP/1.1 200 OK\r\n"))
  #expect(left.contains("Cache-Control: no-store"))
  #expect(left.contains("25 min of this site left today"))
  #expect(left.contains("Open Posato to open it for a few minutes."))
  #expect(left.contains(PauseCopy.pageMarker))
  #expect(try await get("/blocked/left/1").contains("1 min of this site left today"))
  #expect(try await get("/blocked/left/120").contains("120 min of this site left today"))
  let used = try await get("/blocked/used")
  #expect(used.contains("The limit for this site is used up today"))
  #expect(used.contains("It renews at midnight. Return to Posato to change this session."))
  for rejected in [
    "/blocked/left/0", "/blocked/left/00", "/blocked/left/05", "/blocked/left/121",
    "/blocked/left/1000", "/blocked/left/", "/blocked/left", "/blocked/left/+5", "/blocked/left/-5",
    "/blocked/left/5a", "/blocked/left/5/", "/blocked/left/5?x=1", "/blocked/left/5#x",
    "/blocked/left/%35", "/blocked/left/\u{0665}", "/blocked/used/", "/blocked/used?x=1",
    "/blocked/Used", "/blocked/usedx",
  ] {
    #expect(try await get(rejected).isEmpty)
  }
}

@Test func givenABlockedBudgetedHostInCleartextThenThePageSaysWhatIsLeft() async throws {
  let clock = BudgetClock(at(10, 45))
  let proxy = BoundedHTTPProxy(
    selectedHosts: ["example.com", "example.org"],
    sessionEndEpochMilliseconds: millis(at(11, 0)),
    windows: budgetPolicy(
      remaining: [
        RemainingMinutesWire(domain: "example.com", minutes: 7),
        RemainingMinutesWire(domain: "example.org", minutes: 0),
      ]),
    clock: { clock.now },
    pageLocale: Locale(identifier: "en_GB")
  )
  let port = try await runBlockingTestOperation { try proxy.start() }
  defer { proxy.stop() }
  func get(_ host: String) async throws -> String {
    try await sendLoopbackRequest(
      port: port,
      request:
        "GET http://\(host)/private-canary HTTP/1.1\r\nHost: \(host)\r\nConnection: close\r\n\r\n")
  }

  let left = try await get("www.example.com")
  let used = try await get("example.org")

  #expect(left.contains("7 min of this site left today"))
  #expect(used.contains("The limit for this site is used up today"))
  for page in [left, used] {
    #expect(!page.contains("example."))
    #expect(!page.contains("private-canary"))
  }
}

@Test func givenABlockedBudgetedTabWhenPresentedThenTheAdapterWritesTheFixedForm() {
  for (minutes, path) in [(25, "/blocked/left/25"), (0, "/blocked/used")] {
    let runner = StubAppleEventRunner(readResult: "1\t2\thttps://www.example.com/secret")
    var adapter = BrowserPresentationAdapter(
      runner: runner, now: { 10 }, frontmostBrowser: { .chrome })
    runner.writeResult = "http://127.0.0.1:4443\(path)"

    let status = adapter.presentBlockedPage(
      port: 4_443,
      selectedHosts: ["example.com"],
      opensAt: { _ in (hour: 10, minute: 30) },
      minutesLeft: { host in host == "www.example.com" ? minutes : nil }
    )

    #expect(status == .presented)
    #expect(runner.wroteURL?.contains("to \"http://127.0.0.1:4443\(path)\"") == true)
  }
}

@Test func givenRenderedDailyLimitPagesWhenInspectedThenTheyHoldNoActiveContent() throws {
  for minutes in [0, 1, 120] {
    let html = try #require(String(data: BlockedPage.budgetHTML(minutes: minutes), encoding: .utf8))
    for fragment in ["<script", "<form", "<button", "<a ", "href=", "src=", "http:", "https:"] {
      #expect(!html.lowercased().contains(fragment))
    }
  }
}

// MARK: - Support

private final class BudgetClock: @unchecked Sendable {
  private let lock = NSLock()
  private var value: Date

  init(_ value: Date) {
    self.value = value
  }

  var now: Date {
    lock.withLock { value }
  }

  func set(_ date: Date) {
    lock.withLock { value = date }
  }
}

private func hexData(_ hex: String) -> Data {
  var data = Data()
  var index = hex.startIndex
  while index < hex.endIndex {
    let next = hex.index(index, offsetBy: 2)
    data.append(UInt8(hex[index..<next], radix: 16)!)
    index = next
  }
  return data
}

/// The window vector of WebsiteWindowTests, then 25 minutes left for `example.com`.
let remainingPayloadVector =
  windowPayloadVector + "02" + "0001" + "0b6578616d706c652e636f6d" + "19"

/// `example.com` with no end and no plan, used up.
private let minutesOnlyVector =
  "0001" + "0b6578616d706c652e636f6d" + "00" + "02" + "0001" + "0b6578616d706c652e636f6d" + "00"
