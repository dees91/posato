package app.posato.control.cli

import app.posato.control.backend.Backend
import app.posato.control.core.ControlException
import app.posato.control.core.ErrorCode
import app.posato.control.core.Target
import app.posato.control.core.runsInVirtualMachine
import app.posato.control.model.Query
import app.posato.control.model.States
import app.posato.control.model.Step
import app.posato.control.vm.SCHEDULE_CONSENT_QUERY
import app.posato.control.vm.scheduleConsentGiven
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.flag
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.options.required
import com.github.ajalt.clikt.parameters.options.validate
import com.github.ajalt.clikt.parameters.types.int
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.Duration
import java.time.temporal.ChronoUnit

/**
 * Adds a schedule through the editor as a person would: name, set, start and end, on or off. On the Mac the drawn
 * time wheels drop a tap now and then, so each time is set in rounds that read the editor's label and step only the
 * remaining difference, instead of a counted series of taps. On iOS each time is the system's compact time picker,
 * whose wheels are turned straight to the time and then read back.
 */
class FlowScheduleAddCommand : ControlCommand("schedule", "Add a schedule through the editor with a name, an optional set, and its times.") {
    private val name by option("--name", help = "Schedule name.").required()
    private val start by option("--start", help = "Start time, HH:MM.")
    private val end by option("--end", help = "End time, HH:MM.")
    private val startIn by option(
        "--start-in",
        help = "Instead of --start and --end: start this many minutes after the device's clock, at the next whole minute.",
    ).int().validate { require(it in 1..MAX_START_IN_MINUTES) { "use 1 to $MAX_START_IN_MINUTES minutes" } }
    private val length by option("--length", help = "With --start-in: the pause's length in minutes, 15 or more.")
        .int().default(DEFAULT_LENGTH_MINUTES).validate { require(it in MIN_LENGTH_MINUTES..MAX_LENGTH_MINUTES) { "use 15 to 600 minutes" } }
    private val awaitStart by option(
        "--await-start",
        help = "With --start-in: return only once the start has passed, so the scheduled pause is running.",
    ).flag()
    private val set by option("--set", help = "Pause set to choose; the default set when omitted.")
    private val off by option("--off", help = "Save the schedule turned off, so it cannot start during the run.").flag()
    private val days by option(
        "--days",
        help = "Days to run on: every (the default, so a run on any day starts), weekdays, or mon,tue,...,sun.",
    ).default("every")

    override fun execute(session: Session): JsonElement {
        val target = session.target()
        val times = times(session)
        val request = ScheduleRequest(name, times.start, times.end, ScheduleDays.parse(days), set, off)
        ScheduleEditor(session.backend(), target).add(request)
        times.startsInMillis?.let { startsIn ->
            if (awaitStart) waitUntil(times.clockReadAtMillis + startsIn + START_GRACE_MILLIS)
        }
        return buildJsonObject {
            put("name", name)
            put("days", ScheduleDays.summary(request.days))
            put("start", request.start.text)
            put("end", request.end.text)
            set?.let { put("set", it) }
            put("enabled", !off)
            if (startIn != null) put("awaitedStart", awaitStart)
            if (target == Target.DESKTOP && runsInVirtualMachine()) {
                val consent = scheduleConsentGiven(
                    session.context.subprocess.run(listOf("/bin/sh", "-c", SCHEDULE_CONSENT_QUERY)).stdout,
                )
                put("scheduleConsent", consent)
                // Without the consent the saved plan never starts on its own, which once read as an update defect.
                if (!consent) put("warning", "This Mac has not allowed schedules to start on their own; the plan will not start. $CONSENT_HINT")
            }
        }
    }

    /**
     * The times from --start and --end, or from --start-in and --length on the device's own clock, which a guide's
     * setup needs to have a scheduled pause running when its screens are taken.
     */
    private fun times(session: Session): ScheduleTimes {
        val relative = startIn
        if (relative == null) {
            val (from, to) = start to end
            requireUsage(!awaitStart, "--await-start goes with --start-in.")
            if (from != null && to != null) return ScheduleTimes(WheelTime.parse(from), WheelTime.parse(to), null, 0)
            throw ControlException(ErrorCode.USAGE, "Pass --start and --end, or --start-in.")
        }
        requireUsage(start == null && end == null, "Pass --start-in or --start and --end, not both.")
        val now = DeviceClock.now(session)
        val savedAt = System.currentTimeMillis()
        val first = now.plusMinutes(relative.toLong()).plusMinutes(1).truncatedTo(ChronoUnit.MINUTES)
        val last = first.plusMinutes(length.toLong())
        val startsIn = Duration.between(now, first).let { if (it.isNegative) it.plusDays(1) else it }.toMillis()
        return ScheduleTimes(WheelTime(first.hour, first.minute), WheelTime(last.hour, last.minute), startsIn, savedAt)
    }

