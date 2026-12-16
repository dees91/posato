package app.posato.control.scenario

import app.posato.control.core.ControlException
import app.posato.control.core.ErrorCode
import app.posato.control.model.Frame
import app.posato.control.model.Query
import app.posato.control.model.SnapshotNode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/**
 * The stop rules of the wheel scroller, which a capture reaches only on a page of a given length in a given language:
 * an element the page can show only partly, at its top or at its foot, ends the scroll on Linux and Windows, where a
 * tap goes by accessible action, but not on Android, where a tap at a clipped element's center can miss it.
 */
class PageScrollerTest {
    /** A page whose rows move up by [STEP] for each forward wheel, until the last row reaches the window's foot. */
    private class Page(
        private val rows: Map<String, Frame>,
        private val maxOffset: Double,
    ) {
        var offset = 0.0

        fun snapshot(): SnapshotNode = SnapshotNode(
            role = "window",
            frame = Frame(0.0, 0.0, WIDTH, HEIGHT),
            children = rows.map { (id, frame) -> SnapshotNode(role = "button", id = id, frame = frame.copy(y = frame.y - offset)) },
        )

        fun scroll(forward: Boolean) {
            offset = (offset + if (forward) STEP else -STEP).coerceIn(0.0, maxOffset)
        }
    }

    private fun scroller(
        page: Page,
        partialAtPageEnd: Boolean,
        inView: (SnapshotNode, SnapshotNode) -> Boolean,
    ) = PageScroller(
        snapshot = page::snapshot,
        scroll = { _, forward -> page.scroll(forward) },
        inView = inView,
        partialAtPageEnd = partialAtPageEnd,
        settle = {},
    )

    @Test
    fun `an element in the top margin of a page scrolled back to its start is reached`() {
        val page = Page(mapOf("heading" to Frame(0.0, 10.0, 200.0, 30.0)), maxOffset = 400.0)

        scroller(page, partialAtPageEnd = true) { root, target -> PageScroller.wholeOnScreen(root, target) }
            .scrollTo(Query(id = "heading"), TIMEOUT)

        assertEquals(0.0, page.offset)
    }

    @Test
    fun `an element pushed off the top of a short page is scrolled back into view`() {
        val page = Page(mapOf("heading" to Frame(0.0, 10.0, 200.0, 30.0)), maxOffset = 35.0)

        scroller(page, partialAtPageEnd = true) { root, target -> PageScroller.wholeOnScreen(root, target) }
            .scrollTo(Query(id = "heading"), TIMEOUT)

        assertEquals(0.0, page.offset)
    }

    @Test
    fun `an element cut off at the end of the page is reached where taps go by accessible action`() {
        val page = Page(mapOf("last" to Frame(0.0, 1180.0, 200.0, 44.0)), maxOffset = 400.0)

        scroller(page, partialAtPageEnd = true) { root, target -> PageScroller.wholeOnScreen(root, target) }
            .scrollTo(Query(id = "last"), TIMEOUT)

        assertEquals(400.0, page.offset)
    }

    @Test
    fun `an element whose center stays off the page is not reached on Android`() {
        val page = Page(mapOf("last" to Frame(0.0, 1190.0, 200.0, 44.0)), maxOffset = 400.0)

        val failure = assertFailsWith<ControlException> {
            scroller(page, partialAtPageEnd = false, PageScroller::centerOnScreen).scrollTo(Query(id = "last"), TIMEOUT)
        }

        assertEquals(ErrorCode.ELEMENT_NOT_FOUND, failure.code)
    }

    private companion object {
        const val WIDTH = 400.0
        const val HEIGHT = 800.0
        const val STEP = 100.0
        const val TIMEOUT = 5_000L
    }
}
