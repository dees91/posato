package app.posato.control.apple

import app.posato.control.core.ConfigurationKey
import app.posato.control.core.ControlException
import app.posato.control.core.ErrorCode
import app.posato.control.core.ProcessOutput
import app.posato.control.core.RunContext
import app.posato.control.core.Target
import java.nio.file.Files
import java.nio.file.Path
import java.time.Duration
import kotlin.io.path.exists
import kotlin.io.path.listDirectoryEntries

class XcodeBuild(
    private val context: RunContext
) {
    fun appProduct(target: Target): Path = context.layout.derivedData(
        target.id,
    ).resolve("Build").resolve("Products").resolve("$CONFIGURATION-${sdkSuffix(target)}").resolve("Posato.app")

    fun driverDerivedData(target: Target): Path = context.layout.derivedData("driver-${target.id}")

    enum class DriverState { MISSING, STALE, FRESH }

    fun driverState(target: Target): DriverState {
        val testRun = driverTestRun(target) ?: return DriverState.MISSING
        return if (Files.getLastModifiedTime(testRun).toMillis() <
            driverSourcesModifiedAt(context.layout.driverProject.parent)
        ) {
            DriverState.STALE
        } else {
            DriverState.FRESH
        }
    }

    fun driverTestRun(target: Target): Path? = driverDerivedData(target).resolve("Build").resolve("Products").takeIf { it.exists() }
        ?.listDirectoryEntries("*.xctestrun")?.maxByOrNull { Files.getLastModifiedTime(it) }

    fun buildApp(
        target: Target,
        udid: String?
    ): Path {
        val command = buildList {
            addAll(
                listOf("/usr/bin/xcodebuild", "-project", context.layout.iosProject.toString(), "-scheme", "iosApp", "-configuration", CONFIGURATION),
            )
            addAll(destination(target, udid))
            addAll(listOf("-derivedDataPath", context.layout.derivedData(target.id).toString()))
            addAll(signing(target))
            add("build")
        }
        run(command, "Building the iOS application")
        val product = appProduct(target)
        if (!product.exists()) {
            throw ControlException(
                ErrorCode.BUILD_FAILED,
                "xcodebuild finished but ${context.layout.relativize(product)} is missing.",
            )
        }
        return product
    }

    fun buildDriver(
        target: Target,
        udid: String?
    ): Path {
        val command = buildList {
            addAll(listOf("/usr/bin/xcodebuild", "-project", context.layout.driverProject.toString(), "-scheme", "PosatoDriver"))
            addAll(destination(target, udid))
            addAll(listOf("-derivedDataPath", driverDerivedData(target).toString()))
            addAll(signing(target))
            add("build-for-testing")
        }
        run(command, "Building the iOS driver")
        return driverTestRun(target)
            ?: throw ControlException(ErrorCode.BUILD_FAILED, "xcodebuild finished but no .xctestrun file was produced for the driver.")
    }

    fun testWithoutBuilding(
        testRun: Path,
        udid: String,
        resultBundle: Path,
        environment: Map<String, String>,
        log: Path,
        redact: (String) -> String = { it },
        timeout: Duration? = null,
    ): ProcessOutput {
        val command = listOf(
            "/usr/bin/xcodebuild",
            "test-without-building",
            "-xctestrun",
            testRun.toString(),
            "-destination",
            "id=$udid",
            "-resultBundlePath",
            resultBundle.toString(),
            "-only-testing:PosatoDriverUITests/DriverTests/testRunScenario",
        )
        val output = context.subprocess.run(
            command,
            environment = environment.mapKeys { (key, _) -> "TEST_RUNNER_$key" },
            timeout = timeout ?: TEST_TIMEOUT,
            keepOutputOnTimeout = true,
        )
        Files.createDirectories(log.parent)
        Files.writeString(log, redact(output.stdout + "\n--- stderr ---\n" + output.stderr))
        return output
    }

    private fun destination(
        target: Target,
        udid: String?
    ): List<String> = when (target) {
        Target.SIMULATOR -> {
            listOf("-destination", if (udid != null) "platform=iOS Simulator,id=$udid" else "generic/platform=iOS Simulator")
        }

        Target.DEVICE -> {
            listOf("-destination", "generic/platform=iOS")
        }

        Target.DESKTOP, Target.ANDROID, Target.LINUX, Target.WINDOWS -> {
            throw ControlException(ErrorCode.UNSUPPORTED_ON_TARGET, "xcodebuild builds only the iOS application.")
        }
    }

    private fun signing(target: Target): List<String> = when (target) {
        Target.SIMULATOR -> {
            listOf("CODE_SIGNING_ALLOWED=NO", "CODE_SIGNING_REQUIRED=NO")
        }

        Target.DEVICE -> {
            val team = context.configuration.require(
                ConfigurationKey.DEVELOPMENT_TEAM,
                ErrorCode.DEVELOPMENT_TEAM_MISSING,
                "Signing for a physical iPhone",
            )
            listOf("-allowProvisioningUpdates", "DEVELOPMENT_TEAM=$team", "CODE_SIGN_STYLE=Automatic") + teamKeyAuthentication()
        }

        Target.DESKTOP, Target.ANDROID, Target.LINUX, Target.WINDOWS -> {
            emptyList()
        }
    }

    /**
     * The App Store Connect team key that `posato-provisioning` uses, when it is configured, so that automatic signing
     * can reissue the team profile after an App ID gains a capability (`SYNC-028`: Push Notifications) on a Mac whose
     * Xcode holds no account. Without the key, Xcode signs with the profiles it already has.
     */
    private fun teamKeyAuthentication(): List<String> {
        val configuration = context.configuration
        val keyId = configuration.value(ConfigurationKey.ASC_KEY_ID) ?: return emptyList()
        val issuerId = configuration.value(ConfigurationKey.ASC_ISSUER_ID) ?: return emptyList()
        val keyPath = configuration.value(ConfigurationKey.ASC_PRIVATE_KEY_PATH) ?: return emptyList()
        return listOf(
            "-authenticationKeyPath",
            keyPath.replaceFirst(Regex("^~"), System.getProperty("user.home")),
            "-authenticationKeyID",
            keyId,
            "-authenticationKeyIssuerID",
            issuerId,
        )
    }

    private fun run(
        command: List<String>,
        what: String
    ) {
        val output = context.subprocess.run(command, workingDirectory = context.layout.root, timeout = BUILD_TIMEOUT)
        if (!output.succeeded) {
            val errors = output.stdout.lines().filter { it.contains("error:") || it.contains("** BUILD FAILED") }.takeLast(ERROR_LINES)
            throw ControlException(
                ErrorCode.BUILD_FAILED,
                "$what failed with exit code ${output.exitCode}.\n" + errors.joinToString("\n"),
                "Rerun with --verbose to keep the full xcodebuild transcript.",
            )
        }
    }

    companion object {
        private const val CONFIGURATION = "Debug"
        private const val ERROR_LINES = 12
        private val BUILD_TIMEOUT: Duration = Duration.ofMinutes(30)

        /** How long a driver run may take when its caller names no limit. */
        val TEST_TIMEOUT: Duration = Duration.ofMinutes(15)
    }
}

private fun sdkSuffix(target: Target): String = if (target == Target.DEVICE) "iphoneos" else "iphonesimulator"

/** The newest modification time among the driver project's tracked inputs (sources, project, scheme). */
private fun driverSourcesModifiedAt(root: Path): Long = Files.walk(root).use { paths ->
    paths.filter { path -> Files.isRegularFile(path) && path.none { it.toString() == "xcuserdata" } }
        .mapToLong { path -> Files.getLastModifiedTime(path).toMillis() }
        .max()
        .orElse(0L)
}
