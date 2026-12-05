package app.posato.feature.schedules.data

import app.posato.core.database.PosatoDatabase
import app.posato.feature.schedules.domain.CentralEuropeanZone
import app.posato.feature.schedules.domain.HistoryOutcome
import app.posato.feature.schedules.domain.OccurrenceKey
import app.posato.feature.schedules.domain.OffsetScheduleZone
import app.posato.feature.schedules.domain.ScheduleBreak
import app.posato.feature.schedules.domain.ScheduleDate
import app.posato.feature.schedules.domain.ScheduleId
import app.posato.feature.schedules.domain.SchedulePlan
import app.posato.feature.schedules.domain.ScheduleZone
import app.posato.feature.session.domain.SessionClock
import app.posato.feature.targets.data.createLocalPolicyTestDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/*
 * Failure inventory (HISTORY-002). A device run cannot reach these instants or interleavings, so each is proved here
 * against the real schema with an injected clock and zone:
 * - a day written before it is final (today, or a night whose pause still runs), or never written once it is;
 * - an End early, here or received, lost when its schedule is deleted, received late, or counted for a day the
 *   history could not have recorded (older than the catch-up bound, before the history began, or cleared);
 * - a break, a skip, an edit, or a deletion turning a day into the wrong outcome or rewriting a written day;
 * - a run that a plan change placed in time already past counted as ran as planned;
 * - the first check catching days up, the catch-up bound, the 53-week retention, Clear history catching the
 *   cleared days up again;
 * - a daylight-saving day, a time-zone change, or a clock rollback moving the last final date back or rewriting a day.
 */

private val utcZone: ScheduleZone = OffsetScheduleZone { 0L }
private val workspace = ByteArray(16) { 9 }
private val morning = ScheduleId("000000000000400080000000000000b1")
private val night = ScheduleId("000000000000400080000000000000b2")
private const val EVERY_DAY: Int = 0b1111111

/** Every day 09:00 to 09:15. */
private val morningPlan = SchedulePlan(morning, "Morning", EVERY_DAY, 540, 555, true)

/** Every day 22:00 to 06:00 the next morning. */
private val nightPlan = SchedulePlan(night, "Night", EVERY_DAY, 1320, 360, true)

private val dec1 = ScheduleDate(2026, 12, 1)

private fun date(
    month: Int,
    day: Int,
    year: Int = 2026,
): ScheduleDate {
    return ScheduleDate(year, month, day)
}

/** One device: its schedules and history share the database, and every write happens at [now]. */
private class HistoryFixture(
    database: PosatoDatabase,
) {
    var now: Long = 0L
    val store = SqlScheduleStore(database, Dispatchers.Default, SessionClock { now })
    val history = SqlScheduleHistoryStore(database, Dispatchers.Default)

    /** Moves the clock to [minute] on [date]; later writes happen then. */
    fun at(
        date: ScheduleDate,
        minute: Int,
        zone: ScheduleZone = utcZone,
    ) {
        now = zone.instantOf(date, minute)
    }

    suspend fun advanceAt(
        date: ScheduleDate,
        minute: Int,
        zone: ScheduleZone = utcZone,
    ) {
        at(date, minute, zone)
        assertIs<ScheduleResult.Success<Unit>>(history.advance(now, zone))
    }

    suspend fun snapshot(): ScheduleHistorySnapshot {
        return assertIs<ScheduleResult.Success<ScheduleHistorySnapshot>>(history.read()).value
    }

    suspend fun days(): Map<ScheduleDate, HistoryOutcome> {
        return snapshot().days
    }

    /** The first check on this device runs at midnight starting [date]; the history begins there. */
    suspend fun beginOn(date: ScheduleDate) {
        advanceAt(date, 0)
    }

    suspend fun receive(
        synced: SyncedSchedules,
        today: ScheduleDate,
    ) {
        assertIs<ScheduleResult.Success<Unit>>(store.materialize(workspace, synced, today))
    }
}

