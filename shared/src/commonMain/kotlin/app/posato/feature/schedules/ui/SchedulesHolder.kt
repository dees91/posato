package app.posato.feature.schedules.ui

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.posato.feature.schedules.data.LocalScheduleStore
import app.posato.feature.schedules.data.OccurrenceFact
import app.posato.feature.schedules.data.ScheduleResult
import app.posato.feature.schedules.data.ScheduleSnapshot
import app.posato.feature.schedules.data.ScheduleStoreFailure
import app.posato.feature.schedules.domain.ScheduleId
import app.posato.feature.schedules.domain.ScheduleIdGenerator
import app.posato.feature.schedules.domain.ScheduleZone
import app.posato.feature.session.domain.SessionClock
import app.posato.feature.session.domain.SessionTimeFormat
import app.posato.feature.sync.domain.PauseSetId
import app.posato.feature.targets.ui.PauseSetRow
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch

/**
 * The Schedules destination's state: the stored plans as rows, the editor, and the actions. Everything
 * shown is rebuilt from the store after each change, so another device's edit appears the same way.
 */
@Stable
internal class SchedulesHolder(
    private val store: LocalScheduleStore,
    private val zone: ScheduleZone,
    private val clock: SessionClock,
    private val timeFormat: SessionTimeFormat,
    private val ids: ScheduleIdGenerator,
    private val scope: CoroutineScope,
    private val linked: () -> Boolean = { false },
    private val removedSets: () -> Set<PauseSetId> = { emptySet() },
    private val onSaved: suspend () -> Unit = {},
    private val pauseSets: PauseSetSource = PauseSetSource(),
) {
    var state by mutableStateOf(SchedulesUiState())
        private set
    private var snapshot = ScheduleSnapshot()

    /** Keeps the rows current while the destination is shown. */
    suspend fun run() {
        refresh()
        merge(store.changes, pauseSets.changes).collect { refresh() }
    }

    fun openEditor(row: ScheduleRowModel?) {
        val plan = row?.let { selected -> snapshot.schedules.firstOrNull { it.plan.id == selected.id }?.plan }
        val fresh = ScheduleDraft(setId = state.pauseSets.firstOrNull { set -> set.isDefault }?.id ?: PauseSetId.FIRST)
        state = state.copy(editor = plan?.let(ScheduleDraft::of) ?: fresh, editorError = null)
    }

    fun updateDraft(draft: ScheduleDraft) {
        state = state.copy(editor = draft, editorError = null)
    }

    /** Leaving the editor while a save runs would hide that save's result, so it waits until the save ends. */
    fun closeEditor() {
        if (state.saving) {
            return
        }
        state = state.copy(editor = null, editorError = null, showingSetup = false)
    }

    fun save() {
        val draft = state.editor ?: return
        val problem = draft.problem()
        if (problem != null || state.saving) {
            state = state.copy(editorError = problem ?: state.editorError)
            return
        }
        state = state.copy(saving = true)
        scope.launch {
            val saved = writing { store.save(draft.toPlan(draft.id ?: ids.create()), workspaceId = null) }
            state = when (saved) {
                is ScheduleResult.Success -> state.copy(editor = null, editorError = null, saving = false)
                is ScheduleResult.Failure -> state.copy(editorError = saved.reason.toEditorError(), saving = false)
            }
            if (saved is ScheduleResult.Success) {
                refresh()
                onSaved()
            }
        }
    }

    /** Asks before deleting; a null [id] cancels the question. */
    fun confirmDelete(id: ScheduleId?) {
        state = state.copy(confirmingDelete = id)
    }

    fun delete() {
        val id = state.confirmingDelete ?: return
        val row = state.schedules.firstOrNull { it.id == id }
        state = state.copy(confirmingDelete = null, editor = null)
        row?.let { change(it, ScheduleChange.DELETE) }
    }

    /** Reads the schedules again after a first read failed. */
    fun reload() {
        state = state.copy(loadFailed = false)
        scope.launch { refresh() }
    }

    fun showSetup(visible: Boolean) {
        state = state.copy(showingSetup = visible)
    }

    /**
     * Turns a row on or off, skips its next run, or deletes it. One change per row at a time: a press while the
     * row's change runs is ignored. The switch shows its new value at once, and the row keeps its pending change
     * until the rows are read again, so it never jumps back before the stored value is shown; a refused write
     * returns the row to what is stored and is named in the list until the next change.
     */
    fun change(
        row: ScheduleRowModel,
        change: ScheduleChange,
    ) {
        if (row.id in state.pending) {
            return
        }
        val now = clock.currentEpochMillis()
        val write: suspend () -> ScheduleResult<*> = when (change) {
            ScheduleChange.TURN_ON, ScheduleChange.TURN_OFF -> {
                val plan = snapshot.schedules.firstOrNull { it.plan.id == row.id }?.plan ?: return
                { store.save(plan.copy(enabled = change == ScheduleChange.TURN_ON), workspaceId = null) }
            }

            ScheduleChange.SKIP -> {
                val key = snapshot.nextKey(row, now, zone) ?: return
                { store.recordFact(setOf(key), OccurrenceFact.Skip, zone.localAt(now).date, workspaceId = null) }
            }

            ScheduleChange.DELETE -> {
                { store.remove(row.id, workspaceId = null) }
            }
        }
        state = state.copy(pending = state.pending.putting(row.id, change), failedChange = null)
        scope.launch {
            val written = writing(write)
            try {
                refresh()
            } finally {
                val failed = FailedScheduleChange(row.id, row.name, change).takeIf { written is ScheduleResult.Failure }
                state = state.copy(pending = state.pending.removing(row.id), failedChange = failed ?: state.failedChange)
            }
        }
    }

    private suspend fun refresh() {
        val read = store.read() as? ScheduleResult.Success
        if (read == null) {
            // Rows already shown stay; only a first read that fails leaves nothing to show.
            if (!state.loaded) {
                state = state.copy(loadFailed = true)
            }
            return
        }
        snapshot = read.value
        val sets = pauseSets.load()
        val context = ScheduleSetContext(sets, linked(), pauseSets.deviceNoun, removedSets())
        val rows = buildScheduleRows(snapshot, clock.currentEpochMillis(), zone, timeFormat, context)
        state = state.copy(
            loaded = true,
            loadFailed = false,
            schedules = rows.toPersistentList(),
            showUpdateNote = linked() && rows.isEmpty(),
            pauseSets = sets.filterNot(PauseSetRow::refused).toPersistentList(),
        )
    }
}

