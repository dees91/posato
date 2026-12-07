package app.posato.feature.sync.bootstrap

import app.posato.feature.sync.domain.SyncWallClock
import app.posato.feature.sync.mailbox.RecordLookupResult
import app.posato.feature.sync.testContext
import app.posato.feature.targets.data.LocalPolicyResult
import app.posato.feature.targets.data.LocalTargetPolicyState
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Checkpoint writing inside the real pass, over the SQL store of migration 21 (ADR 0006 **Writing**, review R5):
 * writing never changes the status the pass published, and the gate keeps a release build from even looking up.
 */
class AppleSyncCheckpointWritingTest {
    @Test
    fun `given writing is due when a pass completes then the checkpoint is saved head last once that day`() = runTest {
        val harness = linkedHarness(allowed = true)
        try {
            knowOldCheckpoint(harness)
            sync(harness)

            assertEquals(SyncStatus.COMPLETED, harness.sync.state.value.status)
            val chunks = harness.mailbox.saved.filter { bundle -> bundle.copyPayload().startsWith(PSC1) }
            assertTrue(chunks.isNotEmpty())
            val row = harness.database.syncCheckpointWritingQueries.selectCheckpointWriting(workspaceBytes()).executeAsOne()
            assertEquals(NOW / DAY, row.attempt_day)
            assertEquals(1, harness.database.syncCheckpointWritingQueries.selectOwnAuthors(workspaceBytes()).executeAsList().size)

            sync(harness)
            assertEquals(chunks.size, harness.mailbox.saved.count { bundle -> bundle.copyPayload().startsWith(PSC1) })
        } finally {
            harness.close()
        }
    }

    @Test
    fun `given the head lookup throws when a pass completes then the pass still reports completed`() = runTest {
        val harness = linkedHarness(allowed = true)
        try {
            knowOldCheckpoint(harness)
            harness.mailbox.firstRecord = { error("lookup failed") }
            sync(harness)

            assertEquals(SyncStatus.COMPLETED, harness.sync.state.value.status)
            assertTrue(harness.mailbox.lookups > 0)
            assertTrue(harness.mailbox.saved.none { bundle -> bundle.copyPayload().startsWith(PSC1) })
        } finally {
            harness.close()
        }
    }

    @Test
    fun `given the gate is closed when a due pass completes then nothing is looked up or written but the author is kept`() = runTest {
        val harness = linkedHarness(allowed = false)
        try {
            knowOldCheckpoint(harness)
            val joinLookups = harness.mailbox.lookups
            sync(harness)

            assertEquals(SyncStatus.COMPLETED, harness.sync.state.value.status)
            assertEquals(joinLookups, harness.mailbox.lookups)
            assertTrue(harness.mailbox.saved.none { bundle -> bundle.copyPayload().startsWith(PSC1) })
            assertEquals(1, harness.database.syncCheckpointWritingQueries.selectOwnAuthors(workspaceBytes()).executeAsList().size)
        } finally {
            harness.close()
        }
    }

    private suspend fun kotlinx.coroutines.test.TestScope.linkedHarness(allowed: Boolean): AppleSyncTestHarness {
        val harness = AppleSyncTestHarness(
            StandardTestDispatcher(testScheduler),
            wallClock = SyncWallClock { NOW },
            checkpointWritingAllowed = allowed,
        )
        harness.establish()
        harness.sync.syncNow()
        advanceUntilIdle()
        return harness
    }

    /** A checkpoint known from more than 7 days ago makes writing due without 100 operations. */
    private suspend fun knowOldCheckpoint(harness: AppleSyncTestHarness) {
        harness.database.syncCheckpointWritingQueries.insertCheckpointWritingRow(workspaceBytes())
        harness.database.syncCheckpointWritingQueries.raiseKnownHorizon(NOW - 8 * DAY, workspaceBytes())
    }

    /** One local edit, so this process has authored, and the pass that publishes it. */
    private suspend fun kotlinx.coroutines.test.TestScope.sync(harness: AppleSyncTestHarness) {
        val current = assertIs<LocalPolicyResult.Success<LocalTargetPolicyState>>(harness.syncPolicy.read()).value
        val next = harness.mailbox.saved.size
        harness.syncPolicy.replace(current.revision, testPolicy("edit-$next.example"))
        advanceUntilIdle()
        harness.sync.syncNow()
        advanceUntilIdle()
    }

    private fun workspaceBytes(): ByteArray = testContext.workspaceId.value.copyBytes()

    private fun ByteArray.startsWith(prefix: ByteArray): Boolean = size >= prefix.size && prefix.indices.all { this[it] == prefix[it] }

    private companion object {
        const val NOW = 1_800_000_000_000L
        const val DAY = 86_400_000L
        val PSC1 = "PSC1".encodeToByteArray()
    }
}
