package app.posato.control.cli

import app.posato.control.backend.LogsResult
import app.posato.control.backend.ResetPlan
import app.posato.control.core.ControlException
import app.posato.control.core.ControlJson
import app.posato.control.core.ErrorCode
import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.parameters.groups.provideDelegate
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.flag
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.options.required
import com.github.ajalt.clikt.parameters.types.int
import com.github.ajalt.clikt.parameters.types.path
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

class ScreenshotCommand :
    ControlCommand("screenshot", "Capture the application window (desktop), the simulator screen, or a device screenshot through the driver.") {
    private val name by option("--name", help = "Artifact name without extension.").default("screenshot")
    private val out by option("--out", help = "Write the PNG to this path instead of the run directory.").path()
    private val process by ProcessOptions()

    override fun execute(session: Session): JsonElement {
        val path = session.backend(process.selector()).screenshot(name, out)
        return buildJsonObject { put("path", session.layout.relativize(path)) }
    }
}

class LogsCommand : ControlCommand("logs", "Read the captured application log, or stream the simulator log for a few seconds.") {
    private val tail by option("--tail", help = "Number of trailing lines to return.").int().default(DEFAULT_TAIL)
    private val streamSeconds by option("--stream-seconds", help = "Simulator only: stream the unified log for this many seconds.").int()
    private val system by option("--system", help = "Device only: read the system log that `launch --system-log` keeps.").flag()

    override fun execute(session: Session): JsonElement {
        if (system && streamSeconds != null) throw ControlException(ErrorCode.USAGE, "--system reads a kept file; it does not stream.")
        val backend = session.backend()
        val result = if (system) backend.systemLogs(tail) else backend.logs(tail, streamSeconds)
        return ControlJson.pretty.encodeToJsonElement(LogsResult.serializer(), result)
    }

    private companion object {
        const val DEFAULT_TAIL = 200
    }
}

class DbCommand : CliktCommand(name = "db") {
    override fun help(context: Context): String = "Inspect the application's local SQLite databases (desktop and simulator)."

    override fun run() = Unit
}

class DbPathCommand : ControlCommand("path", "Print the local database paths for the target.") {
    override fun execute(session: Session): JsonElement =
        ControlJson.pretty.encodeToJsonElement(ListSerializer(String.serializer()), session.backend().databasePaths().map { it.toString() })
}

@Serializable
data class DbQueryResult(
    val database: String,
    val rows: JsonElement,
    /**
     * True when the output holds U+FFFD. Usually that marks bytes that are not UTF-8 (a TEXT value that is not UTF-8,
     * or a BLOB of a statement no view can hold, such as a PRAGMA), but a stored U+FFFD sets it too.
     */
    val replacedBytes: Boolean = false,
)

/**
 * Runs the statement inside a temporary view and returns each BLOB as its SQL literal, `X'0A1B'`: the macOS guest's
 * `sqlite3` prints a BLOB's raw bytes, which are not UTF-8 and broke the command and its envelope
 * (`sync_replica_checkpoint` in `RELEASE-012`). A statement no view can hold runs as it is.
 */
class DbQueryCommand : ControlCommand("query", "Run a read-only SQL statement against the policy database and return JSON rows.") {
    private val sql by option("--sql", help = "SQL to run, e.g. \"select count(*) from local_pause_set_domain\".").required()
    private val database by option("--database", help = "Database file name when the target has several (default: the first).")

    override fun execute(session: Session): JsonElement {
        val databases = session.backend().databasePaths()
        val chosen = database?.let { name -> databases.firstOrNull { it.fileName.toString() == name } } ?: databases.first()
        if (!chosen.toFile().isFile) {
            throw ControlException(
                ErrorCode.APP_NOT_INSTALLED,
                "The database $chosen does not exist yet.",
                "Launch the application once so it creates its database.",
            )
        }
        val statement = blobsAsLiterals(session, chosen.toString()) ?: sql
        val output = sqlite(session, chosen.toString(), statement).requireSuccess(ErrorCode.COMMAND_FAILED, "Running the SQL statement")
        val rows = ControlJson.lenient.parseToJsonElement(output.stdout.ifBlank { "[]" })
        val result = DbQueryResult(chosen.toString(), rows, replacedBytes = REPLACEMENT in output.stdout)
        return ControlJson.pretty.encodeToJsonElement(DbQueryResult.serializer(), result)
    }

