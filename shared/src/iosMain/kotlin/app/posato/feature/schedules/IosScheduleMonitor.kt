package app.posato.feature.schedules

import app.posato.feature.enforcement.IosEnforcementOutcome

public class IosMonitorSchedule(
    public val id: String,
    public val weekdays: Int,
    public val startMinute: Int,
    public val endMinute: Int,
    public val stoppedDates: List<String>,
    public val startTitle: String,
    public val startBody: String,
    /** The schedule's pause set, as lowercase hex. */
    public val setId: String,
) {
    override fun toString(): String {
        return "IosMonitorSchedule(redacted)"
    }
}

/** One website's window rule in a set (TARGETS-013), for the monitor to open it while Posato is closed. */
public class IosMonitorWindow(
    public val domain: String,
    public val periodMinutes: Int,
    public val lengthMinutes: Int,
) {
    override fun toString(): String {
        return "IosMonitorWindow(redacted)"
    }
}

/** One open budget interval of a website (TARGETS-015), in epoch milliseconds, the end exclusive. */
public class IosMonitorOpenWindow(
    public val domain: String,
    public val startEpochMillis: Long,
    public val endEpochMillis: Long,
) {
    override fun toString(): String {
        return "IosMonitorOpenWindow(redacted)"
    }
}

/**
 * A set a schedule or a running occurrence uses: its websites, this device's app choice identifiers, its rules, and
 * the websites it gives a daily limit.
 */
public class IosMonitorSet(
    public val id: String,
    public val domains: List<String>,
    public val mappingIds: List<String>,
    public val windows: List<IosMonitorWindow>,
    public val limits: List<String>,
) {
    public constructor(id: String, domains: List<String>, mappingIds: List<String>) : this(id, domains, mappingIds, emptyList(), emptyList())

    override fun toString(): String {
        return "IosMonitorSet(redacted)"
    }
}

public class IosMonitorRunning(
    public val id: String,
    public val date: String,
    public val startEpochSeconds: Long,
    public val endEpochSeconds: Long,
)

/** A running occurrence's break, in epoch seconds; over once End break or this device ended it. */
public class IosMonitorBreak(
    public val id: String,
    public val date: String,
    public val startEpochSeconds: Long,
    public val endEpochSeconds: Long,
    public val over: Boolean,
)

/**
 * What the Device Activity monitor needs to start and end schedules while the app is closed. Dates are
 * local `YYYY-MM-DD`; application identifiers are resolved to tokens on the Swift side.
 */
public class IosScheduleMonitorTable(
    public val schedules: List<IosMonitorSchedule>,
    public val running: List<IosMonitorRunning>,
    public val noticesEnabled: Boolean,
    public val endTitle: String,
    public val endBody: String,
    /** The end of a manual session active here, or 0; the monitor says Pause over only after it. */
    public val manualSessionEndEpochSeconds: Long,
    /** The sets the listed plans and running occurrences use, each once. */
    public val sets: List<IosMonitorSet>,
    /** The breaks of the running occurrences. */
    public val breaks: List<IosMonitorBreak>,
    /** The open budget intervals of the websites the sets limit. */
    public val openWindows: List<IosMonitorOpenWindow>,
) {
    public constructor(
        schedules: List<IosMonitorSchedule>,
        running: List<IosMonitorRunning>,
        noticesEnabled: Boolean,
        endTitle: String,
        endBody: String,
        manualSessionEndEpochSeconds: Long,
        sets: List<IosMonitorSet>,
        breaks: List<IosMonitorBreak>,
    ) : this(schedules, running, noticesEnabled, endTitle, endBody, manualSessionEndEpochSeconds, sets, breaks, emptyList())

    override fun toString(): String {
        return "IosScheduleMonitorTable(redacted)"
    }
}

/** Implemented in Swift: writes the App Group table, registers the activities, and reports starts the monitor announced. */
public interface IosScheduleMonitorProvider {
    public fun publish(table: IosScheduleMonitorTable)

    /** Occurrences the monitor started and announced, as `<schedule id>:<YYYY-MM-DD>`. */
    public fun startedOccurrences(): List<String>

    /**
     * Composes the running occurrences from the last published table as the monitor does, each with its own
     * set and what it already holds, within what the manual session leaves, and applies them.
     */
    public fun applySchedule(handler: (IosEnforcementOutcome) -> Unit)

    /**
     * Registers the monitor's return at the nearest pending break deadline, [deadlineEpochSeconds] included, before
     * a break is recorded; false takes no break.
     */
    public fun armBreak(deadlineEpochSeconds: Long): Boolean

    /** Occurrences a break releases now, as `<schedule id>:<YYYY-MM-DD>`: only those whose return is registered. */
    public fun coveredBreaks(): List<String>

    /**
     * Registers the monitor's close of a budget window at [closeEpochMillis] before the window is stored (TARGETS-015,
     * close before open); false when it cannot be registered, such as when no activity is left under the limit.
     */
    public fun registerWindowClose(closeEpochMillis: Long): Boolean
}

/** A process without a monitor, such as a test host. */
public object UnavailableIosScheduleMonitor : IosScheduleMonitorProvider {
    override fun publish(table: IosScheduleMonitorTable): Unit = Unit

    override fun startedOccurrences(): List<String> {
        return emptyList()
    }

    override fun applySchedule(handler: (IosEnforcementOutcome) -> Unit) {
        handler(IosEnforcementOutcome.UNAVAILABLE)
    }

    override fun armBreak(deadlineEpochSeconds: Long): Boolean {
        return false
    }

    override fun coveredBreaks(): List<String> {
        return emptyList()
    }

    override fun registerWindowClose(closeEpochMillis: Long): Boolean {
        return false
    }
}

/** The schedule's own enforcement and its monitor, passed from Swift as one piece. */
internal class IosScheduleBridge(
    val enforcement: app.posato.feature.enforcement.IosEnforcement,
    val monitor: IosScheduleMonitorProvider,
)
