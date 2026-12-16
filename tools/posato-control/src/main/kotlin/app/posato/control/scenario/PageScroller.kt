package app.posato.control.scenario

import app.posato.control.core.ControlException
import app.posato.control.core.ErrorCode
import app.posato.control.model.Query
import app.posato.control.model.SnapshotNode

/**
 * Scrolls a page the way a person swipes a phone or turns a mouse wheel, until the element is in view: for targets
 * whose accessibility API offers no scroll action the driver can use (Compose on Android, Linux, and Windows). It
 * scrolls forward until the page stops changing, then back, and gives up at the deadline. [scroll] gets the tree it
 * last read, so a wheel can go over the page's scroll area.
 */
class PageScroller(
    private val snapshot: () -> SnapshotNode,
    private val scroll: (root: SnapshotNode, forward: Boolean) -> Unit,
    /** Whether the found element counts as in view; by default its center is on the screen the tree covers. */
    private val inView: (root: SnapshotNode, target: SnapshotNode) -> Boolean = ::centerOnScreen,
    /**
     * Whether an element the page shows only partly once it stops, at its start or its end, counts as reached: true
     * where a tap goes by accessible action, false where it lands at the element's center.
     */
    private val partialAtPageEnd: Boolean = false,
    private val settle: () -> Unit = { Thread.sleep(SETTLE_MILLIS) },
) {
    fun scrollTo(
        query: Query,
        timeoutMs: Long,
    ) {
        val deadline = System.currentTimeMillis() + timeoutMs
        var forward = true
        var previous: SnapshotNode? = null
        var unchanged = 0
        while (System.currentTimeMillis() < deadline) {
            val root = snapshot()
            val target = QueryMatcher.find(root, query)
            if (target != null && inView(root, target)) return
            unchanged = if (root == previous) unchanged + 1 else 0
            if (unchanged >= STABLE_SNAPSHOTS) {
                // The page stops with the element partly shown at the edge it scrolled toward: no wheel brings more of
                // it in. One cut off at the other edge comes back into view when the wheel turns the other way.
                if (partialAtPageEnd && target != null && partlyShownAtLeadingEdge(root, target, forward)) return
                if (!forward) break
                forward = false
                unchanged = 0
            }
            previous = root
            scroll(root, forward)
            settle()
        }
        throw ControlException(ErrorCode.ELEMENT_NOT_FOUND, "No element matching ${query.describe()} came into view by scrolling.")
    }

    companion object {
        private const val STABLE_SNAPSHOTS = 2
        private const val SETTLE_MILLIS = 400L

        /** Room above and below a scrolled-to element for the window's edge and a guide marker's ring. */
        const val MARKER_ROOM = 48.0

        /** The element has height and its center lies within the root's frame. */
        fun centerOnScreen(
            root: SnapshotNode,
            target: SnapshotNode,
        ): Boolean {
            val centerY = target.frame.y + target.frame.h / 2
            return target.frame.h > 0 && centerY >= root.frame.y && centerY <= root.frame.y + root.frame.h
        }

        private fun overlaps(
            root: SnapshotNode,
            target: SnapshotNode,
        ): Boolean = target.frame.h > 0 && target.frame.y < root.frame.y + root.frame.h && target.frame.y + target.frame.h > root.frame.y

        /**
         * The element is partly on screen and reaches into the [MARKER_ROOM] at the edge the page last scrolled toward:
         * the foot when [forward], else the top.
         */
        private fun partlyShownAtLeadingEdge(
            root: SnapshotNode,
            target: SnapshotNode,
            forward: Boolean,
        ): Boolean {
            if (!overlaps(root, target)) return false
            return if (forward) {
                target.frame.y + target.frame.h > root.frame.y + root.frame.h - MARKER_ROOM
            } else {
                target.frame.y < root.frame.y + MARKER_ROOM
            }
        }

        /**
         * The element lies wholly within the root's frame, at least [inset] from its top and foot, so a screenshot shows
         * all of it and room for a marker drawn around it; an element taller than that counts once its center is on
         * screen.
         */
        fun wholeOnScreen(
            root: SnapshotNode,
            target: SnapshotNode,
            inset: Double = MARKER_ROOM,
        ): Boolean {
            val top = root.frame.y + inset
            val foot = root.frame.y + root.frame.h - inset
            if (target.frame.h > foot - top) return centerOnScreen(root, target)
            return target.frame.h > 0 && target.frame.y >= top && target.frame.y + target.frame.h <= foot
        }

        /**
         * The scroll area a wheel should turn for [query]: the largest element with one of [scrollRoles] in the query's
         * `within` scope (the scope itself included), else the largest in the whole tree; null when there is none.
         */
        fun scrollArea(
            root: SnapshotNode,
            query: Query,
            scrollRoles: Set<String>,
        ): SnapshotNode? {
            fun largest(scope: SnapshotNode) = scope.flatten()
                .filter { it.platformRole in scrollRoles && it.frame.w > 0 && it.frame.h > 0 }
                .maxByOrNull { it.frame.w * it.frame.h }
            val scoped = query.within?.let { QueryMatcher.scope(root, it) }?.let(::largest)
            return scoped ?: largest(root)
        }

        /**
         * Where a wheel should turn for [query]: the center of its [scrollArea], or of the window when the tree names
         * none (the parsers keep only named panes), kept [edge] inside the window; a window without usable bounds fails.
         */
        fun wheelPoint(
            root: SnapshotNode,
            query: Query,
            scrollRoles: Set<String>,
            edge: Double,
        ): Pair<Int, Int> {
            val window = root.frame
            val area = scrollArea(root, query, scrollRoles)?.frame ?: window
            if (window.w <= 2 * edge || window.h <= 2 * edge) {
                throw ControlException(ErrorCode.COMMAND_FAILED, "The window reports no usable bounds to scroll in.")
            }
            val x = (area.x + area.w / 2).coerceIn(window.x + edge, window.x + window.w - edge)
            val y = (area.y + area.h / 2).coerceIn(window.y + edge, window.y + window.h - edge)
            return x.toInt() to y.toInt()
        }
    }
}
