package app.posato.helper.dns

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Failure modes: a subdomain of a listed website stays open; a name that only ends in the same letters
 * (`notyoutube.com`) or carries the website as a label inside it (`youtube.com.evil.net`) is blocked; a listed
 * subdomain blocks its parent; `www.com` blocks every `.com` name; case or the trailing dot of a fully qualified name changes the answer.
 */
class CoverRuleTest {
    @Test
    fun `given a listed host then it covers itself, its www name, and every subdomain`() {
        listOf("youtube.com", "www.youtube.com", "m.youtube.com", "a.b.youtube.com").forEach { name ->
            assertTrue(CoverRule.covers("youtube.com", name), name)
        }
    }

    @Test
    fun `given a listed www host then it covers its base name and the base's subdomains`() {
        listOf("example.org", "www.example.org", "en.example.org").forEach { name ->
            assertTrue(CoverRule.covers("www.example.org", name), name)
        }
    }

    @Test
    fun `given a listed host then names that only share a suffix of letters or contain it as labels stay open`() {
        listOf("notyoutube.com", "youtube.com.evil.net", "youtube.co", "com").forEach { name ->
            assertFalse(CoverRule.covers("youtube.com", name), name)
        }
    }

    @Test
    fun `given a listed subdomain then its parent and siblings stay open`() {
        assertTrue(CoverRule.covers("music.youtube.com", "www.music.youtube.com"))
        listOf("youtube.com", "www.youtube.com", "m.youtube.com").forEach { name ->
            assertFalse(CoverRule.covers("music.youtube.com", name), name)
        }
    }

    @Test
    fun `given a listed www host with only a top-level domain after it then it covers itself, not the top-level domain`() {
        assertTrue(CoverRule.covers("www.com", "www.com"))
        listOf("com", "example.com").forEach { name ->
            assertFalse(CoverRule.covers("www.com", name), name)
        }
    }

    @Test
    fun `given upper case or a trailing dot in the looked-up name then the answer is the same`() {
        assertTrue(CoverRule.covers("youtube.com", "WWW.YouTube.COM."))
        assertFalse(CoverRule.covers("youtube.com", "NotYouTube.com."))
    }
}