/** Runs the change the list's notice names again, on the row as it is now; a row deleted meanwhile has nothing to retry. */
internal fun SchedulesHolder.retryChange() {
    val failed = state.failedChange ?: return
    state.schedules.firstOrNull { it.id == failed.id }?.let { row -> change(row, failed.change) }
}

/** A write that throws is reported like one the store refused, so no busy state outlives it. */
private suspend fun writing(write: suspend () -> ScheduleResult<*>): ScheduleResult<*> {
    return try {
        write()
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (_: Exception) {
        ScheduleResult.Failure(ScheduleStoreFailure.STORAGE_FAILURE)
    }
}

private fun ScheduleStoreFailure.toEditorError(): ScheduleEditorError {
    return when (this) {
        ScheduleStoreFailure.CAPACITY -> ScheduleEditorError.FULL
        ScheduleStoreFailure.INVALID_SCHEDULE -> ScheduleEditorError.NAME
        ScheduleStoreFailure.STORAGE_FAILURE, ScheduleStoreFailure.WORKSPACE_UNKNOWN -> ScheduleEditorError.NOT_SAVED
    }
}

/** Where the Schedules destination reads the pause sets a schedule can use, and when they change. */
internal class PauseSetSource(
    val changes: Flow<Unit> = emptyFlow(),
    val deviceNoun: String = "device",
    val load: suspend () -> List<PauseSetRow> = { emptyList() },
)
