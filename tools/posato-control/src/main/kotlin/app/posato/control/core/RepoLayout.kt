package app.posato.control.core

import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.io.path.readText

class RepoLayout(
    val root: Path,
    /** Shared by every worktree and clone, so cited evidence outlives the checkout that recorded it ([sharedRunsDirectory]). */
    val runsDirectory: Path = sharedRunsDirectory(System.getenv(), Path.of(System.getProperty("user.home"))),
) {
    val gradlew: Path = root.resolve("gradlew")
    val localProperties: Path = root.resolve("local.properties")
    val verificationDirectory: Path = root.resolve("build").resolve("verification")
    val latestRunLink: Path = verificationDirectory.resolve("latest")
    val stateFile: Path = verificationDirectory.resolve("state.json")
    val nativeDirectory: Path = verificationDirectory.resolve("native")
    val driverDirectory: Path = verificationDirectory.resolve("driver")

    /** The hub of `relay`: the devices' local Posato folders converge on it, standing in for a folder synchronization service. */
    val syncFolder: Path = verificationDirectory.resolve("sync-folder")
    val toolDirectory: Path = root.resolve("tools").resolve("posato-control")
    val accessibilityBridgeSource: Path = toolDirectory.resolve("native").resolve("macos").resolve("PosatoAxBridge.swift")
    val accessibilityBridgeBinary: Path = nativeDirectory.resolve("posato-ax-bridge")
    val accessibilityBridgeCommand: Path = nativeDirectory.resolve("posato-ax-bridge.command")
    val iosProject: Path = root.resolve("iosApp").resolve("iosApp.xcodeproj")
    val driverProject: Path = toolDirectory.resolve("ios-driver").resolve("PosatoDriver.xcodeproj")
    val stagedDesktopApplication: Path = root
        .resolve("desktopApp")
        .resolve("build")
        .resolve("compose")
        .resolve("binaries")
        .resolve("main")
        .resolve(STAGED_PACKAGE_DIRECTORY)
        .resolve("Posato.app")

    /** Written only inside a Tart guest by `vm install`: the installed candidate that replaces the staged package. */
    val installedApplicationMarker: Path = verificationDirectory.resolve("desktop-application")

    /** The bundle desktop commands drive: an installed candidate when the marker names one, otherwise the staged package. */
    val desktopApplication: Path
        get() = if (installedApplicationMarker.exists()) Path.of(installedApplicationMarker.readText().trim()) else stagedDesktopApplication

    fun derivedData(name: String): Path = verificationDirectory.resolve("derived-data").resolve(name)

    fun relativize(path: Path): String = if (path.startsWith(root)) root.relativize(path).toString() else path.toString()

    companion object {
        /** The driver's own staging directory, apart from the `development-package` that `./gradlew quality` signs ad hoc. */
        const val STAGED_PACKAGE_DIRECTORY = "verification-package"

        /** Overrides where run directories live, for CI, tests, and a guest that keeps its runs in its own checkout. */
        const val RUNS_DIRECTORY_VARIABLE = "POSATO_RUNS_DIR"

        /**
         * `$POSATO_RUNS_DIR`, otherwise `posato/verification/runs` under the XDG state home (`~/.local/state` when
         * `XDG_STATE_HOME` is unset or relative): outside every checkout, so removing a worktree keeps its evidence.
         */
        fun sharedRunsDirectory(
            environment: Map<String, String>,
            home: Path
        ): Path {
            environment[RUNS_DIRECTORY_VARIABLE]?.takeIf { it.isNotBlank() }?.let { return Path.of(it).toAbsolutePath() }
            val stateHome = environment["XDG_STATE_HOME"]?.takeIf { it.isNotBlank() }?.let(Path::of)?.takeIf { it.isAbsolute }
                ?: home.resolve(".local").resolve("state")
            return stateHome.resolve("posato").resolve("verification").resolve("runs")
        }

        private const val ROOT_MARKER = "rootProject.name = \"Posato\""

        fun discover(start: Path = Path.of("").toAbsolutePath()): RepoLayout {
            System.getenv("POSATO_REPO_ROOT")?.let { override ->
                val candidate = Path.of(override).toAbsolutePath()
                if (isRoot(candidate)) return RepoLayout(candidate)
            }
            var current: Path? = start
            while (current != null) {
                if (isRoot(current)) return RepoLayout(current)
                current = current.parent
            }
            throw ControlException(
                ErrorCode.COMMAND_FAILED,
                "The Posato repository root was not found above $start.",
                "Run the tool from inside the repository checkout or set POSATO_REPO_ROOT.",
            )
        }

        private fun isRoot(candidate: Path): Boolean {
            val settings = candidate.resolve("settings.gradle.kts")
            return settings.exists() && Files.isRegularFile(settings) && settings.readText().contains(ROOT_MARKER)
        }
    }
}
