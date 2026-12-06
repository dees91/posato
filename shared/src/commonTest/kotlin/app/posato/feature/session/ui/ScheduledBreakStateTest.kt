package app.posato.feature.session.ui

import app.posato.feature.schedules.domain.OccurrenceKey
import app.posato.feature.schedules.host.BreakStart
import app.posato.feature.schedules.host.ScheduledBreaks
import app.posato.feature.schedules.host.ScheduledPause
import app.posato.feature.schedules.host.ScheduledPauseState
import app.posato.feature.schedules.host.ScheduledPauses
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private class FakeBreaks : ScheduledBreaks {
    var starts = 0
    var ends = 0
    var startResult = CompletableDeferred<BreakStart>()
    var endResult = CompletableDeferred<Boolean>()

    override suspend fun start(minutes: Int): BreakStart {
        starts += 1
        return startResult.await()
    }

    override suspend fun end(): Boolean {
        ends += 1
        return endResult.await()
    }
}

private class FakePauses(
    override val breaks: FakeBreaks = FakeBreaks(),
) : ScheduledPauses {
    val mutablePause = MutableStateFlow<ScheduledPause?>(ScheduledPause("Focus", 0L, 1L, emptySet(), ScheduledPauseState.APPLIED))

    override val pause: StateFlow<ScheduledPause?> = mutablePause

    override suspend fun markAnnounced(
        keys: Set<OccurrenceKey>,
        bit: Int,
    ) = Unit

    override suspend fun endEarly(): Boolean {
        return false
    }
}

/**
 * Take a break and End break write the break to the schedule store, which E2E cannot make fail, and a manual session
 * that starts while the length is being chosen cannot be arranged reliably on a device. Each of these paths used to
 * end without a word: the result of the write was dropped and a press during it wrote again.
 */
class ScheduledBreakStateTest {
    @Test
    fun `given a break that cannot be recorded when a length is chosen then the press shows progress once and then the failure`() = runTest {
        val pauses = FakePauses()
        val state = ScheduledBreakState({ pauses }, { false }, backgroundScope)

        state.actions(running = true).onChoose(10)
        runCurrent()
        state.actions(running = true).onChoose(10)
        runCurrent()
        assertEquals(BreakPending.STARTING, state.actions(running = true).pending)

        pauses.breaks.startResult.complete(BreakStart.FAILED)
        runCurrent()

        val actions = state.actions(running = true)
        assertEquals(1, pauses.breaks.starts)
        assertNull(actions.pending)
        assertEquals(BreakNotice.START_FAILED, actions.notice)
    }

    @Test
    fun `given a manual session that started meanwhile when a length is chosen then no break is asked for and the reason is shown`() = runTest {
        val pauses = FakePauses()
        val state = ScheduledBreakState({ pauses }, { true }, backgroundScope)

        state.actions(running = true).onChoose(10)
        runCurrent()

        assertEquals(0, pauses.breaks.starts)
        assertEquals(BreakNotice.MANUAL_SESSION, state.actions(running = true).notice)
    }

    @Test
    fun `given an end that cannot be recorded when End break is pressed twice then it ends once and says it failed`() = runTest {
        val pauses = FakePauses()
        pauses.mutablePause.value = pauses.mutablePause.value?.copy(breakEndEpochMillis = 1L)
        val state = ScheduledBreakState({ pauses }, { false }, backgroundScope)

        state.actions(running = true).onEnd()
        runCurrent()
        state.actions(running = true).onEnd()
        runCurrent()
        assertEquals(BreakPending.ENDING, state.actions(running = true).pending)

        pauses.breaks.endResult.complete(false)
        runCurrent()

        assertEquals(1, pauses.breaks.ends)
        assertEquals(BreakNotice.END_FAILED, state.actions(running = true).notice)
    }
}
