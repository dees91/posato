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
 * A change to the release roadmap takes a new revision: when the roadmap in the working tree differs from its
 * version at the merge base with [baseRef] in any line besides the `Revision` header, the header's number must be
 * higher. It may rise by more than one only when the prose names each skipped revision, as a pull request that
 * carries two revisions does. In #247 the rows changed while the header stayed at 47 until review caught it.
 *
 * Without a merge base, or when the roadmap is new at the base, there is nothing to compare and the task says so.
 * The task declares no outputs, so it runs every time: its result depends on the base, not only on the file.
 */
abstract class VerifyRoadmapRevision : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val roadmap: RegularFileProperty

    @get:Input
    abstract val baseRef: Property<String>

    @get:Internal
    abstract val repositoryDirectory: DirectoryProperty

    @get:Inject
    abstract val execOperations: ExecOperations

    @TaskAction
    fun verify() {
        val root = repositoryDirectory.get().asFile
        val path = roadmap.get().asFile.relativeTo(root).invariantSeparatorsPath
        val base = git("merge-base", "HEAD", baseRef.get())?.trim()
        if (base == null) {
            logger.warn("Roadmap revision not checked: no merge base with ${baseRef.get()}; fetch it to compare $path.")
            return
        }
        val baseText = git("show", "$base:$path")
        if (baseText == null) {
            logger.lifecycle("Roadmap revision not checked: $path does not exist at the merge base with ${baseRef.get()}.")
            return
        }
        val current = roadmap.get().asFile.readText().lines()
        val previous = baseText.lines()
        val (currentIndex, currentRevision) = header(current, "the working tree")
        val (previousIndex, previousRevision) = header(previous, "the merge base")
        val changed = current.filterIndexed { index, _ -> index != currentIndex } !=
            previous.filterIndexed { index, _ -> index != previousIndex }
        val unnamed = (previousRevision + 1 until currentRevision).filterNot { skipped ->
            current.any { Regex("""\bRevision $skipped\b""").containsMatchIn(it) }
        }
        val problem = when {
            currentRevision < previousRevision -> "the revision falls from $previousRevision to $currentRevision"
            changed && currentRevision == previousRevision -> "the roadmap changed but its revision is still $previousRevision"
            unnamed.isNotEmpty() -> "the revision rises to $currentRevision, but no prose names revision ${unnamed.joinToString()}"
            else -> null
        }
        if (problem != null) {
            throw GradleException(
                "$path: $problem (compared with the merge base with ${baseRef.get()}).\n" +
                    "Any change to the roadmap takes the next revision: raise the number in the \"- **Revision:**\" " +
                    "header, describe the change there, and add its revision paragraph.",
            )
        }
    }

    /** The index of the `Revision` header line and its number. */
    private fun header(
        lines: List<String>,
        where: String,
    ): Pair<Int, Int> {
        lines.forEachIndexed { index, line ->
            HEADER.find(line)?.let { return index to it.groupValues[1].toInt() }
        }
        throw GradleException("The roadmap in $where has no \"- **Revision:** N\" header line.")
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
        val HEADER = Regex("""^- \*\*Revision:\*\* (\d+)""")
    }
}