    private fun requireUsage(
        valid: Boolean,
        message: String,
    ) {
        if (!valid) throw ControlException(ErrorCode.USAGE, message)
    }

    /** Sleeps until [deadline], in short naps, so a long wait still reports through the driver's own timeout. */
    private fun waitUntil(deadline: Long) {
        while (System.currentTimeMillis() < deadline) Thread.sleep(minOf(AWAIT_NAP_MILLIS, deadline - System.currentTimeMillis()).coerceAtLeast(1))
    }

    private class ScheduleTimes(
        val start: WheelTime,
        val end: WheelTime,
        /** How long after [clockReadAtMillis] the start comes; null for fixed times. */
        val startsInMillis: Long?,
        val clockReadAtMillis: Long,
    )

    private companion object {
        const val MAX_START_IN_MINUTES = 30
        const val DEFAULT_LENGTH_MINUTES = 60
        const val MIN_LENGTH_MINUTES = 15
        const val MAX_LENGTH_MINUTES = 600

        /** A device checks for a due schedule about once a minute, so the wait goes past the start by that much. */
        const val START_GRACE_MILLIS = 75_000L
        const val AWAIT_NAP_MILLIS = 5_000L
    }
}

/** A schedule to add through the editor: its name, times, days, optional set, and whether it is saved turned off. */
internal data class ScheduleRequest(
    val name: String,
    val start: WheelTime,
    val end: WheelTime,
    val days: List<String>,
    val set: String? = null,
    val off: Boolean = false,
)

