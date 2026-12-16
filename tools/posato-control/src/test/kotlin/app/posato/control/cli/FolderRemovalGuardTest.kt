package app.posato.control.cli

import app.posato.control.backend.Backend
import app.posato.control.core.ControlException
import app.posato.control.core.ControlJson
import app.posato.control.core.ErrorCode
import app.posato.control.core.Target
import app.posato.control.model.Actions
import app.posato.control.model.Query
import app.posato.control.model.RunResult
import app.posato.control.model.Scenario
import app.posato.control.model.SnapshotNode
import java.lang.reflect.Proxy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/**
 * The section can list Remove workspace only after the removal started waiting for it, which an E2E run cannot time.
 * The workspace's mode must be known before the first press all the same.
 */
class FolderRemovalGuardTest {
    private val tapped = mutableListOf<Query?>()

    @Test
    fun `an iCloud workspace whose button appears late is refused before any press`() {
        val linked = snapshot("sync-row-icloud-mac.json")
        val loading = linked.copy(children = linked.children.filterNot { it.id == "sync_remove_workspace" })
        assertEquals(ErrorCode.REFUSED_WITHOUT_CONFIRMATION, refusal(loading, linked))
    }

    @Test
    fun `a button that appears late without a readable row is refused before any press`() {
        val unreadable = snapshot("sync-row-alert-iphone.json")
        assertEquals(ErrorCode.ELEMENT_NOT_FOUND, refusal(unreadable.copy(children = emptyList()), unreadable))
    }

    private fun refusal(
        first: SnapshotNode,
        later: SnapshotNode,
    ): ErrorCode {
        val backend = backend(first, later)
        val deadline = System.currentTimeMillis() + DEADLINE_MILLIS
        val outcome = runCatching { FlowFolderCommand().remove(backend, deadline) }
        assertEquals(emptyList(), tapped)
        return assertFailsWith<ControlException> { outcome.getOrThrow() }.code
    }

    /** A desktop whose first read of the page is [first] and every later one [later]; it records each tap. */
    private fun backend(
        first: SnapshotNode,
        later: SnapshotNode,
    ): Backend {
        var reads = 0
        val types = arrayOf<Class<*>>(Backend::class.java)
        return Proxy.newProxyInstance(Backend::class.java.classLoader, types) { _, method, arguments ->
            when (method.name) {
                "getTarget" -> {
                    Target.DESKTOP
                }

                "snapshot" -> {
                    if (reads++ == 0) first else later
                }

                "runScenario" -> {
                    tapped += (arguments[0] as Scenario).steps.filter { it.action == Actions.TAP }.map { it.query }
                    RunResult(ok = true)
                }

                else -> {
                    error("Unexpected call: ${method.name}")
                }
            }
        } as Backend
    }

    private fun snapshot(name: String): SnapshotNode = ControlJson.lenient.decodeFromString(
        SnapshotNode.serializer(),
        checkNotNull(javaClass.getResource("/snapshots/$name")).readText(),
    )

    private companion object {
        /** Past the wait between two reads of the page, so the second one happens. */
        const val DEADLINE_MILLIS = 10_000L
    }
}
