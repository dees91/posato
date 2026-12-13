package app.posato.feature.transfer

import app.posato.feature.sync.domain.PauseSetId
import app.posato.feature.sync.testIdentifier
import app.posato.feature.targets.domain.DailyLimit
import app.posato.feature.targets.domain.ExactDomain
import app.posato.feature.targets.domain.LocalPauseSet
import app.posato.feature.targets.domain.PauseSets
import app.posato.feature.targets.domain.WebsiteWindow
import app.posato.feature.transfer.data.PauseSetFileJson
import app.posato.feature.transfer.data.PauseSetJsonResult
import app.posato.feature.transfer.domain.FileSet
import app.posato.feature.transfer.domain.ImportCurrent
import app.posato.feature.transfer.domain.ImportIds
import app.posato.feature.transfer.domain.ImportMode
import app.posato.feature.transfer.domain.ImportPlanResult
import app.posato.feature.transfer.domain.PauseSetFile
import app.posato.feature.transfer.domain.exportFile
import app.posato.feature.transfer.domain.planImport
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/**
 * Daily limits in the pause set file (TARGETS-015, product rules, Export and import). Failure modes: a limit is lost
 * on the way, a file with a rule and a limit for one website imports both, an invalid entry refuses a whole file or
 * imports a limit outside the fixed choices, and an import overwrites a limit or rule the person kept here.
 */
class PauseSetFileBudgetTest {
    private val work = checkNotNull(PauseSetId.of(testIdentifier(10)))
    private val imported = checkNotNull(PauseSetId.of(testIdentifier(20)))
    private val news = domain("news.example")
    private val mail = domain("mail.example")
    private val hourly = checkNotNull(WebsiteWindow.of(60, 5))
    private val half = checkNotNull(DailyLimit.of(30))
    private val hour = checkNotNull(DailyLimit.of(60))

    @Test
    fun `given a set with limits when exported and read back then the limits travel`() {
        val sets = checkNotNull(
            PauseSets.of(
                listOf(LocalPauseSet(work, "Work", listOf(mail, news), windows = mapOf(mail to hourly), budgets = mapOf(news to half))),
                null,
            ),
        )
        val file = exportFile(sets, emptyList())

        assertEquals(mapOf(news to half), file.sets.single().budgets)
        assertEquals(file, assertIs<PauseSetJsonResult.Read>(PauseSetFileJson.decode(PauseSetFileJson.encode(file))).file)
    }

    @Test
    fun `given invalid limit entries and a website with a rule and a limit when read then invalid ones drop and the limit wins`() {
        val bytes = (
            """{"format":"posato-pause-sets","version":1,"schedules":[],"sets":[{"ref":"s1","name":"Work","first":false,""" +
                """"domains":["mail.example","news.example"],"windows":{"news.example":{"period":60,"length":5}},""" +
                """"budgets":{"news.example":30,"mail.example":20,"other.example":30,"NEWS.example":15}}]}"""
        ).encodeToByteArray()
        val oddField = (
            """{"format":"posato-pause-sets","version":1,"schedules":[],"sets":[{"ref":"s1","name":"Work","first":false,""" +
                """"domains":["news.example"],"budgets":["news.example"]}]}"""
        ).encodeToByteArray()

        val set = assertIs<PauseSetJsonResult.Read>(PauseSetFileJson.decode(bytes)).file.sets.single()
        assertEquals(mapOf(news to half), set.budgets)
        assertEquals(emptyMap(), set.windows)
        assertEquals(emptyMap(), assertIs<PauseSetJsonResult.Read>(PauseSetFileJson.decode(oddField)).file.sets.single().budgets)
    }

    @Test
    fun `given each import mode when a file carries limits then replace and separate take them and combine keeps what is here`() {
        val here = checkNotNull(PauseSets.of(listOf(LocalPauseSet(work, "Work", listOf(news), windows = mapOf(news to hourly))), null))
        val file = PauseSetFile(
            listOf(FileSet("s1", "Work", false, listOf(mail, news), budgets = mapOf(news to hour, mail to half))),
            null,
            emptyList(),
        )
        val ids = ImportIds(mapOf("s1" to imported), emptyList())
        val current = ImportCurrent(here, emptyList(), emptySet(), emptySet())

        fun after(
            mode: ImportMode,
            setId: PauseSetId,
        ): LocalPauseSet {
            return assertIs<ImportPlanResult.Planned>(planImport(current, file, mode, ids)).plan.sets.sets.single { it.id == setId }
        }

        assertEquals(mapOf(mail to half), after(ImportMode.COMBINE, work).budgets)
        assertEquals(mapOf(news to hourly), after(ImportMode.COMBINE, work).windows)
        assertEquals(mapOf(news to hour, mail to half), after(ImportMode.SEPARATE, imported).budgets)
        assertEquals(mapOf(news to hour, mail to half), after(ImportMode.REPLACE, imported).budgets)
    }

    private fun domain(value: String): ExactDomain {
        return checkNotNull(ExactDomain.restore(value))
    }
}
