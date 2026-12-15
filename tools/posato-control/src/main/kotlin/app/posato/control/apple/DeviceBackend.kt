package app.posato.control.apple

import app.posato.control.backend.Backend
import app.posato.control.backend.BuildOptions
import app.posato.control.backend.BuildResult
import app.posato.control.backend.Evidence
import app.posato.control.backend.Interaction
import app.posato.control.backend.LaunchOptions
import app.posato.control.backend.LaunchResult
import app.posato.control.backend.Lifecycle
import app.posato.control.backend.LogsResult
import app.posato.control.backend.ResetPlan
import app.posato.control.backend.StatusResult
import app.posato.control.core.ConfigurationKey
import app.posato.control.core.ConfigurationSource
import app.posato.control.core.ControlException
import app.posato.control.core.ControlJson
import app.posato.control.core.ErrorCode
import app.posato.control.core.LaunchedProcess
import app.posato.control.core.RunContext
import app.posato.control.core.RunState
import app.posato.control.core.RunStateStore
import app.posato.control.core.Target
import app.posato.control.core.TrackedProcess
import app.posato.control.model.Actions
import app.posato.control.model.DoctorCheck
import app.posato.control.model.LaunchConfiguration
import app.posato.control.model.Scenario
import app.posato.control.model.Severity
import app.posato.control.model.Step
import kotlinx.serialization.SerializationException
import java.io.IOException
import java.nio.file.Path
import java.time.Duration
import java.time.Instant
import kotlin.io.path.exists
import kotlin.io.path.readLines
import kotlin.io.path.readText
import kotlin.streams.asSequence

class DeviceSession(
    private val context: RunContext,
    val devicectl: Devicectl,
    private val explicitUdid: String?,
) {
    private var resolved: PhysicalDevice? = null

    /** The phone `--udid` names, else `posato.control.device`, else null for the first connected phone. */
    val preference: String?
        get() = explicitUdid ?: context.configuration.value(ConfigurationKey.DEVICE)

    fun udid(): String = device().udid

    /** The selected, connected phone; its [PhysicalDevice.hardwareUdid] addresses lockdown tools. */
    fun device(): PhysicalDevice {
        resolved?.let { return it }
        val preference = preference
        val devices = devicectl.listDevices()
        val chosen = selectDevice(preference, devices) ?: throw missingDevice(preference, devices)
        if (!chosen.connected) {
            throw ControlException(
                ErrorCode.NO_CONNECTED_DEVICE,
                "The device '${chosen.name}' is ${if (chosen.overNetwork) NETWORK_ONLY else "paired but not connected"}.",
                CONNECT_HINT,
            )
        }
        return chosen.also { resolved = it }
    }

    private fun missingDevice(
        preference: String?,
        devices: List<PhysicalDevice>
    ): ControlException {
        if (preference != null) return unmatchedDevice(preference)
        val networkOnly = networkOnlyDevices(devices)
        return if (networkOnly.isEmpty()) {
            ControlException(ErrorCode.NO_CONNECTED_DEVICE, "No iPhone is connected.", "Connect and unlock the iPhone, then trust this Mac.")
        } else {
            ControlException(ErrorCode.NO_CONNECTED_DEVICE, "No iPhone is connected: ${describeNetworkOnly(networkOnly)}.", CONNECT_HINT)
        }
    }

    fun isInstalled(udid: String): Boolean = devicectl.installedBundles(udid).contains(IOS_BUNDLE_ID)
}

private const val NETWORK_ONLY = "paired over the network only; posato-control needs a cable"
private const val CONNECT_HINT = "Connect the iPhone to this Mac with a cable, unlock it, and trust this Mac if it asks."

/**
 * The phone [preference] names by CoreDevice identifier, hardware UDID, or name; without one, the first connected
 * phone.
 */
internal fun selectDevice(
    preference: String?,
    devices: List<PhysicalDevice>,
): PhysicalDevice? = if (preference != null) {
    matchingDevices(preference, devices).firstOrNull()
} else {
    devices.firstOrNull { it.connected }
}

