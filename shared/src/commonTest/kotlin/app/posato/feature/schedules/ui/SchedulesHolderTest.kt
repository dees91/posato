package app.posato.feature.schedules.ui

import app.posato.core.database.PosatoDatabase
import app.posato.feature.schedules.data.FakeScheduleSyncLink
import app.posato.feature.schedules.data.LocalScheduleStore
import app.posato.feature.schedules.data.ScheduleResult
import app.posato.feature.schedules.data.ScheduleSnapshot
import app.posato.feature.schedules.data.ScheduleStoreFailure
import app.posato.feature.schedules.data.SqlScheduleStore
import app.posato.feature.schedules.data.SyncScheduleStore
import app.posato.feature.schedules.data.scheduleTestClock
import app.posato.feature.schedules.domain.CentralEuropeanZone
import app.posato.feature.schedules.domain.ScheduleDate
import app.posato.feature.schedules.domain.ScheduleId
import app.posato.feature.schedules.domain.SchedulePlan
import app.posato.feature.schedules.domain.utc
import app.posato.feature.session.domain.SessionClock
import app.posato.feature.session.domain.SessionTimeFormat
import app.posato.feature.sync.bootstrap.BootstrapStoreFailure
import app.posato.feature.sync.bootstrap.BootstrapStoreResult
import app.posato.feature.targets.data.createLocalPolicyTestDatabase
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** Sunday 2026-09-27 08:00 local (06:00 UTC, summer time). */
private val NOW = utc(ScheduleDate(2026, 9, 27), 6 * 60)

private val formatDays = object : SessionTimeFormat {
    override fun formatTime(
        epochMillis: Long,
        nowEpochMillis: Long,
    ): String {
        return CentralEuropeanZone.localAt(epochMillis).date.toString()
    }
}

private suspend fun TestScope.withHolder(
    name: String,
    link: FakeScheduleSyncLink? = null,
    block: suspend (SchedulesHolder, SqlScheduleStore, MutableList<Unit>) -> Unit,
) {
    val testDatabase = createLocalPolicyTestDatabase(name)
    val driver = testDatabase.openDriver()
    try {
        val store = SqlScheduleStore(PosatoDatabase(driver), StandardTestDispatcher(testScheduler), scheduleTestClock)
        val saved = mutableListOf<Unit>()
        var next = 0
        val holder = SchedulesHolder(
            store = link?.let { SyncScheduleStore(store, it) } ?: store,
            zone = CentralEuropeanZone,
            clock = SessionClock { NOW },
            timeFormat = formatDays,
            ids = { ScheduleId("00000000000040008000${(++next).toString(16).padStart(12, '0')}") },
            scope = this,
            onSaved = { saved += Unit },
        )
        val collecting = launch { holder.run() }
        advanceUntilIdle()
        try {
            block(holder, store, saved)
        } finally {
            collecting.cancel()
        }
    } finally {
        driver.close()
        testDatabase.delete()
    }
}

class SchedulesHolderTest {
    @Test
    fun `given a draft the rules refuse when saved then the editor names the problem and nothing is stored`() = runTest {
        withHolder("holder-invalid.db") { holder, store, saved ->
            holder.openEditor(null)
            holder.updateDraft(ScheduleDraft(name = "Focus", days = persistentSetOf()))

            holder.save()
            advanceUntilIdle()

            assertEquals(ScheduleEditorError.NO_DAY, holder.state.editorError)
            assertEquals(emptyList(), saved)
            assertEquals(0, (store.read() as ScheduleResult.Success).value.schedules.size)
        }
    }

    @Test
    fun `given a name with a line break when saved then the editor refuses it like the wire would`() = runTest {
        withHolder("holder-name.db") { holder, _, _ ->
            holder.openEditor(null)
            holder.updateDraft(ScheduleDraft(name = "Two\nlines"))

            holder.save()

            assertEquals(ScheduleEditorError.NAME, holder.state.editorError)
        }
    }

    @Test
    fun `given a valid new schedule when saved then the row appears with its next run and notices are asked once`() = runTest {
        withHolder("holder-save.db") { holder, _, saved ->
            holder.openEditor(null)
            holder.updateDraft(ScheduleDraft(name = "Morning"))

            holder.save()
            advanceUntilIdle()

            assertNull(holder.state.editor)
            val row = holder.state.schedules.single()
            assertEquals("Morning", row.name)
            assertEquals("Next: Mon, ${ScheduleDate(2026, 9, 28)}", row.nextRunLabel)
            assertEquals(1, saved.size)
        }
    }

    @Test
    fun `given a schedule when its next occurrence is skipped then the next run moves and the skip is shown`() = runTest {
        withHolder("holder-skip.db") { holder, store, _ ->
            store.save(SchedulePlan(ScheduleId("000000000000400080000000000000a1"), "Weekdays", 0b0011111, 540, 600, true), null)
            advanceUntilIdle()
            holder.change(holder.state.schedules.single(), ScheduleChange.SKIP)
            advanceUntilIdle()

            val row = holder.state.schedules.single()
            assertEquals("Next: Tue, ${ScheduleDate(2026, 9, 29)}", row.nextRunLabel)
            assertEquals("Skipped: Mon, ${ScheduleDate(2026, 9, 28)}", row.skippedLabel)
        }
    }

