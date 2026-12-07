package app.posato.control.apple

import app.posato.control.core.ControlException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/**
 * The iPhone's system log carries every app's lines, personal ones included; only the named processes may reach a
 * run's evidence. pymobiledevice3 applies the filter to each rendered line, `date time Process{Image}[pid] <LEVEL>:`,
 * and a mistake here is invisible in a capture that happens to hold only Posato lines.
 */
class DeviceSystemLogTest {
    private val lines = listOf(
        "2026-12-07 07:12:36.340563 Posato{CloudKit}[812] <ERROR>: zone fetch failed",
        "2026-12-07 07:12:36.359577 cloudd{CloudKit}[95] <NOTICE>: operation finished",
        "2026-12-07 07:12:36.373070 SpringBoard{CoreMotion}[35] <DEBUG>: Posato{CloudKit} in a message",
        "2026-12-07 07:12:36.373070 PosatoShield{ManagedSettings}[40] <INFO>: another process",
        "2026-12-07 07:12:36.373070 MobileSMS{}[77] <INFO>: cloudd{x}",
    )

    @Test
    fun `given Posato and cloudd when filtering the rendered log then only their own lines pass`() {
        val filter = Regex(systemLogFilter(listOf("Posato", "cloudd")))

        assertEquals(lines.take(2), lines.filter { line -> filter.containsMatchIn(line) })
    }

    @Test
    fun `given a process name with regex characters when building the filter then it is refused`() {
        assertFailsWith<ControlException> { systemLogFilter(listOf("Posato|.*")) }
        assertFailsWith<ControlException> { systemLogFilter(emptyList()) }
    }
}
