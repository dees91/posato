package app.posato.control.cli

import app.posato.control.android.AndroidBackend
import app.posato.control.android.AndroidDevice
import app.posato.control.android.AndroidGrants
import app.posato.control.apple.DEFAULT_SYSTEM_LOG_PROCESSES
import app.posato.control.apple.Devicectl
import app.posato.control.apple.PhysicalDevice
import app.posato.control.apple.Simctl
import app.posato.control.apple.SimulatorDevice
import app.posato.control.backend.BuildOptions
import app.posato.control.backend.BuildResult
import app.posato.control.backend.LaunchOptions
import app.posato.control.backend.LaunchResult
import app.posato.control.backend.StatusResult
import app.posato.control.core.ControlException
import app.posato.control.core.ControlJson
import app.posato.control.core.ErrorCode
import app.posato.control.core.Target
import app.posato.control.guide.GuideLanguage
import app.posato.control.linux.LinuxBackend
import app.posato.control.windows.WindowsBackend
import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.parameters.options.associate
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.flag
import com.github.ajalt.clikt.parameters.options.multiple
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.options.split
import com.github.ajalt.clikt.parameters.options.validate
import com.github.ajalt.clikt.parameters.types.choice
import com.github.ajalt.clikt.parameters.types.path
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonElement

class BuildCommand : ControlCommand("build", "Build the application for the target (desktop: staged package; iOS: xcodebuild).") {
    override val hostDesktopAllowed = true
    override val mainCheckoutAllowed = true

    private val signingIdentity by option("--signing-identity", help = "macOS signing identity override for the staged package.")
    private val verify by option("--verify", help = "Run the strict desktop packaging verification after staging.").flag()
    private val driver by option("--driver", help = "Also build the iOS XCUITest driver for the target.").flag()
    private val verificationSeams by option(
        "--verification-seams",
        help = "Desktop: build the development package with the verification-only zone seams, for iCloud fixture runs only.",
    ).flag()
    private val updateFeed by option(
        "--update-feed",
        help = "Desktop: embed a loopback update feed that serves nothing, so About shows Check for Updates… for the update guide's screen.",
    ).flag()

    private val windowsVersion by option(
        "--windows-version",
        help = "Windows: package this major.minor.patch version instead of the app's, such as a higher one for a major-upgrade check.",
    ).validate { require(Regex("""\d+\.\d+\.\d+""").matches(it)) { "use major.minor.patch, such as 1.6.0" } }

    override fun execute(session: Session): JsonElement {
        val backend = session.backend()
        windowsVersion?.let { version ->
            if (backend !is WindowsBackend) {
                throw ControlException(ErrorCode.UNSUPPORTED_ON_TARGET, "--windows-version applies to the windows target.")
            }
            backend.packageVersion = version
        }
        return ControlJson.pretty.encodeToJsonElement(
            BuildResult.serializer(),
            backend.build(BuildOptions(signingIdentity, verify, driver, verificationSeams, updateFeed)),
        )
    }
}

class InstallCommand : ControlCommand("install", "Install the built application on the simulator, device, Android, or the Linux or Windows clone.") {
    private val grants by option(
        "--grants",
        help = "Android: all (every grant, as for unattended runs), settings (only the Settings-page grants; " +
            "onboarding raises the VPN, notification, and battery requests), or none.",
    ).choice(AndroidGrants.choices)
    private val packageFile by option(
        "--package",
        help = "Android, Linux, or Windows: install this built APK, .deb, or .msi, such as a release candidate, instead of the development build.",
    ).path(mustExist = true, canBeDir = false)

    override fun execute(session: Session): JsonElement {
        val backend = session.backend()
        packageFile?.let { file ->
            when (backend) {
                is AndroidBackend -> backend.packageFile = file
                is LinuxBackend -> backend.packageFile = file
                is WindowsBackend -> backend.packageFile = file
                else -> throw ControlException(ErrorCode.UNSUPPORTED_ON_TARGET, "--package applies to the android, linux, and windows targets.")
            }
        }
        grants?.let { chosen ->
            if (backend !is AndroidBackend) throw ControlException(ErrorCode.UNSUPPORTED_ON_TARGET, "--grants applies to the android target.")
            backend.grants = chosen
        }
        return ControlJson.pretty.encodeToJsonElement(StatusResult.serializer(), backend.install())
    }
}

class LaunchCommand : ControlCommand("launch", "Launch the application and track its process.") {
    private val fresh by option("--fresh", help = "Reset the application state before launching.").flag()
    private val captureLogs by option(
        "--capture-logs",
        help = "Keep a console attachment (device) or capture stdout/stderr (desktop, simulator).",
    ).flag()
    private val build by option("--build", help = "Build (and install) before launching.").flag()
    private val arguments by option("--arg", help = "Launch argument; repeatable.").multiple()
    private val environment by option("--env", help = "Launch environment variable KEY=VALUE; repeatable.").associate()
    private val systemLog by option(
        "--system-log",
        help = "Device: also keep the iPhone system log lines of --system-log-process while the application runs.",
    ).flag()
    private val systemLogProcesses by option(
        "--system-log-process",
        help = "Comma-separated processes whose system log lines are kept (default: Posato,cloudd).",
    ).split(",")
    private val adopt by option(
        "--adopt",
        help = "Desktop in a VM: track the one running instance instead of starting one, such as the build an update relaunched.",
    ).flag()
    private val language by option(
        "--language",
        help = "Start Posato in this shipped language, such as pl, while the system stays English; en returns it to the system language.",
    )

