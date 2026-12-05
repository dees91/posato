package app.posato.control.cli

import app.posato.control.core.ControlException
import app.posato.control.core.ErrorCode
import app.posato.control.model.Actions
import app.posato.control.model.Query
import app.posato.control.model.States
import app.posato.control.model.Step
import com.github.ajalt.clikt.parameters.options.flag
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.types.choice
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.TextStyle
import java.util.Locale

/**
 * Reads History below the Schedules list (`HISTORY-002`) through its week columns, each one accessibility element
 * labelled "Week of <date>: ran as planned Monday, ...; ended early ...". With `--date` and `--expect` it fails
 * unless that day reads so; `--clear` presses Clear history and its confirmation and waits for the empty caption.
 * Flows run in English, so the labels are read in English.
 */
class FlowHistoryCommand : ControlCommand("history", "Read the Schedules History grid, check one day, or clear it.") {
    private val date by option("--date", help = "Day to check, YYYY-MM-DD; needs --expect.")
    private val expect by option("--expect", help = "What --date must read: kept, ended, or none.").choice(KEPT, ENDED, NONE)
    private val clear by option("--clear", help = "Press Clear history and confirm it, then read the empty grid.").flag()

    override fun execute(session: Session): JsonElement {
        if ((date == null) != (expect == null)) throw ControlException(ErrorCode.USAGE, "--date and --expect go together.")
        val checked = date?.let(::parseDay)
        val backend = session.backend()
        val title = FlowControls.byId("history_title")
        FlowSteps.run(backend, listOf(FlowControls.buttonId("nav_schedules"), FlowSteps.reveal(title)))
        // An open section's caption sits below its row; on a short screen the grid may be off screen, so the caption
        // is revealed first and only a section without it is opened.
        val caption = Query(text = CAPTION)
        FlowSteps.run(backend, listOf(Step(action = Actions.SCROLL_TO, query = caption, optional = true, timeoutSeconds = PROBE_SECONDS)))
        if (CAPTION !in FlowSteps.labels(backend)) {
            // A collapsed section shows only its row; opening it is remembered, as a person's would be.
            FlowSteps.run(backend, listOf(FlowSteps.tap(title), FlowSteps.waitFor(caption)))
        }
        if (clear) {
            val action = FlowControls.byId("history_clear")
            FlowSteps.run(
                backend,
                listOf(
                    FlowSteps.reveal(action),
                    FlowSteps.tap(action),
                    FlowSteps.waitFor(Query(text = "Clear history?")),
                    FlowControls.alertButton("history_clear_confirm", "Clear", session.target().isApple),
                    FlowSteps.waitFor(Query(text = EMPTY_CAPTION), timeoutSeconds = OUTCOME_SECONDS),
                    FlowSteps.waitFor(action, States.ABSENT),
                ),
            )
        }
        FlowSteps.run(backend, listOf(FlowSteps.reveal(Query(textContains = WEEK_PREFIX)), FlowSteps.screenshot("history")))
        return read(FlowSteps.labels(backend), checked)
    }

    /** The recorded days the week labels name; fails when [checked] does not read as `--expect`. */
    private fun read(
        labels: List<String>,
        checked: LocalDate?,
    ): JsonElement {
        val weeks = labels.filter { it.startsWith(WEEK_PREFIX) }
        if (weeks.isEmpty()) throw ControlException(ErrorCode.ELEMENT_NOT_FOUND, "History shows no week column.")
        val recorded = weeks.flatMap(::recordedDays).toMap().toSortedMap()
        val reads = checked?.let { recorded[it] ?: NONE }
        val result = buildJsonObject {
            put("weeks", weeks.size)
            put("empty", EMPTY_CAPTION in labels)
            putJsonObject("recorded") { recorded.forEach { (day, outcome) -> put(day.toString(), outcome) } }
            if (checked != null) {
                put("date", checked.toString())
                put("reads", reads)
            }
        }
        if (reads != null && reads != expect) {
            throw ControlException(ErrorCode.ASSERTION_FAILED, "History reads $checked as $reads, not $expect.", result = result)
        }
        return result
    }

    private fun parseDay(text: String): LocalDate = try {
        LocalDate.parse(text)
    } catch (_: DateTimeParseException) {
        throw ControlException(ErrorCode.USAGE, "--date is YYYY-MM-DD.")
    }

    private companion object {
        const val KEPT = "kept"
        const val ENDED = "ended"
        const val NONE = "none"
        const val WEEK_PREFIX = "Week of "
        const val EMPTY_CAPTION = "Days show here after your scheduled pauses end."
        const val CAPTION = "Days your scheduled pauses ran as planned on this device."
        const val PROBE_SECONDS = 5.0
        const val OUTCOME_SECONDS = 30.0
    }
}

private const val KEPT_GROUP = "ran as planned "
private const val ENDED_GROUP = "ended early "
private val WEEK_DATES = listOf("MMMM d, yyyy", "d MMMM yyyy").map { DateTimeFormatter.ofPattern(it, Locale.ENGLISH) }
private val DAY_NAMES = DayOfWeek.entries.associateBy { it.getDisplayName(TextStyle.FULL, Locale.ENGLISH) }

/** The days one week label records, by date: its first day is the date it names, and each later day follows it. */
internal fun recordedDays(label: String): List<Pair<LocalDate, String>> {
    val body = label.removePrefix("Week of ")
    val colon = body.indexOf(": ")
    if (colon < 0) return emptyList()
    val start = WEEK_DATES.firstNotNullOfOrNull { format ->
        runCatching { LocalDate.parse(body.substring(0, colon), format) }.getOrNull()
    } ?: throw ControlException(ErrorCode.ASSERTION_FAILED, "Cannot read the week in \"$label\".")
    val week = (0L until DayOfWeek.entries.size).map(start::plusDays).associateBy { it.dayOfWeek }
    return body.substring(colon + 2).split("; ").flatMap { group ->
        val outcome = when {
            group.startsWith(KEPT_GROUP) -> "kept"
            group.startsWith(ENDED_GROUP) -> "ended"
            else -> return@flatMap emptyList()
        }
        group.substringAfter(if (outcome == "kept") KEPT_GROUP else ENDED_GROUP).split(", ").mapNotNull { name ->
            DAY_NAMES[name.trim()]?.let(week::get)?.let { it to outcome }
        }
    }
}
