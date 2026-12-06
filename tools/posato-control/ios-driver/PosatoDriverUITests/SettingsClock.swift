import XCTest

/// Moves the iPhone's clock through Settings > General > Date & Time, as a person would, for checks that need time
/// to pass (a History day becoming final, a schedule's end). `set` turns Set Automatically off and picks the date in
/// the calendar and the time on the wheels; `network` turns Set Automatically back on. Both report the switch, the
/// picker's text, and the device clock as this runner reads it, so the host can check the result.
///
/// `observed` on the test iPhone (iOS 26.5, 2026-12-06): Date & Time opens in about 10 s from a fresh Settings
/// process; the switch is enabled with Screen Time on and Posato authorized; turning it off shows the time zone and a
/// "Date and Time Picker" whose date button opens a calendar popover and whose time button opens hour and minute
/// wheels.
final class SettingsClock {
  typealias Attach = (XCTAttachment) -> Void

  private static let settingsBundle = "com.apple.Preferences"
  private static let generalId = "com.apple.settings.general"
  private static let rowLabel = "Date & Time"
  private static let switchLabel = "Set Automatically"
  private static let pickerLabel = "Date and Time Picker"
  private static let maxSwipes = 8
  /// A last stop for the calendar walk. The host refuses moves of a week or more from its own clock before any
  /// scenario reaches the driver, for the `clock` command and a scenario `clock` step alike.
  private static let maxMonths = 1
  /// A set clock reads the target minute, or the next one when the minute turned meanwhile.
  private static let setTolerance: TimeInterval = 120
  private static let maxWheelTaps = 30
  private static let maxRowsPerTap = 2
  /// The height of one wheel row in points on the test iPhone (iOS 26.5).
  private static let wheelRowHeight: CGFloat = 32
  private static let settle: TimeInterval = 1
  private static let pollInterval: TimeInterval = 0.5

  private let settings = XCUIApplication(bundleIdentifier: settingsBundle)
  private let attach: Attach
  private let timeout: TimeInterval
  /// The screenshots this clock change attached, for the step's artifacts.
  private(set) var shots: [String] = []

  init(attach: @escaping Attach, timeout: TimeInterval) {
    self.attach = attach
    self.timeout = timeout
  }

  /// `network`, or a local time `YYYY-MM-DDTHH:MM`; returns the JSON report.
  func perform(_ request: String) throws -> String {
    defer { settings.terminate() }
    if request == "network" {
      try openDateAndTime()
      try setAutomatic(true)
      return try report(stage: "network")
    }
    guard let target = Self.parse(request) else {
      throw DriverError(
        .scenarioInvalid, "clock takes network or YYYY-MM-DDTHH:MM, not '\(request)'")
    }
    try openDateAndTime()
    do {
      try setAutomatic(false)
      try pickDate(target)
      try pickTime(target)
      let text = try report(stage: "set")
      let elapsed = Date().timeIntervalSince(Calendar.current.date(from: target) ?? .distantPast)
      guard elapsed >= 0, elapsed < Self.setTolerance else {
        throw DriverError(
          .assertionFailed, "the device clock reads \(text) after setting \(request)")
      }
      return text
    } catch {
      // A failed set must not leave the phone on manual time.
      shot("set-failed")
      try? openDateAndTime()
      try? setAutomatic(true)
      throw error
    }
  }

  // MARK: - Navigation

  private func openDateAndTime() throws {
    settings.terminate()
    settings.activate()
    guard settings.wait(for: .runningForeground, timeout: timeout) else {
      throw DriverError(.waitTimeout, "Settings did not come to the foreground within \(timeout) s")
    }
    let general = settings.buttons[Self.generalId]
    guard general.waitForExistence(timeout: timeout) else {
      throw DriverError(.elementNotFound, "Settings shows no General row")
    }
    general.tap()
    let row = settings.buttons.matching(NSPredicate(format: "label == %@", Self.rowLabel))
      .firstMatch
    var swipes = 0
    while !(row.exists && row.isHittable) {
      guard swipes < Self.maxSwipes else {
        throw DriverError(
          .elementNotFound, "General shows no \(Self.rowLabel) row after \(swipes) swipes")
      }
      settings.swipeUp()
      swipes += 1
    }
    row.tap()
    guard automaticSwitch.waitForExistence(timeout: timeout) else {
      shot("date-time-missing")
      throw DriverError(.elementNotFound, "\(Self.rowLabel) shows no \(Self.switchLabel) switch")
    }
  }

