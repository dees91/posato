package app.posato.feature.notifications

import app.posato.feature.enforcement.BudgetStatus
import app.posato.feature.enforcement.WebsiteBudget
import app.posato.feature.sync.testIdentifier
import app.posato.feature.targets.domain.BudgetWindow
import app.posato.feature.targets.domain.DailyLimit
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The close notice of a daily-limit window opened on this device (TARGETS-015). The system shows a scheduled notice
 * even while Posato is closed, so one left in place after its window was closed early, ignored on admission, or
 * refused by the writer tells the person a website paused again when it never opened or already did; E2E cannot
 * order two devices' offline windows to produce the ignored case on demand.
 */
class BudgetCloseNoticesTest {
    private val half = checkNotNull(DailyLimit.of(30))
    private val opened = OpenedWindow(testIdentifier(1), NEWS, START + 10 * MINUTE, DATE, minutesLeft = 20)
    private var now = START

    private fun window(
        admitted: Boolean = true,
        closed: Boolean = false,
    ): BudgetWindow {
        return BudgetWindow(testIdentifier(1), NEWS, START, DATE, 10, 30, admitted, closed)
    }

    private fun open(minutesLeft: Int): List<WebsiteBudget> {
        return listOf(WebsiteBudget(NEWS, NEWS, half, BudgetStatus.OpenUntil(START + 10 * MINUTE, minutesLeft, START)))
    }

    private fun notices(
        platform: RecordingWindowPlatform,
        crossesMidnight: Boolean = false,
    ): BudgetCloseNotices {
        return BudgetCloseNotices(platform, AmountTexts, { now }) { epochMillis -> if (crossesMidnight && epochMillis > START) DATE + 1 else DATE }
    }

    @Test
    fun `given a window opened here when it is scheduled then the notice is due at its end and names the minutes left`() = runTest {
        val platform = RecordingWindowPlatform(readsAmount = true)

        notices(platform).opened(opened)

        assertEquals(listOf("schedule ${START + 10 * MINUTE} left 20"), platform.calls)
    }

    @Test
    fun `given a platform that cannot keep the amount current when a window opens then the notice names no amount`() = runTest {
        val platform = RecordingWindowPlatform(readsAmount = false)

        notices(platform).opened(opened)

        assertEquals(listOf("schedule ${START + 10 * MINUTE} no amount"), platform.calls)
    }

    @Test
    fun `given a window that ends after midnight when it opens then the notice names no amount`() = runTest {
        val platform = RecordingWindowPlatform(readsAmount = true)

        notices(platform, crossesMidnight = true).opened(opened)

        assertEquals(listOf("schedule ${START + 10 * MINUTE} no amount"), platform.calls)
    }

    @Test
    fun `given notices turned off when a window opens then nothing is scheduled`() = runTest {
        val platform = RecordingWindowPlatform(readsAmount = true, switchedOn = false)

        notices(platform).opened(opened)

        assertEquals(emptyList(), platform.calls)
    }

    @Test
    fun `given a scheduled window closed early when the windows change then its notice is withdrawn`() = runTest {
        val platform = RecordingWindowPlatform(readsAmount = true)
        val notices = notices(platform)
        notices.opened(opened)

        notices.update(listOf(window(closed = true)), open(20))

        assertEquals("cancel", platform.calls.last())
    }

    @Test
    fun `given a scheduled window that admission ignores when the windows change then its notice is withdrawn`() = runTest {
        val platform = RecordingWindowPlatform(readsAmount = true)
        val notices = notices(platform)
        notices.opened(opened)

        notices.update(listOf(window(admitted = false)), emptyList())

        assertEquals("cancel", platform.calls.last())
    }

    @Test
    fun `given a scheduled window the writer refused when the windows change then its notice is withdrawn`() = runTest {
        val platform = RecordingWindowPlatform(readsAmount = true)
        val notices = notices(platform)
        notices.opened(opened)

        notices.update(emptyList(), emptyList())

        assertEquals("cancel", platform.calls.last())
    }

    @Test
    fun `given fewer minutes left after another device's window when the windows change then the notice names the new amount`() = runTest {
        val platform = RecordingWindowPlatform(readsAmount = true)
        val notices = notices(platform)
        notices.opened(opened)

        notices.update(listOf(window()), open(5))

        assertEquals("schedule ${START + 10 * MINUTE} left 5", platform.calls.last())
    }

