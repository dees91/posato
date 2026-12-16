package app.posato.control.windows

import app.posato.control.model.Query
import app.posato.control.scenario.QueryMatcher
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Windows reads Posato through the Java Access Bridge, where an icon button has no name and publishes its control
 * id as its description. Read as a label, the id is lost and every flow that presses such a button by id fails.
 */
class JabSnapshotTest {
    @Test
    fun `an icon button whose description has an id's shape is found by that id`() {
        val dump = """{"role": "frame", "name": "Posato", "path": "", "children": [""" +
            """{"role": "push button", "description": "help_daily_limit", "bounds": [1, 1, 10, 10], "path": "0/1"}]}"""

        assertEquals("0/1", QueryMatcher.require(parseJabDump(dump), Query(id = "help_daily_limit")).path)
    }

    @Test
    fun `an icon button labelled in words keeps that label and has no id`() {
        val dump = """{"role": "frame", "name": "Posato", "path": "", "children": [""" +
            """{"role": "push button", "description": "Increase Minutes", "bounds": [1, 1, 10, 10], "path": "0/1"}]}"""

        assertEquals("0/1", QueryMatcher.require(parseJabDump(dump), Query(text = "Increase Minutes")).path)
    }
}
