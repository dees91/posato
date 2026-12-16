// Posato accessibility bridge for the macOS desktop application.
//
// A single-file helper that the `posato-control` CLI compiles on demand. It
// reads the accessibility tree of a running application, performs button
// presses, types text through keyboard events, and reports window identifiers
// and permission state. Its `ocr` command recognizes text in a PNG, which the
// CLI uses on framebuffer captures of a Tart guest. All output is JSON on
// standard output.

import AppKit
import ApplicationServices
import Foundation
import Vision

struct BridgeError: Error {
  let code: String
  let message: String
}

struct Frame: Encodable {
  let x: Double
  let y: Double
  let w: Double
  let h: Double
}

struct Node: Encodable {
  let role: String
  let id: String?
  let label: String?
  let value: String?
  let enabled: Bool
  let focused: Bool
  let frame: Frame
  let platformRole: String
  let path: String
  let children: [Node]
}

struct WindowInfo: Encodable {
  let id: Int
  let layer: Int
  let name: String?
  let x: Double
  let y: Double
  let w: Double
  let h: Double
}

enum Bridge {
  static let keyCodes: [String: CGKeyCode] = [
    "return": 36, "enter": 76, "tab": 48, "escape": 53, "delete": 51, "space": 49,
    "up": 126, "down": 125, "left": 123, "right": 124,
    "a": 0, "s": 1, "d": 2, "f": 3, "h": 4, "g": 5, "z": 6, "x": 7, "c": 8, "v": 9,
    "b": 11, "q": 12, "w": 13, "e": 14, "r": 15, "y": 16, "t": 17, "1": 18, "2": 19,
    "3": 20, "4": 21, "6": 22, "5": 23, "9": 25, "7": 26, "8": 28, "0": 29,
    "o": 31, "u": 32, "i": 34, "p": 35, "l": 37, "j": 38, "k": 40, "n": 45, "m": 46,
  ]

  static func attribute(_ element: AXUIElement, _ name: String) -> AnyObject? {
    var value: AnyObject?
    let result = AXUIElementCopyAttributeValue(element, name as CFString, &value)
    return result == .success ? value : nil
  }

  /// A button merges the descriptions of its content into its own, so the help of a button whose label
  /// has a spoken form reads "session_preset_1_h, 1 hour". The id is the part before the first comma when
  /// that part has an id's shape; any other help stays whole.
  static func controlId(_ help: String) -> String {
    let leading = help.components(separatedBy: ", ").first ?? help
    let shape = "^[a-z][a-z0-9]*(_[a-z0-9]+)+$"
    return leading.range(of: shape, options: .regularExpression) != nil ? leading : help
  }

  static func string(_ element: AXUIElement, _ name: String) -> String? {
    guard let raw = attribute(element, name) else { return nil }
    if let text = raw as? String { return text.isEmpty ? nil : text }
    if let number = raw as? NSNumber { return number.stringValue }
    return nil
  }

  static func bool(_ element: AXUIElement, _ name: String) -> Bool? {
    attribute(element, name) as? Bool
  }

  static func frame(_ element: AXUIElement) -> Frame {
    var point = CGPoint.zero
    var size = CGSize.zero
    if let position = attribute(element, kAXPositionAttribute) {
      AXValueGetValue(position as! AXValue, .cgPoint, &point)
    }
    if let dimensions = attribute(element, kAXSizeAttribute) {
      AXValueGetValue(dimensions as! AXValue, .cgSize, &size)
    }
    return Frame(x: point.x, y: point.y, w: size.width, h: size.height)
  }

  static func unifiedRole(_ role: String) -> String {
    switch role {
    case kAXButtonRole, kAXPopUpButtonRole, kAXMenuButtonRole, kAXCheckBoxRole, kAXRadioButtonRole:
      return "button"
    case kAXTextFieldRole, kAXTextAreaRole, kAXComboBoxRole:
      return "textField"
    case kAXStaticTextRole:
      return "text"
    case kAXGroupRole, kAXScrollAreaRole, kAXListRole, kAXTableRole, kAXOutlineRole, kAXRowRole,
      kAXCellRole:
      return "group"
    case kAXWindowRole:
      return "window"
    case kAXProgressIndicatorRole, kAXBusyIndicatorRole:
      return "progress"
    default:
      return "other"
    }
  }

  static func children(_ element: AXUIElement) -> [AXUIElement] {
    attribute(element, kAXChildrenAttribute) as? [AXUIElement] ?? []
  }