  private var automaticSwitch: XCUIElement {
    settings.switches.matching(NSPredicate(format: "label == %@", Self.switchLabel)).firstMatch
  }

  private var picker: XCUIElement {
    settings.buttons.matching(NSPredicate(format: "label == %@", Self.pickerLabel)).firstMatch
  }

  private func setAutomatic(_ on: Bool) throws {
    let row = automaticSwitch
    guard row.isEnabled else {
      shot("automatic-disabled")
      throw DriverError(
        .preconditionNotMet,
        "\(Self.switchLabel) is disabled; a Screen Time restriction or a device profile may lock the clock"
      )
    }
    let wanted = on ? "1" : "0"
    if (row.value as? String) != wanted {
      row.switches.firstMatch.tap()
    }
    guard poll({ (row.value as? String) == wanted }) else {
      shot("automatic-stuck")
      throw DriverError(
        .waitTimeout, "\(Self.switchLabel) did not turn \(on ? "on" : "off") within \(timeout) s")
    }
    if !on, !picker.waitForExistence(timeout: timeout) {
      shot("picker-missing")
      throw DriverError(
        .elementNotFound, "\(Self.pickerLabel) did not appear after turning \(Self.switchLabel) off"
      )
    }
  }

  // MARK: - Date and time

  private func pickDate(_ target: DateComponents) throws {
    picker.buttons.element(boundBy: 0).tap()
    let next = settings.buttons["DatePicker.NextMonth"]
    let previous = settings.buttons["DatePicker.PreviousMonth"]
    guard next.waitForExistence(timeout: timeout) else {
      shot("calendar-missing")
      throw DriverError(.elementNotFound, "the date button opened no calendar")
    }
    // The calendar opens at the device's current month.
    let now = Calendar.current.dateComponents([.year, .month], from: Date())
    let months =
      ((target.year ?? 0) * 12 + (target.month ?? 0)) - ((now.year ?? 0) * 12 + (now.month ?? 0))
    guard abs(months) <= Self.maxMonths else {
      throw DriverError(.scenarioInvalid, "clock moves at most \(Self.maxMonths) months")
    }
    for _ in 0..<abs(months) {
      (months > 0 ? next : previous).tap()
      Thread.sleep(forTimeInterval: Self.settle / 2)
    }
    // A day's label reads like "Monday, 7 December" or "Today, Sunday, 6 December"; its text is the day alone.
    let day = settings.buttons.matching(NSPredicate(format: "label CONTAINS ','")).containing(
      NSPredicate(
        format: "elementType == %d AND label == %@", XCUIElement.ElementType.staticText.rawValue,
        String(target.day ?? 0))
    ).firstMatch
    guard day.waitForExistence(timeout: timeout) else {
      shot("day-missing")
      throw DriverError(.elementNotFound, "the calendar shows no day \(target.day ?? 0)")
    }
    day.tap()
    Thread.sleep(forTimeInterval: Self.settle)
    dismissPopover()
  }

  private func pickTime(_ target: DateComponents) throws {
    picker.buttons.element(boundBy: 1).tap()
    let wheels = settings.pickerWheels
    guard wheels.firstMatch.waitForExistence(timeout: timeout), wheels.count >= 2 else {
      shot("wheels-missing")
      throw DriverError(
        .elementNotFound, "the time button opened \(wheels.count) picker wheels, not 2")
    }
    try turn(wheels.element(boundBy: 0), to: target.hour ?? 0, unit: "hour", cycle: 24)
    try turn(wheels.element(boundBy: 1), to: target.minute ?? 0, unit: "minute", cycle: 60)
    Thread.sleep(forTimeInterval: Self.settle)
    dismissPopover()
  }

