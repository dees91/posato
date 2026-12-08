package app.posato.buildlogic

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

/**
 * Keeps mandate decisions honestly labelled in the authority documents. On 2026-12-07 decisions taken under the
 * maintainer's overnight mandate entered ADRs as "`user-confirmed` (..., accepted by the coordinator under the
 * maintainer's overnight mandate; for morning review)", and a reviewer blocked a pull request over the label.
 * AGENTS.md now names that state `mandate-accepted`. A `user-confirmed` label whose own parenthetical (or, without
 * one, sentence) carries mandate wording must also say the maintainer confirmed it on a date, and a
 * `mandate-accepted` label must name the mandate's date.
 */
abstract class VerifyMandateProvenance : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val textFiles: ConfigurableFileCollection

    @get:Internal
    abstract val repositoryDirectory: DirectoryProperty

    @TaskAction
    fun verify() {
        // Positive control: the rules must still reject the wording that started this check.
        check(
            mandateProvenanceProblems(
                "`user-confirmed` (2026-12-07, accepted by the coordinator under the maintainer's overnight mandate; " +
                    "for morning review)",
            ).size == 1 &&
                mandateProvenanceProblems("`mandate-accepted` (overnight mandate)").size == 1,
        ) {
            "The mandate provenance rules no longer detect their own fixture."
        }
        val root = repositoryDirectory.get().asFile
        val findings = textFiles.files
            .map { it to it.relativeTo(root).invariantSeparatorsPath }
            .sortedBy { (_, path) -> path }
            .flatMap { (file, path) -> mandateProvenanceProblems(file.readText()).map { "$path: $it" } }
        if (findings.isNotEmpty()) {
            throw GradleException(
                findings.joinToString(prefix = "Mandate provenance labels need attention:\n", separator = "\n") { "- $it" } +
                    "\nA decision accepted under a maintainer mandate is `mandate-accepted` with the mandate date; it " +
                    "becomes `user-confirmed` with \"confirmed by the maintainer on YYYY-MM-DD\" (AGENTS.md, Provenance labels; docs/development/review-rules.md).",
            )
        }
    }
}

private val LABEL = Regex("""\b(user-confirmed|mandate-accepted)\b""")
private val MANDATE_WORDING = Regex("""\bmandate\b(?!-accepted)|accepted\s+by\s+the\s+coordinator|for\s+morning\s+review""", RegexOption.IGNORE_CASE)
private val MAINTAINER_CONFIRMATION = Regex("""(confirmed|accepted)\s+by\s+the\s+maintainer\s+on\s+\d{4}-\d{2}-\d{2}""", RegexOption.IGNORE_CASE)
private val DATE = Regex("""\d{4}-\d{2}-\d{2}""")
private val SENTENCE_END = Regex("""[.!?](?=\s|$)""")
private val CLAUSE_END = Regex("""[.!?;](?=\s|$)""")
private val BLOCK_START = Regex("""^\s*([-*+]\s|\d+\.\s|\||#)""")

/** The mandate provenance problems in the Markdown [text], each naming its line; empty when every label is honest. */
fun mandateProvenanceProblems(text: String): List<String> = paragraphs(text).flatMap { (firstLine, paragraph) ->
    LABEL.findAll(paragraph).mapNotNull { match ->
        val scope = labelScope(paragraph, match.range)
        val line = firstLine + paragraph.substring(0, match.range.first).count { it == '\n' }
        val unconfirmed = match.value == "user-confirmed" && MANDATE_WORDING.containsMatchIn(scope) &&
            !MAINTAINER_CONFIRMATION.containsMatchIn(scope)
        val undated = match.value == "mandate-accepted" && !DATE.containsMatchIn(scope)
        if (unconfirmed) {
            "line $line: `user-confirmed` sits with mandate wording but does not say \"confirmed by the maintainer on YYYY-MM-DD\""
        } else if (undated) {
            "line $line: `mandate-accepted` does not name the mandate date (YYYY-MM-DD)"
        } else {
            null
        }
    }.toList()
}

/** Paragraphs and list items or table rows, each with its first line number; their lines stay joined by newlines. */
private fun paragraphs(text: String): List<Pair<Int, String>> {
    val result = mutableListOf<Pair<Int, String>>()
    var start = 0
    val current = mutableListOf<String>()

    fun flush() {
        if (current.isNotEmpty()) result.add(start to current.joinToString("\n"))
        current.clear()
    }
    text.lines().forEachIndexed { index, line ->
        if (line.isBlank() || BLOCK_START.containsMatchIn(line)) flush()
        if (line.isNotBlank()) {
            if (current.isEmpty()) start = index + 1
            current.add(line)
        }
    }
    flush()
    return result
}

/**
 * The text a label speaks for: the parenthetical right after it with the rest of that clause, else the
 * parenthetical around it, else its sentence.
 */
private fun labelScope(
    paragraph: String,
    label: IntRange
): String {
    var next = label.last + 1
    while (next < paragraph.length && (paragraph[next] == '`' || paragraph[next].isWhitespace())) next++
    if (next < paragraph.length && paragraph[next] == '(') {
        // The parenthetical and the rest of its clause, up to the next label.
        val closed = closingParen(paragraph, next)
        val clauseEnd = CLAUSE_END.find(paragraph, closed - 1)?.range?.last?.plus(1) ?: paragraph.length
        val nextLabel = LABEL.find(paragraph, label.last + 1)?.range?.first ?: paragraph.length
        return paragraph.substring(label.first, maxOf(closed, minOf(clauseEnd, nextLabel)))
    }
    var depth = 0
    for (index in label.first - 1 downTo 0) {
        when (paragraph[index]) {
            ')' -> depth++
            '(' -> if (depth == 0) return paragraph.substring(index, closingParen(paragraph, index)) else depth--
        }
    }
    val sentenceStart = SENTENCE_END.findAll(paragraph).lastOrNull { it.range.last < label.first }?.range?.last?.plus(1) ?: 0
    val sentenceEnd = SENTENCE_END.find(paragraph, label.last + 1)?.range?.last?.plus(1) ?: paragraph.length
    return paragraph.substring(sentenceStart, sentenceEnd)
}

/** The index just past the parenthesis that closes the one at [open], or the paragraph's end when none does. */
private fun closingParen(
    paragraph: String,
    open: Int
): Int {
    var depth = 0
    for (index in open until paragraph.length) {
        when (paragraph[index]) {
            '(' -> depth++
            ')' -> if (--depth == 0) return index + 1
        }
    }
    return paragraph.length
}
