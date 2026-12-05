package app.posato.feature.schedules.ui

import app.posato.feature.schedules.domain.ScheduleDate
import platform.Foundation.NSCalendar
import platform.Foundation.NSDate
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSDateFormatterLongStyle
import platform.Foundation.NSDateFormatterNoStyle
import platform.Foundation.NSTimeZone
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.Foundation.timeZoneForSecondsFromGMT

private const val DAYS_IN_WEEK: Int = 7
private const val SUNDAY_SHIFT: Int = 5
private const val SECONDS_PER_DAY: Double = 86_400.0
private const val NOON_SECONDS: Double = 43_200.0

/** `NSCalendar` counts weekdays from 1 for Sunday. */
internal actual fun historyFirstWeekday(): Int {
    return (NSCalendar.currentCalendar.firstWeekday.toInt() + SUNDAY_SHIFT) % DAYS_IN_WEEK
}

internal actual fun historyShortMonth(month: Int): String {
    return NSDateFormatter().shortStandaloneMonthSymbols[month - 1] as String
}

/** Noon in UTC, formatted in UTC, names the same calendar date in every zone. */
internal actual fun historyLongDate(date: ScheduleDate): String {
    val formatter = NSDateFormatter().apply {
        dateStyle = NSDateFormatterLongStyle
        timeStyle = NSDateFormatterNoStyle
        timeZone = NSTimeZone.timeZoneForSecondsFromGMT(0)
    }
    val instant = NSDate.dateWithTimeIntervalSince1970(date.epochDay * SECONDS_PER_DAY + NOON_SECONDS)
    return checkNotNull(formatter.stringFromDate(instant))
}
