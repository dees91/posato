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

/**
 * The Mac's platform UUID (`IOPlatformUUID`), which Migration Assistant and backups do not carry to another Mac; null
 * off macOS or when it cannot be read. Used only through [checkpointDeviceMarker], never stored.
 */
internal fun macPlatformUuid(): String? {
    if (!System.getProperty("os.name").orEmpty().startsWith("Mac")) return null
    return runCatching {
        val process = ProcessBuilder("/usr/sbin/ioreg", "-rd1", "-c", "IOPlatformExpertDevice").redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().use { reader -> reader.readText() }
        process.waitFor()
        PLATFORM_UUID.find(output)?.groupValues?.get(1)
    }.getOrNull()
}

private val PLATFORM_UUID = Regex(""""IOPlatformUUID" = "([0-9A-Fa-f-]{36})"""")