private suspend fun withHistory(
    name: String,
    block: suspend HistoryFixture.() -> Unit,
) {
    val testDatabase = createLocalPolicyTestDatabase(name)
    val driver = testDatabase.openDriver()
    try {
        HistoryFixture(PosatoDatabase(driver)).block()
    } finally {
        driver.close()
        testDatabase.delete()
    }
}

class ScheduleHistoryTest {
    @Test
    fun `given a schedule that ran to its end when the next day begins then the day ran as planned`() = runTest {
        withHistory("history-kept.db") {
            beginOn(dec1)
            store.save(morningPlan, null)

            advanceAt(date(12, 2), 1)

            assertEquals(mapOf(dec1 to HistoryOutcome.KEPT), days())
            assertEquals(dec1, snapshot().lastFinal)
        }
    }

    @Test
    fun `given the first check on this device when it runs then the history begins there and earlier days stay dots`() = runTest {
        withHistory("history-first-check.db") {
            at(date(11, 20), 0)
            store.save(morningPlan, null)

            advanceAt(dec1, 1)

            assertEquals(emptyMap(), days())
            assertEquals(date(11, 30), snapshot().lastFinal)
        }
    }

    @Test
    fun `given an End early here when recorded then the day is ended early at once and stays so once final`() = runTest {
        withHistory("history-ended-here.db") {
            beginOn(dec1)
            store.save(morningPlan, null)
            at(dec1, 545)

            store.recordFact(setOf(OccurrenceKey(morning, dec1)), OccurrenceFact.End, dec1, null)

            assertEquals(mapOf(dec1 to HistoryOutcome.ENDED), days())
            assertEquals(emptyMap(), snapshot().shown(dec1))
            advanceAt(date(12, 2), 1)
            assertEquals(mapOf(dec1 to HistoryOutcome.ENDED), snapshot().shown(date(12, 2)))
        }
    }

    @Test
    fun `given an End early received from another device when synced then the day is ended early`() = runTest {
        withHistory("history-ended-received.db") {
            beginOn(dec1)
            store.save(morningPlan, null)

            receive(SyncedSchedules(live = listOf(morningPlan), ends = setOf(OccurrenceKey(morning, dec1))), dec1)
            advanceAt(date(12, 2), 1)

            assertEquals(mapOf(dec1 to HistoryOutcome.ENDED), days())
        }
    }

    @Test
    fun `given an End early received for a schedule the workspace removed when synced then the day is still ended early`() = runTest {
        withHistory("history-ended-removed.db") {
            beginOn(dec1)
            store.save(morningPlan, null)

            receive(SyncedSchedules(removed = setOf(morning), ends = setOf(OccurrenceKey(morning, dec1))), dec1)
            advanceAt(date(12, 2), 1)

            assertEquals(emptyList(), assertIs<ScheduleResult.Success<ScheduleSnapshot>>(store.read()).value.schedules)
            assertEquals(mapOf(dec1 to HistoryOutcome.ENDED), days())
        }
    }

    @Test
    fun `given a break taken in the pause when the day is final then it still ran as planned`() = runTest {
        withHistory("history-break.db") {
            beginOn(dec1)
            store.save(morningPlan, null)
            at(dec1, 542)
            store.recordFact(setOf(OccurrenceKey(morning, dec1)), OccurrenceFact.Break(ScheduleBreak(now, 5)), dec1, null)
            store.recordFact(setOf(OccurrenceKey(morning, dec1)), OccurrenceFact.BreakEnd, dec1, null)

            advanceAt(date(12, 2), 1)

            assertEquals(mapOf(dec1 to HistoryOutcome.KEPT), days())
        }
    }

    @Test
    fun `given every occurrence of a day skipped when the day is final then it stays neutral`() = runTest {
        withHistory("history-skipped.db") {
            beginOn(dec1)
            store.save(morningPlan, null)
            store.save(nightPlan.copy(endMinute = 1380), null)
            store.recordFact(setOf(OccurrenceKey(morning, dec1), OccurrenceKey(night, dec1)), OccurrenceFact.Skip, dec1, null)

            advanceAt(date(12, 2), 1)

            assertEquals(emptyMap(), days())
            assertEquals(dec1, snapshot().lastFinal)
        }
    }