  static func node(_ element: AXUIElement, path: String, depth: Int, maxDepth: Int) -> Node {
    let role = string(element, kAXRoleAttribute) ?? "AXUnknown"
    let subrole = string(element, kAXSubroleAttribute)
    let title = string(element, kAXTitleAttribute)
    let description = string(element, kAXDescriptionAttribute)
    let placeholder = string(element, kAXPlaceholderValueAttribute)
    let unified = unifiedRole(role)
    let rawValue = string(element, kAXValueAttribute)
    let label: String?
    let value: String?
    if unified == "text" {
      label = description ?? title ?? rawValue
      value = rawValue
    } else if unified == "group" || unified == "window" {
      label = title ?? description
      value = nil
    } else {
      label = title ?? description ?? placeholder
      value = rawValue
    }
    let childNodes: [Node]
    if depth < maxDepth {
      childNodes = children(element).enumerated().map { index, child in
        node(
          child, path: path.isEmpty ? "\(index)" : "\(path)/\(index)", depth: depth + 1,
          maxDepth: maxDepth)
      }
    } else {
      childNodes = []
    }
    // Compose desktop exposes no accessibility identifier. On a verification host a button's help is
    // its stable id (see ControlId.jvm.kt); text keeps its visible value as the label.
    let help = unified == "text" ? nil : string(element, kAXHelpAttribute).map(controlId)
    return Node(
      role: unified,
      id: string(element, kAXIdentifierAttribute) ?? help,
      label: label,
      value: value,
      enabled: bool(element, kAXEnabledAttribute) ?? true,
      focused: bool(element, kAXFocusedAttribute) ?? false,
      frame: frame(element),
      platformRole: subrole.map { "\(role)/\($0)" } ?? role,
      path: path,
      children: childNodes
    )
  }

  static func requireInspectable(pid: pid_t) throws {
    guard inspectable(pid: pid) else {
      throw BridgeError(
        code: "PROCESS_NOT_INSPECTABLE",
        message:
          "Process \(pid) exposes no accessibility server, so it has no element tree; "
          + "press, type and screenshot still reach it while it is frontmost.")
    }
  }

  static func snapshot(pid: pid_t, maxDepth: Int) throws -> Node {
    try requireInspectable(pid: pid)
    let application = AXUIElementCreateApplication(pid)
    let windows = children(application).filter { string($0, kAXRoleAttribute) == kAXWindowRole }
    let windowNodes = windows.enumerated().map { index, window in
      node(window, path: "\(index)", depth: 1, maxDepth: maxDepth)
    }
    return Node(
      role: "other",
      id: nil,
      label: string(application, kAXTitleAttribute),
      value: nil,
      enabled: true,
      focused: false,
      frame: Frame(x: 0, y: 0, w: 0, h: 0),
      platformRole: kAXApplicationRole,
      path: "",
      children: windowNodes
    )
  }

  static func resolve(pid: pid_t, path: String) throws -> AXUIElement {
    try requireInspectable(pid: pid)
    let application = AXUIElementCreateApplication(pid)
    let windows = children(application).filter { string($0, kAXRoleAttribute) == kAXWindowRole }
    let indexes = path.split(separator: "/").compactMap { Int($0) }
    guard let first = indexes.first, windows.indices.contains(first) else {
      throw BridgeError(code: "ELEMENT_NOT_FOUND", message: "No window at path \(path).")
    }
    var current = windows[first]
    for index in indexes.dropFirst() {
      let next = children(current)
      guard next.indices.contains(index) else {
        throw BridgeError(
          code: "ELEMENT_NOT_FOUND",
          message: "Path \(path) no longer resolves; take a new snapshot.")
      }
      current = next[index]
    }
    return current
  }

  static func windows(pid: pid_t) -> [WindowInfo] {
    let options: CGWindowListOption = [.optionOnScreenOnly, .excludeDesktopElements]
    let list = CGWindowListCopyWindowInfo(options, kCGNullWindowID) as? [[String: Any]] ?? []
    return list.compactMap { info in
      guard (info[kCGWindowOwnerPID as String] as? pid_t) == pid,
        let number = info[kCGWindowNumber as String] as? Int
      else { return nil }
      let bounds = info[kCGWindowBounds as String] as? [String: Double] ?? [:]
      return WindowInfo(
        id: number,
        layer: info[kCGWindowLayer as String] as? Int ?? 0,
        name: info[kCGWindowName as String] as? String,
        x: bounds["X"] ?? 0,
        y: bounds["Y"] ?? 0,
        w: bounds["Width"] ?? 0,
        h: bounds["Height"] ?? 0
      )
    }
  }

  static func press(_ element: AXUIElement) throws {
    let result = AXUIElementPerformAction(element, kAXPressAction as CFString)
    guard result == .success else {
      throw BridgeError(
        code: "AX_ERROR", message: "AXPress failed with AXError \(result.rawValue).")
    }
  }

