package app.posato.feature.session.data

import app.posato.core.database.PosatoDatabase
import app.posato.core.database.createDesktopDatabaseDriver
import app.posato.feature.session.domain.FrozenStartSet
import app.posato.feature.session.domain.LocalSessionStatus
import app.posato.feature.session.domain.SessionEndKind
import app.posato.feature.sync.domain.SessionId
import app.posato.feature.sync.testIdentifier
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import java.sql.DriverManager
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/**
 * On the desktops every database thread has its own SQLite connection. **End early** on a scheduled pause ends
 * the manual pause while the schedule store, or a folder exchange, writes on another connection; the end reads
 * before it writes, so SQLite refuses it at once instead of waiting, and the manual pause kept running
 * (`SESSION-012`). Such writes are short, so the end must still go through.
 */
class EarlyEndContentionTest {
    @Test
    fun `given another connection writing for a moment when the session is ended early then it ends`() = runBlocking<Unit> {
        val path = Files.createTempDirectory("posato-early-end-").resolve("posato-policy.db").toString()
        val driver = createDesktopDatabaseDriver(path)
        val store = SqlLocalSessionStore(PosatoDatabase(driver), Dispatchers.IO)
        try {
            val session = SessionId(testIdentifier(212))
            assertIs<LocalSessionResult.Success<*>>(store.start(session, NOW, NOW + DURATION, NOW, FROZEN))
            val writer = DriverManager.getConnection("jdbc:sqlite:$path")
            writer.createStatement().use { statement -> statement.execute("BEGIN IMMEDIATE") }
            val release = Thread {
                Thread.sleep(HOLD_MILLIS)
                writer.createStatement().use { statement -> statement.execute("ROLLBACK") }
                writer.close()
            }.apply { start() }

            val ended = store.endEarly(NOW + 1_000L)

            release.join()
            assertEquals(SessionEndKind.ENDED_EARLY, assertIs<LocalSessionStatus.Ended>(assertIs<LocalSessionResult.Success<*>>(ended).value).kind)
            assertIs<LocalSessionStatus.Ended>(assertIs<LocalSessionResult.Success<*>>(store.read(NOW + 2_000L)).value)
        } finally {
            driver.close()
        }
    }

    private companion object {
        const val NOW = 1_000_000_000_000L
        const val DURATION = 30 * 60_000L
        const val HOLD_MILLIS = 150L
        val FROZEN = FrozenStartSet(persistentListOf("example.com"), null)
    }
}
