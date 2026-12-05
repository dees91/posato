package app.posato.feature.schedules.data

import app.posato.feature.schedules.domain.OccurrenceKey
import app.posato.feature.schedules.domain.OccurrencePin
import app.posato.feature.schedules.domain.ScheduleBreak
import app.posato.feature.schedules.domain.ScheduleDate
import app.posato.feature.schedules.domain.ScheduleFacts
import app.posato.feature.schedules.domain.ScheduleId
import app.posato.feature.schedules.domain.SchedulePlan

/** A plan as this device shows it; a refused one was not accepted by the shared workspace's cap. */
internal data class StoredSchedule(
    val plan: SchedulePlan,
    val refused: Boolean = false,
    /** When the plan's days, times, or on-off state last changed on this device; null from before `HISTORY-002`. */
    val changedEpochMillis: Long? = null,
)

/** A fact about one occurrence that every device learns: a skip, an early end, a break, or a break ended early. */
internal sealed interface OccurrenceFact {
    /** Stops the occurrence before it starts. */
    data object Skip : OccurrenceFact

    /** Ends the running occurrence early. */
    data object End : OccurrenceFact

    /** Releases the running occurrence from [taken]'s start for its length. */
    data class Break(
        val taken: ScheduleBreak,
    ) : OccurrenceFact

    /** Ends the occurrence's break early. */
    data object BreakEnd : OccurrenceFact
}

/**
 * What a host saw: runs it saw start, notice bits it posted, runs that stopped, the natural ends it observed,
 * and observed ends too old to matter.
 */
internal data class ScheduleHostUpdate(
    val pins: List<OccurrencePin> = emptyList(),
    val notices: Map<OccurrenceKey, Int> = emptyMap(),
    val released: Set<OccurrenceKey> = emptySet(),
    val expired: Map<OccurrenceKey, Long> = emptyMap(),
    val forgotten: Set<OccurrenceKey> = emptySet(),
    /** Breaks this device saw end; each is recorded before restrictions return for it. */
    val breaksOver: Set<OccurrenceKey> = emptySet(),
    /** Ended-break records for dates before this one are dropped. */
    val breaksOverBefore: ScheduleDate? = null,
) {
    val isEmpty: Boolean
        get() {
            return pins.isEmpty() && notices.isEmpty() && released.isEmpty() && expired.isEmpty() && forgotten.isEmpty() &&
                breaksOver.isEmpty()
        }

    override fun toString(): String {
        return "ScheduleHostUpdate(redacted)"
    }
}

internal data class ScheduleSnapshot(
    val schedules: List<StoredSchedule> = emptyList(),
    val facts: ScheduleFacts = ScheduleFacts(),
    val pins: List<OccurrencePin> = emptyList(),
) {
    val runnable: List<SchedulePlan>
        get() {
            return schedules.filterNot(StoredSchedule::refused).map(StoredSchedule::plan)
        }

    override fun toString(): String {
        return "ScheduleSnapshot(redacted)"
    }
}

internal sealed interface ScheduleIntent {
    val scheduleId: ScheduleId

    data class Put(
        val plan: SchedulePlan,
    ) : ScheduleIntent {
        override val scheduleId: ScheduleId
            get() {
                return plan.id
            }
    }

    data class Remove(
        override val scheduleId: ScheduleId,
    ) : ScheduleIntent

    data class Skip(
        val key: OccurrenceKey,
        val authorDate: ScheduleDate,
    ) : ScheduleIntent {
        override val scheduleId: ScheduleId
            get() {
                return key.schedule
            }
    }

    data class End(
        val key: OccurrenceKey,
        val authorDate: ScheduleDate,
    ) : ScheduleIntent {
        override val scheduleId: ScheduleId
            get() {
                return key.schedule
            }
    }

    /** A break taken here; [taken] keeps the press instant, which the writer may clamp earlier. */
    data class Break(
        val key: OccurrenceKey,
        val authorDate: ScheduleDate,
        val taken: ScheduleBreak,
    ) : ScheduleIntent {
        override val scheduleId: ScheduleId
            get() {
                return key.schedule
            }
    }

    data class BreakEnd(
        val key: OccurrenceKey,
        val authorDate: ScheduleDate,
    ) : ScheduleIntent {
        override val scheduleId: ScheduleId
            get() {
                return key.schedule
            }
    }
}

internal class SequencedScheduleIntent(
    val sequence: Long,
    workspaceId: ByteArray,
    val intent: ScheduleIntent,
) {
    private val workspace = workspaceId.copyOf()

    fun belongsTo(workspaceId: ByteArray): Boolean {
        return workspace.contentEquals(workspaceId)
    }

    override fun toString(): String {
        return "SequencedScheduleIntent(redacted)"
    }
}

internal enum class ScheduleStoreFailure {
    STORAGE_FAILURE,
    INVALID_SCHEDULE,
    CAPACITY,
    WORKSPACE_UNKNOWN,
}

internal sealed interface ScheduleResult<out T> {
    data class Success<T>(
        val value: T,
    ) : ScheduleResult<T>

    data class Failure(
        val reason: ScheduleStoreFailure,
    ) : ScheduleResult<Nothing>
}