/** The editor path behind `flow schedule`, also used by `store capture` to prepare its schedule. */
internal class ScheduleEditor(
    private val backend: Backend,
    private val target: Target,
) {
    fun add(request: ScheduleRequest) {
        FlowSteps.run(backend, openEditor(request.name))
        request.set?.let { chosen -> chooseSet(backend, target, chosen) }
        FlowSteps.run(backend, chooseDays(request.days))
        if (!target.isApple) {
            // The Mac presses through accessibility, which needs no scrolling; Android taps the element's centre on screen.
            val pressInPlace = target == Target.DESKTOP
            setTime(WheelKind.START, request.start, pressInPlace)
            setTime(WheelKind.END, request.end, pressInPlace)
        } else {
            setSystemTime(WheelKind.START, request.start)
            setSystemTime(WheelKind.END, request.end)
        }
        // The list reloads after the editor closes, so the row is waited for rather than read from one snapshot. The list
        // is not lazy: a row below the fold is still in the tree.
        // iOS reports the tappable row as a button and the Mac as text, so the row's own words identify it.
        val row = Query(textContains = "${request.name}, ${ScheduleDays.summary(request.days)} ")
        FlowSteps.run(backend, beforeSave(request.off))
        save()
        FlowSteps.run(backend, listOf(FlowSteps.screenshot("schedule-saved"), FlowSteps.waitFor(row)))
    }

    private fun openEditor(name: String): List<Step> {
        // A leftover open editor is left the way each host offers: the Mac's in-page link or the iOS bar's back.
        val back = FlowControls.schedulesBack(target.isApple)
        return listOf(
            FlowSteps.tap(back, optional = true, timeoutSeconds = SHORT_SECONDS),
            FlowControls.buttonId("nav_schedules"),
            FlowSteps.reveal(FlowControls.byId("action_add_schedule")),
            FlowControls.buttonId("action_add_schedule"),
            FlowSteps.waitFor(Query(role = FlowSteps.ROLE_TEXT_FIELD)),
            FlowSteps.typeInto(name, submit = true),
        )
    }

    private fun chooseDays(chosen: List<String>): List<Step> = ScheduleDays.toggles(chosen).flatMap { day ->
        val button = Query(text = day, role = FlowSteps.ROLE_BUTTON)
        listOf(FlowSteps.reveal(button), FlowSteps.tap(button))
    }

    private fun beforeSave(off: Boolean): List<Step> {
        val steps = mutableListOf<Step>()
        if (off) {
            // The Mac reads the row as a button and iOS as a switch, so the query names no role.
            val toggle = Query(textContains = "Schedule on,")
            steps += listOf(FlowSteps.reveal(toggle), FlowSteps.tap(toggle))
        }
        steps += FlowSteps.reveal(SAVE)
        return steps
    }

    /**
     * Presses Save and waits for the editor to close. A plan the editor refuses, such as one under 15 minutes, stays
     * open with its reason below the fields, often below the fold, so the reason is read back as the labels that
     * appeared since the press.
     */
    private fun save() {
        val shownBeforeSave = FlowSteps.labels(backend).toSet()
        try {
            FlowSteps.run(backend, listOf(FlowSteps.tap(SAVE), FlowSteps.waitFor(SAVE, States.ABSENT)))
        } catch (failure: ControlException) {
            val labels = FlowSteps.labels(backend)
            val reason = labels.filterNot { it in shownBeforeSave }.takeIf { "Save schedule" in labels }.orEmpty()
            throw if (reason.isEmpty()) {
                failure
            } else {
                ControlException(ErrorCode.ASSERTION_FAILED, "The editor kept the schedule open: ${reason.joinToString("; ")}", cause = failure)
            }
        }
    }

    /** Steps one wheel toward [goal] in rounds; each round opens the wheel, steps the read difference, and closes it. */
    private fun setTime(
        kind: WheelKind,
        goal: WheelTime,
        pressInPlace: Boolean,
    ) {
        repeat(MAX_ROUNDS) {
            // A small iPhone keeps the time buttons below the fold, where they carry no label.
            FlowSteps.run(backend, listOf(kind.reveal()))
            val current = kind.read(FlowSteps.labels(backend))
                ?: throw ControlException(ErrorCode.ELEMENT_NOT_FOUND, "The editor shows no ${kind.label} time.")
            if (current == goal) return
            FlowSteps.run(backend, kind.round(current, goal, pressInPlace))
        }
        FlowSteps.run(backend, listOf(kind.reveal()))
        val reached = kind.read(FlowSteps.labels(backend))
        if (reached != goal) {
            throw ControlException(ErrorCode.ASSERTION_FAILED, "${kind.label} stayed at ${reached?.text} instead of ${goal.text}.")
        }
    }

    /**
     * Opens the iOS compact time picker for [kind], turns its hour and minute wheels to [goal], closes it, and reads
     * the picker back. The first picker is Starts and the second Ends; the wheels follow the device's 12- or 24-hour clock.
     */
    private fun setSystemTime(
        kind: WheelKind,
        goal: WheelTime,
    ) {
        val picker = Query(text = SYSTEM_PICKER, index = kind.ordinal)
        FlowSteps.run(backend, listOf(FlowSteps.reveal(picker), FlowSteps.tap(picker), FlowSteps.sleep(PICKER_SETTLE_SECONDS)))
        // The device's own clock setting decides whether the picker has a wheel for AM and PM.
        val wheels = FlowSteps.nodes(backend).count { node -> node.platformRole == PICKER_WHEEL }
        FlowSteps.run(
            backend,
            listOf(
                FlowSteps.adjustWheels(SystemTimeWheels.values(goal, wheels)),
                FlowSteps.tap(Query(id = POPOVER_DISMISS)),
                FlowSteps.sleep(PICKER_SETTLE_SECONDS),
            ),
        )
        val shown = FlowSteps.nodes(backend).filter { node -> node.label == SYSTEM_PICKER }.getOrNull(kind.ordinal)?.value
        if (SystemTimeWheels.parse(shown) != goal) {
            throw ControlException(ErrorCode.ASSERTION_FAILED, "${kind.label} shows $shown instead of ${goal.text}.")
        }
    }

    private companion object {
        val SAVE = FlowControls.byId("action_save_schedule")
        const val SYSTEM_PICKER = "Time Picker"
        const val PICKER_WHEEL = "XCUIElementType.pickerWheel"
        const val POPOVER_DISMISS = "PopoverDismissRegion"
        const val PICKER_SETTLE_SECONDS = 1.0
        const val MAX_ROUNDS = 4
        const val SHORT_SECONDS = 3.0
    }
}