  /// Turns a wheel by tapping the rows above or below its selection, up to two rows at a time, and reads its value
  /// after each tap. `adjust(toPickerWheelValue:)` leaves these wheels where they are (`observed` 2026-12-06). A
  /// value carries words around its number, such as "21 o'clock" or "05 minutes" in English; only the number counts.
  private func turn(_ wheel: XCUIElement, to number: Int, unit: String, cycle: Int) throws {
    for _ in 0..<Self.maxWheelTaps {
      guard let current = Self.number(in: wheel.value as? String) else {
        throw DriverError(.elementNotFound, "the \(unit) wheel shows no number")
      }
      let forward = ((number - current) % cycle + cycle) % cycle
      if forward == 0 { return }
      let rows =
        forward <= cycle / 2
        ? min(forward, Self.maxRowsPerTap) : -min(cycle - forward, Self.maxRowsPerTap)
      let offset = CGFloat(rows) * Self.wheelRowHeight / wheel.frame.height
      wheel.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5 + offset)).tap()
      _ = poll({ Self.number(in: wheel.value as? String) != current })
    }
    shot("wheel-\(unit)")
    throw DriverError(
      .assertionFailed, "the \(unit) wheel reads '\((wheel.value as? String) ?? "")', not \(number)"
    )
  }

  private static func number(in value: String?) -> Int? {
    guard let value, let digits = value.range(of: "[0-9]+", options: .regularExpression) else {
      return nil
    }
    return Int(value[digits])
  }

  /// A tap on the navigation bar, outside the popover, closes it as a person's tap beside it would.
  private func dismissPopover() {
    settings.navigationBars.firstMatch.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5))
      .tap()
    Thread.sleep(forTimeInterval: Self.settle)
  }

  // MARK: - Report

  private func report(stage: String) throws -> String {
    shot(stage)
    let automatic = (automaticSwitch.value as? String) == "1" ? "on" : "off"
    let pickerText = picker.exists ? (picker.value as? String) : nil
    let formatter = ISO8601DateFormatter()
    formatter.timeZone = TimeZone.current
    formatter.formatOptions = [.withInternetDateTime]
    let now = Date()
    let report: [String: String] = [
      "automatic": automatic,
      "picker": pickerText ?? "",
      "deviceTime": formatter.string(from: now),
      "deviceEpochMs": String(Int64((now.timeIntervalSince1970 * 1000).rounded(.down))),
      "timeZone": TimeZone.current.identifier,
    ]
    let data = try JSONSerialization.data(withJSONObject: report, options: [.sortedKeys])
    return String(decoding: data, as: UTF8.self)
  }

  private func shot(_ name: String) {
    let attachment = XCTAttachment(
      data: XCUIScreen.main.screenshot().pngRepresentation, uniformTypeIdentifier: "public.png")
    attachment.name = "clock-\(name).png"
    attachment.lifetime = .keepAlways
    attach(attachment)
    shots.append(attachment.name ?? "")
  }

  /// Waits on the uptime clock: the wall clock jumps while this type moves it.
  private func poll(_ condition: () -> Bool) -> Bool {
    let deadline = ProcessInfo.processInfo.systemUptime + timeout
    while !condition() {
      if ProcessInfo.processInfo.systemUptime >= deadline { return false }
      Thread.sleep(forTimeInterval: Self.pollInterval)
    }
    return true
  }

  private static func parse(_ text: String) -> DateComponents? {
    let formatter = DateFormatter()
    formatter.locale = Locale(identifier: "en_US_POSIX")
    formatter.timeZone = TimeZone.current
    formatter.dateFormat = "yyyy-MM-dd'T'HH:mm"
    guard let date = formatter.date(from: text) else { return nil }
    return Calendar.current.dateComponents([.year, .month, .day, .hour, .minute], from: date)
  }
}
