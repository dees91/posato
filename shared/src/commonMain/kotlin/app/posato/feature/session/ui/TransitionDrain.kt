package app.posato.feature.session.ui

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first

/**
 * Whether the session owner still has a settled transition to carry out. A pass that a push started on a background
 * iPhone answers iOS only after the restrictions it received are applied or cleared (`SYNC-028`).
 */
internal class TransitionDrain {
    private val state = MutableStateFlow(State.IDLE)

    /** A transition was settled; the drain loop will carry it out. */
    fun queue() {
        state.value = State.QUEUED
    }

    /** Runs one round of the drain loop; a transition queued meanwhile keeps the drain busy for the next round. */
    suspend fun running(work: suspend () -> Unit) {
        state.compareAndSet(State.QUEUED, State.RUNNING)
        try {
            work()
        } finally {
            state.compareAndSet(State.RUNNING, State.IDLE)
        }
    }

    suspend fun awaitIdle() {
        state.first { current -> current == State.IDLE }
    }

    private enum class State {
        IDLE,
        QUEUED,
        RUNNING,
    }
}
