import XCTest

/// Executes scenario steps one at a time against the application under test.
///
/// Step failures never fail the XCTest; they are reported through the
/// returned `ScenarioResult`. XCUITest interaction issues raised while a step
/// runs must be forwarded to `recordIssue(_:)` so that they become step
/// failures instead of test failures.
final class ScenarioExecutor {
  typealias Attach = (XCTAttachment) -> Void

  private static let focusTimeout: TimeInterval = 2
  private static let pollInterval: TimeInterval = 0.25
  private static let settleInterval: TimeInterval = 0.5
  private static let scrollAttempts = 80
  private static let uncoverAttempts = 3
  private static let revealAttempts = 8
  private static let keyboardSettle: TimeInterval = 0.3
  private static let extraDeletes = 3
  private static let clearRounds = 3
  private static let stillRounds = 10
  private static let stillInterval: TimeInterval = 0.1
  private static let foregroundTimeout: TimeInterval = 2
  private static let rowWeight: CGFloat = 3
  private static let scrollSettle: TimeInterval = 0.5
  private static let edgeInset: CGFloat = 2
  /// Where a screen swipe may start, as fractions of the window height, in order of preference.
  private static let swipeStarts: [CGFloat] = [0.5, 0.4, 0.8, 0.3, 0.6]
  private static let swipeDistance: CGFloat = 0.3
  private static let minDragViewportHeight: CGFloat = 80
  private static let screenSwipeCoverage: CGFloat = 0.9
  private static let orientations: [String: UIDeviceOrientation] = [
    "portrait": .portrait,
    "portraitUpsideDown": .portraitUpsideDown,
    "landscapeLeft": .landscapeLeft,
    "landscapeRight": .landscapeRight,
  ]
  private static let appearances: [String: XCUIDevice.Appearance] = [
    "light": .light,
    "dark": .dark,
  ]
  private static let appearanceSettle: TimeInterval = 1

  private static let keypadDismissTimeout: TimeInterval = 10
  private static let keyTimeout: TimeInterval = 3
  private static let keyInterval: TimeInterval = 0.2
  private static let keypadSettle: TimeInterval = 0.3

  private static let springboardScope = "springboard"
  private static let secretPrefix = "POSATO_SECRET_"
  private static let noBreakSpace = "\u{00A0}"

  private let scenario: Scenario
  private let app: XCUIApplication
  private let springboard = XCUIApplication(bundleIdentifier: "com.apple.springboard")
  private let attach: Attach
  private var recordedIssues: [String] = []
  /// What a `probeURL` step saw, and when its load started on the device clock.
  private var stepObserved: String?
  private var stepObservedAt: Int64?
  private var stepProbeRetries: Int?

  init(scenario: Scenario, bundleIdentifier: String, attach: @escaping Attach) {
    self.scenario = scenario
    self.app = XCUIApplication(bundleIdentifier: bundleIdentifier)
    self.attach = attach
  }

  func recordIssue(_ issue: XCTIssue) {
    recordedIssues.append(issue.compactDescription)
  }

  /// XCTest can report that the application's accessibility server did not answer while a tap's
  /// effect, such as a dialog raising the keyboard, is still coming up, although the tap landed
  /// (`observed` 2026-10-07: the New set dialog was open in the failure screenshot). Only a tap
  /// ignores it, and only while the application stays in front; a later step must assert what
  /// the tap should have done.
  private static func isTransientAfterTap(_ issue: String, action: String) -> Bool {
    action == "tap" && issue.contains("Failed to get matching snapshots")
      && issue.contains("kAXErrorServerNotFound")
  }

  func run() -> ScenarioResult {
    if !scenario.launch.skip, let error = launch() {
      return ScenarioResult(ok: false, steps: [], error: error)
    }
    var results: [StepResult] = []
    var firstFailure: DriverError?
    for (index, step) in scenario.steps.enumerated() {
      let result = execute(step, index: index)
      results.append(result)
      guard !result.ok else { continue }
      if firstFailure == nil, let error = result.error {
        let label = result.name.map { " (\($0))" } ?? ""
        firstFailure = DriverError(
          DriverErrorCode(rawValue: error.code) ?? .stepFailed,
          "step \(index)\(label) \(step.action): \(error.message)"
        )
      }
      if !scenario.continueOnFailure {
        break
      }
    }
    return ScenarioResult(ok: firstFailure == nil, steps: results, error: firstFailure)
  }

  // MARK: - Launch

  private func launch() -> DriverError? {
    recordedIssues = []
    let configuration = scenario.launch
    let running = app.state == .runningForeground || app.state == .runningBackground
    let relaunch = !running || configuration.terminateExisting || configuration.fresh
    if running, relaunch {
      app.terminate()
    }
    app.launchArguments = configuration.arguments
    app.launchEnvironment = configuration.environment
    if relaunch {
      app.launch()
    } else {
      app.activate()
    }
    if let issue = recordedIssues.first {
      return DriverError(.stepFailed, "launch failed: \(issue)")
    }
    guard app.state == .runningForeground else {
      return DriverError(.stepFailed, "launch failed: application state \(app.state.rawValue)")
    }
    return nil
  }

  // MARK: - Step dispatch

