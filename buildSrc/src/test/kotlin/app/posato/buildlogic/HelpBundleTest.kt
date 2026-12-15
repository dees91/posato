package app.posato.buildlogic

import org.gradle.api.GradleException
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/**
 * The application bundles `docs/help/` as the build finds it, while `HELP-004` translates it file by file. A device
 * cannot show these failures on purpose, because it only ever sees the content that exists: a translation that lacks
 * an entry would drop that question from its FAQ, and a platform note left in the shared answer would tell an iPhone
 * user about the Mac's menu bar.
 */
class HelpBundleTest {
    private val root: File = Files.createTempDirectory("help").toFile()

    @AfterTest
    fun cleanUp() {
        root.deleteRecursively()
    }

    @Test
    fun `given a translation without an entry when bundling then the English entry stands in and links keep the language`() {
        english()
        write("pl/topics.yaml", "- id: pauses\n  name: Pauzy\n  description: Opis.\n")
        write("pl/faq/other.md", "---\nquestion: Inne?\n---\n\nTak.\n")

        val polish = helpBundle(root, "pl", "1.9.0")

        assertEquals("pl", polish.urlLanguage)
        assertEquals(listOf("Can I end a pause early?", "Inne?"), polish.faq.map { it.question })
        assertEquals("Pauzy", polish.topics.single().name)
    }

    @Test
    fun `given a language without a help directory when bundling then everything is English and links go to English help`() {
        english()

        val german = helpBundle(root, "de", "1.9.0")

        assertEquals("en", german.urlLanguage)
        assertEquals("Pauses", german.topics.single().name)
    }

    @Test
    fun `given platform notes when bundling then each note leaves the shared answer and is kept under its platform`() {
        english()

        val entry = helpBundle(root, "en", "1.9.0").faq.first()

        assertEquals(1, entry.paragraphs.size)
        assertEquals(setOf("mac", "windows"), entry.notes.keys)
        val mac = entry.notes.getValue("mac").single().joinToString("") { it.text }
        assertEquals("With the window closed, the menu bar has End session early too.", mac)
    }

    @Test
    fun `given bold code and links when bundling then each becomes its own span`() {
        english()

        val spans = helpBundle(root, "en", "1.9.0").faq.first().paragraphs.single()

        assertEquals(
            listOf(
                HelpSpan("Yes. Press ", HelpSpan.PLAIN, null),
                HelpSpan("End session early", HelpSpan.BOLD, null),
                HelpSpan(" in ", HelpSpan.PLAIN, null),
                HelpSpan("Session", HelpSpan.CODE, null),
                HelpSpan(", or read ", HelpSpan.PLAIN, null),
                HelpSpan("the guide", HelpSpan.PLAIN, "guide:start-a-pause"),
                HelpSpan(".", HelpSpan.PLAIN, null),
            ),
            spans,
        )
    }

    @Test
    fun `given a translated What's new when bundling then features keep the English targets and platforms`() {
        english()
        write("pl/topics.yaml", "- id: pauses\n  name: Pauzy\n  description: Opis.\n")
        write("pl/whats-new/1.9.md", "---\nfeatures:\n  - id: daily-limit\n    title: Limity\n    text: Tekst.\n---\n")

        val feature = helpBundle(root, "pl", "1.9.0").whatsNew.single().features.single()

        assertEquals("Limity", feature.title)
        assertEquals(listOf("iphone", "mac"), feature.platforms)
        assertEquals("daily-limit", feature.guide)
        assertNull(feature.screen)
    }

    @Test
    fun `given an unquoted release number when bundling then the build stops instead of reading 1_10 as 1_1`() {
        english()
        write("en/whats-new/1.10.md", "---\nversion: 1.10\nfeatures: []\n---\n")

        assertFailsWith<GradleException> { helpBundle(root, "en", "1.10.0") }
    }

    @Test
    fun `given a question under a topic help yaml does not list when bundling then the build stops instead of hiding it`() {
        english()
        write("en/faq/lost.md", "---\nquestion: Lost?\ntopic: sync\norder: 1\n---\n\nYes.\n")

        assertFailsWith<GradleException> { helpBundle(root, "en", "1.9.0") }
    }

    @Test
    fun `given a feature that leads to an unknown screen when bundling then the build stops instead of a button that only closes`() {
        english()
        write(
            "en/whats-new/1.9.md",
            "---\nversion: \"1.9\"\nfeatures:\n  - id: x\n    title: X\n    text: T.\n    platforms: [mac]\n" +
                "    target: { screen: settings }\n---\n",
        )

        assertFailsWith<GradleException> { helpBundle(root, "en", "1.9.0") }
    }

    @Test
    fun `given a feature that leads to a guide that does not exist when bundling then the build stops instead of dropping its button`() {
        english()
        write(
            "en/whats-new/1.9.md",
            "---\nversion: \"1.9\"\nfeatures:\n  - id: x\n    title: X\n    text: T.\n    platforms: [mac]\n" +
                "    target: { guide: missing }\n---\n",
        )

        assertFailsWith<GradleException> { helpBundle(root, "en", "1.9.0") }
    }

    private fun english() {
        write("help.yaml", "topics: [pauses]\nplatforms: [iphone, mac, android, linux, windows]\npopular: []\n")
        write("en/topics.yaml", "- id: pauses\n  name: Pauses\n  description: Pausing.\n")
        write(
            "en/faq/end-early.md",
            """
            ---
            question: Can I end a pause early?
            topic: pauses
            order: 1
            guide: start-a-pause
            ---

            Yes. Press **End session early** in `Session`,
            or read [the guide](guide:start-a-pause).

            > [!only mac]
            > With the window closed, the menu bar has
            > End session early too.

            > [!only windows]
            > The notification area has it too.
            """.trimIndent() + "\n",
        )
        write("en/faq/other.md", "---\nquestion: Other?\ntopic: pauses\norder: 2\n---\n\nYes.\n")
        write(
            "en/guides/daily-limit/index.md",
            "---\ntitle: Give a website a daily limit\nsummary: S.\ntopic: pauses\norder: 1\nrelated: [x]\n---\n\nBody.\n",
        )
        write("en/guides/daily-limit/mac.md", "---\nscreens: []\n---\n\n1. Step.\n")
        write(
            "en/whats-new/1.9.md",
            "---\nversion: \"1.9\"\nfeatures:\n  - id: daily-limit\n    title: Daily limits\n    text: Text.\n" +
                "    platforms: [iphone, mac]\n    target: { guide: daily-limit }\n---\n",
        )
    }

    private fun write(
        path: String,
        text: String,
    ) {
        val file = File(root, path)
        file.parentFile.mkdirs()
        file.writeText(text)
    }
}
