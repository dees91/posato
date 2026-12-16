package app.posato.control.cli

import app.posato.control.backend.Backend
import app.posato.control.backend.LaunchOptions
import app.posato.control.core.ControlException
import app.posato.control.core.ControlJson
import app.posato.control.core.ErrorCode
import app.posato.control.core.RunContext
import app.posato.control.core.Target
import app.posato.control.guide.CaptureGeometry
import app.posato.control.guide.GuideLanguage
import app.posato.control.guide.GuideScreen
import app.posato.control.guide.GuideVariant
import app.posato.control.guide.MarkerShape
import app.posato.control.guide.PendingMarkers
import app.posato.control.guide.PlacedMarker
import app.posato.control.guide.TapMarkers
import app.posato.control.guide.commandWords
import app.posato.control.guide.requireVisible
import app.posato.control.model.Query
import app.posato.control.model.Roles
import app.posato.control.model.SnapshotNode
import app.posato.control.scenario.QueryMatcher
import app.posato.control.vm.STANDARD_INPUT
import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.parameters.options.flag
import com.github.ajalt.clikt.parameters.options.multiple
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.options.required
import com.github.ajalt.clikt.parameters.types.path
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.nio.file.Files
import java.nio.file.Path
import java.time.Duration
import javax.imageio.ImageIO

/** Screenshots for the help guides on `posato.app`. */
class GuideCommand : CliktCommand(name = "guide") {
    override fun help(context: Context): String = "Make the help guides' screenshots from the running application."

    override fun run() = Unit
}

/**
 * Captures the screens of one guide variant on one target in each requested language (QUALITY-029), from the guide's
 * `HELP-001` source: `<guide>/<platform>.md`. Before a screen it runs the setup commands that no earlier screen ran,
 * in English; then for each language it launches Posato in that language, runs the screen's reach steps, captures the
 * screen, finds each marker in the accessibility tree, and draws the numbered markers on the capture.
 */
class GuideCaptureCommand : ControlCommand("capture", "Capture a guide's screens with numbered tap markers in each shipped language.") {
    private val guide by option(
        "--guide",
        help = "The guide's directory, such as docs/help/en/guides/daily-limit, or - for the platform file on standard input.",
    ).required()
    private val guideId by option("--guide-id", help = "The guide's identifier when --guide is -; otherwise the directory's name.")
    private val languages by option(
        "--language",
        help = "A shipped language code, such as pl; repeat or separate with commas. Default: all.",
    ).multiple()
    private val screens by option("--screen", help = "Capture only this screen id; repeatable. Default: every screen.").multiple()
    private val out by option(
        "--out",
        help = "Directory for <language>/<guide>/<platform>/<screen>.png, such as docs/help/screenshots; default: the run directory.",
    ).path(canBeFile = false)
    private val drawOnHost by option(
        "--draw-on-host",
        hidden = true,
        help = "Leave each capture's markers in <screen>.markers.json for the host to draw; the macOS relay passes it.",
    ).flag()
    private val skipSetup by option("--skip-setup", help = "Leave out the setup commands, for a rerun on a state they already made.").flag()

