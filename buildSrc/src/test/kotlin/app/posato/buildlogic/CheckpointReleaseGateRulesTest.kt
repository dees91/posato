package app.posato.buildlogic

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Checkpoint writing must start exactly one release after the reader shipped (decision D1): a writer one release early
 * stops every device of the previous release. The gate's constants are easy to edit by accident, so this check keeps
 * them consecutive and, once the reader release is past, requires its tag to skip checkpoint chunks.
 */
class CheckpointReleaseGateRulesTest {
    private fun gate(
        reader: String,
        first: String,
    ): String {
        return """
            internal object CheckpointWritingGate {
                const val READER_RELEASE = "$reader"
                const val FIRST_WRITING_RELEASE = "$first"
            }
            """.trimIndent()
    }

    private val readerFeed = "if (PageCodec.isCheckpointChunk(payload)) continue // isCheckpointChunk"

    @Test
    fun `given consecutive releases before the reader ships when checking then nothing is reported`() {
        assertEquals(emptyList(), checkpointGateProblems(gate("1.8.0", "1.9.0"), "1.7.0") { null })
        assertEquals(emptyList(), checkpointGateProblems(gate("1.8.0", "1.9.0"), "1.8.0") { null })
    }

    @Test
    fun `given a first writing release that is not the next minor release when checking then it is named`() {
        for (first in listOf("1.8.0", "1.8.1", "1.10.0", "2.0.0", "1.9.1")) {
            val problems = checkpointGateProblems(gate("1.8.0", first), "1.7.0") { null }
            assertEquals(1, problems.size, first)
            assertTrue(problems.single().contains("1.9.0"), first)
        }
    }

    @Test
    fun `given a version past the reader release when its tag is missing or does not skip chunks then the release stops`() {
        val missing = checkpointGateProblems(gate("1.8.0", "1.9.0"), "1.9.0") { null }
        assertTrue(missing.single().contains("v1.8.0"))
        val withoutReader = checkpointGateProblems(gate("1.8.0", "1.9.0"), "1.8.1") { "class AppleMailboxExchange" }
        assertTrue(withoutReader.single().contains("isCheckpointChunk"))
        assertEquals(emptyList(), checkpointGateProblems(gate("1.8.0", "1.9.0"), "1.9.0") { tag -> readerFeed.takeIf { tag == "v1.8.0" } })
    }

    @Test
    fun `given constants or an application version that cannot be read when checking then it is named`() {
        assertEquals(1, checkpointGateProblems("object CheckpointWritingGate", "1.7.0") { null }.size)
        assertEquals(1, checkpointGateProblems(gate("1.8", "1.9.0"), "1.7.0") { null }.size)
        assertEquals(1, checkpointGateProblems(gate("1.8.0", "1.9.0"), "1.7") { null }.size)
    }
}
