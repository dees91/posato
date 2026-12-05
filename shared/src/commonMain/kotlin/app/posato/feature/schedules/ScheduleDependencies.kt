package app.posato.feature.schedules

import app.posato.feature.schedules.data.LocalScheduleStore
import app.posato.feature.schedules.data.ScheduleHistoryStore
import app.posato.feature.schedules.domain.ScheduleZone

/** The schedule store the UI uses, this device's time zone, and its history, provided by each platform graph. */
public class ScheduleDependencies internal constructor(
    internal val store: LocalScheduleStore,
    internal val zone: ScheduleZone,
    /** This device's own history of scheduled pauses, never synchronized. */
    internal val history: ScheduleHistoryStore,
)
