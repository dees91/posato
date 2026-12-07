package app.posato.control.apple

import app.posato.control.core.ControlException
import app.posato.control.core.ControlJson
import app.posato.control.core.ErrorCode
import app.posato.control.core.RunContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.nio.file.Files
import java.nio.file.Path
import java.time.Duration

@Serializable
data class PhysicalDevice(
    val udid: String,
    val name: String,
    val model: String? = null,
    val osVersion: String? = null,
    val connected: Boolean,
    val developerMode: String? = null,
    val paired: Boolean = false,
    val wired: Boolean = false,
    val overNetwork: Boolean = false,
    /** The hardware UDID (`00008110-…`) that lockdown tools such as pymobiledevice3 and machine-ledger use. */
    val hardwareUdid: String? = null,
)

/** Reads the device list from the `result` object of `devicectl list devices`; Xcode 27 also lists simulators there. */
internal fun parseDevices(result: JsonObject): List<PhysicalDevice> {
    val devices = result["devices"]?.jsonArray ?: return emptyList()
    val physical = devices.filter { element ->
        element.jsonObject["hardwareProperties"]?.jsonObject?.get("reality")?.jsonPrimitive?.content != "simulated"
    }
    return physical.map { element ->
        val device = element.jsonObject
        val properties = device["deviceProperties"]?.jsonObject
        val connection = device["connectionProperties"]?.jsonObject
        val hardware = device["hardwareProperties"]?.jsonObject
        val transport = connection?.get("transportType")?.jsonPrimitive?.content
        PhysicalDevice(
            udid = device.getValue("identifier").jsonPrimitive.content,
            name = properties?.get("name")?.jsonPrimitive?.content ?: "unknown",
            model = hardware?.get("marketingName")?.jsonPrimitive?.content ?: hardware?.get("productType")?.jsonPrimitive?.content,
            osVersion = properties?.get("osVersionNumber")?.jsonPrimitive?.content,
            connected = connection?.get("tunnelState")?.jsonPrimitive?.content == "connected",
            developerMode = properties?.get("developerModeStatus")?.jsonPrimitive?.content,
            paired = connection?.get("pairingState")?.jsonPrimitive?.content == "paired",
            wired = transport == "wired",
            overNetwork = transport == "localNetwork",
            hardwareUdid = hardware?.get("udid")?.jsonPrimitive?.content,
        )
    }
}

/**
 * Paired devices on a cable whose CoreDevice tunnel has gone idle. The tunnel drops after about a minute
 * without traffic; a details request brings it back, so these devices are reachable, not missing.
 */
internal fun idleWiredDevices(devices: List<PhysicalDevice>): List<PhysicalDevice> = devices.filter { it.paired && it.wired && !it.connected }

/**
 * The `devicectl` arguments for [options], writing its result to [jsonOutput], then [positional] arguments after
 * `--`, so an application argument such as `-AppleLanguages` is not read as one of devicectl's options.
 */
internal fun devicectlCommand(
    options: List<String>,
    jsonOutput: String,
    positional: List<String>
): List<String> {
    val command = listOf("devicectl") + options + listOf("--json-output", jsonOutput)
    return if (positional.isEmpty()) command else command + "--" + positional
}