/** Every phone [preference] names; more than one when phones share a name, which only a UDID tells apart. */
private fun matchingDevices(
    preference: String,
    devices: List<PhysicalDevice>,
): List<PhysicalDevice> = devices.filter { it.udid == preference || it.hardwareUdid == preference || it.name == preference }

/**
 * The one phone [preference] names, for a flow that must not act on another: a name that several paired phones share
 * is refused. Later steps take the phone's [PhysicalDevice.udid], since its name may match another phone by then.
 */
internal fun onlyDevice(
    preference: String,
    devices: List<PhysicalDevice>,
): PhysicalDevice {
    val matches = matchingDevices(preference, devices)
    return matches.singleOrNull() ?: throw if (matches.isEmpty()) {
        unmatchedDevice(preference)
    } else {
        ControlException(
            ErrorCode.PRECONDITION_NOT_MET,
            "This flow needs one named iPhone, and ${matches.size} paired phones match '$preference'.",
            "Name it by its UDID, with --udid or posato.control.device; `posato-control devices list` prints it.",
        )
    }
}

private fun unmatchedDevice(preference: String) =
    ControlException(ErrorCode.NO_CONNECTED_DEVICE, "No paired device matches '$preference'.", "Run `posato-control devices list`.")

/** `device.connected` for the phone [preference] names, so `doctor -t device --udid <id>` checks that phone. */
internal fun deviceConnectionCheck(
    preference: String?,
    devices: List<PhysicalDevice>,
): DoctorCheck {
    val chosen = selectDevice(preference, devices)
    return when {
        chosen != null && chosen.connected -> {
            DoctorCheck.pass("device.connected", "Connected: ${chosen.model ?: "iPhone"} on iOS ${chosen.osVersion ?: "?"}.")
        }

        chosen != null -> {
            val state = if (chosen.overNetwork) NETWORK_ONLY else "paired but not connected"
            DoctorCheck.fail("device.connected", "The device '${chosen.name}' is $state.", CONNECT_HINT, Severity.WARN)
        }

        preference != null -> {
            DoctorCheck.fail("device.connected", "No paired device matches '$preference'.", "Run `posato-control devices list`.", Severity.WARN)
        }

        else -> {
            val networkOnly = networkOnlyDevices(devices)
            val reason = if (networkOnly.isEmpty()) "" else ": ${describeNetworkOnly(networkOnly)}"
            DoctorCheck.fail("device.connected", "No iPhone is connected (${devices.size} paired)$reason.", CONNECT_HINT, Severity.WARN)
        }
    }
}

/**
 * Paired devices that devicectl reaches only over the network, which the driver cannot use. devicectl omits the
 * transport of an unplugged or switched-off iPhone, which therefore reads as not connected rather than network-only.
 */
internal fun networkOnlyDevices(devices: List<PhysicalDevice>): List<PhysicalDevice> = devices.filter { it.paired && it.overNetwork && !it.connected }

private fun describeNetworkOnly(devices: List<PhysicalDevice>): String = devices.joinToString("; ") { device -> "'${device.name}' is $NETWORK_ONLY" }

