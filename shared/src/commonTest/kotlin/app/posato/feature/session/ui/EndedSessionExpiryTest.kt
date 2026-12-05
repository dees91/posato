package app.posato.feature.session.ui

import app.posato.feature.enforcement.EnforcementOutcome
import app.posato.feature.enforcement.reconciliationId
import app.posato.feature.session.data.LocalSessionResult
import app.posato.feature.session.domain.FakeSessionClock
import app.posato.feature.session.domain.FrozenStartSet
import app.posato.feature.session.domain.LocalSessionStatus
import app.posato.feature.sync.domain.SessionId
import app.posato.feature.sync.testIdentifier
import app.posato.feature.targets.data.LocalPolicyResult
import app.posato.feature.targets.data.LocalTargetPolicyState
import app.posato.feature.targets.domain.TargetPolicy
import app.posato.feature.targets.domain.TargetPolicyValidationResult
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * `SESSION-011`: a helper that cleared a pause by itself at its end reports that expiry until Posato acknowledges it.
 * Posato acknowledged it only while its own row was still active, so an end it saw first, such as a pause that ended
 * while Posato was closed, left the helper reporting the expired session.
 */
class EndedSessionExpiryTest {
    private val scheduler = TestCoroutineScheduler()
    private val dispatcher = StandardTestDispatcher(scheduler)

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `given a pause that ended while Posato was closed when it launches then the helper's expiry is acknowledged`() = runTest(dispatcher) {
        val store = FakeLocalSessionStore()
        val session = SessionId(testIdentifier(41))
        assertIs<LocalSessionResult.Success<LocalSessionStatus>>(store.start(session, NOW, NOW + DURATION, NOW, START_SET))
        val enforcement = FakeEnforcementPort(statusOutcome = EnforcementOutcome.CLEARED)
        enforcement.expiredSessionIds = setOf(session.reconciliationId())
        val clock = FakeSessionClock(NOW + DURATION + LATER)
        val owner = ownerOf(store, enforcement, clock)

        owner.settle(assertIs<LocalSessionStatus.Ended>(read(store, clock.nowEpochMillis)))
        scheduler.runCurrent()

        assertEquals(listOf(session.reconciliationId()), enforcement.acknowledgedSessionIds)
        assertTrue(enforcement.expiredSessionIds.isEmpty())
        assertTrue("apply" !in enforcement.calls)
    }

    @Test
    fun `given a helper that clears a pause just before Posato does when it ends then the expiry is acknowledged`() = runTest(dispatcher) {
        val store = FakeLocalSessionStore()
        val session = SessionId(testIdentifier(42))
        assertIs<LocalSessionResult.Success<LocalSessionStatus>>(store.start(session, NOW, NOW + DURATION, NOW, START_SET))
        val enforcement = FakeEnforcementPort(statusOutcome = EnforcementOutcome.CLEARED)
        val clock = FakeSessionClock(NOW)
        val owner = ownerOf(store, enforcement, clock)
        owner.settle(read(store, NOW))
        scheduler.runCurrent()
        assertTrue("apply" in enforcement.calls)

        // The helper's own end lands between Posato reading the ended row and its clear.
        enforcement.clearHook = { enforcement.expiredSessionIds = setOf(session.reconciliationId()) }
        clock.nowEpochMillis = NOW + DURATION
        owner.onTick(clock.nowEpochMillis)
        scheduler.runCurrent()

        assertTrue("clear" in enforcement.calls)
        assertEquals(listOf(session.reconciliationId()), enforcement.acknowledgedSessionIds)
        assertTrue(enforcement.expiredSessionIds.isEmpty())
    }

    @Test
    fun `given an ended pause the helper does not report when it settles then nothing is acknowledged`() = runTest(dispatcher) {
        val store = FakeLocalSessionStore()
        val session = SessionId(testIdentifier(43))
        assertIs<LocalSessionResult.Success<LocalSessionStatus>>(store.start(session, NOW, NOW + DURATION, NOW, START_SET))
        val enforcement = FakeEnforcementPort(statusOutcome = EnforcementOutcome.CLEARED)
        enforcement.expiredSessionIds = setOf(SessionId(testIdentifier(44)).reconciliationId())
        val clock = FakeSessionClock(NOW + DURATION + LATER)
        val owner = ownerOf(store, enforcement, clock)

        owner.settle(read(store, clock.nowEpochMillis))
        scheduler.runCurrent()

        assertTrue(enforcement.acknowledgedSessionIds.isEmpty())
        assertEquals(1, enforcement.expiredSessionIds.size)
    }

    private fun ownerOf(
        store: FakeLocalSessionStore,
        enforcement: FakeEnforcementPort,
        clock: FakeSessionClock,
    ): SessionTransitionOwner {
        val policy = (TargetPolicy.fromStoredValues(listOf("stable.example"), null) as TargetPolicyValidationResult.Success).policy
        val policyStore = FakeSessionPolicyStore(LocalPolicyResult.Success(LocalTargetPolicyState(0, policy)))
        return sessionOwnerOf(store, enforcement, clock, policyStore, FakeSessionMappings(), dispatcher = dispatcher)
    }

    private suspend fun read(
        store: FakeLocalSessionStore,
        now: Long,
    ): LocalSessionStatus {
        return assertIs<LocalSessionResult.Success<LocalSessionStatus>>(store.read(now)).value
    }

    private companion object {
        const val NOW: Long = 1_000_000_000_000L
        const val DURATION: Long = 30 * 60_000L
        const val LATER: Long = 10 * 60_000L
        val START_SET: FrozenStartSet = FrozenStartSet(persistentListOf("stable.example"), null)
    }
}
