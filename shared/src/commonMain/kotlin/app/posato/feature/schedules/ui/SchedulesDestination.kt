package app.posato.feature.schedules.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.posato.core.designsystem.PosatoDevice
import app.posato.core.designsystem.PosatoLayout
import app.posato.feature.notifications.NotificationPermission
import app.posato.feature.notifications.SessionNotifier
import app.posato.feature.onboarding.ApplicationAccessPort
import app.posato.feature.onboarding.ApplicationAccessResult
import app.posato.feature.onboarding.MacHelperSetupUiState
import app.posato.feature.onboarding.promptInProgress
import app.posato.feature.schedules.data.LocalScheduleStore
import app.posato.feature.schedules.domain.RandomScheduleIdGenerator
import app.posato.feature.schedules.domain.ScheduleZone
import app.posato.feature.session.domain.SessionClock
import app.posato.feature.session.domain.SessionTimeFormat
import app.posato.feature.sync.bootstrap.AppleSync
import app.posato.feature.targets.ui.loadPauseSetRows
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch

@Composable
internal fun SchedulesDestination(
    inputs: SchedulesInputs,
    device: PosatoDevice,
    layout: PosatoLayout,
    macSetupState: MacHelperSetupUiState?,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val holder = remember(inputs) {
        SchedulesHolder(
            inputs.store,
            inputs.zone,
            inputs.clock,
            inputs.timeFormat,
            RandomScheduleIdGenerator,
            scope,
            linked = { inputs.sync.state.value.linked },
            removedSets = { inputs.sync.state.value.removedPauseSets },
            onSaved = { inputs.notifier?.onScheduleSaved() },
            pauseSets = inputs.pauseSetSource(device.noun),
        )
    }
    val history = remember(inputs) { inputs.history?.let { ScheduleHistoryHolder(it, inputs.store.changes, inputs.zone, inputs.clock, scope) } }
    LaunchedEffect(macSetupState) { macSetupState?.readQuietly() }
    val screenTime = remember(inputs) { ScreenTimeRequest(inputs, scope) }
    LaunchedEffect(screenTime) { screenTime.run() }
    val notices = inputs.notifier?.settings?.collectAsState()?.value
    val readiness = ScheduleDeviceReadiness(
        mac = macSetupState?.presentation()?.scheduleReadiness() ?: MacScheduleReadiness.READY,
        screenTimeAllowed = screenTime.allowed,
        offerNotices = notices?.enabled == true && notices.permission == NotificationPermission.NOT_DETERMINED,
        screenTimeRequesting = screenTime.requesting,
        screenTimeRefusal = screenTime.refusal,
        macSetupBusy = macSetupState?.presentation()?.busy == true,
    )
    SchedulesScreen(
        holder = holder,
        device = device,
        layout = layout,
        readiness = readiness,
        modifier = modifier,
        onAllowScreenTime = screenTime::request,
        onTurnOnNotices = { scope.launch { inputs.notifier?.askNow() } },
        onAllowSchedules = { macSetupState?.let { it.consent.allow(it.presentation()) } },
        macSetupContent = macSetupState?.schedulesSetupContent(),
        setupPromptOpen = macSetupState?.presentation()?.promptInProgress() == true,
        history = history,
    )
}

/** Whether Screen Time lets schedules pause apps here, and Allow Screen Time with its system prompt. */
@Stable
private class ScreenTimeRequest(
    private val inputs: SchedulesInputs,
    private val scope: CoroutineScope,
) {
    var allowed by mutableStateOf(true)
        private set
    var requesting by mutableStateOf(false)
        private set

    /** What the last request returned when it did not allow access. */
    var refusal by mutableStateOf<ApplicationAccessResult?>(null)
        private set

    suspend fun run() {
        inputs.applicationMappings.invalidations.onStart { emit(Unit) }.collect {
            allowed = inputs.applicationMappings.load().allowsScheduledStarts()
        }
    }

    /** One system prompt at a time; its answer is read back, and a refusal says what happened. */
    fun request() {
        if (requesting) {
            return
        }
        requesting = true
        refusal = null
        scope.launch {
            try {
                val answer = ask(inputs.applicationAccess)
                allowed = inputs.applicationMappings.load().allowsScheduledStarts()
                refusal = answer.takeIf { !allowed }
            } finally {
                requesting = false
            }
        }
    }

    /** A request that throws reads as a failed check, so the card says so instead of nothing. */
    private suspend fun ask(access: ApplicationAccessPort): ApplicationAccessResult {
        return try {
            access.requestAuthorization()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            ApplicationAccessResult.Failed
        }
    }
}

private fun SchedulesInputs.pauseSetSource(deviceNoun: String): PauseSetSource {
    val policies = policies ?: return PauseSetSource(deviceNoun = deviceNoun)
    return PauseSetSource(merge(policies.policyChanges, applicationMappings.invalidations), deviceNoun) {
        loadPauseSetRows(policies, applicationMappings)
    }
}
