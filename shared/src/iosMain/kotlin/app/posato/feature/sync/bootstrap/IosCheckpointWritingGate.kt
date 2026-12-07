package app.posato.feature.sync.bootstrap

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

/**
 * `identifierForVendor`, which a backup restore to another iPhone does not carry; null before first unlock. Used only
 * through [checkpointDeviceMarker], never stored.
 */
internal fun iosVendorId(): String? {
    return UIDevice.currentDevice.identifierForVendor?.UUIDString
}
