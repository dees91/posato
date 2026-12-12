package app.posato.feature.targets.data

import app.cash.sqldelight.db.SqlDriver
import app.posato.core.database.PosatoDatabase
import app.posato.feature.sync.domain.PauseSetId
import app.posato.feature.targets.domain.DailyLimit
import app.posato.feature.targets.domain.ExactDomain
import app.posato.feature.targets.domain.PolicySyncWrite
import app.posato.feature.targets.domain.SequencedPolicyIntent
import app.posato.feature.targets.domain.StoredPolicyIntent
import app.posato.feature.targets.domain.WebsiteWindow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/**
 * Migration 23 on a database release 1.8 left behind (schema version 22). Failure mode: rebuilding the policy
 * intent queue for kind 23 drops a rule change not yet published, or a limit cannot be queued after it.
 */
class SqlBudgetMigrationTest {
    private val news = checkNotNull(ExactDomain.restore("news.example"))
    private val hourly = checkNotNull(WebsiteWindow.of(60, 5))
    private val half = checkNotNull(DailyLimit.of(30))

    @Test
    fun `given a version twenty-two database with a queued rule when migrated then it survives and limits can be queued`() = runTest {
        val testDatabase = createLocalPolicyTestDatabase("budget-migration-22.db")
        val seeding = testDatabase.openDriverAt(22)
        seeding.seed("INSERT INTO local_pause_set_domain(set_id, canonical_domain) VALUES (zeroblob(16), 'news.example')")
        seeding.seed(
            "INSERT INTO sync_policy_intent(workspace_id, kind, set_id, canonical_domain, set_name, window_period, window_length) " +
                "VALUES (X'09090909090909090909090909090909', 'set_window', zeroblob(16), 'news.example', NULL, 60, 5)",
        )
        seeding.close()

        val driver = testDatabase.openDriver()
        try {
            val store = SqlLocalTargetPolicyStore(PosatoDatabase(driver), Dispatchers.Default)
            val rule = StoredPolicyIntent.SetWindow(news, PauseSetId.FIRST, hourly)
            assertEquals(listOf<StoredPolicyIntent>(rule), store.readIntents().queued())

            val limit = StoredPolicyIntent.SetBudget(news, PauseSetId.FIRST, half)
            val clear = StoredPolicyIntent.SetBudget(news, PauseSetId.FIRST, null)
            assertIs<LocalPolicyResult.Success<Unit>>(store.recordIntents(PolicySyncWrite(ByteArray(16) { 9 }, listOf(limit, clear))))

            assertEquals(listOf(rule, limit, clear), store.readIntents().queued())
        } finally {
            driver.close()
            testDatabase.delete()
        }
    }
}

private fun LocalPolicyResult<List<SequencedPolicyIntent>>.queued(): List<StoredPolicyIntent> {
    return assertIs<LocalPolicyResult.Success<List<SequencedPolicyIntent>>>(this).value.map { it.intent }
}

private fun SqlDriver.seed(sql: String) {
    execute(identifier = null, sql = sql, parameters = 0).value
}
