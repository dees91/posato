package app.posato.feature.sync.mailbox

import app.posato.feature.sync.bootstrap.bindingA
import app.posato.feature.sync.bootstrap.bindingB
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TestTimeSource

/**
 * The one loop both Apple adapters use for a removal or a link's leftover sweep. A relaunch resume shows in E2E only
 * as a shorter press, and the keep and clear rules need outcomes (a lost companion, an account change, a malformed
 * token, a cancellation) that the real zone cannot be made to produce on demand.
 */
class ResumableRemovalTest {
    private val operation = RemovalOperation.SWEEP_BUNDLES

    @Test
    fun `given a press stopped after progress when a new loop runs over the same store then it resumes there`() = runTest {
        val store = MemoryRemovalResumeStore()
        ResumableRemoval(store).run(operation, bindingA, budget(), EXHAUSTED, MALFORMED) { checkpoint ->
            if (checkpoint == null) RemovalPass.Advanced(byteArrayOf(1)) else RemovalPass.Ended(RETRYABLE, keepCheckpoint = true)
        }

        val seen = mutableListOf<ByteArray?>()
        val result = ResumableRemoval(store).run(operation, bindingA, budget(), EXHAUSTED, MALFORMED) { checkpoint ->
            seen.add(checkpoint?.copyOf())
            RemovalPass.Ended(DONE, keepCheckpoint = false)
        }

        assertEquals(DONE, result)
        assertContentEquals(byteArrayOf(1), seen.single())
        assertNull(store.read(operation, bindingA))
    }

    @Test
    fun `given a saved checkpoint of another binding when a press runs then it starts from the beginning`() = runTest {
        val store = MemoryRemovalResumeStore()
        store.save(operation, bindingA, byteArrayOf(1))
        val seen = mutableListOf<ByteArray?>()

        ResumableRemoval(store).run(operation, bindingB, budget(), EXHAUSTED, MALFORMED) { checkpoint ->
            seen.add(checkpoint)
            RemovalPass.Ended(DONE, keepCheckpoint = false)
        }

        assertNull(seen.single())
    }

    @Test
    fun `given an end that does not keep the checkpoint when it ends then the next press starts over`() = runTest {
        for (result in listOf(DONE, UNKNOWN, ACCOUNT_CHANGED)) {
            val store = MemoryRemovalResumeStore()
            store.save(operation, bindingA, byteArrayOf(1))

            ResumableRemoval(store).run(operation, bindingA, budget(), EXHAUSTED, MALFORMED) {
                RemovalPass.Ended(result, keepCheckpoint = false)
            }

            assertNull(store.read(operation, bindingA), result)
        }
    }

    @Test
    fun `given a retryable end without a token when it ends then the checkpoint stays`() = runTest {
        val store = MemoryRemovalResumeStore()
        store.save(operation, bindingA, byteArrayOf(1))

        val result = ResumableRemoval(store).run(operation, bindingA, budget(), EXHAUSTED, MALFORMED) {
            RemovalPass.Ended(RETRYABLE, keepCheckpoint = true)
        }

        assertEquals(RETRYABLE, result)
        assertContentEquals(byteArrayOf(1), store.read(operation, bindingA))
    }

    @Test
    fun `given a cancellation mid press when it propagates then the checkpoint stays`() = runTest {
        val store = MemoryRemovalResumeStore()
        store.save(operation, bindingA, byteArrayOf(1))

        assertFailsWith<CancellationException> {
            ResumableRemoval(store).run(operation, bindingA, budget(), EXHAUSTED, MALFORMED) { checkpoint ->
                if (checkpoint?.contentEquals(byteArrayOf(1)) == true) {
                    RemovalPass.Advanced(byteArrayOf(2))
                } else {
                    throw CancellationException("quit")
                }
            }
        }

        assertContentEquals(byteArrayOf(2), store.read(operation, bindingA))
    }

    @Test
    fun `given an empty or missing checkpoint when a pass advances then the press ends malformed and starts over`() = runTest {
        for (next in listOf(null, ByteArray(0), ByteArray(RemovalOperation.SWEEP_BUNDLES.maximumCheckpointBytes + 1))) {
            val store = MemoryRemovalResumeStore()
            store.save(operation, bindingA, byteArrayOf(1))

            val result = ResumableRemoval(store).run(operation, bindingA, budget(), EXHAUSTED, MALFORMED) {
                RemovalPass.Advanced(next)
            }

            assertEquals(MALFORMED, result)
            assertNull(store.read(operation, bindingA))
        }
    }

    @Test
    fun `given passes without progress when lost or repeated then three in a row end the press and keep the checkpoint`() = runTest {
        val store = MemoryRemovalResumeStore()
        val script = ArrayDeque(
            listOf<RemovalPass<String>>(
                RemovalPass.Advanced(byteArrayOf(1)),
                RemovalPass.Lost,
                RemovalPass.Advanced(byteArrayOf(1)),
                RemovalPass.Lost,
                RemovalPass.Ended(DONE, keepCheckpoint = false),
            ),
        )
        var passes = 0

        val result = ResumableRemoval(store).run(operation, bindingA, budget(), EXHAUSTED, MALFORMED) {
            passes += 1
            script.removeFirst()
        }

        assertEquals(EXHAUSTED, result)
        assertEquals(4, passes)
        assertContentEquals(byteArrayOf(1), store.read(operation, bindingA))
    }

    @Test
    fun `given checkpoints that keep advancing when past ten passes then one press finishes`() = runTest {
        val store = MemoryRemovalResumeStore()
        var passes = 0

        val result = ResumableRemoval(store).run(operation, bindingA, budget(), EXHAUSTED, MALFORMED) {
            passes += 1
            if (passes < 50) RemovalPass.Advanced(byteArrayOf(passes.toByte())) else RemovalPass.Ended(DONE, keepCheckpoint = false)
        }

        assertEquals(DONE, result)
        assertEquals(50, passes)
    }

    @Test
    fun `given checkpoints that keep advancing past the ceiling when the press runs then it ends and keeps the checkpoint`() = runTest {
        val store = MemoryRemovalResumeStore()
        val time = TestTimeSource()
        var passes = 0

        val result = ResumableRemoval(store).run(
            operation,
            bindingA,
            RemovalBudget.WhileProgressing(ceiling = 5.minutes, timeSource = time),
            EXHAUSTED,
            MALFORMED,
        ) {
            passes += 1
            time += 1.minutes
            RemovalPass.Advanced(byteArrayOf(passes.toByte()))
        }

        assertEquals(EXHAUSTED, result)
        assertEquals(5, passes)
        assertContentEquals(byteArrayOf(5), store.read(operation, bindingA))
    }

    private fun budget(): RemovalBudget = RemovalBudget.WhileProgressing()

    private companion object {
        const val DONE = "done"
        const val RETRYABLE = "retryable"
        const val UNKNOWN = "unknown"
        const val ACCOUNT_CHANGED = "account changed"
        const val EXHAUSTED = "exhausted"
        const val MALFORMED = "malformed"
    }
}
