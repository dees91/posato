package app.posato.feature.sync.bootstrap

import app.posato.feature.sync.FakeSyncCryptoProvider
import app.posato.feature.sync.domain.SyncWallClock
import app.posato.feature.sync.mailbox.ChangeFetchResult
import app.posato.feature.targets.data.LocalPolicyResult
import app.posato.feature.targets.data.LocalTargetPolicyState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/**
 * A device in use checks the workspace on its own every few seconds, so a change made on another device arrives
 * without a trigger on this one (`SYNC-027`). Virtual time shows what an end-to-end run cannot: when a timed pass
 * runs, that it never shortens the `SYNC-020` retry series, and that it never shows the running state.
 */
class AppleSyncLiveExchangeTest {
    @Test
    fun `given two linked devices when one saves then the live other applies it within the interval`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val mailbox = SharedFakeMailboxPort()
        val first = AppleSyncTestHarness(dispatcher, "live-first.db", mailboxPort = mailbox, wallClock = SyncWallClock { 100 })
        val second = AppleSyncTestHarness(
            dispatcher,
            "live-second.db",
            mailboxPort = mailbox,
            wallClock = SyncWallClock { 200 },
            cryptoProvider = FakeSyncCryptoProvider(streamSeed = 0x5A),
        )
        try {
            first.establish()
            second.establish()
            backgroundScope.launch { second.sync.live.stay() }
            first.sync.onForeground()
            second.sync.onForeground()
            settle()

            first.recordDomainChanges(testPolicy(), testPolicy("first.example"))
            settle()
            assertEquals(emptyList(), localDomains(second))

            advanceTimeBy(LIVE_INTERVAL_MILLIS)
            runCurrent()

            assertEquals(listOf("first.example"), localDomains(second))
        } finally {
            first.close()
            second.close()
        }
    }

    @Test
    fun `given a live device when a timed pass runs then the running state never shows`() = runTest {
        val harness = AppleSyncTestHarness(StandardTestDispatcher(testScheduler), name = "live-quiet.db")
        try {
            harness.establish()
            backgroundScope.launch { harness.sync.live.stay() }
            harness.sync.onForeground()
            settle()
            assertEquals(SyncStatus.COMPLETED, harness.sync.state.value.status)
            val gate = CompletableDeferred<Unit>()
            val fetchesBefore = harness.mailbox.cursors.size
            harness.mailbox.beforeFetch = { gate.await() }

            advanceTimeBy(LIVE_INTERVAL_MILLIS)
            runCurrent()

            assertEquals(fetchesBefore + 1, harness.mailbox.cursors.size)
            assertEquals(SyncStatus.COMPLETED, harness.sync.state.value.status)
            gate.complete(Unit)
            runCurrent()
            assertEquals(SyncStatus.COMPLETED, harness.sync.state.value.status)
        } finally {
            harness.close()
        }
    }

    @Test
    fun `given a retry series on a live device when the interval passes then no pass runs before the retry delay`() = runTest {
        val harness = AppleSyncTestHarness(StandardTestDispatcher(testScheduler), name = "live-retry.db")
        try {
            harness.establish()
            backgroundScope.launch { harness.sync.live.stay() }
            repeat(2) { harness.mailbox.pages.addLast(ChangeFetchResult.Retryable) }
            harness.sync.syncNow()
            runCurrent()
            // The first retry follows 5 s later and fails too; the next waits 15 s.
            advanceTimeBy(RETRY_FIRST_MILLIS)
            runCurrent()
            val fetchesAfterSecondFailure = harness.mailbox.cursors.size

            advanceTimeBy(RETRY_SECOND_MILLIS - 1)
            runCurrent()
            assertEquals(fetchesAfterSecondFailure, harness.mailbox.cursors.size)

            advanceTimeBy(1)
            runCurrent()
            assertEquals(fetchesAfterSecondFailure + 1, harness.mailbox.cursors.size)
            assertEquals(SyncStatus.COMPLETED, harness.sync.state.value.status)
        } finally {
            harness.close()
        }
    }

    @Test
    fun `given an exhausted retry series on a live device then it checks again only after the longest retry delay`() = runTest {
        val harness = AppleSyncTestHarness(StandardTestDispatcher(testScheduler), name = "live-exhausted.db")
        try {
            harness.establish()
            backgroundScope.launch { harness.sync.live.stay() }
            repeat(RETRY_SERIES.size + 1) { harness.mailbox.pages.addLast(ChangeFetchResult.Retryable) }
            harness.sync.syncNow()
            runCurrent()
            RETRY_SERIES.forEach { delay ->
                advanceTimeBy(delay)
                runCurrent()
            }
            assertEquals(SyncStatus.RETRYABLE, harness.sync.state.value.status)
            val fetchesAfterSeries = harness.mailbox.cursors.size

            advanceTimeBy(RETRY_SERIES.last() - 1)
            runCurrent()
            assertEquals(fetchesAfterSeries, harness.mailbox.cursors.size)

            advanceTimeBy(1)
            runCurrent()
            assertEquals(fetchesAfterSeries + 1, harness.mailbox.cursors.size)
            assertEquals(SyncStatus.COMPLETED, harness.sync.state.value.status)
        } finally {
            harness.close()
        }
    }

    @Test
    fun `given a device that stopped being live then no timed pass runs`() = runTest {
        val harness = AppleSyncTestHarness(StandardTestDispatcher(testScheduler), name = "live-stopped.db")
        try {
            harness.establish()
            val live = backgroundScope.launch { harness.sync.live.stay() }
            harness.sync.onForeground()
            settle()
            live.cancel()
            runCurrent()
            val fetches = harness.mailbox.cursors.size

            advanceTimeBy(LIVE_INTERVAL_MILLIS * 6)
            runCurrent()

            assertEquals(fetches, harness.mailbox.cursors.size)
        } finally {
            harness.close()
        }
    }

    @Test
    fun `given a device that becomes live after its last pass then the next timed pass still runs`() = runTest {
        val harness = AppleSyncTestHarness(StandardTestDispatcher(testScheduler), name = "live-late.db")
        try {
            harness.establish()
            harness.sync.onForeground()
            settle()
            backgroundScope.launch { harness.sync.live.stay() }
            runCurrent()
            val fetches = harness.mailbox.cursors.size

            advanceTimeBy(LIVE_INTERVAL_MILLIS)
            runCurrent()

            assertEquals(fetches + 1, harness.mailbox.cursors.size)
        } finally {
            harness.close()
        }
    }

    @Test
    fun `given a device not live at its check when it becomes live then it checks within the interval`() = runTest {
        val harness = AppleSyncTestHarness(StandardTestDispatcher(testScheduler), name = "live-again.db")
        try {
            harness.establish()
            val first = backgroundScope.launch { harness.sync.live.stay() }
            harness.sync.onForeground()
            settle()
            first.cancel()
            advanceTimeBy(LIVE_INTERVAL_MILLIS * 3)
            runCurrent()
            val fetches = harness.mailbox.cursors.size

            backgroundScope.launch { harness.sync.live.stay() }
            advanceTimeBy(LIVE_INTERVAL_MILLIS)
            runCurrent()

            assertEquals(fetches + 1, harness.mailbox.cursors.size)
        } finally {
            harness.close()
        }
    }

    @Test
    fun `given a live device when it waits for its next check then it holds no background time`() = runTest {
        var holds = 0
        val counting = SyncBackgroundTime {
            holds++
            AutoCloseable { holds-- }
        }
        val harness = AppleSyncTestHarness(StandardTestDispatcher(testScheduler), name = "live-hold.db", backgroundTime = counting)
        try {
            harness.establish()
            backgroundScope.launch { harness.sync.live.stay() }
            harness.sync.onForeground()
            settle()

            assertEquals(0, holds)
        } finally {
            harness.close()
        }
    }

    @Test
    fun `given a live device whose workspace was removed then no timed pass runs`() = runTest {
        val harness = AppleSyncTestHarness(StandardTestDispatcher(testScheduler), name = "live-removed.db")
        try {
            harness.establish()
            backgroundScope.launch { harness.sync.live.stay() }
            harness.sync.onForeground()
            settle()
            harness.sync.removeWorkspace()
            settle()
            val fetches = harness.mailbox.cursors.size

            advanceTimeBy(LIVE_INTERVAL_MILLIS * 6)
            runCurrent()

            assertEquals(false, harness.sync.state.value.linked)
            assertEquals(fetches, harness.mailbox.cursors.size)
        } finally {
            harness.close()
        }
    }

    @Test
    fun `given a retry series on a resident desktop when its periodic check runs then no extra pass starts`() = runTest {
        val harness = AppleSyncTestHarness(StandardTestDispatcher(testScheduler), name = "live-periodic.db")
        try {
            harness.establish()
            backgroundScope.launch { harness.sync.live.stay() }
            harness.mailbox.pages.addLast(ChangeFetchResult.Retryable)
            harness.sync.syncNow()
            runCurrent()
            val fetches = harness.mailbox.cursors.size

            harness.sync.onForeground(periodic = true)
            advanceTimeBy(RETRY_FIRST_MILLIS - 1)
            runCurrent()

            assertEquals(fetches, harness.mailbox.cursors.size)
        } finally {
            harness.close()
        }
    }

    @Test
    fun `given a live device when nothing changed then a timed check makes one change fetch and nothing else`() = runTest {
        val harness = AppleSyncTestHarness(StandardTestDispatcher(testScheduler), name = "live-cheap.db")
        try {
            harness.establish()
            backgroundScope.launch { harness.sync.live.stay() }
            harness.sync.onForeground()
            settle()
            assertEquals(SyncStatus.COMPLETED, harness.sync.state.value.status)
            val fetches = harness.mailbox.cursors.size
            val accountCalls = harness.account.calls
            val zoneFetches = harness.cloud.zoneFetchCalls
            val anchorReads = harness.cloud.anchorReadCalls

            advanceTimeBy(LIVE_INTERVAL_MILLIS)
            runCurrent()

            assertEquals(fetches + 1, harness.mailbox.cursors.size)
            assertEquals(accountCalls, harness.account.calls)
            assertEquals(zoneFetches, harness.cloud.zoneFetchCalls)
            assertEquals(anchorReads, harness.cloud.anchorReadCalls)
            assertEquals(SyncStatus.COMPLETED, harness.sync.state.value.status)
        } finally {
            harness.close()
        }
    }

    @Test
    fun `given a live device whose retry series ended when the network returns then the next check recovers`() = runTest {
        val harness = AppleSyncTestHarness(StandardTestDispatcher(testScheduler), name = "live-series-ended.db")
        try {
            harness.establish()
            backgroundScope.launch { harness.sync.live.stay() }
            harness.sync.onForeground()
            settle()
            assertEquals(SyncStatus.COMPLETED, harness.sync.state.value.status)
            repeat(7) { harness.mailbox.pages.addLast(ChangeFetchResult.Retryable) }
            (listOf(LIVE_INTERVAL_MILLIS) + RETRY_SERIES).forEach {
                advanceTimeBy(it)
                runCurrent()
            }
            assertEquals(SyncStatus.RETRYABLE, harness.sync.state.value.status)

            advanceTimeBy(2 * 60 * 60_000L)
            runCurrent()

            assertEquals(SyncStatus.COMPLETED, harness.sync.state.value.status)
        } finally {
            harness.close()
        }
    }

    @Test
    fun `given a resident device whose series ended before the writer opened when the account returns then it recovers`() = runTest {
        val harness = AppleSyncTestHarness(StandardTestDispatcher(testScheduler), name = "live-unopened.db")
        try {
            harness.establish()
            harness.account.default = BindingResolution.Undetermined
            backgroundScope.launch { harness.sync.live.stay() }
            harness.sync.onForeground()
            RETRY_SERIES.forEach {
                advanceTimeBy(it)
                runCurrent()
            }
            assertEquals(SyncStatus.RETRYABLE, harness.sync.state.value.status)

            harness.account.default = BindingResolution.Available(bindingA)
            repeat(4) {
                harness.sync.onForeground(periodic = true)
                advanceTimeBy(PERIODIC_TICK_MILLIS)
                runCurrent()
            }

            assertEquals(SyncStatus.COMPLETED, harness.sync.state.value.status)
        } finally {
            harness.close()
        }
    }

    /** Runs what is due now and the short local work after it, without reaching the next timed pass. */
    private fun TestScope.settle() {
        runCurrent()
        advanceTimeBy(1)
        runCurrent()
    }

    private suspend fun localDomains(harness: AppleSyncTestHarness): List<String> {
        val state = assertIs<LocalPolicyResult.Success<LocalTargetPolicyState>>(harness.sqlPolicy.read()).value
        return state.policy.domains.map { it.canonicalValue }
    }

    private companion object {
        const val LIVE_INTERVAL_MILLIS = 10_000L
        const val RETRY_FIRST_MILLIS = 5_000L
        const val RETRY_SECOND_MILLIS = 15_000L
        const val PERIODIC_TICK_MILLIS = 30 * 60_000L
        val RETRY_SERIES = listOf(5_000L, 15_000L, 60_000L, 300_000L, 900_000L)
    }
}
