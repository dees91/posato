package app.posato.control.cli

import app.posato.control.core.ControlJson
import app.posato.control.model.SnapshotNode
import app.posato.control.scenario.QueryMatcher
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * `flow set --window` and `--budget` open a rule dialog through the website row's menu button. Every row's button
 * shares the id `targets_website_menu`, and the set's own menu button in the header is labelled the same way, so a set
 * named like one of its websites must not lead the flow to another row. The trees are the Mac, Linux, and Windows
 * snapshots recorded by the DESIGN-007 runs, cut down to the header and the two rows, with the set renamed from
 * `Menu` to `news.example`.
 */
class WebsiteMenuQueryTest {
    @Test
    fun `the menu button of the named website is chosen when the set has the same name`() {
        listOf("macos", "linux", "windows").forEach { platform ->
            val tree = snapshot("website-row-menu-$platform.json")
            val chosen = QueryMatcher.require(tree, FlowControls.websiteMenu("news.example"))
            assertEquals("More actions for news.example", chosen.label, platform)
            assertEquals(FlowControls.WEBSITE_MENU_ID, chosen.id, platform)
        }
    }

    @Test
    fun `a website that is not listed matches no menu button`() {
        listOf("macos", "linux", "windows").forEach { platform ->
            val tree = snapshot("website-row-menu-$platform.json")
            assertEquals(null, QueryMatcher.find(tree, FlowControls.websiteMenu("missing.example")), platform)
        }
    }

    private fun snapshot(name: String): SnapshotNode = ControlJson.lenient.decodeFromString(
        SnapshotNode.serializer(),
        checkNotNull(javaClass.getResource("/snapshots/$name")).readText(),
    )
}
