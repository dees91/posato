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
import app.posato.control.guide.GuideScreens
import app.posato.control.guide.PixelRect
import app.posato.control.guide.TapMarkers
import app.posato.control.model.Query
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
 * Captures one guide's screens on one target in each requested language (QUALITY-029). It runs the platform's prepare
 * commands once in English, then for each language relaunches Posato in it, walks the screens in order, captures each,
 * finds each marker in the accessibility tree, and draws the numbered markers on the capture.
 */
class GuideCaptureCommand : ControlCommand("capture", "Capture a guide's screens with numbered tap markers in each shipped language.") {
    private val guideFile by option("--guide", help = "The guide's screen list (JSON), or - for standard input.").required()
    private val languages by option(
        "--language",
        help = "A shipped language code, such as pl; repeat or separate with commas. Default: all.",
    ).multiple()
    private val out by option("--out", help = "Directory for <guide>/<platform>/<language>/<screen>.png; default: the run directory.")
        .path(canBeFile = false)
    private val skipPrepare by option("--skip-prepare", help = "Leave out the prepare commands, for a rerun on a state they already made.").flag()

    override fun execute(session: Session): JsonElement {
        val target = session.target()
        val text = if (guideFile == STANDARD_INPUT) System.`in`.readBytes().decodeToString() else Files.readString(Path.of(guideFile))
        val guide = GuideScreens.parse(text)
        val block = guide.forTarget(target)
        val selected = GuideLanguage.select(languages)
        val platform = GuideScreens.platformOf(target)
        val root = (out?.toAbsolutePath() ?: session.context.runDirectory.resolve(DEFAULT_DIRECTORY)).resolve(guide.guide).resolve(platform)
        val backend = session.backend()
        val capture = GuideCapture(session, backend, target)
        val prepared = if (skipPrepare) emptyList() else capture.prepare(block.prepare)
        val files = mutableListOf<CapturedScreen>()
        try {
            selected.forEach { language ->
                capture.relaunch(language)
                block.screens.forEach { screen -> files += capture.capture(screen, language, root.resolve(language.code)) }
            }
        } finally {
            // The Mac and Android keep a per-app language; English gives the next run the system language again.
            if (selected.any { !it.isEnglish } && (target == Target.DESKTOP || target == Target.ANDROID)) {
                runCatching { backend.terminate() }
                runCatching { backend.launch(LaunchOptions().withLanguage(target, GuideLanguage.one(GuideLanguage.ENGLISH).localeId)) }
            }
        }
        return buildJsonObject {
            put("guide", guide.guide)
            put("platform", platform)
            put("out", session.layout.relativize(root))
            putJsonArray("languages") { selected.forEach { add(JsonPrimitive(it.code)) } }
            putJsonArray("prepare") { prepared.forEach { add(it) } }
            putJsonArray("screens") {
                files.forEach { shot ->
                    add(
                        buildJsonObject {
                            put("language", shot.language)
                            put("screen", shot.screen)
                            put("file", session.layout.relativize(shot.file))
                            putJsonArray("markers") {
                                shot.markers.forEachIndexed { index, rect ->
                                    add(
                                        buildJsonObject {
                                            put("number", index + 1)
                                            putJsonObject("rect") {
                                                put("x", rect.x)
                                                put("y", rect.y)
                                                put("w", rect.w)
                                                put("h", rect.h)
                                            }
                                        },
                                    )
                                }
                            }
                        },
                    )
                }
            }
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
    val markers: List<PixelRect>,
)

private class GuideCapture(
    private val session: Session,
    private val backend: Backend,
    private val target: Target,
) {
    private val context: RunContext = session.context

    /**
     * Runs each prepare command through this driver's own launcher, in English, as a separate run whose envelope stays
     * in its own run directory. The flows read English labels, so the application is relaunched in English first.
     */
    fun prepare(commands: List<List<String>>): List<JsonObject> {
        if (commands.isEmpty()) return emptyList()
        backend.launch(LaunchOptions().withLanguage(target, GuideLanguage.one(GuideLanguage.ENGLISH).localeId))
        val launcher = session.layout.toolDirectory.resolve(LAUNCHER)
        if (!Files.isExecutable(launcher)) {
            throw ControlException(
                ErrorCode.PRECONDITION_NOT_MET,
                "The driver's launcher is missing at ${session.layout.relativize(launcher)}.",
                INSTALL_HINT,
            )
        }
        return commands.mapIndexed { index, arguments ->
            val runId = "${context.runId}-prepare-${index + 1}"
            val targetOptions = listOf("-t", target.id) + listOfNotNull(session.options.udid?.let { "--udid" }, session.options.udid)
            val output = context.subprocess.run(
                listOf(launcher.toString()) + arguments + targetOptions + listOf("--run-id", runId),
                timeout = Duration.ofMinutes(PREPARE_MINUTES),
            )
            val envelope = runCatching { ControlJson.lenient.parseToJsonElement(output.stdout).jsonObject }.getOrNull()
            val ok = envelope?.get("ok")?.jsonPrimitive?.boolean == true
            if (!ok) {
                val error = envelope?.get("error")?.toString() ?: output.stderr.trim().lines().lastOrNull().orEmpty()
                throw ControlException(
                    ErrorCode.PRECONDITION_NOT_MET,
                    "Prepare command ${index + 1} (${arguments.joinToString(" ")}) failed in run $runId: $error",
                    "Start from a freshly onboarded Posato, or pass --skip-prepare when an earlier run already prepared it.",
                )
            }
            buildJsonObject {
                put("command", arguments.joinToString(" "))
                put("runId", runId)
            }
        }
    }

    /** Starts Posato afresh in [language], so the walk of screens begins on Session. */
    fun relaunch(language: GuideLanguage) {
        backend.terminate()
        backend.launch(LaunchOptions().withLanguage(target, language.localeId))
    }

    fun capture(
        screen: GuideScreen,
        language: GuideLanguage,
        directory: Path,
    ): CapturedScreen {
        val label = "${language.code}/${screen.name}"
        FlowSteps.run(backend, screen.reach + FlowSteps.sleep(screen.settleSeconds))
        val raw = backend.screenshot("guide-${language.code}-${screen.name}", null)
        val tree = backend.snapshot(null, null)
        val treeFile = context.artifactPath("guide-trees", "${language.code}-${screen.name}.json")
        Files.writeString(treeFile, ControlJson.pretty.encodeToString(SnapshotNode.serializer(), tree))
        val image = ImageIO.read(raw.toFile())
            ?: throw ControlException(ErrorCode.COMMAND_FAILED, "The capture of $label at ${session.layout.relativize(raw)} is not a readable image.")
        val geometry = CaptureGeometry.of(target, tree, image.width, image.height)
        val rects = screen.markers.map { query -> geometry.toPixels(locate(tree, query, label, treeFile).frame) }
        val marked = TapMarkers.draw(TapMarkers.crop(image, geometry.crop), rects, geometry.markerUnit)
        Files.createDirectories(directory)
        val file = directory.resolve("${screen.name}.png")
        if (!ImageIO.write(marked, "png", file.toFile())) throw ControlException(ErrorCode.COMMAND_FAILED, "No PNG writer is available.")
        context.recordArtifact(file)
        return CapturedScreen(language.code, screen.name, file, rects)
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
        const val PREPARE_MINUTES = 15L
    }
}
