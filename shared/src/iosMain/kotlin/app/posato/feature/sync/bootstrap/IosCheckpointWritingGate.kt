package app.posato.feature.sync.bootstrap

import app.posato.feature.sync.domain.CompactionPolicy
import platform.Foundation.NSBundle
import platform.Foundation.NSProcessInfo
import platform.UIKit.UIDevice
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.Platform

/**
 * The release gate on iOS: the app's marketing version, or a debug Kotlin binary launched with
 * [CheckpointWritingGate.VERIFICATION_SWITCH] set to `1` (a verification build; App Store builds are release binaries).
 */
@OptIn(ExperimentalNativeApi::class)
internal fun iosCheckpointWritingAllowed(): Boolean {
    val version = NSBundle.mainBundle.objectForInfoDictionaryKey("CFBundleShortVersionString") as? String
    val switched = Platform.isDebugBinary &&
        NSProcessInfo.processInfo.environment[CheckpointWritingGate.VERIFICATION_SWITCH] == CheckpointWritingGate.SWITCHED_ON
    return CheckpointWritingGate.allows(version, switched)
}

/** The compaction policy on iOS: the verification policy only in a debug Kotlin binary launched with its switch. */
@OptIn(ExperimentalNativeApi::class)
internal fun iosCompactionPolicy(): CompactionPolicy {
    val switched = Platform.isDebugBinary &&
        NSProcessInfo.processInfo.environment[CompactionPolicy.VERIFICATION_SWITCH] == CheckpointWritingGate.SWITCHED_ON
    return if (switched) CompactionPolicy.VERIFICATION else CompactionPolicy.DEFAULT
}

/**
 * The app's unified-log writer for sync diagnostics, set once at launch. NSLog would redact the line as `<private>`
 * in the system log of a connected iPhone, so the app logs it as public text; the line names only the outcome and
 * counters ([AppleCheckpointWriting]).
 */
var syncDiagnosticLog: ((String) -> Unit)? = null

/** Writes the checkpoint writing step's diagnostic line through [syncDiagnosticLog], or nowhere before it is set. */
internal fun iosCheckpointWritingDiagnostic(line: String) {
    syncDiagnosticLog?.invoke(line)
}

/**
 * `identifierForVendor`, which a backup restore to another iPhone does not carry; null before first unlock. Used only
 * through [checkpointDeviceMarker], never stored.
 */
internal fun iosVendorId(): String? {
    return UIDevice.currentDevice.identifierForVendor?.UUIDString
}