  /// Clicks the centre of `element` as a pointer would. A file panel's rows ignore AXPress and refuse a set
  /// selection, and the panel runs in a service of its own, so only a real click selects one.
  static func click(_ element: AXUIElement) throws {
    let bounds = frame(element)
    guard bounds.w > 0, bounds.h > 0 else {
      throw BridgeError(code: "ELEMENT_NOT_FOUND", message: "The element has no visible bounds.")
    }
    let location = CGPoint(x: bounds.x + bounds.w / 2, y: bounds.y + bounds.h / 2)
    for type in [CGEventType.mouseMoved, .leftMouseDown, .leftMouseUp] {
      guard
        let event = CGEvent(
          mouseEventSource: nil, mouseType: type, mouseCursorPosition: location, mouseButton: .left)
      else {
        throw BridgeError(code: "AX_ERROR", message: "Could not create a pointer event.")
      }
      event.setIntegerValueField(.mouseEventClickState, value: 1)
      event.post(tap: .cgSessionEventTap)
      usleep(80_000)
    }
  }

  /// A two-finger swipe to the right over the main window, as the trackpad reports it: phased,
  /// continuous scroll events that AppKit's swipe tracking follows. A long first movement completes
  /// the swipe between pages; a short one is released below the threshold and cancels it.
  static func swipeBack(pid: pid_t, complete: Bool) throws {
    try requireFrontmost(pid: pid)
    let candidates = windows(pid: pid).filter { $0.layer == 0 }
    guard let window = candidates.max(by: { $0.w * $0.h < $1.w * $1.h }) else {
      throw BridgeError(
        code: "DESKTOP_WINDOW_UNAVAILABLE", message: "The application shows no window to swipe.")
    }
    let location = CGPoint(x: window.x + window.w / 2, y: window.y + window.h / 2)
    guard
      let movement = CGEvent(
        mouseEventSource: nil, mouseType: .mouseMoved, mouseCursorPosition: location,
        mouseButton: .left)
    else {
      throw BridgeError(code: "AX_ERROR", message: "Could not create a pointer event.")
    }
    movement.post(tap: .cghidEventTap)
    let step: Int32 = complete ? 700 : 40
    let phases: [(Int32, Int64, Int64)] =
      [(0, 128, 0), (step, 1, 0)] + Array(repeating: (step / 10, 2, 0), count: 10) + [(0, 4, 0)]
      + Array(repeating: (step / 20, 0, 2), count: 8) + [(0, 0, 3)]
    for (delta, phase, momentum) in phases {
      guard
        let event = CGEvent(
          scrollWheelEvent2Source: nil, units: .pixel, wheelCount: 2, wheel1: 0, wheel2: delta,
          wheel3: 0)
      else {
        throw BridgeError(code: "AX_ERROR", message: "Could not create a scrolling event.")
      }
      event.location = location
      event.setIntegerValueField(.scrollWheelEventIsContinuous, value: 1)
      event.setIntegerValueField(.scrollWheelEventScrollPhase, value: phase)
      event.setIntegerValueField(.scrollWheelEventMomentumPhase, value: momentum)
      event.post(tap: .cghidEventTap)
      usleep(16_000)
    }
    RunLoop.current.run(until: Date().addingTimeInterval(0.8))
  }

  static func scroll(pid: pid_t, path: String, forward: Bool) throws {
    try requireFrontmost(pid: pid)
    let element = try resolve(pid: pid, path: path)
    guard string(element, kAXRoleAttribute) == kAXScrollAreaRole else {
      throw BridgeError(
        code: "ELEMENT_NOT_FOUND", message: "The requested element is not a scroll area.")
    }
    let bounds = frame(element)
    guard bounds.w > 0, bounds.h > 0 else {
      throw BridgeError(
        code: "ELEMENT_NOT_FOUND", message: "The scroll area has no visible bounds.")
    }
    let distance = Int32(min(bounds.h * 0.75, 1000)) * (forward ? -1 : 1)
    guard
      let event = CGEvent(
        scrollWheelEvent2Source: nil, units: .pixel, wheelCount: 1, wheel1: distance, wheel2: 0,
        wheel3: 0)
    else {
      throw BridgeError(code: "AX_ERROR", message: "Could not create a scrolling event.")
    }
    let location = try uncoveredPoint(in: bounds, pid: pid)
    event.location = location
    // In a Mac guest the page ignored the wheel in about one run of three when it came within seconds of Posato's
    // launch, and in about one of five when the pointer already rested where it was moved (`QUALITY-031`). So the
    // pointer arrives from a few points away, and the wheel turns again while nothing on the page has moved, for up
    // to about two seconds; at the end of a page nothing moves, which the caller reads as the end.
    let before = contentFrames(element)
    for _ in 0..<scrollAttempts {
      for point in [CGPoint(x: location.x + 4, y: location.y + 4), location] {
        guard
          let movement = CGEvent(
            mouseEventSource: nil, mouseType: .mouseMoved, mouseCursorPosition: point,
            mouseButton: .left)
        else {
          throw BridgeError(
            code: "AX_ERROR", message: "Could not position the pointer over the scroll area.")
        }
        movement.post(tap: .cgSessionEventTap)
        Thread.sleep(forTimeInterval: 0.05)
      }
      Thread.sleep(forTimeInterval: 0.1)
      try requireFrontmost(pid: pid)
      event.post(tap: .cgSessionEventTap)
      Thread.sleep(forTimeInterval: 0.25)
      if contentFrames(element) != before { return }
    }
  }

