package app.posato.feature.schedules.data

import app.cash.sqldelight.async.coroutines.awaitAsList
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.posato.core.database.PosatoDatabase
import app.posato.feature.schedules.domain.CentralEuropeanZone
import app.posato.feature.schedules.domain.HistoryOutcome
import app.posato.feature.schedules.domain.OccurrenceKey
import app.posato.feature.schedules.domain.ScheduleBreak
import app.posato.feature.schedules.domain.ScheduleDate
import app.posato.feature.schedules.domain.ScheduleId
import app.posato.feature.schedules.domain.ScheduleOccurrences
import app.posato.feature.schedules.domain.SchedulePlan
import app.posato.feature.targets.data.createLocalPolicyTestDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class SqlScheduleMigrationTest {
    @Test
    fun `given a version eleven database with a session when migrated then schedules work and the session survives`() = runTest {
        val testDatabase = createLocalPolicyTestDatabase("schedule-migration.db")
        val seeding = testDatabase.openDriverAt(11)
        seeding.executeSql(
            "INSERT INTO local_session(singleton, session_id, start_epoch_millis, end_epoch_millis, ended_early, origin) " +
                "VALUES (1, X'000102030405060708090A0B0C0D0E0F', 1700000000000, 1700000150000, 0, 'local')",
        )
        seeding.close()

        val driver = testDatabase.openDriver()
        try {
            val database = PosatoDatabase(driver)
            val store = SqlScheduleStore(database, Dispatchers.Default, scheduleTestClock)
            val plan = SchedulePlan(ScheduleId("000000000000400080000000000000a1"), "Focus", 1, 540, 600, true)

            assertIs<ScheduleResult.Success<SchedulePlan>>(store.save(plan, null))
            assertEquals(listOf(plan), assertIs<ScheduleResult.Success<ScheduleSnapshot>>(store.read()).value.runnable)
            assertEquals(1, database.localSessionQueries.selectSession().awaitAsList().size)
        } finally {
            driver.close()
            testDatabase.delete()
        }
    }

    @Test
    fun `given a released version twelve database when migrated then local stops are gone and pins and facts survive`() = runTest {
        val testDatabase = createLocalPolicyTestDatabase("schedule-migration-12.db")
        val seeding = testDatabase.openDriverAt(12)
        seeding.executeSql(
            "INSERT INTO local_schedule(schedule_id, name, weekdays, start_minute, end_minute, enabled, refused) " +
                "VALUES (X'$FOCUS_HEX', 'Focus', 1, 540, 600, 1, 0)",
        )
        seeding.executeSql("INSERT INTO local_schedule_terminal VALUES (X'$FOCUS_HEX', 2026, 9, 28)")
        seeding.executeSql("INSERT INTO local_schedule_fact VALUES (X'$FOCUS_HEX', 'skip', 2026, 10, 5)")
        seeding.executeSql("INSERT INTO local_schedule_pin VALUES (X'$FOCUS_HEX', 2026, 9, 21, 1790000000000, 1)")
        seeding.close()

        val driver = testDatabase.openDriver()
        try {
            val store = SqlScheduleStore(PosatoDatabase(driver), Dispatchers.Default, scheduleTestClock)
            val snapshot = assertIs<ScheduleResult.Success<ScheduleSnapshot>>(store.read()).value
            val focus = ScheduleId(FOCUS_HEX.lowercase())
            val monday = ScheduleDate(2026, 9, 28)

            assertEquals(1, snapshot.pins.single().notices)
            assertEquals(setOf(OccurrenceKey(focus, ScheduleDate(2026, 10, 5))), snapshot.facts.skipped)
            val now = CentralEuropeanZone.instantOf(monday, 570)
            val running = ScheduleOccurrences.active(snapshot.runnable, snapshot.facts, now, CentralEuropeanZone)
            assertEquals(OccurrenceKey(focus, monday), running.single().key)
            val tables = driver.executeQuery(
                identifier = null,
                sql = "SELECT count(*) FROM sqlite_master WHERE name = 'local_schedule_terminal'",
                mapper = { cursor -> QueryResult.Value(cursor.next().value && cursor.getLong(0) == 0L) },
                parameters = 0,
            ).value
            assertTrue(tables)
        } finally {
            driver.close()
            testDatabase.delete()
        }
    }

    @Test
    fun `given a released version fourteen database with pending intents when migrated then they survive and breaks can be recorded`() = runTest {
        // Failure mode: rebuilding the intent queue for break kinds could drop a skip or end not yet published.
        val testDatabase = createLocalPolicyTestDatabase("schedule-migration-14.db")
        val seeding = testDatabase.openDriverAt(14)
        seeding.executeSql(
            "INSERT INTO local_schedule(schedule_id, name, weekdays, start_minute, end_minute, enabled, refused, set_id) " +
                "VALUES (X'$FOCUS_HEX', 'Focus', 1, 540, 600, 1, 0, zeroblob(16))",
        )
        seeding.executeSql(
            "INSERT INTO sync_schedule_intent(workspace_id, kind, schedule_id, year, month, day, author_year, author_month, " +
                "author_day, set_id) VALUES (X'$WORKSPACE_HEX', 'skip', X'$FOCUS_HEX', 2026, 10, 5, 2026, 10, 1, zeroblob(16))",
        )
        seeding.close()

        val driver = testDatabase.openDriver()
        try {
            val store = SqlScheduleStore(PosatoDatabase(driver), Dispatchers.Default, scheduleTestClock)
            val focus = ScheduleId(FOCUS_HEX.lowercase())
            val workspace = WORKSPACE_HEX.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
            val key = OccurrenceKey(focus, ScheduleDate(2026, 10, 5))
            val skip = ScheduleIntent.Skip(key, ScheduleDate(2026, 10, 1))

            assertEquals(
                listOf<ScheduleIntent>(skip),
                assertIs<ScheduleResult.Success<List<SequencedScheduleIntent>>>(store.readIntents()).value.map {
                    it.intent
                },
            )
            val taken = ScheduleBreak(1_790_000_000_000, 5)
            assertIs<ScheduleResult.Success<Unit>>(
                store.recordFact(setOf(key), OccurrenceFact.Break(taken), ScheduleDate(2026, 10, 5), workspace),
            )
            val intents = assertIs<ScheduleResult.Success<List<SequencedScheduleIntent>>>(store.readIntents()).value.map { it.intent }
            assertEquals(listOf(skip, ScheduleIntent.Break(key, ScheduleDate(2026, 10, 5), taken)), intents)
            assertEquals(mapOf(key to taken), assertIs<ScheduleResult.Success<ScheduleSnapshot>>(store.read()).value.facts.breaks)
        } finally {
            driver.close()
            testDatabase.delete()
        }
    }

    @Test
    fun `given a released version seventeen database when migrated then its schedules survive and the history starts empty`() = runTest {
        // Failure mode: the history tables missing after an update, or an update that loses the schedules it derives from.
        val testDatabase = createLocalPolicyTestDatabase("schedule-migration-17.db")
        val seeding = testDatabase.openDriverAt(17)
        seeding.executeSql(
            "INSERT INTO local_schedule(schedule_id, name, weekdays, start_minute, end_minute, enabled, refused, set_id) " +
                "VALUES (X'$FOCUS_HEX', 'Focus', 127, 540, 600, 1, 0, zeroblob(16))",
        )
        seeding.close()

        val driver = testDatabase.openDriver()
        try {
            val database = PosatoDatabase(driver)
            val history = SqlScheduleHistoryStore(database, Dispatchers.Default)
            val zone = CentralEuropeanZone
            val day = ScheduleDate(2026, 12, 1)

            assertIs<ScheduleResult.Success<Unit>>(history.advance(zone.instantOf(day, 0), zone))
            assertIs<ScheduleResult.Success<Unit>>(history.advance(zone.instantOf(day.plusDays(1), 1), zone))

            val snapshot = assertIs<ScheduleResult.Success<ScheduleHistorySnapshot>>(history.read()).value
            assertEquals(mapOf(day to HistoryOutcome.KEPT), snapshot.days.filterKeys { it == day })
            val store = SqlScheduleStore(database, Dispatchers.Default, scheduleTestClock)
            val schedules = assertIs<ScheduleResult.Success<ScheduleSnapshot>>(store.read()).value
            assertEquals(1, schedules.runnable.size)
        } finally {
            driver.close()
            testDatabase.delete()
        }
    }
}

private const val WORKSPACE_HEX: String = "09090909090909090909090909090909"
private const val FOCUS_HEX: String = "000000000000400080000000000000A1"

private fun SqlDriver.executeSql(sql: String) {
    execute(identifier = null, sql = sql, parameters = 0).value
}
