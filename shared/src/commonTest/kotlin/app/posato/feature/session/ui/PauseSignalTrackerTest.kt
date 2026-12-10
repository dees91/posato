package app.posato.feature.session.ui

import app.posato.feature.session.domain.LocalSessionStatus
import app.posato.feature.session.domain.SessionEndKind
import app.posato.feature.session.domain.SessionOrigin
import app.posato.feature.session.domain.SessionRecord
import app.posato.feature.sync.domain.SessionId
import app.posato.feature.sync.mailbox.PauseSignal
import app.posato.feature.sync.testIdentifier
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * `SYNC-028`: a pause signal raises a notice on another iPhone, so a late or wrong one misleads the person. These
 * cases need a device offline for minutes or a pause started and ended within one pass, which the device runs cannot
 * produce on demand.
 */
class PauseSignalTrackerTest {
    private val start = 1_790_000_000_000L
    private val first = SessionId(testIdentifier(1))
    private val second = SessionId(testIdentifier(2))

    private fun record(id: SessionId) = SessionRecord(id, start, start + 25 * 60_000L)

    private fun active(id: SessionId) = LocalSessionStatus.Active(record(id), 25 * 60_000L, origin = SessionOrigin.LOCAL)

    private fun ended(id: SessionId) = LocalSessionStatus.Ended(record(id), SessionEndKind.ENDED_EARLY, SessionOrigin.LOCAL)

    @Test
    fun `given a start authored then the pass after it signals the start once`() {
        val tracker = PauseSignalTracker()
        tracker.onLocalStart(first, start)
        tracker.onAuthored(PauseSignal.STARTED, first)

        assertEquals(PauseSignal.STARTED, tracker.take(start + 5_000L, active(first)))
        assertNull(tracker.take(start + 6_000L, active(first)))
    }

    @Test
    fun `given a start not yet authored then nothing is signalled before the change is published`() {
        val tracker = PauseSignalTracker()
        tracker.onLocalStart(first, start)

        assertNull(tracker.take(start + 5_000L, active(first)))
        tracker.onAuthored(PauseSignal.STARTED, first)
        assertEquals(PauseSignal.STARTED, tracker.take(start + 6_000L, active(first)))
    }

    @Test
    fun `given a pass that completes long after the press then the stale signal is dropped`() {
        val tracker = PauseSignalTracker()
        tracker.onLocalStart(first, start)
        tracker.onAuthored(PauseSignal.STARTED, first)

        assertNull(tracker.take(start + PauseSignalTracker.FRESH_MILLIS + 1L, active(first)))
        assertNull(tracker.take(start + 1_000L, active(first)))
    }

    @Test
    fun `given a start and its end before any pass then nothing is signalled`() {
        val tracker = PauseSignalTracker()
        tracker.onLocalStart(first, start)
        tracker.onAuthored(PauseSignal.STARTED, first)
        tracker.onLocalEnd(first, start + 2_000L)
        tracker.onAuthored(PauseSignal.ENDED, first)

        assertNull(tracker.take(start + 3_000L, ended(first)))
    }

    @Test
    fun `given a signalled start then its early end is signalled`() {
        val tracker = PauseSignalTracker()
        tracker.onLocalStart(first, start)
        tracker.onAuthored(PauseSignal.STARTED, first)
        tracker.take(start + 1_000L, active(first))
        tracker.onLocalEnd(first, start + 60_000L)
        tracker.onAuthored(PauseSignal.ENDED, first)

        assertEquals(PauseSignal.ENDED, tracker.take(start + 61_000L, ended(first)))
    }

    @Test
    fun `given a start that is no longer the running pause then it is not signalled`() {
        val tracker = PauseSignalTracker()
        tracker.onLocalStart(first, start)
        tracker.onAuthored(PauseSignal.STARTED, first)

        assertNull(tracker.take(start + 1_000L, active(second)))
        assertNull(tracker.take(start + 2_000L, LocalSessionStatus.Inactive))
    }

    @Test
    fun `given an end while the same pause still runs then it is not signalled`() {
        val tracker = PauseSignalTracker()
        tracker.onLocalEnd(first, start)
        tracker.onAuthored(PauseSignal.ENDED, first)

        assertNull(tracker.take(start + 1_000L, active(first)))
    }

    @Test
    fun `given an authored change of another pause then the pending one stays unpublished`() {
        val tracker = PauseSignalTracker()
        tracker.onLocalStart(first, start)
        tracker.onAuthored(PauseSignal.STARTED, second)

        assertNull(tracker.take(start + 1_000L, active(first)))
    }
}