    @Test
    fun `given a pause across midnight when the next morning comes then its start day is final only at its end`() = runTest {
        withHistory("history-midnight.db") {
            beginOn(dec1)
            store.save(nightPlan, null)

            advanceAt(date(12, 2), 359)
            assertEquals(emptyMap(), days())
            assertEquals(date(11, 30), snapshot().lastFinal)

            advanceAt(date(12, 2), 360)
            assertEquals(mapOf(dec1 to HistoryOutcome.KEPT), days())
            assertEquals(dec1, snapshot().lastFinal)
        }
    }

    @Test
    fun `given the spring-forward day when its pause ends then the day ran as planned`() = runTest {
        withHistory("history-dst.db") {
            val springDay = date(3, 29)
            advanceAt(springDay, 0, CentralEuropeanZone)
            // 01:30 to 03:30 local loses the skipped hour and still runs to its end.
            store.save(morningPlan.copy(startMinute = 90, endMinute = 210), null)

            advanceAt(springDay, 209, CentralEuropeanZone)
            advanceAt(date(3, 30), 1, CentralEuropeanZone)

            assertEquals(mapOf(springDay to HistoryOutcome.KEPT), days())
        }
    }

    @Test
    fun `given a written day when its schedule is edited or deleted later then its row stays`() = runTest {
        withHistory("history-edit.db") {
            beginOn(dec1)
            store.save(morningPlan, null)
            advanceAt(date(12, 2), 1)

            at(date(12, 2), 700)
            store.save(morningPlan.copy(startMinute = 600, endMinute = 615), null)
            store.remove(morning, null)
            advanceAt(date(12, 3), 1)

            assertEquals(mapOf(dec1 to HistoryOutcome.KEPT), days())
        }
    }

    @Test
    fun `given a plan created or turned back on or moved earlier after its time passed when the day is final then it stays neutral`() = runTest {
        withHistory("history-plan-change.db") {
            beginOn(dec1)
            at(dec1, 900)
            store.save(morningPlan, null)
            advanceAt(date(12, 2), 1)
            assertEquals(emptyMap(), days())

            at(date(12, 2), 600)
            store.save(morningPlan.copy(enabled = false), null)
            store.save(morningPlan, null)
            advanceAt(date(12, 3), 1)
            assertEquals(emptyMap(), days())

            // 09:00 to 10:00 runs, and at 09:30 it is moved to 08:00 to 09:15: the stopped run does not count.
            store.save(morningPlan.copy(endMinute = 600), null)
            at(date(12, 3), 570)
            store.save(morningPlan.copy(startMinute = 480), null)
            advanceAt(date(12, 4), 1)
            assertEquals(emptyMap(), days())
        }
    }

    @Test
    fun `given a plan renamed or moved later the same day when the day is final then the run still counts`() = runTest {
        withHistory("history-plan-later.db") {
            beginOn(dec1)
            store.save(morningPlan, null)
            at(dec1, 570)
            store.save(morningPlan.copy(name = "Early focus"), null)
            advanceAt(date(12, 2), 1)
            assertEquals(mapOf(dec1 to HistoryOutcome.KEPT), days())

            at(date(12, 2), 300)
            store.save(morningPlan.copy(startMinute = 600, endMinute = 615), null)
            advanceAt(date(12, 3), 1)
            assertEquals(HistoryOutcome.KEPT, days()[date(12, 2)])
        }
    }

    @Test
    fun `given a plan changed on another device while this one was off when caught up then its days stay blank`() = runTest {
        withHistory("history-remote-change.db") {
            beginOn(dec1)
            store.save(morningPlan, null)

            at(date(12, 6), 1)
            receive(SyncedSchedules(live = listOf(morningPlan.copy(startMinute = 480, endMinute = 495))), date(12, 6))
            advanceAt(date(12, 6), 2)

            assertEquals(emptyMap(), days())
            assertEquals(date(12, 5), snapshot().lastFinal)
        }
    }