    override fun execute(session: Session): JsonElement {
        val target = session.target()
        val platform = GuideVariant.platformOf(target)
        val (id, variant) = readVariant(platform)
        unknownScreen(variant)?.let { throw ControlException(ErrorCode.USAGE, "The $platform variant of $id has no screen $it.") }
        val selected = GuideLanguage.select(languages)
        val root = out?.toAbsolutePath() ?: session.context.runDirectory.resolve(DEFAULT_DIRECTORY)
        val capture = GuideCapture(session, session.backend(), target, drawOnHost)
        val done = mutableListOf<String>()
        val setupRuns = mutableListOf<JsonObject>()
        val files = mutableListOf<CapturedScreen>()
        val gaps = mutableListOf<GuideScreen>()
        try {
            variant.screens.filter { screens.isEmpty() || it.id in screens }.forEach { screen ->
                if (screen.gap != null) {
                    gaps += screen
                    return@forEach
                }
                // A screen's setup creates its data; what an earlier screen already created is not created twice.
                val pending = screen.setup.filter { it !in done }
                if (!skipSetup && pending.isNotEmpty()) setupRuns += capture.setup(pending, done.size)
                done += pending
                selected.forEach { language ->
                    capture.relaunch(language)
                    files += capture.capture(screen, language, root.resolve(language.code).resolve(id).resolve(platform))
                }
            }
        } finally {
            // The Mac and Android keep a per-app language, and every target leaves Posato running in the last one, so
            // English gives the next command the language its flows read.
            if (selected.any { !it.isEnglish }) {
                runCatching { capture.relaunch(GuideLanguage.one(GuideLanguage.ENGLISH)) }
            }
        }
        return report(session, Report(id, platform, root, selected, setupRuns, files, gaps))
    }

    /** The guide's identifier and its variant for [platform], from the guide's directory or standard input. */
    private fun readVariant(platform: String): Pair<String, GuideVariant> {
        if (guide == STANDARD_INPUT) {
            val id = guideId(null)
            return id to GuideVariant.parse(System.`in`.readBytes().decodeToString(), "$id/$platform.md")
        }
        val directory = Path.of(guide)
        val file = directory.resolve("$platform.md")
        if (!Files.isRegularFile(file)) {
            throw ControlException(
                ErrorCode.USAGE,
                "The guide at $directory has no $platform.md, so it does not cover this target's system.",
                "Pass a guide directory that holds $platform.md, such as docs/help/en/guides/<guide-id>.",
            )
        }
        val id = guideId(directory.toAbsolutePath().normalize().fileName.toString())
        return id to GuideVariant.parse(Files.readString(file), "$id/$platform.md")
    }

    /** The guide's identifier, a path segment of every image, so it must be an identifier as the format writes one. */
    private fun guideId(directoryName: String?): String {
        val id = guideId ?: directoryName ?: throw ControlException(ErrorCode.USAGE, "--guide - needs --guide-id.")
        if (!GuideVariant.isIdentifier(id)) {
            throw ControlException(ErrorCode.USAGE, "The guide id '$id' is not lower-case words joined by hyphens.", "Pass --guide-id.")
        }
        return id
    }

    private fun unknownScreen(variant: GuideVariant): String? = screens.firstOrNull { wanted -> variant.screens.none { it.id == wanted } }

    private class Report(
        val id: String,
        val platform: String,
        val root: Path,
        val languages: List<GuideLanguage>,
        val setupRuns: List<JsonObject>,
        val files: List<CapturedScreen>,
        val gaps: List<GuideScreen>,
    )

    private fun report(
        session: Session,
        report: Report,
    ): JsonElement = buildJsonObject {
        put("guide", report.id)
        put("platform", report.platform)
        put("out", session.layout.relativize(report.root))
        putJsonArray("languages") { report.languages.forEach { add(JsonPrimitive(it.code)) } }
        putJsonArray("setup") { report.setupRuns.forEach { add(it) } }
        putJsonArray("gaps") {
            report.gaps.forEach { screen ->
                add(
                    buildJsonObject {
                        put("screen", screen.id)
                        put("gap", screen.gap)
                    },
                )
            }
        }
        putJsonArray("screens") {
            report.files.forEach { shot ->
                add(
                    buildJsonObject {
                        put("language", shot.language)
                        put("screen", shot.screen)
                        put("file", session.layout.relativize(shot.file))
                        putJsonArray("markers") { shot.markers.forEach { add(markerJson(it)) } }
                    },
                )
            }
        }
    }

    private fun markerJson(marker: PlacedMarker): JsonObject = buildJsonObject {
        put("n", marker.number)
        put("action", marker.shape.id)
        putJsonObject("rect") {
            put("x", marker.rect.x)
            put("y", marker.rect.y)
            put("w", marker.rect.w)
            put("h", marker.rect.h)
        }
    }