class DeviceLifecycle(
    private val context: RunContext,
    private val session: DeviceSession,
    private val xcodeBuild: XcodeBuild,
    private val stateStore: RunStateStore,
    private val evidence: Evidence,
) : Lifecycle {
    override fun doctor(): List<DoctorCheck> {
        StrayReaders(context).stop()
        return DeviceDoctor(context, session).checks(driverCheck())
    }

    /**
     * Runs the driver once without touching Posato, which makes iOS enable UI automation. A locked iPhone, or one
     * waiting for its XCTest passcode after a restart, then shows here at the start of a session instead of failing
     * the first interaction an hour later (release 1.4 retro). It takes the driver's start-up time, about 6 to 12 s,
     * and brings the XCTest runner to the front briefly, so it runs only for an explicit `doctor -t device`.
     */
    override fun automationProbe(): List<DoctorCheck> {
        if (xcodeBuild.driverState(Target.DEVICE) != XcodeBuild.DriverState.FRESH) {
            return listOf(
                DoctorCheck.unknown(
                    "device.automation",
                    "Not probed: the device driver is not built from its current sources.",
                    "Run `build -t device --driver`, then `doctor -t device` again.",
                ),
            )
        }
        return try {
            // The probe reads the appearance on the way: in Light the Screen Time passcode keypad is unreadable to
            // XCUITest on iOS 26.5, and a run that forgot to restore the mode changes every capture after it.
            val probe = Scenario(launch = LaunchConfiguration(skip = true), steps = listOf(Step(action = Actions.APPEARANCE)))
            val run = IosDriverRunner(context, xcodeBuild, Target.DEVICE).run(probe, session.udid(), IOS_BUNDLE_ID, PROBE_TIMEOUT)
            listOf(DoctorCheck.pass("device.automation", "The test iPhone accepts UI automation."), appearanceCheck(run))
        } catch (exception: ControlException) {
            val locked = exception.code == ErrorCode.DEVICE_AUTOMATION_LOCKED
            listOf(
                DoctorCheck.fail(
                    "device.automation",
                    if (locked) {
                        "DEVICE_AUTOMATION_LOCKED: the test iPhone is locked or waits for its XCTest passcode."
                    } else {
                        exception.message ?: exception.code.name
                    },
                    if (locked) "Unlock the iPhone, enter its passcode if it asks, and run `doctor -t device` again." else exception.hint,
                    Severity.WARN,
                ),
            )
        }
    }

    private fun appearanceCheck(run: DriverRun): DoctorCheck = try {
        val report = AppearanceReport.read(context.layout.root, run.result)
        DoctorCheck.pass("device.appearance", "The system appearance is ${report.after}.")
    } catch (exception: ControlException) {
        DoctorCheck.fail("device.appearance", exception.message ?: "The appearance is unreadable.", "Run `appearance -t device`.", Severity.INFO)
    }

    private fun driverCheck(): DoctorCheck = when (xcodeBuild.driverState(Target.DEVICE)) {
        XcodeBuild.DriverState.FRESH -> DoctorCheck.pass("device.driver", "The device driver is built and up to date.")

        XcodeBuild.DriverState.STALE -> DoctorCheck.fail(
            "device.driver",
            "The device driver build is older than its sources.",
            "Run `build -t device --driver`; interaction commands rebuild it on demand.",
            Severity.WARN,
        )

        XcodeBuild.DriverState.MISSING -> DoctorCheck.fail(
            "device.driver",
            "The device driver is not built yet.",
            "Run `build -t device --driver`; interaction commands build it on demand.",
            Severity.INFO,
        )
    }

    override fun build(options: BuildOptions): BuildResult {
        val started = System.currentTimeMillis()
        val app = xcodeBuild.buildApp(Target.DEVICE, null)
        val driver = if (options.driver) xcodeBuild.buildDriver(Target.DEVICE, null) else null
        return BuildResult(
            context.layout.relativize(app),
            "development",
            driver?.let { context.layout.relativize(it) },
            System.currentTimeMillis() - started,
        )
    }

    override fun install(): StatusResult {
        val udid = session.udid()
        val app = xcodeBuild.appProduct(Target.DEVICE)
        if (!app.exists()) {
            throw ControlException(
                ErrorCode.APP_NOT_STAGED,
                "No device build at ${context.layout.relativize(app)}.",
                "Run `posato-control build -t device` first.",
            )
        }
        session.devicectl.install(udid, app)
        return status()
    }

    override fun launch(options: LaunchOptions): LaunchResult {
        if (options.build) {
            build(BuildOptions())
            install()
        }
        val udid = session.udid()
        if (!session.isInstalled(
                udid,
            )
        ) {
            throw ControlException(
                ErrorCode.APP_NOT_INSTALLED,
                "Posato is not installed on the device.",
                "Run `posato-control install -t device` first.",
            )
        }
        val kept = keptSystemLog(stateStore.load().device, options, udid)
        // Any other reader from an earlier launch never outlives the state that names it.
        if (kept == null) stateStore.load().device?.let { earlier -> TrackedProcess.terminate(earlier.systemLogPid, earlier.systemLogStartedAt) }
        if (options.fresh) {
            evidence.reset(dryRun = false, keepInstall = false)
            install()
        }
        StrayReaders(context).stop()
        var started: Pair<Long, Path>? = null
        var launched = false
        try {
            started = options.systemLog?.let { processes -> startSystemLog(processes) }
            return launchTracked(options, udid, started ?: kept).also { launched = true }
        } finally {
            // Whatever ends the launch early, the reader it started has no state to name it.
            if (!launched) started?.let { (pid, _) -> TrackedProcess.terminate(pid, TrackedProcess.startedAt(pid)) }
        }
    }

    private fun launchTracked(
        options: LaunchOptions,
        udid: String,
        systemLog: Pair<Long, Path>?,
    ): LaunchResult {
        val logPath = context.artifactPath("device-console.log")
        val consolePid: Long?
        val consoleStartedAt: Long?
        val pid: Long?
        if (options.captureLogs) {
            consolePid = session.devicectl.startConsole(udid, IOS_BUNDLE_ID, logPath).pid()
            consoleStartedAt = TrackedProcess.startedAt(consolePid)
            pid = null
            context.recordArtifact(logPath)
        } else {
            consolePid = null
            consoleStartedAt = null
            pid = session.devicectl.launch(udid, IOS_BUNDLE_ID, options.arguments, options.environment)
        }
        stateStore.update(
            Target.DEVICE,
            LaunchedProcess(
                pid = pid,
                udid = udid,
                logPath = logPath.toString().takeIf {
                    options.captureLogs
                },
                runId = context.runId,
                consolePid = consolePid,
                consoleStartedAt = consoleStartedAt,
                systemLogPid = systemLog?.first,
                systemLogStartedAt = systemLog?.first?.let(TrackedProcess::startedAt),
                systemLogPath = systemLog?.second?.toString(),
            ),
        )
        return LaunchResult(
            pid = pid,
            udid = udid,
            logPath = logPath.takeIf { options.captureLogs }?.let { context.layout.relativize(it) },
            systemLogPath = systemLog?.second?.let { context.layout.relativize(it) },
        )
    }

    /** Starts the system log reader before the application, so its first lines are kept too. Returns its pid and file. */
    private fun startSystemLog(processes: List<String>): Pair<Long, Path> {
        val device = session.device()
        val hardwareUdid = device.hardwareUdid
            ?: throw ControlException(
                ErrorCode.COMMAND_FAILED,
                "devicectl reported no hardware UDID for '${device.name}', which the system log reader needs.",
                "Run `devices list` and check that the phone is paired over the cable.",
            )
        val file = context.artifactPath("device-system.log")
        val reader = DeviceSystemLog(context).start(hardwareUdid, processes, file)
        context.recordArtifact(file)
        return reader.pid() to file
    }

    override fun terminate(): StatusResult {
        val tracked = stateStore.load().device
        stopReaders(tracked)
        StrayReaders(context).stop()
        val udid = tracked?.udid
        val pid = tracked?.pid
        if (udid != null && pid != null) {
            try {
                if (session.devicectl.isRunning(udid, pid)) session.devicectl.terminate(udid, pid)
            } catch (exception: ControlException) {
                context.log("The recorded device process $pid could not be reached: ${exception.message}")
            }
        }
        // The system log stays readable with `logs --system` after the application ends.
        val kept = tracked?.systemLogPath?.let { path -> LaunchedProcess(udid = udid, runId = tracked.runId, systemLogPath = path) }
        stateStore.update(Target.DEVICE, kept)
        return status()
    }

    override fun status(): StatusResult {
        StrayReaders(context).stop()
        val udid = session.udid()
        val tracked = stateStore.load().device
        val sameDevice = tracked != null && tracked.udid == udid
        val consoleAlive = sameDevice && TrackedProcess.isAlive(tracked.consolePid, tracked.consoleStartedAt)
        val processAlive = sameDevice && tracked.pid?.let { session.devicectl.isRunning(udid, it) } == true
        return StatusResult(
            installed = session.isInstalled(udid),
            running = processAlive || consoleAlive,
            pid = tracked?.pid?.takeIf { processAlive },
            udid = udid,
            appPath = xcodeBuild.appProduct(Target.DEVICE).takeIf { it.exists() }?.let { context.layout.relativize(it) },
            signingMode = "development",
            logPath = tracked?.logPath?.takeIf { consoleAlive },
            lastRunId = tracked?.runId,
        )
    }
}