    @Test
    fun `given a device off for weeks when it checks again then only the last seven days are caught up`() = runTest {
        withHistory("history-catch-up.db") {
            beginOn(dec1)
            store.save(morningPlan, null)

            advanceAt(date(12, 20), 1)

            assertEquals((13..19).associate { day -> date(12, day) to HistoryOutcome.KEPT }, days())
            assertEquals(date(12, 19), snapshot().lastFinal)
        }
    }

    @Test
    fun `given an End early before the device was off for weeks when it checks again then no ring shows outside the recorded days`() = runTest {
        withHistory("history-ended-skipped.db") {
            beginOn(dec1)
            store.save(morningPlan, null)
            at(dec1, 545)
            store.recordFact(setOf(OccurrenceKey(morning, dec1)), OccurrenceFact.End, dec1, null)

            advanceAt(date(12, 20), 1)

            assertEquals((13..19).associate { day -> date(12, day) to HistoryOutcome.KEPT }, snapshot().shown(date(12, 20)))
        }
    }

    @Test
    fun `given a plan the workspace refused when it becomes runnable after its time passed then the day stays neutral`() = runTest {
        withHistory("history-refused-promoted.db") {
            beginOn(dec1)
            at(dec1, 480)
            receive(SyncedSchedules(refused = listOf(morningPlan)), dec1)
            at(dec1, 600)
            receive(SyncedSchedules(live = listOf(morningPlan)), dec1)

            advanceAt(date(12, 2), 1)

            assertEquals(emptyMap(), days())
        }
    }

    @Test
    fun `given days older than 53 weeks when the history advances then they are deleted`() = runTest {
        withHistory("history-retention.db") {
            val first = date(11, 23)
            beginOn(first)
            store.save(morningPlan, null)
            advanceAt(date(11, 24), 1)
            advanceAt(dec1, 1)
            assertEquals((23..30).associate { day -> date(11, day) to HistoryOutcome.KEPT }, days())

            // 371 days after the first recorded day it is still kept; one day later it goes.
            advanceAt(first.plusDays(371), 1)
            assertTrue(first in days())
            advanceAt(first.plusDays(372), 1)
            assertTrue(first !in days())
            assertTrue(first.plusDays(1) in days())
        }
    }

    @Test
    fun `given Clear history when the next check runs then the cleared days are not caught up again`() = runTest {
        withHistory("history-clear.db") {
            beginOn(date(11, 28))
            store.save(morningPlan, null)
            advanceAt(dec1, 1)
            assertEquals(3, days().size)

            assertIs<ScheduleResult.Success<Unit>>(history.clear())
            assertEquals(emptyMap(), days())
            assertEquals(date(11, 30), snapshot().lastFinal)

            advanceAt(dec1, 700)
            assertEquals(emptyMap(), days())
            advanceAt(date(12, 2), 1)
            assertEquals(mapOf(dec1 to HistoryOutcome.KEPT), days())
        }
    }

    @Test
    fun `given the section collapsed when days become final then they are still written`() = runTest {
        withHistory("history-collapsed.db") {
            beginOn(dec1)
            store.save(morningPlan, null)

            assertIs<ScheduleResult.Success<Unit>>(history.setCollapsed(true))
            advanceAt(date(12, 2), 1)

            assertEquals(mapOf(dec1 to HistoryOutcome.KEPT), days())
            assertTrue(snapshot().collapsed)
        }
    }

    @Test
    fun `given an End early when its schedule is deleted the same day then the day is still ended early`() = runTest {
        withHistory("history-ended-deleted.db") {
            beginOn(dec1)
            store.save(morningPlan, null)
            at(dec1, 545)
            store.recordFact(setOf(OccurrenceKey(morning, dec1)), OccurrenceFact.End, dec1, null)

            store.remove(morning, null)
            advanceAt(date(12, 2), 1)

            assertEquals(mapOf(dec1 to HistoryOutcome.ENDED), days())
        }
    }