    /** [sql] read through a temporary view with every BLOB as a literal; null when no view can hold it. */
    private fun blobsAsLiterals(
        session: Session,
        path: String,
    ): String? {
        // Every piece of generated SQL starts on a new line, so a trailing `--` comment in [sql] cannot swallow it.
        val view = "create temp view $VIEW as\n$sql\n;"
        // SQLite keeps the view's text up to the statement's own terminator, so it, not the driver, tells that `;`
        // from one in a literal or a comment, and drops what follows it.
        val stored = "(select sql from sqlite_temp_master where name = '$VIEW')"
        val listed = sqlite(session, path, "$view\nselect name, $stored as stored from pragma_table_info('$VIEW', 'temp');")
        if (!listed.succeeded || listed.stdout.isBlank()) return null
        // Two statements print two arrays; they run as given and fail there with sqlite3's own message.
        val rows = try {
            ControlJson.lenient.parseToJsonElement(listed.stdout).jsonArray.map { it.jsonObject }
        } catch (_: SerializationException) {
            return null
        }
        val columns = rows.map { it.getValue("name").jsonPrimitive.content }
        val query = rows.first().getValue("stored").jsonPrimitive.content.substringAfter("$VIEW as\n")
        val selected = columns.joinToString(", ") { name ->
            val column = "\"" + name.replace("\"", "\"\"") + "\""
            "case when typeof($column) = 'blob' then 'X''' || hex($column) || '''' else $column end as $column"
        }
        // The view only lists the columns; the rows come from a derived table, so the statement sees no view of ours.
        return "select $selected from (\n$query\n);"
    }

    private fun sqlite(
        session: Session,
        path: String,
        statement: String,
    ) = session.context.subprocess.run(listOf("/usr/bin/sqlite3", "-readonly", "-json", path, statement))

    private companion object {
        const val REPLACEMENT = '\uFFFD'
        const val VIEW = "posato_query"
    }
}

class ResetCommand :
    ControlCommand(
        "reset",
        "Delete the application's local state (desktop, simulator) or uninstall it (device). Backs up deleted files into the run directory.",
    ) {
    private val dryRun by option("--dry-run", help = "List what would be deleted without deleting.").flag()
    private val yes by option("--yes", help = "Confirm the deletion.").flag()
    private val keepInstall by option("--keep-install", help = "Simulator: delete the database files but keep the app installed.").flag()

    override fun execute(session: Session): JsonElement {
        if (!dryRun && !yes) {
            val plan = session.backend().reset(dryRun = true, keepInstall = keepInstall)
            throw ControlException(
                ErrorCode.REFUSED_WITHOUT_CONFIRMATION,
                "Refusing to delete state without --yes. Planned: ${plan.deletions.size} file(s)" +
                    (if (plan.uninstall) " and an uninstall." else "."),
                "Rerun with --dry-run to list the paths, then with --yes to confirm.",
            )
        }
        return ControlJson.pretty.encodeToJsonElement(ResetPlan.serializer(), session.backend().reset(dryRun, keepInstall))
    }
}

class CleanupCommand : ControlCommand("cleanup", "Stop processes this tool started and optionally purge derived data. Never deletes run evidence.") {
    override val mainCheckoutAllowed = true

    private val dryRun by option("--dry-run", help = "List the actions without performing them.").flag()
    private val purgeDerivedData by option("--purge-derived-data", help = "Also delete the persistent DerivedData directories for the target.").flag()

    override fun execute(session: Session): JsonElement =
        ControlJson.pretty.encodeToJsonElement(ListSerializer(String.serializer()), session.backend().cleanup(dryRun, purgeDerivedData))
}

class ArtifactsCommand : ControlCommand("artifacts", "Print the run directory layout and the latest run.") {
    override val hostDesktopAllowed = true
    override val mainCheckoutAllowed = true

    override fun execute(session: Session): JsonElement = buildJsonObject {
        put("runsDirectory", session.layout.relativize(session.layout.runsDirectory))
        put("latest", session.layout.relativize(session.layout.latestRunLink))
        put("stateFile", session.layout.relativize(session.layout.stateFile))
        put("currentRun", session.layout.relativize(session.context.runDirectory))
    }
}