    override fun execute(session: Session): JsonElement {
        if (adopt && session.target() != Target.DESKTOP) {
            throw ControlException(ErrorCode.UNSUPPORTED_ON_TARGET, "--adopt applies to the desktop target only.")
        }
        val processes = systemLogProcesses(session.target())
        val options = LaunchOptions(fresh, captureLogs, build, arguments, environment, adopt, processes)
            .withLanguage(session.target(), language?.let { GuideLanguage.one(it).localeId })
        return ControlJson.pretty.encodeToJsonElement(LaunchResult.serializer(), session.backend().launch(options))
    }

    /** The processes `--system-log` keeps, or null without it; the option applies to the device alone. */
    private fun systemLogProcesses(target: Target): List<String>? {
        val problem = when {
            systemLog && target != Target.DEVICE -> "--system-log applies to the device target only."
            systemLogProcesses != null && !systemLog -> "--system-log-process needs --system-log."
            else -> null
        }
        if (problem != null) throw ControlException(ErrorCode.UNSUPPORTED_ON_TARGET, problem)
        return (systemLogProcesses ?: DEFAULT_SYSTEM_LOG_PROCESSES).takeIf { systemLog }
    }
}

class TerminateCommand : ControlCommand("terminate", "Terminate the application process this tool started.") {
    override fun execute(session: Session): JsonElement =
        ControlJson.pretty.encodeToJsonElement(StatusResult.serializer(), session.backend().terminate())
}

class StatusCommand : ControlCommand("status", "Report installation, process, and signing state for the target.") {
    override fun execute(session: Session): JsonElement =
        ControlJson.pretty.encodeToJsonElement(StatusResult.serializer(), session.backend().status())
}

@Serializable
data class DeviceInventory(
    val simulators: List<SimulatorDevice>,
    val devices: List<PhysicalDevice>,
    /** Android phones and emulators adb lists, with their state (`device`, `unauthorized`, `offline`). */
    val android: List<AndroidListing> = emptyList(),
)

@Serializable
data class AndroidListing(
    val serial: String,
    val state: String,
    val model: String? = null,
)

class DevicesCommand : CliktCommand(name = "devices") {
    override fun help(context: Context): String = "List, boot, or shut down simulators and list paired iPhones and Android devices."

    override fun run() = Unit
}

class DevicesListCommand : ControlCommand("list", "List available simulators, paired iPhones, and Android devices.") {
    override val mainCheckoutAllowed = true

    override fun execute(session: Session): JsonElement {
        val adb = session.context.subprocess.run(listOf(AndroidDevice.ADB, "devices", "-l")).stdout
        val inventory = DeviceInventory(Simctl(session.context).listDevices(), Devicectl(session.context).listDevices(), parseAdbDevices(adb))
        return ControlJson.pretty.encodeToJsonElement(DeviceInventory.serializer(), inventory)
    }
}

class DevicesBootCommand : ControlCommand("boot", "Boot a simulator (the configured one, or by --device-type name).") {
    private val deviceType by option("--device-type", help = "Simulator name, e.g. \"iPhone 17\".")

    override fun execute(session: Session): JsonElement {
        val simctl = Simctl(session.context)
        val devices = simctl.listDevices()
        val name = deviceType ?: session.options.udid ?: session.configuration.value(app.posato.control.core.ConfigurationKey.SIMULATOR)
        val chosen = if (name != null) {
            devices.firstOrNull { it.name == name || it.udid == name }
                ?: throw ControlException(
                    ErrorCode.NO_BOOTED_SIMULATOR,
                    "No available simulator is named '$name'.",
                    "Run `posato-control devices list`.",
                )
        } else {
            devices.firstOrNull { it.state == "Booted" } ?: devices.firstOrNull { it.name.startsWith("iPhone") } ?: devices.firstOrNull()
                ?: throw ControlException(ErrorCode.NO_BOOTED_SIMULATOR, "No iOS simulator is available.", "Install an iOS runtime in Xcode.")
        }
        simctl.boot(chosen.udid)
        return ControlJson.pretty.encodeToJsonElement(
            ListSerializer(SimulatorDevice.serializer()),
            simctl.listDevices().filter {
                it.state == "Booted"
            },
        )
    }
}

class DevicesShutdownCommand : ControlCommand("shutdown", "Shut down every booted simulator.") {
    override fun execute(session: Session): JsonElement {
        val simctl = Simctl(session.context)
        simctl.listDevices().filter { it.state == "Booted" }.forEach { simctl.shutdown(it.udid) }
        return ControlJson.pretty.encodeToJsonElement(ListSerializer(SimulatorDevice.serializer()), simctl.listDevices())
    }
}

/** `adb devices -l`: a header, then one line per device with its serial, state, and `key:value` details. */
internal fun parseAdbDevices(output: String): List<AndroidListing> = output.lines().drop(1).mapNotNull { line ->
    val fields = line.trim().split(Regex("\\s+"))
    if (fields.size < 2) return@mapNotNull null
    AndroidListing(fields[0], fields[1], fields.firstOrNull { it.startsWith("model:") }?.substringAfter("model:"))
}
