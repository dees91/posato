package app.posato.buildlogic

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * `docs/wiki/log.md` merges with `merge=union`, so a rebase can join two entries' lines without a conflict. On
 * 2026-12-06 one left two headings with no body between them, and nothing caught it.
 */
class WikiLogRulesTest {
    @Test
    fun `given two consecutive headings when checking the log then the empty entry is named`() {
        val log =
            """
            # Wiki Log

            ## [2026-12-06] tooling | First entry

            ## [2026-12-06] fix | Second entry

            - A body.
            """.trimIndent()

        val problems = wikiLogProblems(log)

        assertEquals(1, problems.size)
        assertTrue(problems.single().contains("line 3"))
        assertTrue(problems.single().contains("no body"))
    }

    @Test
    fun `given a heading without the date type and title shape when checking the log then it is named`() {
        val log =
            """
            # Wiki Log

            ## 2026-12-06 tooling - Missing brackets

            - A body.
            """.trimIndent()

        assertTrue(wikiLogProblems(log).single().contains("line 3"))
    }

    @Test
    fun `given a date earlier than the entry above when checking the log then it is named`() {
        val log =
            """
            # Wiki Log

            ## [2026-12-06] tooling | Later

            - A body.

            ## [2026-12-05] fix | Earlier

            - A body.
            """.trimIndent()

        val problems = wikiLogProblems(log)

        assertEquals(1, problems.size)
        assertTrue(problems.single().contains("line 7"))
        assertTrue(problems.single().contains("2026-12-05"))
    }

    @Test
    fun `given well formed entries in date order when checking the log then it passes`() {
        val log =
            """
            # Wiki Log

            ## [2026-12-05] tooling | First

            - A body.

            ## [2026-12-05] fix | Same day

            Prose also counts as a body.
            """.trimIndent()

        assertEquals(emptyList<String>(), wikiLogProblems(log))
    }
}