    @Test
    fun `given a notice scheduled before a relaunch when its window is closed or notices are turned off then it is withdrawn`() = runTest {
        val platform = RecordingWindowPlatform(readsAmount = false)
        notices(platform).opened(opened)
        val closed = notices(platform)
        closed.recover(listOf(opened))
        closed.update(listOf(window(closed = true)), emptyList())
        assertEquals("cancel", platform.calls.last())

        notices(platform).opened(opened)
        val switchedOff = notices(platform)
        switchedOff.recover(listOf(opened))
        switchedOff.setEnabled(false)
        assertEquals("cancel", platform.calls.last())
    }

    @Test
    fun `given another device's overlapping window that ends later when the windows change then the notice moves to the later end`() = runTest {
        val platform = RecordingWindowPlatform(readsAmount = false)
        val notices = notices(platform)
        notices.opened(opened)

        notices.update(
            listOf(window()),
            listOf(WebsiteBudget(NEWS, NEWS, half, BudgetStatus.OpenUntil(START + 15 * MINUTE, 5, START))),
        )

        assertEquals("schedule ${START + 15 * MINUTE} no amount", platform.calls.last())
    }

    @Test
    fun `given a notice an overlapping window extended when that window closes after the own end then a later window brings no second notice`() =
        runTest {
            val platform = RecordingWindowPlatform(readsAmount = false)
            val notices = notices(platform)
            val extended = BudgetWindow(testIdentifier(2), NEWS, START + 5 * MINUTE, DATE, 10, 30, admitted = true, closed = false)
            val later = extended.copy(id = testIdentifier(3), startEpochMillis = START + 13 * MINUTE)
            notices.recover(listOf(opened.copy(untilEpochMillis = START + 15 * MINUTE)))
            now = START + 12 * MINUTE

            notices.update(listOf(window(), extended.copy(closed = true)), emptyList())
            now = START + 13 * MINUTE
            notices.update(
                listOf(window(), extended.copy(closed = true), later),
                listOf(WebsiteBudget(NEWS, NEWS, half, BudgetStatus.OpenUntil(START + 23 * MINUTE, 5, START + 13 * MINUTE))),
            )

            assertEquals(emptyList(), platform.calls.filter { call -> call.startsWith("schedule") })
        }

    @Test
    fun `given notices turned off while a window is open then its notice is withdrawn and returns when turned on`() = runTest {
        val platform = RecordingWindowPlatform(readsAmount = true)
        val notices = notices(platform)
        notices.opened(opened)

        platform.switchedOn = false
        notices.setEnabled(false)
        platform.switchedOn = true
        notices.setEnabled(true)

        assertEquals(listOf("schedule ${START + 10 * MINUTE} left 20", "cancel", "schedule ${START + 10 * MINUTE} left 20"), platform.calls)
    }

    private object AmountTexts : BudgetNoticeTexts {
        override suspend fun windowClosed(minutesLeft: Int?): NoticeText {
            return NoticeText("Daily limit", minutesLeft?.let { "left $it" } ?: "no amount")
        }
    }

    private class RecordingWindowPlatform(
        readsAmount: Boolean,
        var switchedOn: Boolean = true,
    ) : SessionNotificationPlatform {
        val calls = mutableListOf<String>()
        private val scheduled = mutableSetOf<String>()

        override val windowCloses: WindowCloseNotifications = object : WindowCloseNotifications {
            override val readsAmount: Boolean = readsAmount

            override fun schedule(
                identifier: String,
                atEpochMillis: Long,
                title: String,
                body: String,
            ) {
                scheduled += identifier
                calls += "schedule $atEpochMillis $body"
            }

            override fun cancel(identifier: String) {
                if (scheduled.remove(identifier)) calls += "cancel"
            }
        }

        override val receivedPauseNeedsResume: Boolean = false

        override fun permission(handler: (NotificationPermission) -> Unit) = handler(NotificationPermission.ALLOWED)

        override fun requestPermission(handler: (NotificationPermission) -> Unit) = handler(NotificationPermission.ALLOWED)

        override fun scheduleEnd(
            atEpochMillis: Long,
            title: String,
            body: String,
        ) = Unit

        override fun cancelEnd() = Unit

        override fun post(
            title: String,
            body: String,
        ) = Unit

        override fun isEnabled(): Boolean = switchedOn

        override fun setEnabled(enabled: Boolean) = Unit

        override fun wasPermissionAsked(): Boolean = true

        override fun markPermissionAsked() = Unit
    }

    private companion object {
        const val NEWS = "news.example"
        const val START = 1_790_000_000_000L
        const val MINUTE = 60_000L
        const val DATE = 20_717
    }
}