  static let scrollAttempts = 5

  /// The positions of a scroll area's direct children, which change when its content scrolls.
  static func contentFrames(_ element: AXUIElement) -> [Double] {
    children(element).prefix(40).flatMap { child -> [Double] in
      let box = frame(child)
      return [box.x, box.y]
    }
  }

  /// A point of `bounds` that no other process's window covers. The wheel goes to the window under the pointer, so a
  /// system dialog over the centre of a page, such as the screen recording reminder in a Mac guest, took every
  /// event and the page never moved (`QUALITY-031`). The centre comes first, then a grid across the area.
  static func uncoveredPoint(in bounds: Frame, pid: pid_t) throws -> CGPoint {
    let options: CGWindowListOption = [.optionOnScreenOnly, .excludeDesktopElements]
    let list = CGWindowListCopyWindowInfo(options, kCGNullWindowID) as? [[String: Any]] ?? []
    // The list runs front to back: only the windows before the process's first one can cover it. The Dock and
    // Notification Center keep a transparent window as large as the screen, which lets the pointer through.
    let screen = CGDisplayBounds(CGMainDisplayID())
    var covering: [(owner: String, rect: CGRect)] = []
    for info in list {
      if (info[kCGWindowOwnerPID as String] as? pid_t) == pid { break }
      guard (info[kCGWindowAlpha as String] as? Double ?? 1) > 0,
        let box = info[kCGWindowBounds as String] as? [String: Double]
      else { continue }
      let rect = CGRect(
        x: box["X"] ?? 0, y: box["Y"] ?? 0, width: box["Width"] ?? 0, height: box["Height"] ?? 0)
      let layer = info[kCGWindowLayer as String] as? Int ?? 0
      // The pointer itself is a window of the cursor level.
      let cursorLevel = Int(CGWindowLevelForKey(.cursorWindow))
      if rect.width > 0, rect.height > 0, !rect.contains(screen), layer < cursorLevel {
        covering.append((info[kCGWindowOwnerName as String] as? String ?? "another process", rect))
      }
    }
    let fractions = [0.5, 0.3, 0.7, 0.1, 0.9]
    for fy in fractions {
      for fx in fractions {
        let point = CGPoint(x: bounds.x + bounds.w * fx, y: bounds.y + bounds.h * fy)
        if !covering.contains(where: { $0.rect.contains(point) }) { return point }
      }
    }
    let owners = Set(covering.map(\.owner)).sorted().joined(separator: ", ")
    throw BridgeError(
      code: "PRECONDITION_NOT_MET",
      message: "Windows of \(owners) cover the scroll area; close them before scrolling.")
  }

  /// True when the process answers accessibility requests at all. A helper that only runs a modal panel never
  /// starts an NSApplication event loop, so it owns a real window while exposing no accessibility server.
  static func inspectable(pid: pid_t) -> Bool {
    let application = AXUIElementCreateApplication(pid)
    AXUIElementSetMessagingTimeout(application, 2)
    var value: AnyObject?
    return AXUIElementCopyAttributeValue(application, kAXRoleAttribute as CFString, &value)
      == .success
  }

  static let activationAttempts = 20
  static let activationInterval: TimeInterval = 0.1

  static func frontmostPid() -> pid_t? {
    NSWorkspace.shared.frontmostApplication?.processIdentifier
  }

