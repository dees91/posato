package app.posato.control.backend

import app.posato.control.core.ControlException
import app.posato.control.core.ErrorCode
import app.posato.control.core.Target
import app.posato.control.model.DoctorCheck
import app.posato.control.model.Query
import app.posato.control.model.RunResult
import app.posato.control.model.Scenario
import app.posato.control.model.SnapshotNode
import kotlinx.serialization.Serializable
import java.nio.file.Path

@Serializable
data class BuildOptions(
    val signingIdentity: String? = null,
    val verify: Boolean = false,
    val driver: Boolean = false,
    /** Desktop: compile the SYNC-021 verification seams into the development package (fixture runs only). */
    val verificationSeams: Boolean = false,
    /** Desktop: embed a loopback update feed that serves nothing, so About shows its Updates section (guide screens only). */
    val updateFeed: Boolean = false,
)

@Serializable
data class BuildResult(
    val appPath: String? = null,
    val signingMode: String? = null,
    val driverTestRun: String? = null,
    val durationMs: Long,
)

@Serializable
data class LaunchOptions(
    val fresh: Boolean = false,
    val captureLogs: Boolean = false,
    val build: Boolean = false,
    val arguments: List<String> = emptyList(),
    val environment: Map<String, String> = emptyMap(),
    val adopt: Boolean = false,
    /** Device only: the processes whose iPhone system log lines are kept while the application runs; null keeps none. */
    val systemLog: List<String>? = null,
    /**
     * The application's language and region, such as `pl_PL`, while the system stays English: the Mac's per-app
     * language, Android's per-app locale, and on Linux and Windows the JVM locale, where a person sets the session
     * language instead. `en_US` returns the first two to the system language. iOS takes it as launch arguments
     * ([withLanguage]). Null leaves the language as it is.
     */
    val language: String? = null,
) {
    /** [language] as each target takes it: iOS as `-AppleLanguages` and `-AppleLocale` arguments, the others as is. */
    fun withLanguage(
        target: Target,
        language: String?,
    ): LaunchOptions {
        if (language == null) return this
        val (code, _) = splitLanguage(language)
        return if (target.isApple) {
            copy(
                arguments = arguments + listOf("-AppleLanguages", "($code)", "-AppleLocale", language),
            )
        } else {
            copy(language = language)
        }
    }
}

@Serializable
data class LaunchResult(
    val pid: Long? = null,
    val udid: String? = null,
    val logPath: String? = null,
    val windowId: Long? = null,
    val systemLogPath: String? = null,
)

@Serializable
data class StatusResult(
    val installed: Boolean,
    val running: Boolean,
    val pid: Long? = null,
    val udid: String? = null,
    val appPath: String? = null,
    val containerPath: String? = null,
    val signingMode: String? = null,
    val windowId: Long? = null,
    val logPath: String? = null,
    val lastRunId: String? = null,
)

@Serializable
data class ResetPlan(
    val deletions: List<String>,
    val uninstall: Boolean,
    val performed: Boolean,
    val backupDirectory: String? = null,
)

@Serializable
data class LogsResult(
    val logPath: String? = null,
    val lines: List<String> = emptyList(),
)

interface Lifecycle {
    fun doctor(): List<DoctorCheck>

    /** A short live check that the target accepts UI automation, and what it read on the way; empty where no probe exists. */
    fun automationProbe(): List<DoctorCheck> = emptyList()

    fun build(options: BuildOptions): BuildResult

    fun install(): StatusResult

    fun launch(options: LaunchOptions): LaunchResult

    fun terminate(): StatusResult

    fun status(): StatusResult
}

interface Evidence {
    fun screenshot(
        name: String,
        out: Path?
    ): Path

    fun logs(
        tail: Int,
        streamSeconds: Int?
    ): LogsResult

    /** The tail of the iPhone system log that `launch --system-log` keeps; only the device has one. */
    fun systemLogs(tail: Int): LogsResult = throw ControlException(
        ErrorCode.UNSUPPORTED_ON_TARGET,
        "Only the device target keeps a system log.",
        "Use `logs` for the application log.",
    )

    fun databasePaths(): List<Path>

    fun reset(
        dryRun: Boolean,
        keepInstall: Boolean
    ): ResetPlan

    fun cleanup(
        dryRun: Boolean,
        purgeDerivedData: Boolean
    ): List<String>
}

interface Interaction {
    fun snapshot(
        root: Query?,
        maxDepth: Int?
    ): SnapshotNode

    fun runScenario(scenario: Scenario): RunResult

    /**
     * Types into whatever the addressed process has focused, without resolving an element. A window that exposes no
     * accessibility tree, such as the macOS helper's open panel, can be reached no other way.
     */
    fun typeFocused(
        text: String,
        clear: Boolean,
        submit: Boolean
    ): Unit = throw ControlException(
        ErrorCode.UNSUPPORTED_ON_TARGET,
        "Typing into the focused element without a query is a desktop capability.",
        "Pass an element query, or use -t desktop with --process.",
    )

    /** Waits until the addressed process owns, or no longer owns, a visible window; for a window with no element tree. */
    fun awaitWindow(
        timeoutSeconds: Double,
        present: Boolean
    ): Unit = throw ControlException(
        ErrorCode.UNSUPPORTED_ON_TARGET,
        "Waiting for a process window is a desktop capability.",
        "Pass an element query, or use -t desktop with --process.",
    )
}

interface Backend :
    Lifecycle,
    Evidence,
    Interaction {
    val target: Target
}

/** A language and region such as `pl_PL` as its two parts; anything else is refused before it reaches a shell. */
fun splitLanguage(language: String): Pair<String, String> {
    val match = Regex("([a-z]{2,3})_([A-Z]{2})").matchEntire(language)
        ?: throw ControlException(ErrorCode.USAGE, "'$language' is not a language and region such as pl_PL.")
    return match.groupValues[1] to match.groupValues[2]
}

/** The JVM properties that start Posato in [language], such as `pl_PL`. */
fun javaLocaleProperties(language: String): String {
    val (code, region) = splitLanguage(language)
    return "-Duser.language=$code -Duser.country=$region"
}

/** Whether [language] is English, which the Mac and Android take as the system language again. */
fun isEnglish(language: String): Boolean = splitLanguage(language).first == "en"
