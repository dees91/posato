package app.posato.feature.session.ui

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * End early on a scheduled pause also ends a manual pause that runs beside it. On the desktops each database
 * thread has its own SQLite connection, so the two ends written at once refused each other and the manual pause
 * kept running (`SESSION-012`); the scheduled end starts only once the manual end is written or refused.
 */
class ScheduledEndStateTest {
    @Test
    fun `given a running manual end when End early is confirmed then the scheduled end waits for it`() = runTest {
        val events = mutableListOf<String>()
        val manualWritten = CompletableDeferred<Unit>()
        val state = ScheduledEndState(
            confirmManualEnd = {},
            endManual = {
                backgroundScope.launch {
                    events += "manual started"
                    manualWritten.await()
                    events += "manual written"
                }
            },
            endScheduled = { events += "scheduled" },
            scope = backgroundScope,
        )

        state.actions(restricts = true).onConfirm()
        runCurrent()
        manualWritten.complete(Unit)
        runCurrent()

        assertEquals(listOf("manual started", "manual written", "scheduled"), events)
    }

    @Test
    fun `given no manual pause when End early is confirmed then the scheduled end runs`() = runTest {
        var scheduledEnds = 0
        val state = ScheduledEndState(confirmManualEnd = {}, endManual = { null }, endScheduled = { scheduledEnds += 1 }, scope = backgroundScope)

        state.actions(restricts = true).onConfirm()
        runCurrent()

        assertEquals(1, scheduledEnds)
    }
}
