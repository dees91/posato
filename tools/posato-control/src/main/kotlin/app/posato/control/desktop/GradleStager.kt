package app.posato.control.desktop

import app.posato.control.core.ConfigurationKey
import app.posato.control.core.ErrorCode
import app.posato.control.core.RepoLayout
import app.posato.control.core.RunContext
import java.time.Duration

class GradleStager(
    private val context: RunContext
) {
    fun stage(
        signingIdentity: String?,
        verify: Boolean,
        verificationSeams: Boolean = false,
        updateFeed: Boolean = false,
    ) {
        val identity = signingIdentity ?: context.configuration.value(ConfigurationKey.MACOS_SIGNING_IDENTITY)
        val syncProfile = context.configuration.value(ConfigurationKey.MACOS_SYNC_PROVISIONING_PROFILE)
        val command = buildList {
            add(context.layout.gradlew.toString())
            add(":desktopApp:stageMacOsDevelopmentPackage")
            if (verify) add(":desktopApp:verifyMacOsDevelopmentPackaging")
            add("--console=plain")
            // A directory of its own, which `./gradlew quality` and its ad-hoc signing leave alone.
            add("-PposatoMacOsDevelopmentPackageName=${RepoLayout.STAGED_PACKAGE_DIRECTORY}")
            if (identity != null) add("-PposatoMacOsSigningIdentity=$identity")
            // An Apple Development identity needs the untracked app.posato.macos.sync profile or packaging fails closed.
            if (syncProfile != null) add("-PposatoMacOsSyncProvisioningProfile=$syncProfile")
            if (verificationSeams) add("-PposatoMacOsVerificationSeams=true")
            if (updateFeed) {
                // Nothing listens on the discard port, so a check finds no update; the key verifies no real archive.
                add("-PposatoMacOsUpdateFeedUrl=$GUIDE_FEED_URL")
                add("-PposatoMacOsUpdatePublicKey=$GUIDE_FEED_KEY")
            }
        }
        context.subprocess.run(command, workingDirectory = context.layout.root, timeout = GRADLE_TIMEOUT)
            .requireSuccess(
                ErrorCode.BUILD_FAILED,
                "Staging the desktop package",
                "Run ./gradlew :desktopApp:stageMacOsDevelopmentPackage -PposatoMacOsDevelopmentPackageName=" +
                    "${RepoLayout.STAGED_PACKAGE_DIRECTORY} manually to inspect the failure.",
            )
    }

    private companion object {
        const val GUIDE_FEED_URL = "http://127.0.0.1:9/appcast-test.xml"

        /** 32 zero bytes: a well-formed EdDSA public key that no release is signed with. */
        const val GUIDE_FEED_KEY = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA="
        val GRADLE_TIMEOUT: Duration = Duration.ofMinutes(20)
    }
}
