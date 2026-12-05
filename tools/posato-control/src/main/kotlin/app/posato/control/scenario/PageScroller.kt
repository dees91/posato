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

        /** The element has height and its center lies within the root's frame. */
        fun centerOnScreen(
            root: SnapshotNode,
            target: SnapshotNode,
        ): Boolean {
            val centerY = target.frame.y + target.frame.h / 2
            return target.frame.h > 0 && centerY >= root.frame.y && centerY <= root.frame.y + root.frame.h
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
    }
}
