package app.posato.control.cli

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * An iPhone set to a 12-hour clock shows the schedule editor's time picker with an hour wheel of 1 to 12 and a third
 * wheel for AM and PM, and reads the chosen time back as "6:00 AM". `flow schedule` turned the hour wheel to "06",
 * which that wheel does not have, so the setup of every schedule guide failed there (`HELP-004`). Only an iPhone with
 * that clock setting shows the failure, and the test iPhone's setting is the person's, so the mapping is pinned here.
 */
class SystemTimeWheelsTest {
    @Test
    fun `a 24-hour picker takes two zero-padded wheels`() {
        assertEquals(listOf("06", "05"), SystemTimeWheels.values(WheelTime(6, 5), wheelCount = 2))
        assertEquals(listOf("18", "30"), SystemTimeWheels.values(WheelTime(18, 30), wheelCount = 2))
    }

    @Test
    fun `a 12-hour picker takes the hour without padding and the half of the day`() {
        assertEquals(listOf("6", "00", "AM"), SystemTimeWheels.values(WheelTime(6, 0), wheelCount = 3))
        assertEquals(listOf("6", "30", "PM"), SystemTimeWheels.values(WheelTime(18, 30), wheelCount = 3))
        assertEquals(listOf("12", "15", "AM"), SystemTimeWheels.values(WheelTime(0, 15), wheelCount = 3))
        assertEquals(listOf("12", "45", "PM"), SystemTimeWheels.values(WheelTime(12, 45), wheelCount = 3))
    }

    @Test
    fun `reads the picker's value on either clock`() {
        assertEquals(WheelTime(6, 0), SystemTimeWheels.parse("06:00"))
        assertEquals(WheelTime(6, 0), SystemTimeWheels.parse("6:00 AM"))
        assertEquals(WheelTime(18, 30), SystemTimeWheels.parse("6:30 PM"))
        assertEquals(WheelTime(0, 15), SystemTimeWheels.parse("12:15 AM"))
        assertEquals(WheelTime(12, 45), SystemTimeWheels.parse("12:45 PM"))
        assertNull(SystemTimeWheels.parse(null))
        assertNull(SystemTimeWheels.parse("Time Picker"))
    }
}