class Devicectl(
    private val context: RunContext
) {
    /** Lists paired devices, first waking any idle tunnel to a device on a cable so it reads as connected. */
    fun listDevices(): List<PhysicalDevice> {
        fun read() = parseDevices(json(listOf("list", "devices"), ErrorCode.COMMAND_FAILED, "Listing devices"))

        val devices = read()
        val idle = idleWiredDevices(devices)
        if (idle.isEmpty()) return devices
        idle.forEach { device ->
            try {
                json(listOf("device", "info", "details", "--device", device.udid), ErrorCode.COMMAND_FAILED, "Waking the device tunnel", WAKE_TIMEOUT)
            } catch (exception: ControlException) {
                context.log("The device tunnel did not wake: ${exception.message}")
            }
        }
        return read()
    }

    fun install(
        udid: String,
        app: Path
    ) {
        json(
            listOf("device", "install", "app", "--device", udid, app.toString()),
            ErrorCode.INSTALL_FAILED,
            "Installing on the device",
            INSTALL_TIMEOUT,
        )
    }

    fun uninstall(
        udid: String,
        bundleId: String
    ) {
        json(listOf("device", "uninstall", "app", "--device", udid, bundleId), ErrorCode.COMMAND_FAILED, "Uninstalling from the device")
    }

    fun installedBundles(udid: String): List<String> {
        val result = json(listOf("device", "info", "apps", "--device", udid), ErrorCode.COMMAND_FAILED, "Listing device applications")
        return result["apps"]?.jsonArray?.mapNotNull { it.jsonObject["bundleIdentifier"]?.jsonPrimitive?.content } ?: emptyList()
    }

    fun launch(
        udid: String,
        bundleId: String,
        arguments: List<String>,
        environment: Map<String, String>
    ): Long? {
        val command = buildList {
            addAll(listOf("device", "process", "launch", "--device", udid, "--terminate-existing", "--activate"))
            if (environment.isNotEmpty()) {
                add("--environment-variables")
                add(ControlJson.compact.encodeToString(MapSerializer(String.serializer(), String.serializer()), environment))
            }
        }
        val result = json(
            command,
            ErrorCode.COMMAND_FAILED,
            "Launching on the device",
            hint = "Unlock the iPhone and keep it connected.",
            positional = listOf(bundleId) + arguments,
        )
        return result["process"]?.jsonObject?.get("processIdentifier")?.jsonPrimitive?.content?.toLongOrNull()
    }

    fun startConsole(
        udid: String,
        bundleId: String,
        logFile: Path
    ): Process = context.subprocess.startDetached(
        listOf(
            Simctl.XCRUN,
            "devicectl",
            "device",
            "process",
            "launch",
            "--device",
            udid,
            "--terminate-existing",
            "--activate",
            "--console",
            bundleId,
        ),
        logFile,
    )

    /** True when `pid` exists on the device and runs the Posato application executable. */
    fun isRunning(
        udid: String,
        pid: Long
    ): Boolean {
        val result = json(listOf("device", "info", "processes", "--device", udid), ErrorCode.COMMAND_FAILED, "Listing device processes")
        return result["runningProcesses"]?.jsonArray?.any { entry ->
            val process = entry.jsonObject
            process["processIdentifier"]?.jsonPrimitive?.content?.toLongOrNull() == pid &&
                process["executable"]?.jsonPrimitive?.content?.endsWith("/Posato.app/Posato") == true
        } ?: false
    }

    fun terminate(
        udid: String,
        pid: Long
    ) {
        json(
            listOf("device", "process", "terminate", "--device", udid, "--pid", pid.toString()),
            ErrorCode.COMMAND_FAILED,
            "Terminating the device process",
        )
    }

    /**
     * Copies a file or folder between [host] on this Mac and [inContainer], a path inside [bundleId]'s data
     * container. With [replaceFolder], a folder copied to the device replaces what the folder there held.
     */
    fun copyAppData(
        udid: String,
        bundleId: String,
        toDevice: Boolean,
        host: Path,
        inContainer: String,
        replaceFolder: Boolean = false
    ) {
        val (direction, source, destination) = if (toDevice) {
            Triple("to", host.toString(), inContainer)
        } else {
            Triple("from", inContainer, host.toString())
        }
        json(
            listOf("device", "copy", direction, "--device", udid, "--source", source, "--destination", destination) +
                listOf("--domain-type", "appDataContainer", "--domain-identifier", bundleId) +
                (if (replaceFolder) listOf("--remove-existing-content", "true") else emptyList()),
            ErrorCode.COMMAND_FAILED,
            "Copying a file $direction the device",
        )
    }

    private fun json(
        arguments: List<String>,
        code: ErrorCode,
        what: String,
        timeout: Duration = DEFAULT_TIMEOUT,
        hint: String? = null,
        positional: List<String> = emptyList()
    ): JsonObject {
        val outputFile = Files.createTempFile("posato-control-devicectl", ".json")
        try {
            val command = listOf(Simctl.XCRUN) + devicectlCommand(arguments, outputFile.toString(), positional)
            context.subprocess.run(command, timeout = timeout).requireSuccess(code, what, hint)
            val root = parse(Files.readString(outputFile))
            return root["result"]?.jsonObject ?: JsonObject(emptyMap())
        } finally {
            Files.deleteIfExists(outputFile)
        }
    }

    private fun parse(text: String): JsonObject = try {
        val element: JsonElement = ControlJson.lenient.parseToJsonElement(text)
        element.jsonObject
    } catch (exception: SerializationException) {
        throw ControlException(ErrorCode.COMMAND_FAILED, "Unreadable devicectl output: ${exception.message}", cause = exception)
    }

    private companion object {
        val DEFAULT_TIMEOUT: Duration = Duration.ofSeconds(90)
        val INSTALL_TIMEOUT: Duration = Duration.ofMinutes(5)
        val WAKE_TIMEOUT: Duration = Duration.ofSeconds(30)
    }
}
