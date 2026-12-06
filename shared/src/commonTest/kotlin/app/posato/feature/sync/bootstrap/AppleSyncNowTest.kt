package app.posato.feature.sync.bootstrap

import app.posato.feature.sync.mailbox.ChangeFetchResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * A press of **Sync now** waits for the exchange it asked for, so the section shows it running until it ends and then
 * its outcome; a fast exchange is otherwise over before the next frame. A failed pass keeps its cause class.
 */
class AppleSyncNowTest {
    @Test
    fun `given a slow exchange when Sync now is pressed then the press ends only with the exchange`() = runTest {
        val harness = AppleSyncTestHarness(StandardTestDispatcher(testScheduler), name = "sync-now-waits.db")
        try {
            harness.establish()
            val gate = CompletableDeferred<Unit>()
            harness.mailbox.beforeFetch = { gate.await() }
            val press = async { harness.sync.syncNowAndWait() }
            runCurrent()

            assertFalse(press.isCompleted)
            assertEquals(SyncStatus.SYNCING, harness.sync.state.value.status)

            gate.complete(Unit)
            assertEquals(SyncStatus.COMPLETED, press.await())
        } finally {
            harness.close()
        }
    }

    @Test
    fun `given an unreachable mailbox when Sync now fails then the failure names the connection`() = runTest {
        val harness = AppleSyncTestHarness(StandardTestDispatcher(testScheduler), name = "sync-now-connection.db")
        try {
            harness.establish()
            harness.mailbox.pages.addLast(ChangeFetchResult.Retryable)

            assertEquals(SyncStatus.RETRYABLE, harness.sync.syncNowAndWait())
            assertEquals(SyncFailureCause.CONNECTION, harness.sync.state.value.failure)
        } finally {
            harness.close()
        }
    }

    @Test
    fun `given a changed account when Sync now fails then the failure names the account`() = runTest {
        val harness = AppleSyncTestHarness(StandardTestDispatcher(testScheduler), name = "sync-now-account.db")
        try {
            harness.establish()
            harness.mailbox.pages.addLast(ChangeFetchResult.AccountChanged)

            assertEquals(SyncStatus.RETRYABLE, harness.sync.syncNowAndWait())
            assertEquals(SyncFailureCause.ACCOUNT, harness.sync.state.value.failure)
        } finally {
            harness.close()
        }
    }

    @Test
    fun `given a failed pass when the next one completes then no failure cause is left`() = runTest {
        val harness = AppleSyncTestHarness(StandardTestDispatcher(testScheduler), name = "sync-now-cleared.db")
        try {
            harness.establish()
            harness.mailbox.pages.addLast(ChangeFetchResult.Retryable)
            harness.sync.syncNowAndWait()

            assertEquals(SyncStatus.COMPLETED, harness.sync.syncNowAndWait())
            assertTrue(harness.sync.state.value.failure == null)
        } finally {
            harness.close()
        }
    }
}