/**
 * Chooses [name] as the pause set. On the Mac a drawn "Pause set, <current>" button opens a menu, on iOS a system
 * pop-up button labelled "Pause set" opens the system menu; both menus' rows read "<name>, <detail>".
 */
internal fun chooseSet(
    backend: Backend,
    target: Target,
    name: String,
) {
    if (!target.isApple) {
        val row = Query(textContains = "Pause set,", role = FlowSteps.ROLE_BUTTON)
        FlowSteps.run(
            backend,
            listOf(
                FlowSteps.reveal(row),
                FlowSteps.tap(row),
                // The drawn menu's rows read "<name>, <detail>" and the Mac reports them as text, so no role is named.
                FlowSteps.tap(Query(textContains = "$name, ")),
                FlowSteps.waitFor(Query(text = "Pause set, $name", role = FlowSteps.ROLE_BUTTON)),
            ),
        )
        return
    }
    val picker = Query(text = "Pause set", role = FlowSteps.ROLE_BUTTON)
    FlowSteps.run(
        backend,
        listOf(
            FlowSteps.reveal(picker),
            FlowSteps.tap(picker),
            FlowSteps.tap(Query(textContains = "$name, ", role = FlowSteps.ROLE_BUTTON)),
            FlowSteps.sleep(1.0),
        ),
    )
    val chosen = FlowSteps.nodes(backend).firstOrNull { node -> node.label == "Pause set" }?.value
    if (chosen != name) throw ControlException(ErrorCode.ASSERTION_FAILED, "Pause set shows $chosen instead of $name.")
}

internal data class WheelTime(
    val hour: Int,
    val minute: Int,
) {
    val text: String
        get() = "%02d:%02d".format(hour, minute)

    companion object {
        fun parse(value: String): WheelTime {
            val match = Regex("""(\d{1,2}):(\d{2})""").matchEntire(value.trim())
                ?: throw ControlException(ErrorCode.USAGE, "Times are HH:MM, such as 09:30; got '$value'.")
            val time = WheelTime(match.groupValues[1].toInt(), match.groupValues[2].toInt())
            if (time.hour !in 0..LAST_HOUR || time.minute !in 0..LAST_MINUTE) throw ControlException(ErrorCode.USAGE, "No such time: '$value'.")
            return time
        }

        private const val LAST_HOUR = 23
        private const val LAST_MINUTE = 59
    }
}

/** The editor's two time buttons, "Starts 09:00" and "Ends 11:00" (with " next day" when it ends after midnight). */
internal enum class WheelKind(
    val label: String,
    private val prefix: String,
) {
    START("Start", "Starts"),
    END("End", "Ends"),
    ;

    private val button: Query
        get() = Query(textContains = "$prefix ", role = FlowSteps.ROLE_BUTTON)

    fun read(labels: List<String>): WheelTime? {
        val pattern = Regex("""^$prefix (\d{2}):(\d{2})""")
        return labels.firstNotNullOfOrNull { label -> pattern.find(label) }
            ?.let { match -> WheelTime(match.groupValues[1].toInt(), match.groupValues[2].toInt()) }
    }

    fun reveal(): Step = FlowSteps.reveal(button)

    /**
     * On the Mac an open wheel takes the page's scroll events, so with [pressInPlace] its arrows and Done are pressed
     * where they are: an accessibility press needs no scrolling, and scrolling to a Done below the fold once stopped
     * every later step (`observed` 2026-10-24 on 1.5.1). Android taps on screen, so it scrolls to each first.
     */
    fun round(
        current: WheelTime,
        target: WheelTime,
        pressInPlace: Boolean,
    ): List<Step> {
        val steps = mutableListOf(FlowSteps.reveal(button), FlowSteps.tap(button), FlowSteps.sleep(WHEEL_SETTLE_SECONDS))
        steps += arrows("hours", target.hour - current.hour, pressInPlace)
        steps += arrows("minutes", target.minute - current.minute, pressInPlace)
        steps += press(FlowControls.byId("sync_folder_code_done"), pressInPlace) + FlowSteps.sleep(WHEEL_SETTLE_SECONDS)
        return steps
    }

    private fun arrows(
        unit: String,
        delta: Int,
        pressInPlace: Boolean,
    ): List<Step> {
        if (delta == 0) return emptyList()
        val arrow = Query(text = (if (delta > 0) "Increase" else "Decrease") + " $label $unit")
        val taps = press(arrow, pressInPlace)
        return taps.dropLast(1) + taps.last().copy(repeat = kotlin.math.abs(delta), seconds = TAP_GAP_SECONDS)
    }

    private fun press(
        query: Query,
        pressInPlace: Boolean,
    ): List<Step> = if (pressInPlace) listOf(FlowSteps.tap(query)) else listOf(FlowSteps.reveal(query), FlowSteps.tap(query))

    private companion object {
        const val WHEEL_SETTLE_SECONDS = 1.5
        const val TAP_GAP_SECONDS = 0.3
    }
}

