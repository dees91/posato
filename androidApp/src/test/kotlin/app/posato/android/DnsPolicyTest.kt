package app.posato.android

import app.posato.feature.enforcement.DomainWindowPlan
import app.posato.feature.enforcement.WindowPlanLine
import app.posato.feature.enforcement.WindowSegment
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The VPN decides each name at query time from the saved plans (TARGETS-013, ADR 0010 amendment): the ruled website
 * opens at its boundary and never a millisecond before, a part end needs no new apply, an unruled website and a
 * malformed plan stay blocked, and an open answer may be cached no longer than the window's rest, at least 30 s.
 */
class DnsPolicyTest {
    private val utc = ZoneId.of("UTC")
    private val pause = AppliedPause(
        "session-1",
        AT_1100,
        setOf("example.com", "example.org"),
        emptySet(),
        listOf(DomainWindowPlan("example.com", listOf(WindowSegment(AT_1010, 0, 0), WindowSegment(AT_1100, 30, 5)))),
    )

    private fun answer(
        name: String,
        at: Long,
        applied: AppliedPause? = pause,
    ) = DnsPolicy.answer(name, applied, at, utc)

    @Test
    fun `given a plan cut at a part end when queried around the opening then the ruled name opens at b and not before`() {
        assertEquals(DnsAnswer.Blocked, answer("example.com", AT_1010))
        assertEquals(DnsAnswer.Blocked, answer("example.com", AT_1030 - SECOND))
        assertEquals(DnsAnswer.Blocked, answer("www.example.com", AT_1030 - 1))
        assertEquals(DnsAnswer.Forward(300), answer("example.com", AT_1030))
        assertEquals(DnsAnswer.Forward(300), answer("www.example.com", AT_1030))
        assertEquals(DnsAnswer.Blocked, answer("example.com", AT_1030 + 5 * MINUTE))
    }

    @Test
    fun `given an open window when it nears its close then the time to live shrinks to the rest but not below 30 s`() {
        assertEquals(DnsAnswer.Forward(60), answer("example.com", AT_1030 + 4 * MINUTE))
        assertEquals(DnsAnswer.Forward(30), answer("example.com", AT_1030 + 5 * MINUTE - 10 * SECOND))
    }

    @Test
    fun `given the unruled website of the same pause when queried inside the window then it stays blocked`() {
        assertEquals(DnsAnswer.Blocked, answer("example.org", AT_1030 + MINUTE))
        assertEquals(DnsAnswer.Blocked, answer("www.example.org", AT_1030 + MINUTE))
        assertEquals(DnsAnswer.Forward(null), answer("other.example", AT_1030 + MINUTE))
    }

    @Test
    fun `given a malformed plan when queried inside its window then the website stays blocked`() {
        val late = pause.copy(windows = listOf(DomainWindowPlan("example.com", listOf(WindowSegment(AT_1100 + 1, 30, 5)))))
        val code = pause.copy(windows = listOf(DomainWindowPlan("example.com", listOf(WindowSegment(AT_1100, 45, 5)))))

        assertEquals(DnsAnswer.Blocked, answer("example.com", AT_1030 + MINUTE, late))
        assertEquals(DnsAnswer.Blocked, answer("example.com", AT_1030 + MINUTE, code))
    }

    // TARGETS-014 (ADR 0005 amendment): a listed host and its www name are one website, which covers every name below it.
    @Test
    fun `given a listed website when a subdomain is queried then it is blocked but a suffix sibling is not`() {
        assertEquals(DnsAnswer.Blocked, answer("mail.example.org", AT_1030 + MINUTE))
        assertEquals(DnsAnswer.Blocked, answer("a.b.example.org", AT_1030 + MINUTE))
        assertEquals(DnsAnswer.Forward(null), answer("badexample.org", AT_1030 + MINUTE))
        assertEquals(DnsAnswer.Forward(null), answer("example.org.evil.net", AT_1030 + MINUTE))
    }

    @Test
    fun `given a listed www name when the bare name or a subdomain is queried then it is blocked`() {
        val www = pause.copy(domains = setOf("www.example.net"), windows = emptyList())

        assertEquals(DnsAnswer.Blocked, answer("example.net", AT_1030, www))
        assertEquals(DnsAnswer.Blocked, answer("news.example.net", AT_1030, www))
        assertEquals(DnsAnswer.Forward(null), answer("net", AT_1030, www))
    }

    @Test
    fun `given a listed subdomain when its parent or a sibling is queried then they stay open`() {
        val music = pause.copy(domains = setOf("music.example.net"), windows = emptyList())

        assertEquals(DnsAnswer.Blocked, answer("www.music.example.net", AT_1030, music))
        assertEquals(DnsAnswer.Blocked, answer("eu.music.example.net", AT_1030, music))
        assertEquals(DnsAnswer.Forward(null), answer("example.net", AT_1030, music))
        assertEquals(DnsAnswer.Forward(null), answer("www.example.net", AT_1030, music))
        assertEquals(DnsAnswer.Forward(null), answer("video.example.net", AT_1030, music))
    }

    @Test
    fun `given a subdomain under a ruled and an unruled entry when the window opens then only the ruled names open`() {
        val nested = pause.copy(domains = pause.domains + "news.example.com")

        assertEquals(DnsAnswer.Forward(300), answer("mail.example.com", AT_1030, nested))
        assertEquals(DnsAnswer.Forward(300), answer("example.com", AT_1030, nested))
        assertEquals(DnsAnswer.Blocked, answer("news.example.com", AT_1030, nested))
        assertEquals(DnsAnswer.Blocked, answer("a.news.example.com", AT_1030, nested))
    }

    // TARGETS-015 (ADR 0010 amendment): a budget window is an open segment, the pair 1/1, read back from the saved pause.
    @Test
    fun `given a saved open segment when queried inside it then it opens with the rest as time to live and closes at its end`() {
        val line = "example.com=$AT_1010:0:0;${AT_1010 + 5 * MINUTE}:1:1;$AT_1100:0:0"
        val budget = pause.copy(windows = WindowPlanLine.decode(line).orEmpty())

        assertEquals(DnsAnswer.Blocked, answer("example.com", AT_1010 - SECOND, budget))
        assertEquals(DnsAnswer.Forward(300), answer("example.com", AT_1010, budget))
        assertEquals(DnsAnswer.Forward(30), answer("www.example.com", AT_1010 + 5 * MINUTE - 10 * SECOND, budget))
        assertEquals(DnsAnswer.Blocked, answer("example.com", AT_1010 + 5 * MINUTE, budget))
        assertEquals(DnsAnswer.Blocked, answer("example.org", AT_1010 + MINUTE, budget))
    }

    private companion object {
        const val SECOND = 1_000L
        const val MINUTE = 60_000L
        const val AT_1000 = 1_793_613_600_000L
        const val AT_1010 = AT_1000 + 10 * MINUTE
        const val AT_1030 = AT_1000 + 30 * MINUTE
        const val AT_1100 = AT_1000 + 60 * MINUTE
    }
}
