package app.posato.control.vm

import app.posato.control.core.ControlException
import app.posato.control.core.ControlJson
import app.posato.control.core.ErrorCode
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.nio.file.Files
import java.nio.file.Path

data class TartVm(
    val name: String,
    val running: Boolean,
)

data class VncEndpoint(
    val host: String,
    val port: Int,
    val password: String,
)

/** Reads `tart list --format json`. */
internal fun parseTartList(json: String): List<TartVm> = ControlJson.lenient.parseToJsonElement(json).jsonArray.map { element ->
    val vm = element.jsonObject
    TartVm(vm.getValue("Name").jsonPrimitive.content, vm["Running"]?.jsonPrimitive?.boolean ?: false)
}

/** Reads the configured memory, in MiB, from `tart get --format json`; null when it is missing or unreadable. */
internal fun parseTartMemory(json: String): Int? = runCatching {
    ControlJson.lenient.parseToJsonElement(json).jsonObject["Memory"]?.jsonPrimitive?.intOrNull
}.getOrNull()

/**
 * Refuses a clone that would break the environment. A golden VM and its own clone share a provisioning identifier,
 * and when both run macOS permanently gives one of them a new identifier, which the registered development
 * profile no longer covers. Apple's Virtualization framework also runs at most two macOS guests at once. Clone
 * names are shared by every worktree, so a refusal over an existing clone names its owner through [owner].
 */
internal fun refuseClone(
    vms: List<TartVm>,
    golden: String,
    clone: String,
    owner: (String) -> String = { "" },
) {
    val source = vms.firstOrNull { it.name == golden }
    val shared = "Pick a free line with --line, or ask the session that owns the clone; destroy only a clone this worktree " +
        "created (`posato-control vm destroy --line <line>`)."
    val (reason, hint) = when {
        source == null -> {
            "The golden VM '$golden' does not exist." to "Create it as described in docs/development/unattended-verification.md."
        }

        source.running -> {
            "The golden VM '$golden' is running; a clone beside it would change one provisioning identity." to
                "Wait until whoever prepares it shuts it down (`posato-control vm shutdown`), or ask before stopping it."
        }

        vms.any { it.name == clone } -> {
            "A VM named '$clone' already exists. ${owner(clone)}".trim() to shared
        }

        vms.count { it.running } >= MAX_RUNNING_GUESTS -> {
            val running = vms.filter { it.running }.joinToString(" ") { vm -> owner(vm.name).ifEmpty { "${vm.name} runs." } }
            "Two macOS guests already run, the most Virtualization allows. $running".trim() to shared
        }

        else -> {
            return
        }
    }
    throw ControlException(ErrorCode.VM_UNAVAILABLE, reason, hint)
}

/**
 * Refuses a direct boot of the line's existing VM under the same rules as [refuseClone]. The golden VM is optional:
 * while a line's first golden image is prepared under the clone's name, no golden VM exists yet.
 */
internal fun refuseBoot(
    vms: List<TartVm>,
    golden: String?,
    target: String
) {
    val vm = vms.firstOrNull { it.name == target }
    val running = vms.filter { it.running }.joinToString { it.name }
    val (reason, hint) = when {
        vm == null -> {
            "No VM named '$target' exists." to "Create it with `tart create` or `posato-control vm create`."
        }

        vm.running -> {
            "The VM '$target' already runs." to "Use it, or stop it with `posato-control vm shutdown`."
        }

        vms.any { it.name == golden && it.running } -> {
            "The golden VM '$golden' is running; booting its clone beside it would change one provisioning identity." to
                "Stop the golden VM first (`tart stop $golden`)."
        }

        vms.count { it.running } >= MAX_RUNNING_GUESTS -> {
            "Two macOS guests already run ($running), the most Virtualization allows." to
                "Stop one of them first (`posato-control vm shutdown --line <line>` for a run clone, `tart stop <name>` otherwise)."
        }

        else -> {
            return
        }
    }
    throw ControlException(ErrorCode.VM_UNAVAILABLE, reason, hint)
}