class DeviceEvidence(
    private val context: RunContext,
    private val session: DeviceSession,
    private val xcodeBuild: XcodeBuild,
    private val stateStore: RunStateStore,
    private val interaction: IosInteraction,
) : Evidence {
    override fun screenshot(
        name: String,
        out: Path?
    ): Path {
        val artifact = context.layout.root.resolve(interaction.screenshotArtifact(name))
        if (out == null) return artifact
        java.nio.file.Files.createDirectories(out.toAbsolutePath().parent)
        java.nio.file.Files.copy(artifact, out, java.nio.file.StandardCopyOption.REPLACE_EXISTING)
        return context.recordArtifact(out)
    }

    override fun logs(
        tail: Int,
        streamSeconds: Int?
    ): LogsResult {
        if (streamSeconds !=
            null
        ) {
            throw ControlException(
                ErrorCode.UNSUPPORTED_ON_TARGET,
                "Log streaming is only available on the Simulator.",
                "Launch with `--capture-logs` to keep a console attachment, then read `logs -t device`.",
            )
        }
        val logPath = stateStore.load().device?.logPath?.let { Path.of(it) }
            ?: throw ControlException(
                ErrorCode.UNSUPPORTED_ON_TARGET,
                "No console log was captured for the device.",
                "Launch with `launch -t device --capture-logs`.",
            )
        return LogsResult(context.layout.relativize(logPath), if (logPath.exists()) logPath.readLines().takeLast(tail) else emptyList())
    }

    override fun systemLogs(tail: Int): LogsResult {
        val logPath = stateStore.load().device?.systemLogPath?.let { Path.of(it) }
            ?: throw ControlException(
                ErrorCode.UNSUPPORTED_ON_TARGET,
                "No system log was captured for the device.",
                "Launch with `launch -t device --system-log`.",
            )
        return LogsResult(context.layout.relativize(logPath), if (logPath.exists()) logPath.readLines().takeLast(tail) else emptyList())
    }

    override fun databasePaths(): List<Path> = throw ControlException(
        ErrorCode.UNSUPPORTED_ON_TARGET,
        "The device database is not readable from the Mac.",
        "Use `reset -t device --yes` (uninstall) and verify state through the UI instead.",
    )

    override fun reset(
        dryRun: Boolean,
        keepInstall: Boolean
    ): ResetPlan {
        if (keepInstall) {
            throw ControlException(
                ErrorCode.UNSUPPORTED_ON_TARGET,
                "The device keeps its data only by reinstalling.",
                "Run `reset -t device --yes` and then `install -t device`.",
            )
        }
        val udid = session.udid()
        val installed = session.isInstalled(udid)
        if (dryRun || !installed) return ResetPlan(emptyList(), uninstall = installed, performed = !dryRun && !installed)
        stopReaders(stateStore.load().device)
        StrayReaders(context).stop()
        stateStore.update(Target.DEVICE, null)
        session.devicectl.uninstall(udid, IOS_BUNDLE_ID)
        return ResetPlan(emptyList(), uninstall = true, performed = true)
    }

    override fun cleanup(
        dryRun: Boolean,
        purgeDerivedData: Boolean
    ): List<String> {
        val actions = mutableListOf<String>()
        val tracked = stateStore.load().device
        tracked?.takeIf {
            TrackedProcess.isAlive(it.consolePid, it.consoleStartedAt)
        }?.consolePid?.let { actions.add("stop the device console attachment (pid $it)") }
        tracked?.takeIf {
            TrackedProcess.isAlive(it.systemLogPid, it.systemLogStartedAt)
        }?.systemLogPid?.let { actions.add("stop the device system log reader (pid $it)") }
        val strays = StrayReaders(context)
        actions.addAll(strays.actions())
        val derived = listOf(context.layout.derivedData(Target.DEVICE.id), xcodeBuild.driverDerivedData(Target.DEVICE)).filter { it.exists() }
        if (purgeDerivedData) derived.forEach { actions.add("delete ${context.layout.relativize(it)}") }
        if (!dryRun) {
            stopReaders(tracked)
            strays.stop()
            stateStore.update(Target.DEVICE, null)
            if (purgeDerivedData) derived.forEach { directory -> directory.toFile().deleteRecursively() }
        }
        return actions
    }
}

