package app.posato.feature.targets.ui

import app.posato.core.database.PosatoDatabase
import app.posato.feature.onboarding.data.LocalSetupResult
import app.posato.feature.onboarding.data.LocalSetupStore
import app.posato.feature.onboarding.data.SetupCompletion
import app.posato.feature.schedules.data.SqlScheduleStore
import app.posato.feature.schedules.data.scheduleTestClock
import app.posato.feature.schedules.host.ScheduledPause
import app.posato.feature.session.domain.LocalSessionStatus
import app.posato.feature.session.ui.FakeSessionMappings
import app.posato.feature.sync.domain.PauseSetId
import app.posato.feature.sync.testIdentifier
import app.posato.feature.targets.data.LocalPolicyFailure
import app.posato.feature.targets.data.LocalPolicyResult
import app.posato.feature.targets.data.LocalTargetPolicyState
import app.posato.feature.targets.data.LocalTargetPolicyStore
import app.posato.feature.targets.data.SqlLocalTargetPolicyStore
import app.posato.feature.targets.data.createLocalPolicyTestDatabase
import app.posato.feature.targets.domain.LocalPauseSet
import app.posato.feature.targets.domain.PauseSets
import app.posato.feature.targets.domain.PolicySyncWrite
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * A set change that could not be saved is offered again: Try again repeats the save the person asked for, instead of
 * only reading the list again and leaving the new name behind. A store write failure cannot be induced end to end.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PauseSetRetryTest {
    private val scheduler = TestCoroutineScheduler()
    private val dispatcher = StandardTestDispatcher(scheduler)
    private val evening = checkNotNull(PauseSetId.of(testIdentifier(70)))

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `given a new set whose save failed when trying again then the set is saved and opened`() = runTest(dispatcher) {
        withStore("retry-create.db") { policies ->
            val store = FailingSetWrites(policies, failures = 1)
            val viewModel = PauseSetsViewModel(inputsOf(store))
            advanceUntilIdle()
            val opened = mutableListOf<PauseSetId>()

            viewModel.create("Evening") { id -> opened += id }
            advanceUntilIdle()
            assertEquals(PauseSetsFailure.SAVE_FAILED, viewModel.uiState.value.failure)

            viewModel.retry()
            advanceUntilIdle()

            assertNull(viewModel.uiState.value.failure)
            assertEquals(listOf(PauseSetId.FIRST, evening), policies.setIds())
            assertEquals(listOf(evening), opened)
        }
    }

    private fun inputsOf(store: LocalTargetPolicyStore): PauseSetsInputs {
        return PauseSetsInputs(
            store = store,
            applicationMappings = FakeSessionMappings(),
            schedules = schedules,
            sessionStatus = MutableStateFlow<LocalSessionStatus?>(LocalSessionStatus.Inactive),
            scheduledPause = MutableStateFlow<ScheduledPause?>(null),
            setupStore = NoticeSeen,
            linked = { false },
            ids = { evening },
        )
    }

    private lateinit var schedules: SqlScheduleStore

    private suspend fun withStore(
        name: String,
        block: suspend (SqlLocalTargetPolicyStore) -> Unit,
    ) {
        val testDatabase = createLocalPolicyTestDatabase(name)
        val driver = testDatabase.openDriver()
        try {
            val database = PosatoDatabase(driver)
            val store = SqlLocalTargetPolicyStore(database, dispatcher)
            schedules = SqlScheduleStore(database, dispatcher, scheduleTestClock)
            val revision = (store.read() as LocalPolicyResult.Success<LocalTargetPolicyState>).value.revision
            store.replaceSets(revision, checkNotNull(PauseSets.of(listOf(LocalPauseSet(PauseSetId.FIRST, null, emptyList())), null)))
            block(store)
        } finally {
            driver.close()
            testDatabase.delete()
        }
    }

    private suspend fun SqlLocalTargetPolicyStore.setIds(): List<PauseSetId> {
        return (read() as LocalPolicyResult.Success<LocalTargetPolicyState>).value.sets.sets.map(LocalPauseSet::id)
    }
}

/** The first [failures] set writes fail, as a storage hiccup would; later ones reach the store. */
private class FailingSetWrites(
    private val inner: LocalTargetPolicyStore,
    private var failures: Int,
) : LocalTargetPolicyStore by inner {
    override suspend fun replaceSets(
        expectedRevision: Long,
        sets: PauseSets,
        syncWrite: PolicySyncWrite?,
    ): LocalPolicyResult<LocalTargetPolicyState> {
        if (failures > 0) {
            failures--
            return LocalPolicyResult.Failure(LocalPolicyFailure.STORAGE_FAILURE)
        }
        return inner.replaceSets(expectedRevision, sets, syncWrite)
    }
}

private object NoticeSeen : LocalSetupStore {
    override suspend fun read(): LocalSetupResult<SetupCompletion> = LocalSetupResult.Success(SetupCompletion.COMPLETE)

    override suspend fun markComplete(): LocalSetupResult<Unit> = LocalSetupResult.Success(Unit)

    override suspend fun readPauseSetNoticeShown(): LocalSetupResult<Boolean> = LocalSetupResult.Success(true)

    override suspend fun markPauseSetNoticeShown(): LocalSetupResult<Unit> = LocalSetupResult.Success(Unit)

    override suspend fun readWhatsNewVersion(): LocalSetupResult<String?> = LocalSetupResult.Success(null)

    override suspend fun markWhatsNewVersion(version: String): LocalSetupResult<Unit> = LocalSetupResult.Success(Unit)
}
