package app.posato.feature.schedules.data

import app.posato.core.database.PosatoDatabase
import app.posato.feature.schedules.domain.OccurrenceKey
import app.posato.feature.schedules.domain.ScheduleDate
import app.posato.feature.schedules.domain.ScheduleId
import app.posato.feature.schedules.domain.ScheduleLimits
import app.posato.feature.schedules.domain.SchedulePlan
import app.posato.feature.schedules.domain.toSync
import app.posato.feature.session.data.sweepRetention
import app.posato.feature.session.domain.SessionClock
import app.posato.feature.sync.domain.ScheduleWireRules
import app.posato.feature.targets.domain.normalizeApplicationPolicyNameNfc
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal class SqlScheduleStore(
    private val database: PosatoDatabase,
    private val databaseDispatcher: CoroutineDispatcher,
    /** When a plan's days, times, or on-off state change, this device records the instant for the history. */
    private val clock: SessionClock,
) : ScheduleSyncStore {
    private val writeGate = Mutex()
    private val mutableChanges = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val transactor = ScheduleTransactor(database, databaseDispatcher, mutableChanges)

    override val changes: Flow<Unit>
        get() = mutableChanges

    override val changeAnnouncer: () -> Unit = { mutableChanges.tryEmit(Unit) }

    override suspend fun <T> withWriteGate(block: suspend () -> T): T {
        return writeGate.withLock { block() }
    }

    override suspend fun read(): ScheduleResult<ScheduleSnapshot> {
        return transactor.transact(changed = false, writes = false) { readSnapshot() }
    }

    override suspend fun save(
        plan: SchedulePlan,
        workspaceId: ByteArray?,
    ): ScheduleResult<SchedulePlan> {
        val normalized = plan.copy(name = normalizeApplicationPolicyNameNfc(plan.name.trim()))
        if (!normalized.isStorable()) {
            return ScheduleResult.Failure(ScheduleStoreFailure.INVALID_SCHEDULE)
        }
        return transactor.transact {
            val existing = readSnapshot().schedules.any { it.plan.id == normalized.id }
            if (!existing && liveScheduleCount() >= ScheduleLimits.MAX_SCHEDULES) {
                throw ScheduleStoreException(ScheduleStoreFailure.CAPACITY)
            }
            writeSchedule(normalized, refused = false, clock.currentEpochMillis())
            workspaceId?.let { writeIntent(it, ScheduleIntent.Put(normalized)) }
            normalized
        }
    }

    override suspend fun enable(
        ids: Set<ScheduleId>,
        workspaceId: ByteArray?,
    ): ScheduleResult<Unit> {
        return transactor.transact {
            readSnapshot().schedules.map { stored -> stored.plan }.filter { plan -> plan.id in ids && !plan.enabled }.forEach { plan ->
                val enabled = plan.copy(enabled = true)
                writeSchedule(enabled, refused = false, clock.currentEpochMillis())
                workspaceId?.let { writeIntent(it, ScheduleIntent.Put(enabled)) }
            }
        }
    }

    override suspend fun remove(
        id: ScheduleId,
        workspaceId: ByteArray?,
    ): ScheduleResult<Unit> {
        return transactor.transact {
            deleteScheduleEverywhere(id)
            if (workspaceId == null) {
                scheduleQueries.promoteRefusedSchedules(clock.currentEpochMillis())
            } else {
                writeIntent(workspaceId, ScheduleIntent.Remove(id))
            }
        }
    }

    override suspend fun recordFact(
        keys: Set<OccurrenceKey>,
        kind: OccurrenceFact,
        authorDate: ScheduleDate,
        workspaceId: ByteArray?,
    ): ScheduleResult<Unit> {
        return transactor.transact {
            keys.forEach { key ->
                writeOccurrenceFact(key, kind)
                workspaceId?.let { writeIntent(it, kind.intentFor(key, authorDate)) }
            }
            // The history keeps an End early at once, so deleting its schedule later the same day does not lose it.
            if (kind == OccurrenceFact.End) {
                recordEndedEarly(keys.map { it.date }, today = authorDate)
            }
        }
    }

    override suspend fun recordHost(update: ScheduleHostUpdate): ScheduleResult<Unit> {
        // The host's own writes never wake the host again.
        return transactor.transact(changed = false) { writeHostUpdate(update) }
    }

    override suspend fun readIntents(): ScheduleResult<List<SequencedScheduleIntent>> {
        return transactor.transact(changed = false, writes = false) { readIntentRows() }
    }

    override suspend fun deleteIntent(sequence: Long): ScheduleResult<Unit> {
        return transactor.transact(changed = false) { scheduleQueries.deleteScheduleIntent(sequence) }
    }

    override suspend fun seedOnce(
        workspaceId: ByteArray,
        synced: SyncedSchedules,
        today: ScheduleDate,
    ): ScheduleResult<Boolean> {
        return transactor.transact { seedWorkspace(workspaceId, synced, today) }
    }

    override suspend fun materialize(
        workspaceId: ByteArray,
        synced: SyncedSchedules,
        today: ScheduleDate,
    ): ScheduleResult<Unit> {
        return transactor.transact { applySynced(workspaceId, synced, today, clock.currentEpochMillis()) }
    }
}

/** One transaction on the schedule tables, which says once after commit that the schedules changed. */
private class ScheduleTransactor(
    private val database: PosatoDatabase,
    private val databaseDispatcher: CoroutineDispatcher,
    private val changes: MutableSharedFlow<Unit>,
) {
    suspend fun <T> transact(
        changed: Boolean = true,
        writes: Boolean = true,
        block: suspend PosatoDatabase.() -> T,
    ): ScheduleResult<T> {
        val result: ScheduleResult<T> = withContext(databaseDispatcher) {
            try {
                // Only a write sweeps what ended parts kept: a read that also wrote would fail while another
                // connection writes.
                ScheduleResult.Success(
                    database.transactionWithResult<T> { database.block().also { if (writes) database.sweepRetention() } },
                )
            } catch (expectedCancellation: CancellationException) {
                throw expectedCancellation
            } catch (failure: ScheduleStoreException) {
                ScheduleResult.Failure(failure.reason)
            } catch (_: Exception) {
                ScheduleResult.Failure(ScheduleStoreFailure.STORAGE_FAILURE)
            }
        }
        if (changed && result is ScheduleResult.Success) {
            changes.tryEmit(Unit)
        }
        return result
    }
}

/** A plan the store may keep: valid for the engine, for the wire, and with a synchronizable identifier. */
internal fun SchedulePlan.isStorable(): Boolean {
    return problem() == null && ScheduleWireRules.isValidName(name) && id.toSync() != null
}