    companion object {
        /** Under the run directory, also inside a macOS guest, whose relay copies it to the host's `--out`. */
        internal const val DEFAULT_DIRECTORY = "guide-screenshots"
    }
}

internal class CapturedScreen(
    val language: String,
    val screen: String,
    val file: Path,
    val markers: List<PlacedMarker>,
)

private class GuideCapture(
    private val session: Session,
    private val backend: Backend,
    private val target: Target,
    private val drawOnHost: Boolean,
) {
    private val context: RunContext = session.context

    /**
     * Runs each setup command through this driver's own launcher, in English, as a separate run nested in this run's
     * directory, `setup/<run id>-setup-<n>`, so a macOS guest's relay copies it back with the rest. The flows read English
     * labels, so Posato is launched in English first.
     */
    fun setup(
        commands: List<String>,
        earlier: Int,
    ): List<JsonObject> {
        relaunch(GuideLanguage.one(GuideLanguage.ENGLISH))
        val launcher = session.layout.toolDirectory.resolve(LAUNCHER)
        if (!Files.isExecutable(launcher)) {
            throw ControlException(
                ErrorCode.PRECONDITION_NOT_MET,
                "The driver's launcher is missing at ${session.layout.relativize(launcher)}.",
                INSTALL_HINT,
            )
        }
        return commands.mapIndexed { index, command ->
            val runId = "${context.runId}-setup-${earlier + index + 1}"
            val output = context.subprocess.run(
                listOf(launcher.toString()) + commandWords(command) + globalOptions(runId),
                timeout = Duration.ofMinutes(SETUP_MINUTES),
            )
            val envelope = runCatching { ControlJson.lenient.parseToJsonElement(output.stdout).jsonObject }.getOrNull()
            if (envelope?.get("ok")?.jsonPrimitive?.boolean != true) {
                val error = envelope?.get("error")?.toString() ?: output.stderr.trim().lines().lastOrNull().orEmpty()
                throw ControlException(
                    ErrorCode.PRECONDITION_NOT_MET,
                    "The setup command '$command' failed in run $runId: $error",
                    "Start from a set-up Posato with no data, as docs/help/README.md requires, or pass --skip-setup when an earlier run made it.",
                )
            }
            buildJsonObject {
                put("command", command)
                put("runId", runId)
            }
        }
    }

    /** The target, timeout, and verbosity of this run, for a setup run under `setup/` in its directory. */
    private fun globalOptions(runId: String): List<String> {
        val options = session.options
        return listOf("-t", target.id) +
            listOfNotNull(options.udid?.let { "--udid" }, options.udid) +
            listOf("--run-id", runId, "--artifacts", context.runDirectory.resolve(SETUP_DIRECTORY).toString()) +
            listOf("--timeout", options.timeoutSeconds.toString()) +
            listOfNotNull("--verbose".takeIf { options.verbose })
    }

    /** Starts Posato afresh in [language]; each screen's reach starts from the screen it opens on. */
    fun relaunch(language: GuideLanguage) {
        repeat(LAUNCH_ATTEMPTS) {
            backend.terminate()
            backend.launch(LaunchOptions().withLanguage(target, language.localeId))
            if (rendered()) return
        }
        throw ControlException(
            ErrorCode.COMMAND_FAILED,
            "Posato showed an empty window after $LAUNCH_ATTEMPTS launches in ${language.code}.",
            "Check the target with `snapshot`; the last capture is in the run directory.",
        )
    }

    /**
     * Whether the window shows labelled elements within [RENDER_SECONDS], then lets it settle for one poll. A reach starts
     * with a tap, and a tap does not wait: on Android a tap right after the launch found an empty window (observed
     * 2026-12-15). A window that stays empty gets one more launch.
     */
    private fun rendered(): Boolean {
        val deadline = System.nanoTime() + Duration.ofSeconds(RENDER_SECONDS).toNanos()
        while (System.nanoTime() < deadline) {
            // A window's own title is not content; a window still opening can refuse a snapshot.
            var labelled = false
            runCatching { backend.snapshot(null, null) }.getOrNull()?.walk { node: SnapshotNode ->
                if (node.role != Roles.WINDOW && !node.label.isNullOrBlank()) labelled = true
            }
            Thread.sleep(POLL_MILLIS)
            if (labelled) return true
        }
        return false
    }

    fun capture(
        screen: GuideScreen,
        language: GuideLanguage,
        directory: Path,
    ): CapturedScreen {
        val label = "${language.code}/${screen.id}"
        FlowSteps.run(backend, screen.reach + FlowSteps.sleep(SETTLE_SECONDS))
        val raw = backend.screenshot("guide-${language.code}-${screen.id}", null)
        val tree = backend.snapshot(null, null)
        val treeFile = context.artifactPath("guide-trees", "${language.code}-${screen.id}.json")
        Files.writeString(treeFile, ControlJson.pretty.encodeToString(SnapshotNode.serializer(), tree))
        val image = ImageIO.read(raw.toFile())
            ?: throw ControlException(ErrorCode.COMMAND_FAILED, "The capture of $label at ${session.layout.relativize(raw)} is not a readable image.")
        val geometry = CaptureGeometry.of(target, tree, image.width, image.height)
        val markers = screen.markers.map { marker ->
            PlacedMarker(marker.n, geometry.toPixels(locate(tree, marker.query, label, treeFile).frame), MarkerShape.of(marker.action))
        }
        val cropped = TapMarkers.crop(image, geometry.crop)
        markers.forEach { requireVisible(it, cropped.width, cropped.height, label) }
        Files.createDirectories(directory)
        val file = directory.resolve("${screen.id}.png")
        val marked = if (drawOnHost) {
            val pending = PendingMarkers(geometry.markerUnit, markers)
            Files.writeString(
                directory.resolve(screen.id + PendingMarkers.SUFFIX),
                ControlJson.pretty.encodeToString(PendingMarkers.serializer(), pending),
            )
            cropped
        } else {
            TapMarkers.draw(cropped, markers, geometry.markerUnit)
        }
        if (!ImageIO.write(marked, "png", file.toFile())) throw ControlException(ErrorCode.COMMAND_FAILED, "No PNG writer is available.")
        context.recordArtifact(file)
        return CapturedScreen(language.code, screen.id, file, markers)
    }

    /** The one element a marker points at; Compose can publish a control twice, as a node and a child with its bounds. */
    private fun locate(
        tree: SnapshotNode,
        query: Query,
        label: String,
        treeFile: Path,
    ): SnapshotNode {
        val hits = QueryMatcher.findAll(tree, query).distinctBy { it.frame }
        return when {
            hits.isEmpty() -> throw ControlException(
                ErrorCode.ELEMENT_NOT_FOUND,
                "Screen $label: no element matches the marker ${query.describe()}.",
                "The tree is in ${session.layout.relativize(treeFile)}.",
            )

            hits.size > 1 -> throw ControlException(
                ErrorCode.ELEMENT_AMBIGUOUS,
                "Screen $label: ${hits.size} elements match the marker ${query.describe()}.",
                "Narrow the marker with index, near, or within; the tree is in ${session.layout.relativize(treeFile)}.",
            )

            else -> hits.single()
        }
    }

    private companion object {
        val LAUNCHER: Path = Path.of("build", "install", "posato-control", "bin", "posato-control")
        const val INSTALL_HINT = "Run ./gradlew :posato-control:installDist."
        const val SETUP_MINUTES = 15L
        const val SETUP_DIRECTORY = "setup"
        const val LAUNCH_ATTEMPTS = 2
        const val RENDER_SECONDS = 20L
        const val POLL_MILLIS = 1_000L
        const val SETTLE_SECONDS = 1.5
    }
}
