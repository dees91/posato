package app.posato.buildlogic

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * On 2026-12-07 decisions taken under the maintainer's overnight mandate entered ADRs labelled "`user-confirmed`
 * (..., accepted by the coordinator under the maintainer's overnight mandate; for morning review)". AGENTS.md had no
 * label for that state, and a reviewer blocked a pull request for over an hour and a half over it. Nothing in
 * `quality` noticed the wording.
 */
class MandateProvenanceRulesTest {
    @Test
    fun `given user-confirmed with mandate wording and no confirmation when checking then the line is named`() {
        val text =
            """
            # ADR

            Some context.

            `user-confirmed` (2026-12-07, accepted by the coordinator under the
            maintainer's overnight mandate; for morning review). The amendment adds checkpoints.
            """.trimIndent()

        val problems = mandateProvenanceProblems(text)

        assertEquals(1, problems.size)
        assertTrue(problems.single().contains("line 5"))
        assertTrue(problems.single().contains("user-confirmed"))
    }

    @Test
    fun `given user-confirmed inside a parenthetical with mandate wording when checking then it is named`() {
        val text =
            """
            - **Retention** (`user-confirmed` 2026-12-08, accepted by the coordinator
              under the maintainer's overnight mandate): a device keeps 30 days.
            """.trimIndent()

        assertTrue(mandateProvenanceProblems(text).single().contains("line 1"))
    }

    @Test
    fun `given user-confirmed with mandate wording and a dated maintainer confirmation when checking then it passes`() {
        val text =
            """
            `user-confirmed` (2026-12-07, accepted by the coordinator under the maintainer's
            overnight mandate; confirmed by the maintainer on 2026-12-08). Bounded join phase 2a.

            Accepted: `user-confirmed`: accepted by the maintainer on 2026-09-27 (proposed
            2026-09-26, delegated night mandate).
            """.trimIndent()

        assertEquals(emptyList<String>(), mandateProvenanceProblems(text))
    }

    @Test
    fun `given a confirmation that belongs to another label in the sentence when checking then the mandate label is named`() {
        val text =
            """
            The product decisions are `user-confirmed` (2026-09-26, delegated night mandate);
            the ADR amendments were accepted by the maintainer on 2026-09-27 (`user-confirmed`).
            """.trimIndent()

        assertTrue(mandateProvenanceProblems(text).single().contains("line 1"))
    }

    @Test
    fun `given user-confirmed and mandate wording in different sentences when checking then it passes`() {
        val text =
            """
            The rule is `user-confirmed` (2026-10-02). A separate overnight mandate later ran the release.
            """.trimIndent()

        assertEquals(emptyList<String>(), mandateProvenanceProblems(text))
    }

    @Test
    fun `given a sentence about the rule with mandate wording before a bare label when checking then it passes`() {
        val text =
            """
            Mandate decisions become `user-confirmed` after the morning review.
            """.trimIndent()

        assertEquals(emptyList<String>(), mandateProvenanceProblems(text))
    }

    @Test
    fun `given mandate wording after a bare label in the same clause when checking then it is named`() {
        val text =
            """
            The retention rule is `user-confirmed` under the overnight mandate, for morning review.
            """.trimIndent()

        assertTrue(mandateProvenanceProblems(text).single().contains("line 1"))
    }

    @Test
    fun `given mandate wording after the label's parenthetical in the same sentence when checking then it is named`() {
        val text =
            """
            `user-confirmed` (2026-12-08): accepted by the coordinator under the overnight mandate; for morning review.
            """.trimIndent()

        assertTrue(mandateProvenanceProblems(text).single().contains("line 1"))
    }

    @Test
    fun `given the mandate-accepted name next to user-confirmed when checking then it is not mandate wording`() {
        val text =
            """
            A `mandate-accepted` (2026-12-07) decision later becomes `user-confirmed`.
            """.trimIndent()

        assertEquals(emptyList<String>(), mandateProvenanceProblems(text))
    }

    @Test
    fun `given mandate-accepted without a date when checking then it is named`() {
        val text =
            """
            Intro.

            `mandate-accepted` (accepted by the coordinator under the overnight mandate): the base is pruned.
            """.trimIndent()

        val problems = mandateProvenanceProblems(text)

        assertEquals(1, problems.size)
        assertTrue(problems.single().contains("line 3"))
        assertTrue(problems.single().contains("mandate-accepted"))
    }

    @Test
    fun `given mandate-accepted naming the mandate date when checking then it passes`() {
        val text =
            """
            `mandate-accepted` (overnight mandate of 2026-12-07): the base is pruned.

            - Retention (`mandate-accepted`, mandate 2026-12-07): 30 days.
            """.trimIndent()

        assertEquals(emptyList<String>(), mandateProvenanceProblems(text))
    }
}
