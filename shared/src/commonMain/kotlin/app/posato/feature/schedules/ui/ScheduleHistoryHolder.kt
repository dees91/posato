package app.posato.feature.schedules.ui

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.posato.feature.schedules.data.ScheduleHistoryStore
import app.posato.feature.schedules.data.ScheduleResult
import app.posato.feature.schedules.domain.ScheduleZone
import app.posato.feature.session.domain.SessionClock
import kotlinx.collections.immutable.toPersistentMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** The History section's state on the Schedules list: the days with a shape, today, and the section's actions. */
@Stable
internal class ScheduleHistoryHolder(
    private val store: ScheduleHistoryStore,
    private val zone: ScheduleZone,
    private val clock: SessionClock,
    private val scope: CoroutineScope,
) {
    var state by mutableStateOf(ScheduleHistoryUiState())
        private set

    /** Keeps the days current while the destination is shown; the schedule host's check announces each new day. */
    suspend fun run() {
        refresh()
        store.changes.collect { refresh() }
    }

    /** Opens or collapses History; the device remembers a collapsed section. */
    fun toggle() {
        val expanded = !state.expanded
        state = state.copy(expanded = expanded)
        scope.launch { store.setCollapsed(!expanded) }
    }

    /** Asks before clearing; false cancels the question. */
    fun confirmClear(asking: Boolean) {
        state = state.copy(confirmingClear = asking)
    }

    fun clear() {
        state = state.copy(confirmingClear = false)
        scope.launch {
            store.clear()
            refresh()
        }
    }

    private suspend fun refresh() {
        val read = (store.read() as? ScheduleResult.Success)?.value ?: return
        val today = zone.localAt(clock.currentEpochMillis()).date
        state = state.copy(today = today, days = read.shown(today).toPersistentMap(), expanded = !read.collapsed)
    }
}