    @Test
    fun `given a day written as planned when an End early for it arrives later then it becomes ended early`() = runTest {
        withHistory("history-ended-late.db") {
            beginOn(dec1)
            store.save(morningPlan, null)
            advanceAt(date(12, 2), 1)

            receive(SyncedSchedules(live = listOf(morningPlan), ends = setOf(OccurrenceKey(morning, dec1))), date(12, 3))

            assertEquals(mapOf(dec1 to HistoryOutcome.ENDED), days())
        }
    }

    @Test
    fun `given an End early for a day the history could not record when it arrives then nothing is written`() = runTest {
        withHistory("history-ended-ignored.db") {
            // Before the history began: no check ran yet on this device.
            receive(SyncedSchedules(live = listOf(morningPlan), ends = setOf(OccurrenceKey(morning, date(12, 19)))), date(12, 20))
            assertEquals(emptyMap(), days())

            // Older than the catch-up bound after the device was off.
            beginOn(dec1)
            receive(SyncedSchedules(live = listOf(morningPlan), ends = setOf(OccurrenceKey(morning, date(12, 5)))), date(12, 20))
            assertEquals(emptyMap(), days())

            // Cleared: the day was written, then Clear history removed it.
            advanceAt(date(12, 3), 1)
            assertTrue(date(12, 2) in days())
            history.clear()
            receive(SyncedSchedules(live = listOf(morningPlan), ends = setOf(OccurrenceKey(morning, date(12, 2)))), date(12, 3))
            assertEquals(emptyMap(), days())
        }
    }

    @Test
    fun `given today whose only pause already ended when checked then today is never final`() = runTest {
        withHistory("history-today.db") {
            beginOn(dec1)
            store.save(morningPlan, null)

            advanceAt(dec1, 1439)

            assertEquals(emptyMap(), days())
            assertEquals(date(11, 30), snapshot().lastFinal)
        }
    }

    @Test
    fun `given a time-zone change between two occurrences then no day is rewritten and the last final date never moves back`() = runTest {
        withHistory("history-zone.db") {
            var offset = 0L
            val moving = OffsetScheduleZone { offset }
            beginOn(dec1)
            store.save(morningPlan, null)
            advanceAt(date(12, 2), 1)

            // Ten hours west: it is 14:01 on 1 December again on this device's calendar.
            offset = -10 * 60 * 60_000L
            assertIs<ScheduleResult.Success<Unit>>(history.advance(now, moving))
            assertEquals(mapOf(dec1 to HistoryOutcome.KEPT), days())
            assertEquals(dec1, snapshot().lastFinal)

            advanceAt(date(12, 3), 1, moving)
            assertEquals(mapOf(dec1 to HistoryOutcome.KEPT, date(12, 2) to HistoryOutcome.KEPT), days())
        }
    }

    @Test
    fun `given a clock rolled back after a day was written when checked then nothing changes until the clock passes again`() = runTest {
        withHistory("history-rollback.db") {
            beginOn(dec1)
            store.save(morningPlan, null)
            advanceAt(date(12, 5), 1)
            val written = days()

            advanceAt(date(12, 2), 1)
            assertEquals(written, days())
            assertEquals(date(12, 4), snapshot().lastFinal)
            assertEquals(emptyMap(), snapshot().shown(date(12, 2)).filterKeys { it >= date(12, 2) })

            advanceAt(date(12, 6), 1)
            assertEquals(written + (date(12, 5) to HistoryOutcome.KEPT), days())
        }
    }

    @Test
    fun `given no check ran yet when read then the history is empty and open`() = runTest {
        withHistory("history-empty.db") {
            val snapshot = snapshot()

            assertEquals(emptyMap(), snapshot.days)
            assertNull(snapshot.lastFinal)
            assertTrue(!snapshot.collapsed)
        }
    }
}
