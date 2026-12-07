package app.posato.feature.sync.bootstrap

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * A device of the reader release must never write, and the first writing release must write without anyone
 * remembering to switch it on (decision D1). A wrong comparison (text order, a lost patch, a suffix) shows only on
 * a released build, too late for E2E, so the boundary is checked here.
 */
class CheckpointWritingGateTest {
    @Test
    fun `given application versions when the gate is asked then only the first writing release and later write`() {
        val expected = mapOf(
            "1.7.0" to false,
            "1.8.0" to false,
            "1.8.99" to false,
            "1.9.0" to true,
            "1.9.1" to true,
            "1.10.0" to true,
            "2.0.0" to true,
            "1.9" to false,
            "1.9.0-beta" to false,
            "01.9.0" to false,
            "" to false,
            null to false,
        )

        val actual = expected.keys.associateWith { version -> CheckpointWritingGate.allows(version, verificationWriting = false) }

        assertEquals(expected, actual)
    }

    @Test
    fun `given a verification build switched on when the gate is asked then it writes below the first writing release`() {
        assertEquals(
            listOf(true, true),
            listOf("1.7.0", null).map { version -> CheckpointWritingGate.allows(version, verificationWriting = true) },
        )
    }
}
