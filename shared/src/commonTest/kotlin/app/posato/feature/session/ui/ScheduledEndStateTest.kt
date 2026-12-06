package app.posato.feature.session.ui

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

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
            endScheduled = {
                events += "scheduled"
                true
            },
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
        val state = ScheduledEndState(
            confirmManualEnd = {},
            endManual = { null },
            endScheduled = {
                scheduledEnds += 1
                true
            },
            scope = backgroundScope,
        )

        state.actions(restricts = true).onConfirm()
        runCurrent()

        assertEquals(1, scheduledEnds)
    }

    /**
     * The end of a scheduled pause is a store write that E2E cannot make fail. The pause card stayed with no sign
     * that the press did anything, a second press wrote the end again, and a refused write said nothing.
     */
    @Test
    fun `given a scheduled end still running when End early is pressed again then nothing more is written and a refusal is shown`() = runTest {
        var scheduledEnds = 0
        val written = CompletableDeferred<Boolean>()
        val state = ScheduledEndState(
            confirmManualEnd = {},
            endManual = { null },
            endScheduled = {
                scheduledEnds += 1
                written.await()
            },
            scope = backgroundScope,
        )

        state.actions(restricts = true).onConfirm()
        runCurrent()
        state.actions(restricts = true).onConfirm()
        runCurrent()
        assertTrue(state.actions(restricts = true).ending)

        written.complete(false)
        runCurrent()

        val actions = state.actions(restricts = true)
        assertEquals(1, scheduledEnds)
        assertFalse(actions.ending)
        assertTrue(actions.failed)
    }

    @Test
    fun `given a refused scheduled end when Retry is pressed then the end runs again and a success clears the failure`() = runTest {
        val results = ArrayDeque(listOf(false, true))
        val state = ScheduledEndState(confirmManualEnd = {}, endManual = { null }, endScheduled = { results.removeFirst() }, scope = backgroundScope)

        state.actions(restricts = true).onConfirm()
        runCurrent()
        state.actions(restricts = true).onRetry()
        runCurrent()

        assertTrue(results.isEmpty())
        assertFalse(state.actions(restricts = true).failed)
    }
}
