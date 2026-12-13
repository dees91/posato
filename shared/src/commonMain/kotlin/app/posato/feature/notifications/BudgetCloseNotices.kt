package app.posato.feature.notifications

import app.posato.feature.enforcement.BudgetStatus
import app.posato.feature.enforcement.WebsiteBudget
import app.posato.feature.enforcement.openUntil
import app.posato.feature.sync.domain.SyncIdentifier
import app.posato.feature.targets.domain.BudgetWindow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** A window this device opened: its website [key], its end, its date, and the minutes left after it. */
internal data class OpenedWindow(
    val id: SyncIdentifier,
    val key: String,
    val untilEpochMillis: Long,
    val date: Int,
    val minutesLeft: Int,
) {
    override fun toString(): String {
        return "OpenedWindow(redacted)"
    }
}

internal interface BudgetNoticeTexts {
    /** The close notice's text: with the minutes left, "used up" for 0, or without an amount for null. */
    suspend fun windowClosed(minutesLeft: Int?): NoticeText
}

/**
 * The close notices of the daily-limit windows opened on this device (TARGETS-015, DESIGN.md **The close notice**).
 * Each is scheduled at opening under an identifier that names the window, never the website, and follows the Pause
 * notifications switch. It is withdrawn when its window is closed early, ignored on admission, refused by the writer,
 * or no longer holds the website open here. Where the platform keeps Posato running, the minutes left follow every
 * change until the close; elsewhere, and for a window that ends on the next date, the notice names no amount.
 */
internal class BudgetCloseNotices(
    private val platform: SessionNotificationPlatform,
    private val texts: BudgetNoticeTexts,
    private val now: () -> Long,
    private val localDate: (Long) -> Int,
) {
    private val mutex = Mutex()
    private val opened = mutableMapOf<SyncIdentifier, OpenedWindow>()

    /** What each window's scheduled notice says; absent while none is scheduled. */
    private val scheduled = mutableMapOf<SyncIdentifier, ScheduledClose>()

    /**
     * Takes the unended [windows] an earlier run of the application opened. The system may still hold their notices, so
     * each counts as scheduled with unknown content until [update] withdraws it or schedules it again.
     */
    suspend fun recover(windows: List<OpenedWindow>) {
        mutex.withLock {
            windows.filter { window -> window.id !in opened }.forEach { window ->
                opened[window.id] = window
                scheduled[window.id] = ScheduledClose(untilEpochMillis = null, amount = null)
            }
        }
    }

    suspend fun opened(window: OpenedWindow) {
        mutex.withLock {
            opened[window.id] = window
            schedule(window)
        }
    }

    /** Applies the windows this device keeps, admission decided, and what Session says about each website now. */
    suspend fun update(
        windows: List<BudgetWindow>,
        budgets: List<WebsiteBudget>,
    ) {
        mutex.withLock {
            val kept = windows.associateBy(BudgetWindow::id)
            opened.values.toList().forEach { window ->
                val stored = kept[window.id]
                val open = budgets.firstOrNull { budget -> budget.key == window.key }?.status as? BudgetStatus.OpenUntil
                when {
                    // Its notice was posted, so a later window of the website must not schedule it again.
                    now() >= window.untilEpochMillis -> {
                        opened.remove(window.id)
                        scheduled.remove(window.id)
                    }

                    // Closed, ignored, or refused; or it ended and the overlapping window that held the website open
                    // longer was closed, so a later window of the website must not bring the notice back.
                    stored == null || !stored.admitted || stored.closed || now() >= (openUntil(windows, stored) ?: 0) -> {
                        opened.remove(window.id)
                        withdraw(window.id)
                    }

                    // Another device's overlapping window may keep the website open longer than this one.
                    open != null -> {
                        val current = window.copy(minutesLeft = open.minutesLeft, untilEpochMillis = open.epochMillis)
                        opened[window.id] = current
                        schedule(current)
                    }

                    // At its end the window leaves Session just as the system posts the notice, so only an earlier change
                    // withdraws it.
                    now() < window.untilEpochMillis - CLOSE_GRACE_MILLIS -> {
                        withdraw(window.id)
                    }
                }
            }
        }
    }

    /** The Pause notifications switch changed: every scheduled close notice is withdrawn, or scheduled again. */
    suspend fun setEnabled(enabled: Boolean) {
        mutex.withLock {
            opened.values.toList().forEach { window -> if (enabled) schedule(window) else withdraw(window.id) }
        }
    }

    private suspend fun schedule(window: OpenedWindow) {
        val closes = platform.windowCloses
        if (closes == null || !platform.isEnabled()) {
            return
        }
        val amount = window.minutesLeft.takeIf { closes.readsAmount && localDate(window.untilEpochMillis - 1) == window.date }
        val close = ScheduledClose(window.untilEpochMillis, amount)
        if (scheduled[window.id] == close) {
            return
        }
        val text = texts.windowClosed(amount)
        closes.schedule(window.id.identifier(), window.untilEpochMillis, text.title, text.body)
        scheduled[window.id] = close
    }

    private fun withdraw(id: SyncIdentifier) {
        if (id in scheduled) {
            platform.windowCloses?.cancel(id.identifier())
            scheduled.remove(id)
        }
    }
}

/** A scheduled notice: when it is due, null when an earlier run scheduled it, and the [amount] it names, or null. */
private data class ScheduledClose(
    val untilEpochMillis: Long?,
    val amount: Int?,
)

private fun SyncIdentifier.identifier(): String {
    return WINDOW_CLOSE_PREFIX + copyBytes().joinToString("") { byte -> (byte.toInt() and BYTE_MASK).toString(HEX_RADIX).padStart(2, '0') }
}

private const val CLOSE_GRACE_MILLIS: Long = 5_000L
private const val WINDOW_CLOSE_PREFIX: String = "app.posato.budget.close."
private const val BYTE_MASK: Int = 0xFF
private const val HEX_RADIX: Int = 16