/** Counts established workspaces in the guest's policy database; prints 0 when Posato never ran there. */
internal const val LINKED_WORKSPACE_QUERY = "db=\"\$HOME/Library/Application Support/Posato/posato-policy.db\"; " +
    "if test -f \"\$db\"; then /usr/bin/sqlite3 -readonly \"\$db\" " +
    "'select count(*) from sync_bootstrap_state where established_workspace_id is not null' 2>/dev/null || echo 0; else echo 0; fi"

/** The count [LINKED_WORKSPACE_QUERY] printed; anything unreadable counts as none rather than blocking cleanup. */
internal fun linkedWorkspaces(output: String): Int = output.trim().lines().lastOrNull()?.trim()?.toIntOrNull() ?: 0

internal fun refuseLinkedWorkspace(
    line: VmLine,
    linked: Int
) {
    if (linked > 0) {
        throw ControlException(
            ErrorCode.WORKSPACE_LINKED,
            "Posato in ${line.cloneName} is still linked to an iCloud workspace.",
            "Press Remove workspace in the app first, or pass --keep-workspace for a broken guest.",
        )
    }
}

private val VNC_URL = Regex("""vnc://:([^@\s]+)@([^:\s]+):(\d+)""")

/** The endpoint `tart run --no-graphics --vnc-experimental` prints once the server listens. */
internal fun parseVncEndpoint(output: String): VncEndpoint? = VNC_URL.find(output)?.let { match ->
    val (password, host, port) = match.destructured
    VncEndpoint(host, port.toInt(), password)
}

/** Single-quotes a word for `/bin/sh`. */
internal fun shellQuote(word: String): String = "'" + word.replace("'", "'\\''") + "'"

/** The scenario source that means the host's own standard input. */
internal const val STANDARD_INPUT = "-"

/**
 * The guest cannot read host files, so a scenario argument becomes `-` and its text travels on standard input. A guide
 * directory sends its `mac.md`, the macOS guest's platform file, and names the guide with `--guide-id`. Returns the
 * rewritten arguments and the file to send: a host path, [STANDARD_INPUT] when it already arrives on the host's standard
 * input, or null.
 */
internal fun scenarioOverStdin(arguments: List<String>): Pair<List<String>, String?> {
    val guide = arguments.firstOrNull() == "guide"
    // `--option=value` becomes two words, so both spellings are rewritten alike.
    val joined = if (guide) GUIDE_OPTIONS else setOf("--scenario")
    val args = arguments.flatMap { word ->
        val option = word.substringBefore('=')
        if (word.contains('=') && option in joined) {
            listOf(option, word.substringAfter('='))
        } else {
            listOf(word)
        }
    }
    val index = args.indexOfFirst { it == "--scenario" || (guide && it == "--guide") }
    val source = args.getOrNull(index + 1)?.takeIf { index >= 0 } ?: return args to null
    if (source == STANDARD_INPUT) return args to STANDARD_INPUT
    val rewritten = args.toMutableList().also { it[index + 1] = STANDARD_INPUT }
    if (!guide) return rewritten to source
    val directory = Path.of(source).toAbsolutePath().normalize()
    val file = directory.resolve(MAC_GUIDE_FILE)
    if (!Files.isRegularFile(file)) {
        throw ControlException(
            ErrorCode.USAGE,
            "The guide at $directory has no $MAC_GUIDE_FILE, so it does not cover the Mac.",
            "Pass a guide directory that holds $MAC_GUIDE_FILE, such as docs/help/en/guides/<guide-id>.",
        )
    }
    if (GUIDE_ID_OPTION !in args) rewritten += listOf(GUIDE_ID_OPTION, directory.fileName.toString())
    return rewritten to file.toString()
}

private val GUIDE_OPTIONS = setOf("--guide", "--guide-id", "--scenario")
private const val GUIDE_ID_OPTION = "--guide-id"
private const val MAC_GUIDE_FILE = "mac.md"

/** Evidence the guest writes under its checkout's run directory is copied to [hostGuestDirectory], `<run>/guest/` on the host. */
internal fun relocateGuestPaths(
    envelope: String,
    runId: String,
    hostGuestDirectory: Path
): String = envelope.replace("$GUEST_RUNS/$runId/", "$hostGuestDirectory/")

/** The guest keeps its runs inside its disposable checkout, where the relay copies them from. */
internal const val GUEST_RUNS = "build/verification/runs"

internal const val MAX_RUNNING_GUESTS = 2