  /// Hands the front to the addressed process. A plain command-line tool cannot do that until it has become an
  /// application itself, so the bridge registers as an accessory app first and then yields activation.
  static func activate(pid: pid_t) {
    guard let target = NSRunningApplication(processIdentifier: pid) else { return }
    let application = NSApplication.shared
    application.setActivationPolicy(.accessory)
    if #available(macOS 14, *) {
      application.activate()
    } else {
      application.activate(ignoringOtherApps: true)
    }
    RunLoop.current.run(until: Date().addingTimeInterval(activationInterval))
    target.activate(options: [.activateAllWindows])
    for _ in 0..<activationAttempts where frontmostPid() != pid {
      RunLoop.current.run(until: Date().addingTimeInterval(activationInterval))
    }
  }

  /// How a keyboard event reaches the addressed process.
  enum Delivery {
    /// The process answers accessibility requests, so events are posted straight to it. This is the default path.
    case process(pid_t)
    /// The process exposes no accessibility server, so events go to the session tap while it is frontmost.
    case session
  }

  /// A session-tap event needs a real event source; a per-process post works with none, and keeping that difference
  /// preserves the existing behavior of every command that addresses the tracked application.
  static func source(for delivery: Delivery) -> CGEventSource? {
    switch delivery {
    case .process: return nil
    case .session: return CGEventSource(stateID: .hidSystemState)
    }
  }

  /// A process with no accessibility server cannot receive a per-process post, so its events go to the session tap
  /// instead — but only while it is frontmost, so a keystroke is never delivered to a window the caller did not
  /// address.
  /// `sessionFallback` is on only when the caller addressed a process explicitly. Without it every command keeps the
  /// per-process post it has always used, so no default path can start stealing the front or posting globally.
  static func route(pid: pid_t, sessionFallback: Bool) throws -> Delivery {
    if !sessionFallback || inspectable(pid: pid) { return .process(pid) }
    guard !windows(pid: pid).isEmpty else {
      throw BridgeError(
        code: "PROCESS_NOT_ALLOWED",
        message:
          "Process \(pid) exposes no accessibility server and owns no visible window, so no event can reach it."
      )
    }
    // The addressed process was named explicitly, so bringing its own window forward is what the caller asked for.
    // Activation must happen inside this process and hold until the events are posted: a helper activated by a tool
    // that then exits loses the front again immediately.
    if frontmostPid() != pid { activate(pid: pid) }
    try requireFrontmost(pid: pid)
    return .session
  }

  static func requireFrontmost(pid: pid_t) throws {
    let frontmost = frontmostPid()
    guard frontmost == pid else {
      throw BridgeError(
        code: "PROCESS_NOT_ALLOWED",
        message:
          "Process \(pid) is not frontmost, so its input events cannot be "
          + "delivered; frontmost is \(frontmost.map(String.init) ?? "none").")
    }
  }

  static func post(_ events: [CGEvent], through delivery: Delivery) {
    for event in events {
      switch delivery {
      case .process(let pid): event.postToPid(pid)
      case .session: event.post(tap: .cgSessionEventTap)
      }
    }
  }

  static func postKey(
    _ code: CGKeyCode, flags: CGEventFlags, pid: pid_t, sessionFallback: Bool = false
  ) throws {
    let delivery = try route(pid: pid, sessionFallback: sessionFallback)
    let eventSource = source(for: delivery)
    guard let down = CGEvent(keyboardEventSource: eventSource, virtualKey: code, keyDown: true),
      let up = CGEvent(keyboardEventSource: eventSource, virtualKey: code, keyDown: false)
    else { return }
    down.flags = flags
    up.flags = flags
    post([down, up], through: delivery)
    usleep(20_000)
  }

  static func typeText(_ text: String, pid: pid_t, sessionFallback: Bool = false) throws {
    let delivery = try route(pid: pid, sessionFallback: sessionFallback)
    let eventSource = source(for: delivery)
    for scalar in text.unicodeScalars {
      // Session-tap events are global, so the front is re-checked before every character. Losing it mid-string
      // aborts with a refusal instead of typing the rest of the text into whatever took over.
      if case .session = delivery { try requireFrontmost(pid: pid) }
      var units = Array(String(scalar).utf16)
      guard let down = CGEvent(keyboardEventSource: eventSource, virtualKey: 0, keyDown: true),
        let up = CGEvent(keyboardEventSource: eventSource, virtualKey: 0, keyDown: false)
      else { continue }
      down.keyboardSetUnicodeString(stringLength: units.count, unicodeString: &units)
      up.keyboardSetUnicodeString(stringLength: units.count, unicodeString: &units)
      post([down, up], through: delivery)
      usleep(8_000)
    }
  }

  /// Types into whatever the addressed process has focused, without resolving an element. This is the only way to
  /// reach a window that exposes no accessibility tree, such as the helper's open panel.
  static func typeFocused(_ text: String, clear: Bool, submit: Bool, pid: pid_t) throws {
    if clear {
      try postKey(keyCodes["a"]!, flags: .maskCommand, pid: pid, sessionFallback: true)
      try postKey(keyCodes["delete"]!, flags: [], pid: pid, sessionFallback: true)
      usleep(100_000)
    }
    try typeText(text, pid: pid, sessionFallback: true)
    usleep(200_000)
    if submit {
      try postKey(keyCodes["return"]!, flags: [], pid: pid, sessionFallback: true)
      usleep(100_000)
    }
  }

  static func flags(from names: [String]) -> CGEventFlags {
    var flags: CGEventFlags = []
    for name in names {
      switch name.lowercased() {
      case "cmd", "command": flags.insert(.maskCommand)
      case "shift": flags.insert(.maskShift)
      case "alt", "option": flags.insert(.maskAlternate)
      case "ctrl", "control": flags.insert(.maskControl)
      default: break
      }
    }
    return flags
  }

  static func key(named name: String, modifiers: [String], pid: pid_t, sessionFallback: Bool) throws
  {
    guard let code = keyCodes[name.lowercased()] else {
      throw BridgeError(code: "SCENARIO_INVALID", message: "Unknown key '\(name)'.")
    }
    try postKey(code, flags: flags(from: modifiers), pid: pid, sessionFallback: sessionFallback)
  }

  static func type(into element: AXUIElement, text: String, clear: Bool, submit: Bool, pid: pid_t)
    throws -> String?
  {
    try press(element)
    usleep(250_000)
    if clear {
      try postKey(keyCodes["a"]!, flags: .maskCommand, pid: pid)
      try postKey(keyCodes["delete"]!, flags: [], pid: pid)
      usleep(100_000)
    }
    try typeText(text, pid: pid)
    usleep(200_000)
    if submit {
      try postKey(keyCodes["return"]!, flags: [], pid: pid)
      usleep(100_000)
    }
    return string(element, kAXValueAttribute)
  }
}

