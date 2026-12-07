package app.posato.buildlogic

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.process.ExecOperations
import java.io.ByteArrayOutputStream
import javax.inject.Inject

/**
 * Keeps checkpoint writing one release behind checkpoint reading (ADR 0007 phase 2b amendment, decision D1).
 *
 * The first writing release in [gateSource] must be its reader release with the minor raised by one and patch 0.
 * When the application version in [versionFile] is past the reader release, the tag `v<reader>` must exist and its
 * [readerExchangePath] must skip checkpoint chunks in the feed (`isCheckpointChunk`). The task declares no outputs, so
 * it runs every time: its result depends on the tags, not only on the files.
 */
abstract class VerifyCheckpointReleaseGate : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val gateSource: RegularFileProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val versionFile: RegularFileProperty

    @get:Input
    abstract val readerExchangePath: Property<String>

    @get:Internal
    abstract val repositoryDirectory: DirectoryProperty

    @get:Inject
    abstract val execOperations: ExecOperations

    @TaskAction
    fun verify() {
        val version = VERSION.find(versionFile.get().asFile.readText())?.groupValues?.get(1).orEmpty()
        val problems = checkpointGateProblems(gateSource.get().asFile.readText(), version) { tag ->
            git("show", "$tag:${readerExchangePath.get()}")
        }
        if (problems.isNotEmpty()) {
            throw GradleException(
                "Checkpoint release gate:\n" + problems.joinToString("\n") { problem -> "- $problem" } +
                    "\nSee docs/development/releasing.md, step 2.",
            )
        }
    }

    private fun git(vararg arguments: String): String? {
        val output = ByteArrayOutputStream()
        val result = runCatching {
            execOperations.exec {
                workingDir = repositoryDirectory.get().asFile
                commandLine("git", *arguments)
                standardOutput = output
                errorOutput = ByteArrayOutputStream()
                isIgnoreExitValue = true
            }
        }.getOrNull()
        return output.toString(Charsets.UTF_8).takeIf { result?.exitValue == 0 }
    }

    private companion object {
        val VERSION = Regex("""(?m)^MARKETING_VERSION\s*=\s*(\S+)\s*$""")
    }
}

/**
 * The problems of the gate constants in [gateSource] against [applicationVersion]; [readerExchangeAt] answers the
 * reader's exchange source at a tag, or null when the tag does not exist.
 */
fun checkpointGateProblems(
    gateSource: String,
    applicationVersion: String,
    readerExchangeAt: (String) -> String?,
): List<String> {
    val reader = release(constant(gateSource, "READER_RELEASE"))
    val first = release(constant(gateSource, "FIRST_WRITING_RELEASE"))
    val application = release(applicationVersion)
    if (reader == null || first == null) {
        return listOf("READER_RELEASE and FIRST_WRITING_RELEASE must both be major.minor.patch constants in CheckpointWritingGate.")
    }
    if (application == null) return listOf("MARKETING_VERSION \"$applicationVersion\" in Version.xcconfig is not major.minor.patch.")
    val problems = mutableListOf<String>()
    val next = listOf(reader[0], reader[1] + 1, 0)
    if (first != next) {
        problems += "FIRST_WRITING_RELEASE is ${first.joinToString(".")}; it must be ${next.joinToString(".")}, " +
            "the release after READER_RELEASE ${reader.joinToString(".")}."
    }
    if (compareReleases(application, reader) > 0) {
        val tag = "v" + reader.joinToString(".")
        val source = readerExchangeAt(tag)
        when {
            source == null -> {
                problems += "the version is past the reader release, but tag $tag is missing; fetch the tags."
            }

            !source.contains("isCheckpointChunk") -> {
                problems += "tag $tag does not skip checkpoint chunks (isCheckpointChunk); " +
                    "the reader did not ship, so no later release may write."
            }
        }
    }
    return problems
}

private fun constant(
    source: String,
    name: String,
): String? {
    return Regex("""const val $name = "([^"]*)"""").find(source)?.groupValues?.get(1)
}

private fun release(version: String?): List<Int>? {
    val parts = version?.split('.') ?: return null
    if (parts.size != 3 || parts.any { part -> part.isEmpty() || !part.all(Char::isDigit) || (part.length > 1 && part[0] == '0') }) return null
    return parts.map(String::toInt)
}

private fun compareReleases(
    left: List<Int>,
    right: List<Int>,
): Int {
    return left.zip(right).map { (a, b) -> a.compareTo(b) }.firstOrNull { it != 0 } ?: 0
}
