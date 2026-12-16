package app.posato.control.vm

import app.posato.control.cli.GuideCaptureCommand
import app.posato.control.core.ControlException
import app.posato.control.core.ErrorCode
import app.posato.control.guide.PendingMarkers
import app.posato.control.model.humanLines
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/**
 * `guide capture --out DIR` or `--out=DIR`: the option leaves the forwarded arguments, and DIR receives the guest's
 * screenshots. The guide command also gains `--draw-on-host`, since the guest cannot draw the markers' numbers, and
 * loses `--human`, since the host reads the captured files from the JSON envelope and prints the summary itself.
 */
internal fun guideOutOnHost(forwarded: List<String>): Pair<List<String>, Path?> {
    if (forwarded.firstOrNull() != GUIDE_COMMAND) return forwarded to null
    return takeDirectory(withoutHuman(forwarded) + DRAW_ON_HOST_OPTION, OUT_OPTION)
}

/**
 * `--artifacts DIR` names a host directory, so the option leaves the forwarded arguments: the guest keeps its run under
 * [GUEST_RUNS], where the relay copies it from, and the copy lands in DIR.
 */
internal fun artifactsOnHost(forwarded: List<String>): Pair<List<String>, Path?> = takeDirectory(forwarded, ARTIFACTS_OPTION)

/** [args] without `[option] DIR` and `[option]=DIR`, and the last DIR given, which is the one Clikt would keep. */
private fun takeDirectory(
    args: List<String>,
    option: String,
): Pair<List<String>, Path?> {
    val kept = mutableListOf<String>()
    var directory: String? = null
    val words = args.iterator()
    while (words.hasNext()) {
        val word = words.next()
        when {
            word == option -> {
                directory = if (words.hasNext()) words.next() else throw ControlException(ErrorCode.USAGE, "$option needs a directory.")
            }

            word.startsWith("$option=") -> {
                directory = word.substringAfter('=')
            }

            else -> {
                kept += word
            }
        }
    }
    return kept to directory?.let { Path.of(it).toAbsolutePath() }
}

/**
 * Finishes a relayed `guide capture` whose run directory was copied to [guestRun]: draws the markers, which the guest's
 * JDK cannot, copies a successful run's images to [out], and returns the output as [forwarded] asked for it.
 */
internal fun finishGuide(
    forwarded: List<String>,
    output: GuestOutput,
    guestRun: Path,
    out: Path?,
): GuestOutput {
    if (forwarded.firstOrNull() != GUIDE_COMMAND) return output
    PendingMarkers.drawAll(guestRun.resolve(GuideCaptureCommand.DEFAULT_DIRECTORY))
    if (out != null && output.exitCode == 0) copyGuideScreenshots(guestRun, out, parseEnvelope(output.envelope)?.artifacts.orEmpty())
    return if (HUMAN_OPTION in forwarded) humanOutput(output) else output
}

/**
 * Copies the guide images among the [reported] artifacts of this invocation to [target]. The run directory can also
 * hold images of earlier invocations with the same `--run-id`, which stay where they are.
 */
internal fun copyGuideScreenshots(
    guestRun: Path,
    target: Path,
    reported: List<String>,
) {
    val source = guestRun.resolve(GuideCaptureCommand.DEFAULT_DIRECTORY)
    reported.map { Path.of(it) }.filter { it.startsWith(source) }.forEach { file ->
        val destination = target.resolve(source.relativize(file).toString())
        Files.createDirectories(destination.parent)
        Files.copy(file, destination, StandardCopyOption.REPLACE_EXISTING)
    }
}

/** The output as the guest would have printed it with `--human`, for a command the host relayed without that option. */
internal fun humanOutput(output: GuestOutput): GuestOutput {
    val envelope = parseEnvelope(output.envelope) ?: return output
    return output.copy(envelope = envelope.humanLines().joinToString("\n", postfix = "\n"))
}

private const val GUIDE_COMMAND = "guide"
private const val ARTIFACTS_OPTION = "--artifacts"
private const val OUT_OPTION = "--out"
private const val DRAW_ON_HOST_OPTION = "--draw-on-host"