class DeviceBackend private constructor(
    lifecycle: Lifecycle,
    evidence: Evidence,
    interaction: Interaction,
) : Backend,
    Lifecycle by lifecycle,
    Evidence by evidence,
    Interaction by interaction {
    override val target: Target = Target.DEVICE

    companion object {
        fun create(
            context: RunContext,
            udid: String?
        ): DeviceBackend {
            val session = DeviceSession(context, Devicectl(context), udid)
            val xcodeBuild = XcodeBuild(context)
            val stateStore = RunStateStore(context.layout)
            lateinit var lifecycle: DeviceLifecycle
            val interaction = IosInteraction(IosDriverRunner(context, xcodeBuild, Target.DEVICE), session::udid, IOS_BUNDLE_ID) {
                lifecycle.launch(LaunchOptions(fresh = true))
                lifecycle.terminate()
            }
            val evidence = DeviceEvidence(context, session, xcodeBuild, stateStore, interaction)
            lifecycle = DeviceLifecycle(context, session, xcodeBuild, stateStore, evidence)
            return DeviceBackend(lifecycle, evidence, interaction)
        }
    }
}

/**
 * How long the automation probe may take before it counts as failed. A healthy run takes about 10 s; a phone waiting
 * for its XCTest passcode makes XCTest give up 60 s after the runner starts, about 65 s in all, and only that message
 * proves the passcode prompt, so the probe outlasts it (release 1.8 retro: a 60 s limit cut it off).
 */
