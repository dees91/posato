package app.posato.feature.sync.bootstrap

import app.posato.core.database.PosatoDatabase
import app.posato.feature.schedules.data.scheduleTestClock
import app.posato.feature.sync.domain.KeyEpochId
import app.posato.feature.sync.domain.SyncContext
import app.posato.feature.sync.domain.TransportEpochId
import app.posato.feature.sync.domain.WorkspaceId
import app.posato.feature.sync.mailbox.RemovalOperation
import app.posato.feature.sync.testIdentifier
import app.posato.feature.targets.data.createLocalPolicyTestDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertNull

/**
 * The checkpoint lets a relaunch continue a long zone history instead of starting at its first page, and a
 * checkpoint of another account or workspace must never be resumed. E2E shows the first only as a timing difference
 * and cannot switch the test iPhone's Apple Account, so both are pinned here against the real schema.
 */
class SqlRemovalResumeStoreTest {
    @Test
    fun `given a saved checkpoint when the database is opened again then it is read back for the same binding`() = runTest {
        val testDatabase = createLocalPolicyTestDatabase("removal-resume-reopen.db")
        try {
            val checkpoint = ByteArray(MAXIMUM_DELETE_CHECKPOINT_BYTES) { (it % 251).toByte() }
            val first = testDatabase.openDriver()
            try {
                SqlRemovalResumeStore(PosatoDatabase(first), Dispatchers.Default)
                    .save(RemovalOperation.DELETE_WORKSPACE_RECORDS, bindingA, checkpoint)
            } finally {
                first.close()
            }

            val second = testDatabase.openDriver()
            try {
                val store = SqlRemovalResumeStore(PosatoDatabase(second), Dispatchers.Default)

                assertContentEquals(checkpoint, store.read(RemovalOperation.DELETE_WORKSPACE_RECORDS, bindingA))
                assertNull(store.read(RemovalOperation.SWEEP_BUNDLES, bindingA))
            } finally {
                second.close()
            }
        } finally {
            testDatabase.delete()
        }
    }

    @Test
    fun `given a checkpoint of another binding when read then it is dropped and nothing resumes`() = runTest {
        val testDatabase = createLocalPolicyTestDatabase("removal-resume-binding.db")
        val driver = testDatabase.openDriver()
        try {
            val store = SqlRemovalResumeStore(PosatoDatabase(driver), Dispatchers.Default)
            store.save(RemovalOperation.SWEEP_BUNDLES, bindingA, byteArrayOf(1, 2, 3))

            assertNull(store.read(RemovalOperation.SWEEP_BUNDLES, bindingB))
            assertNull(store.read(RemovalOperation.SWEEP_BUNDLES, bindingA))
        } finally {
            driver.close()
            testDatabase.delete()
        }
    }

    @Test
    fun `given a sweep checkpoint longer than a server token when read then it is dropped`() = runTest {
        val testDatabase = createLocalPolicyTestDatabase("removal-resume-length.db")
        val driver = testDatabase.openDriver()
        try {
            val store = SqlRemovalResumeStore(PosatoDatabase(driver), Dispatchers.Default)
            store.save(RemovalOperation.SWEEP_BUNDLES, bindingA, ByteArray(MAXIMUM_DELETE_CHECKPOINT_BYTES) { 1 })

            assertNull(store.read(RemovalOperation.SWEEP_BUNDLES, bindingA))
        } finally {
            driver.close()
            testDatabase.delete()
        }
    }

    @Test
    fun `given saved checkpoints when a workspace is committed or cleared then none is left`() = runTest {
        val testDatabase = createLocalPolicyTestDatabase("removal-resume-workspace.db")
        val driver = testDatabase.openDriver()
        try {
            val database = PosatoDatabase(driver)
            val bootstrap = SqlBootstrapStore(database, Dispatchers.Default, scheduleTestClock)
            val resume = SqlRemovalResumeStore(database, Dispatchers.Default)
            val workspace = EstablishedWorkspace(
                SyncContext(
                    WorkspaceId(testIdentifier(1)),
                    TransportEpochId(testIdentifier(2)),
                    KeyEpochId(testIdentifier(3)),
                ),
                bindingA,
            )

            resume.save(RemovalOperation.SWEEP_BUNDLES, bindingA, byteArrayOf(1))
            bootstrap.commitEstablished(workspace)
            assertNull(resume.read(RemovalOperation.SWEEP_BUNDLES, bindingA))

            resume.save(RemovalOperation.DELETE_WORKSPACE_RECORDS, bindingA, byteArrayOf(0, 2))
            bootstrap.clearEstablished(workspace)
            assertNull(resume.read(RemovalOperation.DELETE_WORKSPACE_RECORDS, bindingA))
        } finally {
            driver.close()
            testDatabase.delete()
        }
    }

    private companion object {
        /** A delete checkpoint is a phase byte and a server token of up to 16,384 bytes. */
        const val MAXIMUM_DELETE_CHECKPOINT_BYTES: Int = 16_385
    }
}
