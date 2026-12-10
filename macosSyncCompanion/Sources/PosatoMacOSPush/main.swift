import AppKit
import CloudKit
import os

// The Posato push listener (SYNC-028, ADR 0007 amendment). The resident Posato process starts it with private pipes
// and keeps it for as long as it runs. It registers for remote notifications and tells its parent, one line each:
//
//   registered | unavailable   the outcome of the registration
//   changed                    the workspace zone's subscription fired
//   subscribed | not-subscribed  the outcome of a `subscribe` line from the parent
//
// It reads only `subscribe` lines and the end of its input, which means the parent is gone, and then exits. It
// holds the iCloud container and push entitlements and no Keychain access group; it never reads a record, a key,
// or an account identifier, so a forged line on its output can only start an extra exchange in the parent.

enum PushListener {
  static let containerIdentifier = "iCloud.app.posato.sync"
  static let zoneName = "PosatoSyncV1"
  static let subscriptionIdentifier = "posato-sync-v1-zone"
  static let maximumInputLineBytes = 64
  /// Names events only, never an identifier or a record, so verification can time a push in the unified log.
  static let log = Logger(subsystem: "app.posato.macos.push", category: "push")
}

final class ParentChannel: @unchecked Sendable {
  private let lock = NSLock()

  func send(_ line: String) {
    lock.lock()
    defer { lock.unlock() }
    FileHandle.standardOutput.write(Data((line + "\n").utf8))
  }
}

@MainActor
final class PushListenerDelegate: NSObject, NSApplicationDelegate {
  private let parent = ParentChannel()
  private let container = CKContainer(identifier: PushListener.containerIdentifier)

  func applicationDidFinishLaunching(_ notification: Notification) {
    readParentInput()
    NSApplication.shared.registerForRemoteNotifications()
  }

  func application(
    _ application: NSApplication,
    didRegisterForRemoteNotificationsWithDeviceToken deviceToken: Data
  ) {
    PushListener.log.notice("Posato push registered")
    parent.send("registered")
  }

  func application(
    _ application: NSApplication,
    didFailToRegisterForRemoteNotificationsWithError error: any Error
  ) {
    PushListener.log.notice("Posato push registration failed")
    parent.send("unavailable")
  }

  func application(
    _ application: NSApplication,
    didReceiveRemoteNotification userInfo: [String: Any]
  ) {
    let notification = CKNotification(fromRemoteNotificationDictionary: userInfo)
    guard notification?.subscriptionID == PushListener.subscriptionIdentifier else {
      return
    }
    PushListener.log.notice("Posato push received")
    parent.send("changed")
  }

  /// Saves the account-wide subscription of the workspace zone. The identifier is fixed, so every device saves the
  /// same subscription and a repeated save changes nothing.
  private func subscribe() {
    let zoneID = CKRecordZone.ID(
      zoneName: PushListener.zoneName, ownerName: CKCurrentUserDefaultName)
    let subscription = CKRecordZoneSubscription(
      zoneID: zoneID,
      subscriptionID: PushListener.subscriptionIdentifier
    )
    let notificationInfo = CKSubscription.NotificationInfo()
    notificationInfo.shouldSendContentAvailable = true
    subscription.notificationInfo = notificationInfo
    let operation = CKModifySubscriptionsOperation(
      subscriptionsToSave: [subscription],
      subscriptionIDsToDelete: nil
    )
    operation.qualityOfService = .utility
    let parent = self.parent
    operation.modifySubscriptionsResultBlock = { result in
      switch result {
      case .success:
        PushListener.log.notice("Posato push subscribed")
        parent.send("subscribed")
      case .failure:
        PushListener.log.notice("Posato push subscription failed")
        parent.send("not-subscribed")
      }
    }
    container.privateCloudDatabase.add(operation)
  }

  private func readParentInput() {
    Thread.detachNewThread { [weak self] in
      while let line = readLine(strippingNewline: true) {
        guard line.utf8.count <= PushListener.maximumInputLineBytes, line == "subscribe" else {
          continue
        }
        Task { @MainActor in self?.subscribe() }
      }
      exit(EXIT_SUCCESS)
    }
  }
}

guard CommandLine.arguments.count == 1 else {
  exit(EXIT_FAILURE)
}
// Top-level code runs on the main thread; the application and its delegate are main-actor isolated.
MainActor.assumeIsolated {
  let application = NSApplication.shared
  let delegate = PushListenerDelegate()
  application.delegate = delegate
  application.setActivationPolicy(.prohibited)
  application.run()
}