  private func execute(_ step: Step, index: Int) -> StepResult {
    let start = Date()
    recordedIssues = []
    stepObserved = nil
    stepObservedAt = nil
    stepProbeRetries = nil
    var artifacts: [String] = []
    var failure: DriverError?
    do {
      try perform(step, index: index, artifacts: &artifacts)
      let lasting = recordedIssues.first { !Self.isTransientAfterTap($0, action: step.action) }
      if let issue = lasting {
        throw DriverError(.stepFailed, issue)
      }
      if let issue = recordedIssues.first {
        // A crash or a jump to another app leaves no accessibility server either, so only an
        // application still in front counts the tap.
        guard app.wait(for: .runningForeground, timeout: Self.foregroundTimeout) else {
          throw DriverError(.stepFailed, issue)
        }
        NSLog("posato-driver: step %d tap kept despite a transient issue: %@", index, issue)
      }
    } catch let error as DriverError {
      failure = error
    } catch {
      failure = DriverError(.stepFailed, String(describing: error))
    }
    if let error = failure, step.optional == true,
      [DriverErrorCode.elementNotFound, .waitTimeout].map(\.rawValue).contains(error.code)
    {
      failure = nil
    }
    if failure != nil {
      captureFailure(index: index, artifacts: &artifacts)
    }
    let durationMs = Int((Date().timeIntervalSince(start) * 1000).rounded())
    return StepResult(
      index: index,
      name: step.name,
      action: step.action,
      ok: failure == nil,
      durationMs: durationMs,
      artifacts: artifacts,
      error: failure,
      startedAtEpochMs: Self.epochMs(start),
      observed: stepObserved,
      observedAtEpochMs: stepObservedAt,
      probeRetries: stepProbeRetries
    )
  }

  private static func epochMs(_ date: Date) -> Int64 {
    Int64((date.timeIntervalSince1970 * 1000).rounded(.down))
  }

