package app.posato.helper.dns

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Failure modes: a name covered by a blocked entry is forwarded because another covering entry is open in its window
 * (TARGETS-014: blocked while any covering entry is blocked); an open window keeps an upstream's long time to live in
 * caches past its close; a name covered by nothing gets a cap it does not need.
 */
class ResolverRulesTest {
    @Test
    fun `given a name under a blocked entry then it is blocked`() {
        val rules = ResolverRules(held = listOf("youtube.com"), blocked = setOf("youtube.com"))

        assertEquals(Decision.Blocked, rules.decide("m.youtube.com"))
    }

    @Test
    fun `given an open entry and a blocked covering entry then the name is blocked`() {
        val rules = ResolverRules(held = listOf("youtube.com", "music.youtube.com"), blocked = setOf("music.youtube.com"))

        assertEquals(Decision.Blocked, rules.decide("a.music.youtube.com"))
        assertEquals(Decision.Forward(ResolverRules.OPEN_TTL_SECONDS), rules.decide("www.youtube.com"))
    }

    @Test
    fun `given a name that no entry covers then it is forwarded without a cap`() {
        val rules = ResolverRules(held = listOf("youtube.com"), blocked = setOf("youtube.com"))

        assertEquals(Decision.Forward(null), rules.decide("example.org"))
        assertEquals(Decision.Forward(null), ResolverRules.NONE.decide("youtube.com"))
    }
}
