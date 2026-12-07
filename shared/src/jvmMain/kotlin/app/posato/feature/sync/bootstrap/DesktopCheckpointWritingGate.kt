package app.posato.feature.sync.bootstrap

import app.posato.feature.sync.macos.applicationBundleRoot
import app.posato.feature.sync.macos.verification.hasVerificationSeams

/**
 * The release gate on the Mac: the packaged version, or a package carrying the verification seams, which release
 * packaging refuses, launched with [CheckpointWritingGate.VERIFICATION_SWITCH] set to `1`.
 */
internal fun desktopCheckpointWritingAllowed(): Boolean {
    val switched = System.getenv(CheckpointWritingGate.VERIFICATION_SWITCH) == CheckpointWritingGate.SWITCHED_ON &&
        runCatching { hasVerificationSeams(applicationBundleRoot()) }.getOrDefault(false)
    return CheckpointWritingGate.allows(System.getProperty("jpackage.app-version"), switched)
}