/**
 * The days a verification schedule runs on. The editor starts a new plan on weekdays, so a run presses only the days
 * that differ, and the Schedules row then lists the chosen days by their short names.
 */
internal object ScheduleDays {
    val ALL = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
    private val EDITOR_DEFAULT = ALL.take(5)
    private const val SHORT_LENGTH = 3

    fun parse(value: String): List<String> {
        val chosen = when (value.trim().lowercase()) {
            "every" -> ALL

            "weekdays" -> EDITOR_DEFAULT

            else -> value.split(',').map { it.trim().lowercase() }.filter { it.isNotEmpty() }.map { name ->
                ALL.firstOrNull { day -> day.take(SHORT_LENGTH).lowercase() == name }
                    ?: throw ControlException(ErrorCode.USAGE, "Unknown day '$name'; use every, weekdays, or mon,tue,...,sun.")
            }
        }
        if (chosen.isEmpty()) throw ControlException(ErrorCode.USAGE, "--days names no day; use every, weekdays, or mon,tue,...,sun.")
        return ALL.filter { day -> day in chosen }
    }

    fun toggles(target: List<String>): List<String> = ALL.filter { day -> (day in target) != (day in EDITOR_DEFAULT) }

    fun summary(target: List<String>): String = target.joinToString(", ") { day -> day.take(SHORT_LENGTH) }
}

private const val CONSENT_HINT = "Tap \"Allow schedules to start on this Mac\" on Schedules, or create the clone with `vm onboard --allow-schedules`."

/**
 * The iOS time picker's wheels. On a 24-hour clock it has an hour wheel of 00 to 23 and a minute wheel; on a 12-hour
 * clock an hour wheel of 1 to 12, the minute wheel, and a wheel for AM and PM, and it reads back as "6:00 AM", with a
 * narrow space before the half of the day on recent iOS.
 */
internal object SystemTimeWheels {
    private const val TWELVE_HOUR_WHEELS = 3
    private const val HALF_DAY = 12
    private const val HOUR_GROUP = 1
    private const val MINUTE_GROUP = 2
    private const val MERIDIEM_GROUP = 3
    private val SHOWN = Regex("""^(\d{1,2}):(\d{2})(?:[\s\u202F\u00A0]*([AaPp])[Mm])?$""")

    fun values(
        goal: WheelTime,
        wheelCount: Int,
    ): List<String> {
        val minute = "%02d".format(goal.minute)
        if (wheelCount < TWELVE_HOUR_WHEELS) return listOf("%02d".format(goal.hour), minute)
        val hour = (goal.hour % HALF_DAY).let { if (it == 0) HALF_DAY else it }
        return listOf(hour.toString(), minute, if (goal.hour < HALF_DAY) "AM" else "PM")
    }

    fun parse(shown: String?): WheelTime? {
        val match = shown?.trim()?.let(SHOWN::matchEntire) ?: return null
        var hour = match.groupValues[HOUR_GROUP].toInt()
        val minute = match.groupValues[MINUTE_GROUP].toInt()
        when (match.groupValues[MERIDIEM_GROUP].uppercase()) {
            "A" -> if (hour == HALF_DAY) hour = 0
            "P" -> if (hour != HALF_DAY) hour += HALF_DAY
        }
        return WheelTime(hour, minute)
    }
}