private val PROBE_TIMEOUT: java.time.Duration = java.time.Duration.ofSeconds(120)

/**
 * The one-time iPhone provisioning conditions. Developer mode and Screen Time are reported, never granted: Screen Time
 * authorization is a per-installation state that only the application can read, so it stays unknown with the command
 * that reveals it.
 */
private class DeviceDoctor(
    private val context: RunContext,
    private val session: DeviceSession,
) {
    fun checks(driver: DoctorCheck): List<DoctorCheck> {
        val devices = session.devicectl.listDevices()
        val chosen = selectDevice(session.preference, devices)?.takeIf { it.connected }
        return listOfNotNull(
            teamCheck(),
            deviceConnectionCheck(session.preference, devices),
            developerModeCheck(chosen),
            chosen?.let { installedCheck(it.udid) },
            driver,
            screenTimeCheck(),
            DeviceSystemLog(context).doctorCheck(),
        )
    }

    private fun teamCheck(): DoctorCheck {
        val source = context.configuration.source(ConfigurationKey.DEVELOPMENT_TEAM)
        return if (source == ConfigurationSource.ABSENT) {
            DoctorCheck.fail(
                "device.team",
                "No Apple development team is configured.",
                "Add posato.apple.developmentTeam=<team id> to the ignored local.properties file.",
            )
        } else {
            DoctorCheck.pass("device.team", "The Apple development team comes from ${source.name.lowercase().replace('_', ' ')}.")
        }
    }

    private fun developerModeCheck(device: PhysicalDevice?): DoctorCheck {
        val id = "device.developerMode"
        val status = device?.developerMode
        val remedy = "Settings > Privacy & Security > Developer Mode on the iPhone, then restart it."
        return when {
            device == null -> DoctorCheck.unknown(id, "No iPhone is connected, so developer mode cannot be read.", "Connect and unlock the iPhone.")
            status == null -> DoctorCheck.unknown(id, "devicectl did not report a developer mode status for this iPhone.", remedy)
            status.equals("enabled", ignoreCase = true) -> DoctorCheck.pass(id, "Developer mode is enabled on the connected iPhone.")
            else -> DoctorCheck.fail(id, "Developer mode is $status on the connected iPhone.", remedy, Severity.WARN)
        }
    }

    private fun installedCheck(udid: String): DoctorCheck = if (session.isInstalled(udid)) {
        DoctorCheck.pass("device.installed", "Posato is installed on the device.")
    } else {
        DoctorCheck.fail(
            "device.installed",
            "Posato is not installed on the device.",
            "Run `build -t device` then `install -t device`.",
            Severity.WARN,
        )
    }

    private fun screenTimeCheck(): DoctorCheck = DoctorCheck.unknown(
        "device.screenTime",
        "Screen Time authorization for Posato is readable only by the application itself.",
        "Drive the application to Pause sets > My set > Apps and read the access sentence with " +
            "`posato-control find -t device --text-contains \"Screen Time\"`.",
    )
}