  private func perform(_ step: Step, index: Int, artifacts: inout [String]) throws {
    let timeout = step.timeoutSeconds ?? scenario.defaults.timeoutSeconds
    switch step.action {
    case "waitFor":
      try waitFor(step, timeout: timeout)
    case "precondition":
      try precondition(step, timeout: timeout)
    case "tap":
      try tap(try existingElement(step.query, timeout: timeout, action: step.action))
    case "type":
      try type(step, timeout: timeout)
    case "press":
      try press(step)
    case "assert":
      try assert(step)
    case "screenshot":
      artifacts.append(attachScreenshot(named: "screenshot-\(index)-\(step.name ?? "screenshot")"))
    case "snapshot":
      let root = try step.query.map {
        try existingElement($0, timeout: timeout, action: step.action)
      }
      let name = "snapshot-\(index)-\(step.name ?? "snapshot")"
      artifacts.append(try attachSnapshot(named: name, root: root ?? app, maxDepth: step.maxDepth))
    case "sleep":
      guard let seconds = step.seconds else {
        throw DriverError(.scenarioInvalid, "sleep requires seconds")
      }
      Thread.sleep(forTimeInterval: seconds)
    case "sleepUntil":
      try sleepUntil(step)
    case "probeURL":
      try probeURL(step, timeout: timeout)
    case "scrollTo":
      try scrollTo(step, timeout: timeout)
    case "orient":
      try orient(step, timeout: timeout)
    case "appearance":
      artifacts.append(try appearance(step, index: index, timeout: timeout))
    case "launchApp":
      try launchApp(step, timeout: timeout)
    case "openURL":
      try openURL(step)
    case "pressKeys":
      try pressKeys(step, timeout: timeout)
    case "swipeBack":
      swipeBack()
    case "swipeLeft":
      try element(for: step.query, action: "swipeLeft").swipeLeft()
      Thread.sleep(forTimeInterval: Self.scrollSettle)
    case "swipeDown":
      // A drag from the element to the foot of the screen: XCUITest's own swipeDown spans only the element, which on a
      // sheet's title or grabber is too short for UIKit to pull the sheet down.
      let target = try element(for: step.query, action: "swipeDown")
      let start = target.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5))
      let end = app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.98))
      start.press(forDuration: 0.05, thenDragTo: end)
      Thread.sleep(forTimeInterval: Self.scrollSettle)
    case "adjustWheels":
      try adjustWheels(step, timeout: timeout)
    case "terminate":
      app.terminate()
    case "terminateApp":
      try terminateApp(step, timeout: timeout)
    case "clock":
      guard let request = step.text else {
        throw DriverError(.scenarioInvalid, "clock requires text: network or YYYY-MM-DDTHH:MM")
      }
      let clock = SettingsClock(attach: attach, timeout: timeout)
      defer { artifacts.append(contentsOf: clock.shots) }
      stepObserved = try clock.perform(request)
    case "relaunch":
      if let error = launch() {
        throw error
      }
    default:
      throw DriverError(.unsupportedStep, "unknown action '\(step.action)'")
    }
  }

  // MARK: - Actions

  /// Turns the wheels of a system picker to `values`, first wheel first: the wheels inside the element `query`
  /// matches, or the first picker on screen, such as the popover a compact time picker opens.
  private func adjustWheels(_ step: Step, timeout: TimeInterval) throws {
    guard let values = step.values, !values.isEmpty else {
      throw DriverError(.scenarioInvalid, "adjustWheels requires values")
    }
    let scope: XCUIElement =
      try step.query.map { try existingElement($0, timeout: timeout, action: step.action) } ?? app
    let wheels = scope.pickerWheels
    guard wheels.firstMatch.waitForExistence(timeout: timeout), wheels.count >= values.count else {
      throw DriverError(
        .elementNotFound, "found \(wheels.count) picker wheels for \(values.count) values")
    }
    for (position, value) in values.enumerated() {
      wheels.element(boundBy: position).adjust(toPickerWheelValue: value)
    }
    Thread.sleep(forTimeInterval: Self.scrollSettle)
  }

  /// Brings another application forward without terminating it, for example to observe a Screen Time shield.
  private func launchApp(_ step: Step, timeout: TimeInterval) throws {
    guard let bundleId = step.bundleId else {
      throw DriverError(.scenarioInvalid, "launchApp requires bundleId")
    }
    let other = XCUIApplication(bundleIdentifier: bundleId)
    other.activate()
    guard other.wait(for: .runningForeground, timeout: timeout) else {
      throw DriverError(
        .waitTimeout, "\(bundleId) did not come to the foreground within \(timeout) s")
    }
  }

  /// Ends another application, for example Safari, so that the next `openURL` starts a fresh process: after a
  /// pause that blocked websites ends, the first page an already running Safari opens can hang (`IOS-007`).
  private func terminateApp(_ step: Step, timeout: TimeInterval) throws {
    guard let bundleId = step.bundleId else {
      throw DriverError(.scenarioInvalid, "terminateApp requires bundleId")
    }
    let other = XCUIApplication(bundleIdentifier: bundleId)
    guard other.state != .notRunning else { return }
    other.terminate()
    guard other.wait(for: .notRunning, timeout: timeout) else {
      throw DriverError(.waitTimeout, "\(bundleId) was still running after \(timeout) s")
    }
  }

  /// Waits until the device clock reaches `atEpochMs`, so probes land at fixed instants around a boundary; an
  /// instant already passed returns at once, and the step's start time shows how late it ran.
  private func sleepUntil(_ step: Step) throws {
    guard let target = step.atEpochMs else {
      throw DriverError(.scenarioInvalid, "sleepUntil requires atEpochMs")
    }
    let remaining = Double(target) / 1000 - Date().timeIntervalSince1970
    if remaining > 0 {
      Thread.sleep(forTimeInterval: remaining)
    }
  }

  /// One fresh load of `url` in a new Safari process with a cache-busting query, reported as `observed`: `blocked`
  /// when Safari shows its restricted page, `open` when `text` appears, `none` when neither does before the timeout.
  /// A load that shows nothing is retried at once with a fresh load, up to `retries` times; `probeRetries` counts
  /// them. The reported load's start on the device clock is `observedAtEpochMs`. The observation never fails the step.
  private func probeURL(_ step: Step, timeout: TimeInterval) throws {
    guard let text = step.url, let expected = step.text,
      let components = URLComponents(string: text)
    else {
      throw DriverError(
        .scenarioInvalid, "probeURL requires a valid url and the text an open page shows")
    }
    let attempts = 1 + max(0, step.retries ?? 0)
    for attempt in 0..<attempts {
      let seen = try loadOnce(components, expected: expected, timeout: timeout)
      stepObserved = seen
      stepProbeRetries = attempt
      if seen != "none" {
        return
      }
    }
  }

  private func loadOnce(
    _ base: URLComponents, expected: String, timeout: TimeInterval
  ) throws -> String {
    var components = base
    let safari = XCUIApplication(bundleIdentifier: Self.safariBundle)
    if safari.state != .notRunning {
      safari.terminate()
      _ = safari.wait(for: .notRunning, timeout: timeout)
    }
    let started = Date()
    components.queryItems =
      (components.queryItems ?? []) + [
        URLQueryItem(name: "probe", value: String(Self.epochMs(started)))
      ]
    guard let url = components.url else {
      throw DriverError(.scenarioInvalid, "probeURL could not add its query")
    }
    stepObservedAt = Self.epochMs(started)
    XCUIDevice.shared.system.open(url)
    let blocked = safari.descendants(matching: .any).matching(
      NSPredicate(format: "label == %@", Self.restrictedTitle)
    ).firstMatch
    let open = safari.descendants(matching: .any).matching(
      NSPredicate(format: "label == %@", expected)
    ).firstMatch
    var seen = "none"
    _ = poll(timeout: timeout) {
      if blocked.exists {
        seen = "blocked"
        return true
      }
      if open.exists {
        seen = "open"
        return true
      }
      return false
    }
    return seen
  }

  private static let safariBundle = "com.apple.mobilesafari"
  /// The title of Safari's page for a website Screen Time restricts.
  private static let restrictedTitle = "Website Not Allowed"

  private func openURL(_ step: Step) throws {
    guard let text = step.url, let url = URL(string: text) else {
      throw DriverError(.scenarioInvalid, "openURL requires a valid url")
    }
    XCUIDevice.shared.system.open(url)
  }

  /// Types a secret on the system keypad one key at a time. Errors never name a key, so they
  /// cannot leak the secret.
  ///
  /// The keys are tapped through the accessibility tree when the keypad exposes them, and
  /// otherwise at the positions `PasscodeKeypad` measures in a screenshot. Only a keypad that never
  /// appears is a missing element, which an optional step accepts; a keypad that appears and is
  /// not typed, or that stays on screen afterwards, fails the step.
  private func pressKeys(_ step: Step, timeout: TimeInterval) throws {
    guard let name = step.secret,
      let value = ProcessInfo.processInfo.environment[Self.secretPrefix + name.uppercased()],
      let leading = value.first
    else {
      throw DriverError(.scenarioInvalid, "pressKeys requires a secret the host provided")
    }
    let first = springboard.keys[String(leading)]
    var keypad: PasscodeKeypad?
    let appeared = poll(timeout: timeout) {
      if first.exists { return true }
      keypad = PasscodeKeypad.locate()
      return keypad != nil
    }
    guard appeared else {
      throw DriverError(.elementNotFound, "no passcode keypad appeared within \(timeout) s")
    }
    if let keypad {
      try pressByPosition(value, on: try settled(keypad, timeout: timeout))
    } else {
      try pressByAccessibility(value)
    }
    let dismissed = poll(timeout: Self.keypadDismissTimeout) {
      !first.exists && PasscodeKeypad.locate() == nil
    }
    guard dismissed else {
      throw DriverError(
        .stepFailed,
        "the passcode keypad was still on screen \(Self.keypadDismissTimeout) s after typing"
      )
    }
  }

  /// The keypad once two measurements a moment apart agree, so no tap lands on a keypad that is
  /// still sliding in: a tap on the wrong key is a failed passcode attempt.
  private func settled(_ keypad: PasscodeKeypad, timeout: TimeInterval) throws -> PasscodeKeypad {
    var previous = keypad
    var current: PasscodeKeypad?
    let still = poll(timeout: timeout) {
      Thread.sleep(forTimeInterval: Self.keypadSettle)
      current = PasscodeKeypad.locate()
      guard let current else { return false }
      defer { previous = current }
      return current.matches(previous)
    }
    guard still, let current else {
      throw DriverError(.stepFailed, "the passcode keypad did not hold still within \(timeout) s")
    }
    return current
  }

  private func pressByAccessibility(_ value: String) throws {
    NSLog("posato-driver: the passcode keypad is accessible; tapping its keys")
    for (position, character) in value.enumerated() {
      let key = springboard.keys[String(character)]
      guard key.waitForExistence(timeout: Self.keyTimeout) else {
        throw DriverError(
          .stepFailed, "the system keypad has no key for position \(position + 1)")
      }
      key.tap()
    }
  }

  /// Taps each key at its measured centre. The keypad's process does not answer accessibility
  /// queries then, so the taps go through SpringBoard's coordinate space, which is the screen's.
  private func pressByPosition(_ value: String, on keypad: PasscodeKeypad) throws {
    NSLog("posato-driver: the passcode keypad is not accessible; tapping measured key positions")
    let origin = springboard.coordinate(withNormalizedOffset: .zero)
    for (position, character) in value.enumerated() {
      guard let centre = keypad.centres[character] else {
        throw DriverError(
          .stepFailed, "the secret has no keypad key at position \(position + 1)")
      }
      origin.withOffset(CGVector(dx: centre.x, dy: centre.y)).tap()
      Thread.sleep(forTimeInterval: Self.keyInterval)
    }
  }

  private func waitFor(_ step: Step, timeout: TimeInterval) throws {
    guard let state = step.state else {
      throw DriverError(.scenarioInvalid, "waitFor requires state")
    }
    if state == "settled" {
      try waitForSettled(timeout: timeout)
      return
    }
    guard ["exists", "absent", "enabled", "disabled"].contains(state) else {
      throw DriverError(.unsupportedStep, "unknown waitFor state '\(state)'")
    }
    let satisfied = poll(timeout: timeout) {
      Self.holds(state, self.resolve(step.query, action: step.action))
    }
    guard satisfied else {
      throw DriverError(
        .waitTimeout,
        "element did not become \(state) within \(timeout) s: \(describe(step.query))"
      )
    }
  }

  /// A `waitFor` whose miss means the app is not in the state the scenario starts from, such as data an earlier
  /// run left behind, rather than a regression; `text` names the remedy.
  private func precondition(_ step: Step, timeout: TimeInterval) throws {
    do {
      try waitFor(step, timeout: timeout)
    } catch let miss as DriverError where miss.code == DriverErrorCode.waitTimeout.rawValue {
      let remedy = step.text.map { " \($0)" } ?? ""
      throw DriverError(
        .preconditionNotMet,
        "the app is not in the state this scenario starts from: expected \(step.state ?? "") \(describe(step.query)).\(remedy)"
      )
    }
  }

  private func waitForSettled(timeout: TimeInterval) throws {
    let deadline = Date().addingTimeInterval(timeout)
    var previous = SnapshotSerializer.node(from: try app.snapshot())
    while Date() < deadline {
      Thread.sleep(forTimeInterval: Self.settleInterval)
      let current = SnapshotSerializer.node(from: try app.snapshot())
      if current == previous {
        return
      }
      previous = current
    }
    throw DriverError(.waitTimeout, "the application did not settle within \(timeout) s")
  }

  /// Taps a hittable element directly and any other at its centre. An element whose centre is
  /// off screen, such as a button on a screen sliding away, fails the step instead of aborting
  /// the whole run with a synthesized touch at an impossible point.
  private func tap(_ element: XCUIElement) throws {
    waitUntilStill(element)
    if element.isHittable {
      element.tap()
      return
    }
    let frame = element.frame
    let onScreen =
      !frame.isEmpty && frame.midX.isFinite && frame.midY.isFinite
      && Self.isVisible(element, in: app.frame)
    guard onScreen else {
      throw DriverError(.elementNotFound, "the matched element is not on screen")
    }
    element.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).tap()
  }

  /// Waits briefly until the element stops moving, so a tap does not land while a pushed screen
  /// is still sliding in under it.
  private func waitUntilStill(_ element: XCUIElement) {
    var previous = element.frame
    for _ in 0..<Self.stillRounds {
      Thread.sleep(forTimeInterval: Self.stillInterval)
      let current = element.frame
      if current == previous { return }
      previous = current
    }
  }

  private func type(_ step: Step, timeout: TimeInterval) throws {
    guard let text = step.text else {
      throw DriverError(.scenarioInvalid, "type requires text")
    }
    let field = try existingElement(step.query, timeout: timeout, action: step.action)
    let currentValue = SnapshotSerializer.valueText(field.value) ?? ""
    let hasText = !currentValue.isEmpty && currentValue != field.placeholderValue
    let clear = step.clear == true && hasText
    try focus(field, atTrailingEdge: clear)
    // Type through the application so that the field query is not re-resolved
    // after focusing changed its attributes (Compose appends the value to the
    // label of a focused field).
    if clear {
      // The first keystrokes can be dropped while the keyboard animates in, so
      // wait briefly and send a few extra deletes; deleting past the start is harmless.
      Thread.sleep(forTimeInterval: Self.keyboardSettle)
      let deletes = currentValue.count + Self.extraDeletes
      app.typeText(String(repeating: XCUIKeyboardKey.delete.rawValue, count: deletes))
      clearRemainder(placeholder: field.placeholderValue)
    }
    app.typeText(text)
    if step.submit == true {
      app.typeText("\n")
    }
  }

  /// Deletes whatever a burst of deletes left behind: a text view can drop keystrokes while it
  /// settles, so the focused field is read back and emptied in a few bounded rounds.
  private func clearRemainder(placeholder: String?) {
    let focused = app.descendants(matching: .any)
      .matching(NSPredicate(format: "hasKeyboardFocus == 1")).firstMatch
    for _ in 0..<Self.clearRounds {
      Thread.sleep(forTimeInterval: Self.keyboardSettle)
      guard focused.exists else { return }
      let left = SnapshotSerializer.valueText(focused.value) ?? ""
      if left.isEmpty || left == placeholder { return }
      let deletes = left.count + Self.extraDeletes
      app.typeText(String(repeating: XCUIKeyboardKey.delete.rawValue, count: deletes))
    }
  }

  private func focus(_ field: XCUIElement, atTrailingEdge: Bool) throws {
    if SnapshotSerializer.keyboardFocus(of: try field.snapshot()) {
      return
    }
    let offset = CGVector(dx: atTrailingEdge ? 0.9 : 0.5, dy: 0.5)
    field.coordinate(withNormalizedOffset: offset).tap()
    _ = poll(timeout: Self.focusTimeout) { self.app.keyboards.count > 0 }
  }

  private func press(_ step: Step) throws {
    guard let key = step.key else {
      throw DriverError(.scenarioInvalid, "press requires key")
    }
    switch key {
    case "home":
      XCUIDevice.shared.press(.home)
    case "return":
      app.typeText("\n")
    case "delete":
      app.typeText(XCUIKeyboardKey.delete.rawValue)
    case "space":
      app.typeText(" ")
    case "escape":
      try typeKey(.escape, named: key)
    case "tab":
      try typeKey(.tab, named: key)
    case "volumeUp", "volumeDown":
      try pressVolume(key)
    default:
      throw DriverError(.unsupportedStep, "unknown key '\(key)'")
    }
  }

  /// Rotates the device, then waits until the application window has the
  /// matching aspect and its accessibility tree has settled. The window aspect
  /// is the only observable sign of a rotation, so a target that shares the
  /// current aspect (landscape left and right, portrait and upside down, or the
  /// same orientation) first goes through the other aspect. Every hop then
  /// changes the aspect, and an orientation the application does not support
  /// fails instead of passing silently.
  private func orient(_ step: Step, timeout: TimeInterval) throws {
    guard let name = step.orientation, let orientation = Self.orientations[name] else {
      let valid = Self.orientations.keys.sorted().joined(separator: ", ")
      throw DriverError(.scenarioInvalid, "orient requires orientation: \(valid)")
    }
    if windowIsLandscape() == orientation.isLandscape {
      let other: UIDeviceOrientation = orientation.isLandscape ? .portrait : .landscapeLeft
      try rotate(to: other, named: "the intermediate orientation", timeout: timeout)
    }
    try rotate(to: orientation, named: name, timeout: timeout)
    try waitForSettled(timeout: timeout)
  }

  /// Reads the system appearance and, when the step names another one, switches the whole
  /// device to it through XCUIDevice, as Settings > Display & Brightness would, then waits until
  /// the device reports it. It needs no application in front and changes nothing when the device
  /// is already in the requested mode. The attached JSON records the mode before and after.
  private func appearance(_ step: Step, index: Int, timeout: TimeInterval) throws -> String {
    let device = XCUIDevice.shared
    let before = Self.appearanceName(device.appearance)
    if let requested = step.appearance {
      guard let target = Self.appearances[requested] else {
        let valid = Self.appearances.keys.sorted().joined(separator: ", ")
        throw DriverError(.scenarioInvalid, "appearance must be one of: \(valid)")
      }
      if device.appearance != target {
        device.appearance = target
        guard poll(timeout: timeout, until: { device.appearance == target }) else {
          throw DriverError(
            .waitTimeout, "the device did not report \(requested) within \(timeout) s")
        }
        // The system redraws every visible surface after the switch; a following screenshot
        // should show the new mode.
        Thread.sleep(forTimeInterval: Self.appearanceSettle)
      }
    }
    let report = ["before": before, "after": Self.appearanceName(device.appearance)]
    let fileName = "appearance-\(index).json"
    let attachment = XCTAttachment(
      data: try DriverJSON.encoder(pretty: false).encode(report),
      uniformTypeIdentifier: "public.json"
    )
    attachment.name = fileName
    attachment.lifetime = .keepAlways
    attach(attachment)
    return fileName
  }

  private static func appearanceName(_ appearance: XCUIDevice.Appearance) -> String {
    switch appearance {
    case .light: return "light"
    case .dark: return "dark"
    default: return "unspecified"
    }
  }

  private func rotate(
    to orientation: UIDeviceOrientation, named name: String, timeout: TimeInterval
  ) throws {
    XCUIDevice.shared.orientation = orientation
    let adopted = poll(timeout: timeout) { self.windowIsLandscape() == orientation.isLandscape }
    guard adopted else {
      throw DriverError(.waitTimeout, "the application did not adopt \(name) within \(timeout) s")
    }
  }

  private func windowIsLandscape() -> Bool? {
    let frame = app.windows.firstMatch.frame
    return frame.isEmpty ? nil : frame.width > frame.height
  }

  private func pressVolume(_ key: String) throws {
    #if targetEnvironment(simulator)
      throw DriverError(.unsupportedStep, "key '\(key)' is not available on the Simulator")
    #else
      XCUIDevice.shared.press(key == "volumeUp" ? .volumeUp : .volumeDown)
    #endif
  }

  private func typeKey(_ key: XCUIKeyboardKey, named name: String) throws {
    recordedIssues = []
    app.typeText(key.rawValue)
    if let issue = recordedIssues.first {
      recordedIssues = []
      throw DriverError(.unsupportedStep, "key '\(name)' is not available on iOS: \(issue)")
    }
  }

  private func assert(_ step: Step) throws {
    guard let state = step.state else {
      throw DriverError(.scenarioInvalid, "assert requires state")
    }
    guard ["exists", "absent", "enabled", "disabled"].contains(state) else {
      throw DriverError(.unsupportedStep, "unknown assert state '\(state)'")
    }
    guard Self.holds(state, resolve(step.query, action: step.action)) else {
      throw DriverError(
        .assertionFailed, "expected element to be \(state): \(describe(step.query))")
    }
  }

  private func scrollTo(_ step: Step, timeout: TimeInterval) throws {
    let scope: XCUIElement
    if let query = step.query?.within {
      scope = try self.scope(for: query)
    } else {
      scope = app
    }
    let containers =
      step.query?.within != nil || scope.elementType == .scrollView
      ? [scope] : scope.scrollViews.allElementsBoundByIndex
    let container =
      containers.filter({
        $0.exists && !$0.frame.isEmpty && $0.frame.intersects(app.frame)
      })
      .max(by: { $0.frame.width * $0.frame.height < $1.frame.width * $1.frame.height }) ?? app
    let screenSwipe = Self.usesScreenSwipe(container: container, window: app.frame)
    let labelRoot = screenSwipe ? app : container
    let deadline = Date().addingTimeInterval(timeout)
    var previous: [String]?
    var forward = true
    var unchanged = 0
    var uncoverRounds = 0
    for _ in 0..<Self.scrollAttempts {
      if let element = resolve(step.query, action: step.action), element.exists,
        !element.frame.isEmpty, Self.isVisible(element, in: app.frame)
      {
        // An identifier stays in the tree under the bottom bar, where its centre is on screen but a tap
        // lands on the bar, so it is reached once nothing covers it.
        // Some Compose elements never report themselves hittable, so a few pans are the limit for those.
        // A control whose centre clears the bar can still have its lower half under it, which a guide
        // screenshot shows cut off, so it also has to end above the bar.
        let uncovered = element.isHittable && !endsUnderBottomBar(element)
        if uncovered || uncoverRounds >= Self.uncoverAttempts { return }
        uncoverRounds += 1
      }
      let current = Self.scrollLabels(SnapshotSerializer.node(from: try labelRoot.snapshot()))
      unchanged = current == previous ? unchanged + 1 : 0
      if Date() >= deadline || (!forward && unchanged >= 2) { break }
      if unchanged >= 2 {
        forward = false
        unchanged = 0
      }
      previous = current
      pan(in: container, forward: forward, screenSwipe: screenSwipe)
    }
    throw DriverError(
      .elementNotFound,
      "element not reached within the scrolling limit: \(describe(step.query))"
    )
  }

  /// Compose's outer iOS scroll wrapper often fills the window and does not
  /// move Session's inner vertical scroll. A heading `within` scope can also
  /// be too small to drag. A screen swipe is then the gesture that pans.
  private static func usesScreenSwipe(container: XCUIElement, window: CGRect) -> Bool {
    let viewport = container.frame.intersection(window)
    if viewport.height < minDragViewportHeight {
      return true
    }
    return viewport.width >= window.width * screenSwipeCoverage
      && viewport.height >= window.height * screenSwipeCoverage
  }

  /// Whether the element reaches below the top of the bottom navigation bar, found by its
  /// Pause sets and Schedules destinations in the lower half of the window, less their padding.
  private func endsUnderBottomBar(_ element: XCUIElement) -> Bool {
    let window = app.frame
    let barTops = Self.bottomBarIds.compactMap { id -> CGFloat? in
      let item = app.descendants(matching: .any).matching(identifier: id).firstMatch
      guard item.exists, item.frame.minY > window.midY else { return nil }
      return item.frame.minY
    }
    guard let barTop = barTops.min() else { return false }
    return element.frame.maxY > barTop - Self.bottomBarInset
  }

  private static let bottomBarIds = ["nav_pause_sets", "nav_schedules"]
  /// The bar starts above its destinations, by their padding.
  private static let bottomBarInset: CGFloat = 16

  /// Reached means the element's centre is on screen, so a following tap
  /// lands on the element rather than on a bar that clips its edge.
  private static func isVisible(_ element: XCUIElement, in window: CGRect) -> Bool {
    let frame = element.frame
    let centre = CGPoint(x: frame.midX, y: frame.midY)
    return window.contains(centre)
  }

  /// The system back gesture: a drag that starts at the leading screen edge and follows the finger
  /// most of the way across, as a person swipes back in a navigation stack.
  private func swipeBack() {
    let edge = app.coordinate(withNormalizedOffset: CGVector(dx: 0, dy: 0.5))
      .withOffset(CGVector(dx: Self.edgeInset, dy: 0))
    let end = app.coordinate(withNormalizedOffset: CGVector(dx: 0.85, dy: 0.5))
    edge.press(forDuration: 0.05, thenDragTo: end)
    Thread.sleep(forTimeInterval: Self.scrollSettle)
  }

  private func pan(in container: XCUIElement, forward: Bool, screenSwipe: Bool) {
    if screenSwipe {
      swipeScreen(up: forward)
    } else {
      let start = container.coordinate(
        withNormalizedOffset: CGVector(dx: 0.5, dy: forward ? 0.85 : 0.15))
      let end = container.coordinate(
        withNormalizedOffset: CGVector(dx: 0.5, dy: forward ? 0.15 : 0.85))
      start.press(forDuration: 0.05, thenDragTo: end)
    }
    Thread.sleep(forTimeInterval: Self.scrollSettle)
  }

  /// The visible text with its position, so a pan that moves long paragraphs without bringing a new one into view
  /// still counts as progress.
  private static func scrollLabels(_ node: SnapshotNode) -> [String] {
    let own = node.role == "text" ? ["\(node.label ?? "")@\(Int(node.frame.y))"] : []
    return own + node.children.flatMap(scrollLabels)
  }

  // MARK: - Evidence

  private func captureFailure(index: Int, artifacts: inout [String]) {
    if scenario.onFailure.screenshot {
      artifacts.append(attachScreenshot(named: "failure-\(index)-screenshot"))
    }
    if scenario.onFailure.snapshot,
      let name = try? attachSnapshot(named: "failure-\(index)-snapshot", root: app, maxDepth: nil)
    {
      artifacts.append(name)
    }
  }

  private func attachScreenshot(named name: String) -> String {
    let fileName = "\(name).png"
    let attachment = XCTAttachment(
      data: XCUIScreen.main.screenshot().pngRepresentation,
      uniformTypeIdentifier: "public.png"
    )
    attachment.name = fileName
    attachment.lifetime = .keepAlways
    attach(attachment)
    return fileName
  }

  private func attachSnapshot(named name: String, root: XCUIElement, maxDepth: Int?) throws
    -> String
  {
    let fileName = "\(name).json"
    let node = SnapshotSerializer.node(from: try root.snapshot(), maxDepth: maxDepth)
    let data = try DriverJSON.encoder(pretty: false).encode(node)
    let attachment = XCTAttachment(data: data, uniformTypeIdentifier: "public.json")
    attachment.name = fileName
    attachment.lifetime = .keepAlways
    attach(attachment)
    return fileName
  }

  // MARK: - Element resolution

  /// The element for `query`, waiting up to `timeout` for it to exist.
  ///
  /// Compose drops the accessibility label of content clipped at the screen
  /// edge, so when a `near` anchor is visible but the target is not, the
  /// content is scrolled a few times to bring the anchor toward the centre.
  private func existingElement(_ query: ElementQuery?, timeout: TimeInterval, action: String) throws
    -> XCUIElement
  {
    guard let query else {
      throw DriverError(.scenarioInvalid, "\(action) requires a query")
    }
    try validateRoles(query)
    var element = resolve(query, action: action)
    var reveals = 0
    let found = poll(timeout: timeout) {
      if let current = element, current.exists { return true }
      if let near = query.near, reveals < Self.revealAttempts, self.app.keyboards.count == 0,
        let anchor = self.resolve(near, action: action), anchor.exists
      {
        reveals += 1
        self.reveal(anchor)
      }
      element = self.resolve(query, action: action)
      return element?.exists ?? false
    }
    guard found, let resolved = element else {
      throw DriverError(.elementNotFound, "no element matches \(describe(query))")
    }
    return resolved
  }

  /// Scrolls so that `anchor` moves toward the vertical centre of the screen.
  private func reveal(_ anchor: XCUIElement) {
    let screenMidY = app.frame.midY
    let anchorMidY = anchor.frame.midY
    swipeScreen(up: anchorMidY > screenMidY)
    Thread.sleep(forTimeInterval: Self.scrollSettle)
  }

  /// A screen swipe that starts outside system pickers: a drag that begins on a wheel turns the
  /// wheel and changes its value instead of moving the page.
  private func swipeScreen(up: Bool) {
    let wheels = (app.datePickers.allElementsBoundByIndex + app.pickers.allElementsBoundByIndex)
      .filter { $0.exists }
      .map(\.frame)
    let window = app.frame
    let start =
      Self.swipeStarts.first { fraction in
        let point = CGPoint(x: window.midX, y: window.minY + window.height * fraction)
        return !wheels.contains { $0.contains(point) }
      } ?? Self.swipeStarts[0]
    let end = min(max(up ? start - Self.swipeDistance : start + Self.swipeDistance, 0.05), 0.95)
    app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: start))
      .press(
        forDuration: 0.05,
        thenDragTo: app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: end)))
  }

  /// The element for `query`, or `nil` when the query cannot be resolved right now.
  private func resolve(_ query: ElementQuery?, action: String) -> XCUIElement? {
    try? element(for: query, action: action)
  }

  private func element(for query: ElementQuery?, action: String) throws -> XCUIElement {
    guard let query else {
      throw DriverError(.scenarioInvalid, "\(action) requires a query")
    }
    try validateRole(query.role)
    let base = try query.within.map { try scope(for: $0) } ?? root(for: query)
    let matches = base.descendants(matching: .any).matching(
      Self.predicate(for: query, includeRole: true))
    if let near = query.near {
      let anchor = try element(for: near, action: action)
      return try nearest(of: matches, to: anchor, query: query)
    }
    if let index = query.index {
      return matches.element(boundBy: index)
    }
    return matches.firstMatch
  }

  /// Resolves the scope of a `within` query: the anchor is the first element
  /// matching the inner query's text and identifier constraints; with a role,
  /// the scope is the deepest element of that role containing the anchor,
  /// otherwise the anchor itself.
  private func scope(for inner: ElementQuery) throws -> XCUIElement {
    try validateRole(inner.role)
    let base = try inner.within.map { try scope(for: $0) } ?? root(for: inner)
    let anchorPredicate = Self.predicate(for: inner, includeRole: false)
    guard let role = inner.role, role != "any" else {
      let anchors = base.descendants(matching: .any).matching(anchorPredicate)
      return inner.index.map { anchors.element(boundBy: $0) } ?? anchors.firstMatch
    }
    let containers = base.descendants(matching: .any).matching(Self.rolePredicate(role))
      .containing(anchorPredicate)
    guard
      let deepest = containers.allElementsBoundByIndex.last(where: {
        $0.descendants(matching: .any).matching(anchorPredicate).count > 0
      })
    else {
      throw DriverError(
        .elementNotFound, "no \(role) contains an element matching \(describe(inner))")
    }
    return deepest
  }

  /// SpringBoard for system surfaces, another application by bundle identifier (a Screen Time shield or Safari's
  /// blocked page), otherwise the application under test. Queries never activate their root, so the foreground
  /// application keeps its pending system sheet.
  private func root(for query: ElementQuery) -> XCUIApplication {
    switch query.scope {
    case nil: return app
    case Self.springboardScope: return springboard
    case let bundleIdentifier?: return XCUIApplication(bundleIdentifier: bundleIdentifier)
    }
  }

  /// The match closest to `anchor` by frame centre; `index` picks a farther one.
  private func nearest(of matches: XCUIElementQuery, to anchor: XCUIElement, query: ElementQuery)
    throws -> XCUIElement
  {
    guard anchor.exists else {
      throw DriverError(.elementNotFound, "no element matches \(describe(query.near))")
    }
    let anchorFrame = anchor.frame
    let sorted = matches.allElementsBoundByIndex.sorted {
      Self.distance($0.frame, anchorFrame) < Self.distance($1.frame, anchorFrame)
    }
    let index = query.index ?? 0
    guard sorted.indices.contains(index) else {
      throw DriverError(.elementNotFound, "no element matches \(describe(query))")
    }
    return sorted[index]
  }

  /// Row-biased distance: elements on the same line as the anchor win over
  /// elements in neighbouring rows, and vertical stacking still resolves the
  /// closest control below or above a header.
  private static func distance(_ a: CGRect, _ b: CGRect) -> CGFloat {
    abs(a.midY - b.midY) * Self.rowWeight + abs(a.midX - b.midX)
  }

  /// Validates the role of `query` and of its nested `near` and `within` queries up front, so a
  /// typo fails immediately instead of polling to the timeout.
  private func validateRoles(_ query: ElementQuery) throws {
    try validateRole(query.role)
    if let near = query.near { try validateRoles(near) }
    if let within = query.within { try validateRoles(within) }
  }

  private func validateRole(_ role: String?) throws {
    if let role, !ElementRoles.knownRoles.contains(role) {
      throw DriverError(.unsupportedStep, "unknown role '\(role)'")
    }
  }

  private static func predicate(for query: ElementQuery, includeRole: Bool) -> NSPredicate {
    NSPredicate { candidate, _ in
      guard let attributes = candidate as? XCUIElementAttributes else { return false }
      return matches(attributes, query: query, includeRole: includeRole)
    }
  }

  private static func rolePredicate(_ role: String) -> NSPredicate {
    NSPredicate { candidate, _ in
      guard let attributes = candidate as? XCUIElementAttributes else { return false }
      return ElementRoles.role(for: attributes.elementType) == role
    }
  }

  private static func matches(
    _ attributes: XCUIElementAttributes, query: ElementQuery, includeRole: Bool
  ) -> Bool {
    if includeRole, let role = query.role, role != "any",
      ElementRoles.role(for: attributes.elementType) != role
    {
      return false
    }
    if let id = query.id, attributes.identifier != id {
      return false
    }
    let texts = SnapshotSerializer.texts(of: attributes).map(normalized)
    if let text = query.text.map(normalized), !texts.contains(text) {
      return false
    }
    if let fragment = query.textContains.map(normalized),
      !texts.contains(where: { $0.contains(fragment) })
    {
      return false
    }
    return true
  }

  /// System labels such as "Face ID" contain no-break spaces; scenarios spell them with ordinary spaces.
  private static func normalized(_ text: String) -> String {
    text.replacingOccurrences(of: noBreakSpace, with: " ")
  }

  private static func holds(_ state: String, _ element: XCUIElement?) -> Bool {
    let exists = element?.exists ?? false
    switch state {
    case "exists":
      return exists
    case "absent":
      return !exists
    case "enabled":
      return exists && element?.isEnabled == true
    case "disabled":
      return exists && element?.isEnabled == false
    default:
      return false
    }
  }

  private func describe(_ query: ElementQuery?) -> String {
    guard let query else { return "<no query>" }
    var parts: [String] = []
    if let id = query.id { parts.append("id=\"\(id)\"") }
    if let text = query.text { parts.append("text=\"\(text)\"") }
    if let fragment = query.textContains { parts.append("textContains=\"\(fragment)\"") }
    if let role = query.role { parts.append("role=\(role)") }
    if let index = query.index { parts.append("index=\(index)") }
    if let within = query.within { parts.append("within=\(describe(within))") }
    if let near = query.near { parts.append("near=\(describe(near))") }
    return "{" + parts.joined(separator: ", ") + "}"
  }

  // MARK: - Polling

  private func poll(timeout: TimeInterval, until condition: () -> Bool) -> Bool {
    let deadline = Date().addingTimeInterval(timeout)
    while true {
      if condition() {
        return true
      }
      if Date() >= deadline {
        return false
      }
      Thread.sleep(forTimeInterval: Self.pollInterval)
    }
  }
}
