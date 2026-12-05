package app.posato.feature.schedules.ui

import app.posato.feature.schedules.domain.ScheduleDate
import java.time.LocalDate
import java.time.Month
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

internal actual fun historyFirstWeekday(): Int {
    return WeekFields.of(Locale.getDefault()).firstDayOfWeek.value - 1
}

internal actual fun historyShortMonth(month: Int): String {
    return Month.of(month).getDisplayName(TextStyle.SHORT_STANDALONE, Locale.getDefault())
}

internal actual fun historyLongDate(date: ScheduleDate): String {
    val formatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(Locale.getDefault())
    return LocalDate.of(date.year, date.month, date.day).format(formatter)
}
