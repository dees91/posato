package app.posato.control.apple

import app.posato.control.core.ControlException
import app.posato.control.core.ErrorCode
import app.posato.control.core.RunContext
import app.posato.control.model.DoctorCheck
import app.posato.control.model.Severity
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.time.Duration
import java.time.Instant

/** The processes a system log capture keeps unless `--system-log-process` names others. */
val DEFAULT_SYSTEM_LOG_PROCESSES: List<String> = listOf("Posato", "cloudd")

/**
 * How long a system log reader may run. It ends itself then even when nothing stops it, so a reader whose run was lost
 * cannot keep loading the host; a longer capture launches again.
 */
val SYSTEM_LOG_LIFETIME: Duration = Duration.ofHours(2)

/** The one command that installs the system log reader, as doctor names it. */
const val SYSTEM_LOG_INSTALL: String = "uv tool install pymobiledevice3"

private val PROCESS_NAME = Regex("[A-Za-z0-9_-]+(\\.[A-Za-z0-9_-]+)*")

/**
 * The line filter pymobiledevice3 applies to the rendered log, `date time Process{Image}[pid] <LEVEL>: message`: only
 * lines whose process is one of [processes]. A name may hold letters, digits, `_`, `-`, and dots, so no other process
 * can match through a pattern.
 */
internal fun systemLogFilter(processes: List<String>): String {
    if (processes.isEmpty() || processes.any { name -> !PROCESS_NAME.matches(name) }) {
        throw ControlException(
            ErrorCode.USAGE,
            "System log processes must be plain process names: ${processes.joinToString()}.",
            "Pass names such as Posato,cloudd.",
        )
    }
    return "^\\S+ \\S+ (" + processes.joinToString("|") { name -> name.replace(".", "\\.") } + ")\\{"
}

/**
 * Reads the test iPhone's system log, where CloudKit's errors live (`cloudd`, and the CloudKit lines of the Posato
 * process), through pymobiledevice3 over the cable. `log collect --device-udid` would need root; this needs none. The
 * reader runs detached and writes only the named processes' lines into the run's evidence.
 */
class DeviceSystemLog(
    private val context: RunContext,
) {
    /** `POSATO_PYMOBILEDEVICE3`, else the `uv tool` install in `~/.local/bin`, else the first on `PATH`. */
    fun executable(): Path? {
        val candidates = buildList {
            System.getenv(EXECUTABLE_VARIABLE)?.takeIf { it.isNotBlank() }?.let { add(Path.of(it)) }
            add(Path.of(System.getProperty("user.home"), ".local", "bin", EXECUTABLE))
            System.getenv("PATH").orEmpty().split(File.pathSeparator).filter { it.isNotBlank() }.forEach { add(Path.of(it, EXECUTABLE)) }
        }
        return candidates.firstOrNull { path -> Files.isExecutable(path) }
    }

    fun doctorCheck(): DoctorCheck {
        val found = executable()
        return if (found != null) {
            DoctorCheck.pass(CHECK, "pymobiledevice3 reads the iPhone's system log for `launch -t device --system-log`.")
        } else {
            DoctorCheck.fail(
                CHECK,
                "pymobiledevice3 is not installed, so `launch -t device --system-log` cannot read the iPhone's system log.",
                "Run `$SYSTEM_LOG_INSTALL`.",
                Severity.WARN,
            )
        }
    }

    /** Starts the reader for the phone with [hardwareUdid], appending the lines of [processes] to [file]. */
    fun start(
        hardwareUdid: String,
        processes: List<String>,
        file: Path,
    ): Process {
        val filter = systemLogFilter(processes)
        val reader = executable()
            ?: throw ControlException(
                ErrorCode.PRECONDITION_NOT_MET,
                "pymobiledevice3 is not installed.",
                "Run `$SYSTEM_LOG_INSTALL`, then `doctor -t device`.",
            )
        val command = systemLogReaderCommand(reader, hardwareUdid, filter, SYSTEM_LOG_LIFETIME)
        return context.subprocess.startDetached(command, file, environment = mapOf("NO_COLOR" to "1"))
    }

    private companion object {
        const val EXECUTABLE = "pymobiledevice3"
        const val EXECUTABLE_VARIABLE = "POSATO_PYMOBILEDEVICE3"
        const val CHECK = "device.systemLog"
    }
}

/**
 * The reader's command line. Perl sets an alarm of [lifetime] and replaces itself with pymobiledevice3, which keeps the
 * pid and the alarm: when it rings, the default action of `SIGALRM` ends the reader, whatever happened to its run.
 */
internal fun systemLogReaderCommand(
    reader: Path,
    hardwareUdid: String,
    filter: String,
    lifetime: Duration,
): List<String> = listOf(
    "/usr/bin/perl",
    "-e",
    "alarm shift @ARGV; exec { \$ARGV[0] } @ARGV or die \"exec \$ARGV[0]: \$!\\n\"",
    lifetime.seconds.coerceAtLeast(1).toString(),
    reader.toString(),
    "syslog",
    "live",
    "--udid",
    hardwareUdid,
    "--format",
    "text",
    "-e",
    filter,
)

/** Whether [arguments] are those of a reader [DeviceSystemLog.start] began: `syslog live`, then `-e` and its filter. */
internal fun isSystemLogReader(arguments: List<String>): Boolean {
    val live = arguments.windowed(2).indexOfFirst { pair -> pair == listOf("syslog", "live") }
    val filter = arguments.lastIndexOf("-e").takeIf { it > live }?.let { arguments.getOrNull(it + 1) }
    return live >= 0 && filter != null && filter.startsWith(FILTER_PREFIX) && filter.endsWith(FILTER_SUFFIX)
}

/**
 * The system log readers among [candidates] that no checkout names in [named] and that started before
 * [startedBefore]. A launch saves its reader's pid only after the application starts, so a younger reader may still
 * belong to a launch in progress.
 */
internal fun strayReaders(
    candidates: Sequence<ProcessHandle>,
    named: Set<Long>,
    startedBefore: Instant,
): List<ProcessHandle> = candidates
    .filter { handle -> handle.pid() !in named && handle.isAlive }
    .filter { handle -> handle.info().startInstant().map { it.isBefore(startedBefore) }.orElse(false) }
    .filter { handle -> isSystemLogReader(handle.info().arguments().map { it.toList() }.orElse(emptyList())) }
    .toList()

private const val FILTER_PREFIX = "^\\S+ \\S+ ("
private const val FILTER_SUFFIX = ")\\{"