/**
 * The reader an earlier `--system-log` launch on this phone started, which [tracked] names and a launch without
 * `--system-log` keeps, with its file: relaunching the application between steps of an iCloud check stopped the
 * capture (`RELEASE-012`). A `--fresh` launch resets the phone and starts without it.
 */
private fun keptSystemLog(
    tracked: LaunchedProcess?,
    options: LaunchOptions,
    udid: String,
): Pair<Long, Path>? {
    if (options.systemLog != null || options.fresh) return null
    val earlier = tracked?.takeIf { it.udid == udid } ?: return null
    val pid = earlier.systemLogPid ?: return null
    val path = earlier.systemLogPath ?: return null
    return if (TrackedProcess.isAlive(pid, earlier.systemLogStartedAt)) pid to Path.of(path) else null
}

/** Stops the console attachment and the system log reader that [tracked] names; a reader never outlives its state. */
private fun stopReaders(tracked: LaunchedProcess?) {
    TrackedProcess.terminate(tracked?.consolePid, tracked?.consoleStartedAt)
    TrackedProcess.terminate(tracked?.systemLogPid, tracked?.systemLogStartedAt)
}

/**
 * The iPhone system log readers on this Mac that no checkout of the repository names in its state: one left by a
 * removed worktree, a lost state, or a launch killed before it saved its state. A reader another checkout's state
 * names belongs to a live session and is never touched.
 */
private class StrayReaders(
    private val context: RunContext,
) {
    fun find(): List<ProcessHandle> {
        // When the worktrees cannot be listed, a live session's reader cannot be told apart, so nothing is stray.
        val checkouts = checkouts() ?: return emptyList()
        val named = checkouts.mapNotNull { root -> namedReader(root.resolve("build/verification/state.json")) }.toSet()
        val settled = Instant.now().minus(LAUNCH_SETTLING)
        return strayReaders(ProcessHandle.allProcesses().asSequence(), named, settled)
    }

    /** The actions `cleanup --dry-run` lists. */
    fun actions(): List<String> = find().map { handle -> "stop the iPhone system log reader no checkout names (pid ${handle.pid()})" }

    fun stop() {
        find().forEach { handle ->
            TrackedProcess.stop(handle)
            context.log("Stopped the iPhone system log reader ${handle.pid()}, which no checkout's state names.")
        }
    }

    private fun checkouts(): List<Path>? {
        val listed = try {
            context.subprocess.run(listOf("git", "-C", context.layout.root.toString(), "worktree", "list", "--porcelain"))
        } catch (exception: ControlException) {
            context.log("Listing the worktrees failed, so no system log reader is stopped: ${exception.message}")
            return null
        }
        if (!listed.succeeded) return null
        val worktrees = listed.stdout.lines().filter { it.startsWith(WORKTREE) }.map { line -> Path.of(line.removePrefix(WORKTREE)) }
        return (worktrees + context.layout.root).distinct()
    }

    private fun namedReader(stateFile: Path): Long? {
        val text = try {
            stateFile.takeIf { it.exists() }?.readText() ?: return null
        } catch (_: IOException) {
            return null
        }
        val tracked = try {
            ControlJson.lenient.decodeFromString(RunState.serializer(), text).device
        } catch (_: SerializationException) {
            return null
        }
        return TrackedProcess.handleOf(tracked?.systemLogPid, tracked?.systemLogStartedAt)?.pid()
    }

    private companion object {
        const val WORKTREE = "worktree "

        /** Longer than a launch takes from starting the reader to saving its state. */
        val LAUNCH_SETTLING: Duration = Duration.ofSeconds(60)
    }
}
