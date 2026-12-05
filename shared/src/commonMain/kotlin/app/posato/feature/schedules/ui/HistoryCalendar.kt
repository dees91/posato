package app.posato.feature.schedules.ui

import app.posato.feature.schedules.domain.ScheduleDate

/** The device's first day of the week, 0 for Monday through 6 for Sunday, as its locale and settings choose it. */
internal expect fun historyFirstWeekday(): Int

/** The month's short name as the device's locale abbreviates it on its own; [month] runs from 1 to 12. */
internal expect fun historyShortMonth(month: Int): String

/** The date written out in the device's locale, with its year, for a week's spoken label. */
internal expect fun historyLongDate(date: ScheduleDate): String