/// One recognized line in image pixels with a top-left origin.
struct RecognizedLine: Encodable {
  let text: String
  let confidence: Double
  let x: Int
  let y: Int
  let w: Int
  let h: Int
}

/// Frames narrower than this are doubled before recognition.
let smallFrameWidth = 2000

/// Returns `image` drawn at twice its size when it is narrower than `smallFrameWidth`, else `image` itself.
func upscaledForRecognition(_ image: CGImage) -> CGImage {
  guard image.width < smallFrameWidth,
    let context = CGContext(
      data: nil,
      width: image.width * 2,
      height: image.height * 2,
      bitsPerComponent: 8,
      bytesPerRow: 0,
      space: CGColorSpaceCreateDeviceRGB(),
      bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue
    )
  else { return image }
  context.interpolationQuality = .high
  context.draw(image, in: CGRect(x: 0, y: 0, width: image.width * 2, height: image.height * 2))
  return context.makeImage() ?? image
}

/// Recognizes text lines in the image at `path`, most accurate level, without language correction so that
/// labels and identifiers are returned as drawn.
func recognizeText(path: String) throws -> [RecognizedLine] {
  guard let image = NSImage(contentsOfFile: path),
    let cgImage = image.cgImage(forProposedRect: nil, context: nil, hints: nil)
  else {
    throw BridgeError(code: "USAGE", message: "The image at \(path) could not be read.")
  }
  let width = Double(cgImage.width)
  let height = Double(cgImage.height)
  let request = VNRecognizeTextRequest()
  request.recognitionLevel = .accurate
  request.usesLanguageCorrection = false
  // A guest without Retina scaling, such as the macOS 13 golden at 1440 x 900, gives a frame whose menu and dialog
  // text the host's recognizer returned nothing for (macOS 27.0.1). Doubling such a frame restores recognition;
  // the boxes are normalized, so they still map onto the original frame below.
  try VNImageRequestHandler(cgImage: upscaledForRecognition(cgImage)).perform([request])
  return (request.results ?? []).compactMap { observation in
    guard let candidate = observation.topCandidates(1).first else { return nil }
    let box = observation.boundingBox
    return RecognizedLine(
      text: candidate.string,
      confidence: Double(candidate.confidence),
      x: Int(box.minX * width),
      y: Int((1 - box.maxY) * height),
      w: Int(box.width * width),
      h: Int(box.height * height)
    )
  }
}

func emit<T: Encodable>(_ value: T) {
  let encoder = JSONEncoder()
  encoder.outputFormatting = [.sortedKeys]
  let data = try! encoder.encode(value)
  FileHandle.standardOutput.write(data)
  FileHandle.standardOutput.write("\n".data(using: .utf8)!)
}

func fail(_ error: BridgeError) -> Never {
  emit(["error": ["code": error.code, "message": error.message]])
  exit(1)
}

func argument(_ index: Int, _ name: String) throws -> String {
  let arguments = CommandLine.arguments
  guard arguments.count > index else {
    throw BridgeError(code: "USAGE", message: "Missing argument <\(name)>.")
  }
  return arguments[index]
}

func pidArgument(_ index: Int) throws -> pid_t {
  guard let pid = pid_t(try argument(index, "pid")) else {
    throw BridgeError(code: "USAGE", message: "The pid must be an integer.")
  }
  return pid
}

/// Accessibility access must be granted to the responsible host application before the tree can be
/// read or driven. The `POSATO_AX_BRIDGE_ASSUME_UNTRUSTED` environment variable simulates a denied
/// grant so the CLI's failure path can be exercised without revoking the real permission.
func accessibilityTrusted() -> Bool {
  let options = [kAXTrustedCheckOptionPrompt.takeUnretainedValue() as String: false] as CFDictionary
  return AXIsProcessTrustedWithOptions(options)
    && ProcessInfo.processInfo.environment["POSATO_AX_BRIDGE_ASSUME_UNTRUSTED"] == nil
}

