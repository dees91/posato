package app.posato.feature.help

import app.posato.core.database.PosatoDatabase
import app.posato.feature.onboarding.data.LocalSetupResult
import app.posato.feature.onboarding.data.SqlLocalSetupStore
import app.posato.feature.targets.data.createLocalPolicyTestDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

/** `posato-control` cannot make the application's database readable but not writable, so this covers that case. */
class WhatsNewRecordTest {
    @Test
    fun `given the version cannot be recorded when launched then nothing shows until a write succeeds`() = runTest {
        val testDatabase = createLocalPolicyTestDatabase("whats-new-read-only.db")
        val driver = testDatabase.openDriver()
        try {
            val store = SqlLocalSetupStore(PosatoDatabase(driver), Dispatchers.Default)
            store.markWhatsNewVersion("1.8")

            // A trigger refuses the write on every connection of the driver; a pragma would reach only one of them.
            driver.execute(null, "CREATE TRIGGER refuse BEFORE INSERT ON local_whats_new BEGIN SELECT RAISE(ABORT, 'refused'); END", 0)
            assertIs<LocalSetupResult.Failure>(store.markWhatsNewVersion("1.9"))
            assertEquals(LocalSetupResult.Success("1.8"), store.readWhatsNewVersion())
            assertNull(takeWhatsNew(help, store, setUpInThisRun = false))

            driver.execute(null, "DROP TRIGGER refuse", 0)
            assertEquals(help.whatsNew.single(), takeWhatsNew(help, store, setUpInThisRun = false))
            assertNull(takeWhatsNew(help, store, setUpInThisRun = false))
        } finally {
            driver.close()
            testDatabase.delete()
        }
    }

    private val help = HelpContent(
        version = "1.9.0",
        platform = HelpPlatform.ANDROID,
        urlLanguage = "en",
        topics = emptyList(),
        faq = emptyList(),
        guides = emptyMap(),
        whatsNew = listOf(HelpWhatsNew("1.9", listOf(HelpFeature("daily-limit", "Daily limit", "Text", null, null)))),
    )
}
