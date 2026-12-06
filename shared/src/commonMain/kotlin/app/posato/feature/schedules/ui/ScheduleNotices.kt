package app.posato.feature.schedules.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import app.posato.core.designsystem.PosatoActivityIndicator
import app.posato.core.designsystem.PosatoButton
import app.posato.core.designsystem.PosatoNotice
import app.posato.core.designsystem.PosatoSpace
import app.posato.core.designsystem.PosatoTone
import app.posato.feature.onboarding.ApplicationAccessResult
import app.posato.feature.targets.data.LocalApplicationMappingsAccess
import app.posato.generated.resources.Res
import app.posato.generated.resources.action_retry
import app.posato.generated.resources.application_mapping_access_restricted
import app.posato.generated.resources.onboarding_permission_unavailable
import app.posato.generated.resources.schedules_delete_failed
import app.posato.generated.resources.schedules_load_failed
import app.posato.generated.resources.schedules_loading
import app.posato.generated.resources.schedules_screen_time_failed
import app.posato.generated.resources.schedules_screen_time_refused
import app.posato.generated.resources.schedules_skip_failed
import app.posato.generated.resources.schedules_turn_off_failed
import app.posato.generated.resources.schedules_turn_on_failed
import org.jetbrains.compose.resources.stringResource

/** Why Allow Screen Time did not allow access, and what to do next. */
@Composable
internal fun screenTimeRefusalText(refusal: ApplicationAccessResult): String {
    return when (refusal) {
        is ApplicationAccessResult.Determined -> if (refusal.access == LocalApplicationMappingsAccess.RESTRICTED) {
            stringResource(Res.string.application_mapping_access_restricted)
        } else {
            stringResource(Res.string.schedules_screen_time_refused)
        }

        ApplicationAccessResult.Unavailable -> stringResource(Res.string.onboarding_permission_unavailable)

        ApplicationAccessResult.Failed -> stringResource(Res.string.schedules_screen_time_failed)
    }
}

/** A list change the store refused, named with the schedule and offered again. */
@Composable
internal fun ScheduleChangeNotice(
    state: SchedulesUiState,
    actions: ScheduleActions,
) {
    val failed = state.failedChange ?: return
    // A schedule deleted meanwhile, here or on another device, leaves nothing to retry.
    if (state.schedules.none { it.id == failed.id }) return
    val text = when (failed.change) {
        ScheduleChange.TURN_ON -> stringResource(Res.string.schedules_turn_on_failed, failed.name)
        ScheduleChange.TURN_OFF -> stringResource(Res.string.schedules_turn_off_failed, failed.name)
        ScheduleChange.SKIP -> stringResource(Res.string.schedules_skip_failed, failed.name)
        ScheduleChange.DELETE -> stringResource(Res.string.schedules_delete_failed, failed.name)
    }
    PosatoNotice(tone = PosatoTone.Caution, actionContent = {
        PosatoButton(
            onClick = actions.onRetryChange,
            enabled = failed.id !in state.pending,
            controlId = "action_retry_schedule_change",
        ) { Text(stringResource(Res.string.action_retry)) }
    }) {
        Text(text)
    }
}

/** The first read of the schedules: progress until it returns, and a failure with Retry instead of a blank list. */
@Composable
internal fun ScheduleLoadStatus(
    state: SchedulesUiState,
    actions: ScheduleActions,
) {
    if (state.loaded) return
    if (state.loadFailed) {
        PosatoNotice(tone = PosatoTone.Critical, actionContent = {
            PosatoButton(onClick = actions.onReload, controlId = "action_retry") { Text(stringResource(Res.string.action_retry)) }
        }) {
            Text(stringResource(Res.string.schedules_load_failed))
        }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(PosatoSpace.Small), verticalAlignment = Alignment.CenterVertically) {
            PosatoActivityIndicator()
            Text(stringResource(Res.string.schedules_loading))
        }
    }
}