func requireAccessibilityTrust() throws {
  if !accessibilityTrusted() {
    throw BridgeError(
      code: "TCC_ACCESSIBILITY_DENIED",
      message: "Accessibility access is not granted to the application that runs this tool.")
  }
}

struct StatusMenuItem: Encodable {
  let title: String
  let enabled: Bool
}

struct StatusMenuResult: Encodable {
  let description: String
  let items: [StatusMenuItem]
  let opened: Bool?
  let chosen: Bool?
}

enum StatusMenu {
  static func attribute(_ element: AXUIElement, _ name: String) -> AnyObject? {
    var value: AnyObject?
    let status = AXUIElementCopyAttributeValue(element, name as CFString, &value)
    return status == .success ? value : nil
  }

  static func children(_ element: AXUIElement) -> [AXUIElement] {
    return attribute(element, kAXChildrenAttribute) as? [AXUIElement] ?? []
  }

  static func item(pid: pid_t) throws -> AXUIElement {
    let app = AXUIElementCreateApplication(pid)
    guard let bar = attribute(app, "AXExtrasMenuBar"),
      let first = children(bar as! AXUIElement).first
    else {
      throw BridgeError(code: "ELEMENT_NOT_FOUND", message: "The application shows no status item.")
    }
    return first
  }

  static func menuItems(_ statusItem: AXUIElement) -> [AXUIElement] {
    return children(statusItem).flatMap { children($0) }
  }

  static func run(pid: pid_t, mode: String, title: String?) throws -> StatusMenuResult {
    let statusItem = try item(pid: pid)
    var opened: Bool?
    var chosen: Bool?
    switch mode {
    case "open":
      let status = AXUIElementPerformAction(statusItem, kAXPressAction as CFString)
      opened = status == .success || status == .cannotComplete
    case "choose":
      guard let title,
        let target = menuItems(statusItem).first(where: {
          attribute($0, kAXTitleAttribute) as? String == title
        })
      else {
        throw BridgeError(code: "ELEMENT_NOT_FOUND", message: "No status menu item has that title.")
      }
      chosen = AXUIElementPerformAction(target, kAXPressAction as CFString) == .success
    default:
      break
    }
    let items = menuItems(statusItem).map { element in
      StatusMenuItem(
        title: attribute(element, kAXTitleAttribute) as? String ?? "",
        enabled: attribute(element, kAXEnabledAttribute) as? Bool ?? false)
    }
    return StatusMenuResult(
      description: attribute(statusItem, kAXDescriptionAttribute) as? String ?? "",
      items: items, opened: opened, chosen: chosen)
  }

  static func closeWindow(pid: pid_t) throws {
    let app = AXUIElementCreateApplication(pid)
    let windows = children(app).filter {
      attribute($0, kAXRoleAttribute) as? String == kAXWindowRole
    }
    let titled = windows.first(where: {
      attribute($0, kAXTitleAttribute) as? String == "Posato"
    })
    let main = titled ?? windows.first
    guard let window = main,
      let button = attribute(window, kAXCloseButtonAttribute)
    else {
      throw BridgeError(
        code: "DESKTOP_WINDOW_UNAVAILABLE", message: "The application shows no window to close.")
    }
    AXUIElementPerformAction(button as! AXUIElement, kAXPressAction as CFString)
  }

  /// Sets the main window's size and returns the size the window took, which the application may constrain.
  static func resizeWindow(pid: pid_t, width: Double, height: Double) throws -> [String: Double] {
    let app = AXUIElementCreateApplication(pid)
    let windows = children(app).filter {
      attribute($0, kAXRoleAttribute) as? String == kAXWindowRole
    }
    guard
      let window = windows.first(where: { attribute($0, kAXTitleAttribute) as? String == "Posato" })
        ?? windows.first
    else {
      throw BridgeError(
        code: "DESKTOP_WINDOW_UNAVAILABLE", message: "The application shows no window to resize.")
    }
    var size = CGSize(width: width, height: height)
    guard let value = AXValueCreate(.cgSize, &size),
      AXUIElementSetAttributeValue(window, kAXSizeAttribute as CFString, value) == .success
    else {
      throw BridgeError(code: "AX_ERROR", message: "The window refused the new size.")
    }
    let frame = Bridge.frame(window)
    return ["width": frame.w, "height": frame.h]
  }
}

