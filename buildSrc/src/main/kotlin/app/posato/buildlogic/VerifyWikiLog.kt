package app.posato.buildlogic

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

/**
 * Checks the wiki log's entries: `docs/wiki/log.md` merges with `merge=union`, so a rebase can join two entries'
 * lines without a conflict, and one on 2026-12-06 left two headings with no body between them. Every second-level
 * heading must read `## [YYYY-MM-DD] type | Title`, be followed by a body before the next heading, and carry a date
 * no earlier than the entry above it.
 */
abstract class VerifyWikiLog : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val log: RegularFileProperty

    @TaskAction
    fun verify() {
        val file = log.get().asFile
        val problems = wikiLogProblems(file.readText())
        if (problems.isNotEmpty()) {
            throw GradleException(
                "${file.name}: ${problems.joinToString("; ")}.\n" +
                    "Each entry is `## [YYYY-MM-DD] type | Title` followed by its body, appended in date order; " +
                    "after a rebase, date your entry the day of its closeout commit.",
            )
        }
    }
}

private val HEADING = Regex("""^## \[(\d{4}-\d{2}-\d{2})] [a-z][a-z-]* \| \S.*$""")

/** The problems of the wiki log [text], each naming its line; empty when the log is well formed. */
fun wikiLogProblems(text: String): List<String> {
    val problems = mutableListOf<String>()
    var openHeading: Int? = null
    var previousDate: String? = null
    text.lines().forEachIndexed { index, line ->
        val number = index + 1
        if (line.startsWith("## ")) {
            openHeading?.let { problems.add("the entry at line $it has no body") }
            openHeading = number
            val date = HEADING.find(line)?.groupValues?.get(1)
            when {
                date == null -> problems.add("line $number does not read `## [YYYY-MM-DD] type | Title`")
                previousDate != null && date < previousDate -> problems.add("line $number dates $date, before $previousDate above it")
            }
            if (date != null) previousDate = date
        } else if (line.isNotBlank()) {
            openHeading = null
        }
    }
    openHeading?.let { problems.add("the entry at line $it has no body") }
    return problems
}
