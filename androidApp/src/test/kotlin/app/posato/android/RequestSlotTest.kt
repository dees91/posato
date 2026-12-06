package app.posato.android

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * A picker or grant answer reaches the caller that asked for it, and no caller waits forever. Emulator runs cannot
 * reliably press twice while the system picker is in front, or drop a caller's screen between launch and answer, so the
 * slot's rules are proven here: a second request of the same kind never takes the first one's answer, a caller whose
 * screen went away frees the kind for the next press, and a request the window can no longer answer ends with the
 * kind's cancel value.
 */
class RequestSlotTest {
    @Test
    fun `given an open request when a second request of the kind arrives then the first keeps its answer and the second is declined`() = settled {
        val slot = RequestSlot<String?>(null)
        var launches = 0
        val first = async(start = CoroutineStart.UNDISPATCHED) { slot.request { launches++ } }
        val second = async(start = CoroutineStart.UNDISPATCHED) { slot.request { launches++ } }

        assertNull(second.await())
        slot.answer("content://tree/first")

        assertEquals("content://tree/first", first.await())
        assertEquals(1, launches)
    }

    @Test
    fun `given a caller whose screen went away when its answer arrives later then the next request opens a new picker`() = settled {
        val slot = RequestSlot<String?>(null)
        var launches = 0
        val gone = async(start = CoroutineStart.UNDISPATCHED) { slot.request { launches++ } }

        gone.cancelAndJoin()
        slot.answer("content://tree/late")
        val next = async(start = CoroutineStart.UNDISPATCHED) { slot.request { launches++ } }
        slot.answer("content://tree/next")

        assertEquals("content://tree/next", next.await())
        assertEquals(2, launches)
    }

    @Test
    fun `given an open request when the window finishes then the caller gets the cancel value and a new request can open`() = settled {
        val slot = RequestSlot(false)
        val caller = async(start = CoroutineStart.UNDISPATCHED) { slot.request { } }

        slot.abandon()

        assertFalse(caller.await())
        assertFalse(slot.isOpen)
        val next = async(start = CoroutineStart.UNDISPATCHED) { slot.request { } }
        assertTrue(slot.isOpen)
        slot.answer(true)
        assertTrue(next.await())
    }

    @Test
    fun `given a launch that throws when the request fails then the slot is free for the next request`() = settled {
        val slot = RequestSlot<String?>(null)

        runCatching { slot.request { error("no document picker") } }
        yield()

        assertFalse(slot.isOpen)
    }

    /** A caller left waiting fails the test instead of hanging the build. */
    private fun settled(block: suspend CoroutineScope.() -> Unit) = runBlocking { withTimeout(SETTLE_MILLIS, block) }

    private companion object {
        const val SETTLE_MILLIS: Long = 5_000
    }
}