do {
  let command = try argument(1, "command")
  switch command {
  case "permissions":
    emit([
      "accessibility": accessibilityTrusted(),
      "screenRecording": CGPreflightScreenCaptureAccess(),
    ])
  case "request-permissions":
    let options =
      [kAXTrustedCheckOptionPrompt.takeUnretainedValue() as String: true] as CFDictionary
    let accessibility = AXIsProcessTrustedWithOptions(options)
    let screen = CGRequestScreenCaptureAccess()
    emit(["accessibility": accessibility, "screenRecording": screen])
  case "windows":
    emit(Bridge.windows(pid: try pidArgument(2)))
  case "ocr":
    emit(try recognizeText(path: try argument(2, "png")))
  case "snapshot":
    try requireAccessibilityTrust()
    let pid = try pidArgument(2)
    let maxDepth = CommandLine.arguments.count > 3 ? Int(CommandLine.arguments[3]) ?? 64 : 64
    emit(try Bridge.snapshot(pid: pid, maxDepth: maxDepth))
  case "activate":
    try requireAccessibilityTrust()
    let pid = try pidArgument(2)
    guard !Bridge.windows(pid: pid).isEmpty else {
      throw BridgeError(
        code: "PROCESS_NOT_ALLOWED", message: "The addressed process owns no visible window.")
    }
    Bridge.activate(pid: pid)
    try Bridge.requireFrontmost(pid: pid)
    emit(["ok": true])
  case "scroll":
    try requireAccessibilityTrust()
    let pid = try pidArgument(2)
    try Bridge.scroll(
      pid: pid, path: try argument(3, "path"), forward: try argument(4, "direction") == "down")
    emit(["ok": true])
  case "press":
    try requireAccessibilityTrust()
    let pid = try pidArgument(2)
    try Bridge.press(try Bridge.resolve(pid: pid, path: try argument(3, "path")))
    emit(["ok": true])
  case "click":
    try requireAccessibilityTrust()
    let pid = try pidArgument(2)
    try Bridge.click(try Bridge.resolve(pid: pid, path: try argument(3, "path")))
    emit(["ok": true])
  case "type":
    try requireAccessibilityTrust()
    let pid = try pidArgument(2)
    let element = try Bridge.resolve(pid: pid, path: try argument(3, "path"))
    guard let data = Data(base64Encoded: try argument(4, "textBase64")),
      let text = String(data: data, encoding: .utf8)
    else {
      throw BridgeError(code: "USAGE", message: "The text must be base64-encoded UTF-8.")
    }
    let clear = (try? argument(5, "clear")) == "1"
    let submit = (try? argument(6, "submit")) == "1"
    let value = try Bridge.type(into: element, text: text, clear: clear, submit: submit, pid: pid)
    emit(["ok": "true", "value": value ?? ""])
  case "type-focused":
    try requireAccessibilityTrust()
    let pid = try pidArgument(2)
    guard let data = Data(base64Encoded: try argument(3, "textBase64")),
      let text = String(data: data, encoding: .utf8)
    else {
      throw BridgeError(code: "USAGE", message: "The text must be base64-encoded UTF-8.")
    }
    let clear = (try? argument(4, "clear")) == "1"
    let submit = (try? argument(5, "submit")) == "1"
    try Bridge.typeFocused(text, clear: clear, submit: submit, pid: pid)
    emit(["ok": true])
  case "key":
    try requireAccessibilityTrust()
    let pid = try pidArgument(2)
    let modifiers =
      CommandLine.arguments.count > 4
      ? CommandLine.arguments[4].split(separator: ",").map(String.init) : []
    let sessionFallback = (try? argument(5, "sessionFallback")) == "1"
    try Bridge.key(
      named: try argument(3, "key"), modifiers: modifiers, pid: pid,
      sessionFallback: sessionFallback)
    emit(["ok": true])
  case "status-menu":
    try requireAccessibilityTrust()
    let pid = try pidArgument(2)
    let mode = (try? argument(3, "mode")) ?? "read"
    let title = try? argument(4, "title")
    emit(try StatusMenu.run(pid: pid, mode: mode, title: title))
  case "close-window":
    try requireAccessibilityTrust()
    try StatusMenu.closeWindow(pid: try pidArgument(2))
    emit(["ok": true])
  case "resize-window":
    try requireAccessibilityTrust()
    let pid = try pidArgument(2)
    guard let width = Double(try argument(3, "width")),
      let height = Double(try argument(4, "height"))
    else {
      throw BridgeError(code: "USAGE", message: "The width and height must be numbers.")
    }
    emit(try StatusMenu.resizeWindow(pid: pid, width: width, height: height))
  case "swipe-back":
    try requireAccessibilityTrust()
    let pid = try pidArgument(2)
    try Bridge.swipeBack(pid: pid, complete: (try argument(3, "complete")) == "1")
    emit(["ok": true])
  default:
    throw BridgeError(code: "USAGE", message: "Unknown command '\(command)'.")
  }
} catch let error as BridgeError {
  fail(error)
} catch {
  fail(BridgeError(code: "AX_ERROR", message: "\(error)"))
}