    @Test
    fun `given a delete request when not confirmed then nothing is deleted and when confirmed the row goes`() = runTest {
        withHolder("holder-delete.db") { holder, store, _ ->
            val id = ScheduleId("000000000000400080000000000000a1")
            store.save(SchedulePlan(id, "Weekdays", 0b0011111, 540, 600, true), null)
            advanceUntilIdle()

            holder.confirmDelete(id)
            holder.confirmDelete(null)
            holder.delete()
            advanceUntilIdle()
            assertEquals(1, holder.state.schedules.size)

            holder.confirmDelete(id)
            holder.delete()
            advanceUntilIdle()
            assertEquals(0, holder.state.schedules.size)
        }
    }

    @Test
    fun `given ten schedules when another is saved then the editor says the most is ten`() = runTest {
        withHolder("holder-cap.db") { holder, store, _ ->
            (1..10).forEach { value ->
                store.save(
                    SchedulePlan(ScheduleId("00000000000040008000${(100 + value).toString(16).padStart(12, '0')}"), "S$value", 1, 540, 600, true),
                    null,
                )
            }
            holder.openEditor(null)
            holder.updateDraft(ScheduleDraft(name = "Eleventh"))

            holder.save()
            advanceUntilIdle()

            assertEquals(ScheduleEditorError.FULL, holder.state.editorError)
            assertNotNull(holder.state.editor)
        }
    }

    @Test
    fun `given a change that cannot be saved when a row is turned off then it returns on and the list names the change with Retry`() = runTest {
        val link = FakeScheduleSyncLink()
        withHolder("holder-failed.db", link) { holder, store, _ ->
            val id = ScheduleId("000000000000400080000000000000a1")
            store.save(SchedulePlan(id, "Weekdays", 0b0011111, 540, 600, true), null)
            advanceUntilIdle()
            link.captured = BootstrapStoreResult.Failure(BootstrapStoreFailure.STORAGE_FAILURE)

            holder.change(holder.state.schedules.single(), ScheduleChange.TURN_OFF)
            assertEquals(ScheduleChange.TURN_OFF, holder.state.pending[id])
            holder.change(holder.state.schedules.single(), ScheduleChange.TURN_OFF)
            advanceUntilIdle()

            assertEquals(FailedScheduleChange(id, "Weekdays", ScheduleChange.TURN_OFF), holder.state.failedChange)
            assertEquals(true, holder.state.schedules.single().enabled)
            assertNull(holder.state.pending[id])

            link.captured = BootstrapStoreResult.Success(null)
            holder.retryChange()
            advanceUntilIdle()
            assertNull(holder.state.failedChange)
            assertEquals(false, holder.state.schedules.single().enabled)
        }
    }

    @Test
    fun `given a delete that cannot be saved when confirmed then the row stays and the failure names the delete`() = runTest {
        val link = FakeScheduleSyncLink()
        withHolder("holder-delete-failed.db", link) { holder, store, _ ->
            val id = ScheduleId("000000000000400080000000000000a1")
            store.save(SchedulePlan(id, "Weekdays", 0b0011111, 540, 600, true), null)
            advanceUntilIdle()
            link.captured = BootstrapStoreResult.Failure(BootstrapStoreFailure.STORAGE_FAILURE)

            holder.confirmDelete(id)
            holder.delete()
            advanceUntilIdle()

            assertEquals(1, holder.state.schedules.size)
            assertEquals(FailedScheduleChange(id, "Weekdays", ScheduleChange.DELETE), holder.state.failedChange)
        }
    }

    /** A first read that fails left the destination blank, with no sign of loading or of the failure. */
    @Test
    fun `given a first read that fails when Schedules opens then it says so and Retry loads the rows`() = runTest {
        val testDatabase = createLocalPolicyTestDatabase("holder-load-failed.db")
        val driver = testDatabase.openDriver()
        try {
            val sql = SqlScheduleStore(PosatoDatabase(driver), StandardTestDispatcher(testScheduler), scheduleTestClock)
            sql.save(SchedulePlan(ScheduleId("000000000000400080000000000000a1"), "Weekdays", 0b0011111, 540, 600, true), null)
            var failing = true
            val store = object : LocalScheduleStore by sql {
                override suspend fun read(): ScheduleResult<ScheduleSnapshot> {
                    return if (failing) ScheduleResult.Failure(ScheduleStoreFailure.STORAGE_FAILURE) else sql.read()
                }
            }
            val holder = SchedulesHolder(store, CentralEuropeanZone, SessionClock { NOW }, formatDays, { ScheduleId("") }, this)
            val collecting = launch { holder.run() }
            advanceUntilIdle()
            assertEquals(true, holder.state.loadFailed)
            assertEquals(false, holder.state.loaded)

            failing = false
            holder.reload()
            advanceUntilIdle()
            collecting.cancel()

            assertEquals(false, holder.state.loadFailed)
            assertEquals(1, holder.state.schedules.size)
        } finally {
            driver.close()
            testDatabase.delete()
        }
    }
}
