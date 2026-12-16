package app.posato.feature.targets.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import app.posato.core.designsystem.PosatoActionRow
import app.posato.core.designsystem.PosatoButton
import app.posato.core.designsystem.PosatoButtonStyle
import app.posato.core.designsystem.PosatoCaption
import app.posato.core.designsystem.PosatoChoiceGroup
import app.posato.core.designsystem.PosatoSheet
import app.posato.core.designsystem.PosatoSpace
import app.posato.core.designsystem.PosatoToggleButton
import app.posato.core.designsystem.accessibilityHint
import app.posato.core.designsystem.controlId
import app.posato.feature.help.HelpTitle
import app.posato.feature.targets.domain.DailyLimit
import app.posato.generated.resources.Res
import app.posato.generated.resources.action_cancel
import app.posato.generated.resources.action_save_short
import app.posato.generated.resources.targets_budget_120
import app.posato.generated.resources.targets_budget_120_a11y
import app.posato.generated.resources.targets_budget_15
import app.posato.generated.resources.targets_budget_15_a11y
import app.posato.generated.resources.targets_budget_30
import app.posato.generated.resources.targets_budget_30_a11y
import app.posato.generated.resources.targets_budget_45
import app.posato.generated.resources.targets_budget_45_a11y
import app.posato.generated.resources.targets_budget_60
import app.posato.generated.resources.targets_budget_60_a11y
import app.posato.generated.resources.targets_budget_caption
import app.posato.generated.resources.targets_budget_clear
import app.posato.generated.resources.targets_budget_in_use
import app.posato.generated.resources.targets_budget_replaces_window
import app.posato.generated.resources.targets_budget_row_hours
import app.posato.generated.resources.targets_budget_row_minutes
import app.posato.generated.resources.targets_budget_title
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** One fixed limit of the daily limit sheet: its visible label and its spoken label; its control id names the minutes. */
private class LimitChoice(
    val minutes: Int,
    val label: StringResource,
    val spoken: StringResource,
)

private val limitChoices = listOf(
    LimitChoice(15, Res.string.targets_budget_15, Res.string.targets_budget_15_a11y),
    LimitChoice(30, Res.string.targets_budget_30, Res.string.targets_budget_30_a11y),
    LimitChoice(45, Res.string.targets_budget_45, Res.string.targets_budget_45_a11y),
    LimitChoice(60, Res.string.targets_budget_60, Res.string.targets_budget_60_a11y),
    LimitChoice(120, Res.string.targets_budget_120, Res.string.targets_budget_120_a11y),
)

/**
 * Daily limit: one fixed choice group and its caption (DESIGN.md, Release 1.9 daily limits). A website has no limit
 * until one is saved; one with a limit also offers No limit, and one with an Open briefly rule says the limit
 * replaces it.
 */
@Composable
internal fun WebsiteLimitDialog(
    domain: String,
    current: DailyLimit?,
    replacesWindow: Boolean,
    inUse: Boolean,
    onSave: (DailyLimit) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
    saving: WindowRulePending? = null,
    failure: String? = null,
) {
    val busy = saving != null
    var minutes by remember(domain, current) { mutableIntStateOf(current?.minutes ?: DailyLimit.MINUTES.first()) }
    val chosen = checkNotNull(DailyLimit.of(minutes))
    val caption = stringResource(Res.string.targets_budget_caption)
    PosatoSheet(
        onDismissRequest = onDismiss,
        dismissEnabled = !busy,
        title = { HelpTitle(stringResource(Res.string.targets_budget_title, domain), guide = "daily-limit") },
        text = {
            Column(Modifier.accessibilityHint(caption), verticalArrangement = Arrangement.spacedBy(PosatoSpace.Medium)) {
                PosatoChoiceGroup {
                    limitChoices.forEach { choice ->
                        val spoken = stringResource(choice.spoken)
                        PosatoToggleButton(
                            selected = choice.minutes == minutes,
                            onClick = { minutes = choice.minutes },
                            // The id comes first, so on a verification host it replaces the spoken label as every control id does.
                            modifier = Modifier.controlId("targets_budget_${choice.minutes}").semantics { contentDescription = spoken },
                        ) { Text(stringResource(choice.label)) }
                    }
                }
                Text(caption)
                if (replacesWindow) PosatoCaption(stringResource(Res.string.targets_budget_replaces_window))
                if (inUse) PosatoCaption(stringResource(Res.string.targets_budget_in_use))
                failure?.let { text -> PosatoCaption(text, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
            }
        },
        confirmButton = {
            PosatoActionRow {
                if (current != null) {
                    PosatoButton(
                        onClear,
                        style = PosatoButtonStyle.Secondary,
                        enabled = !busy,
                        busy = saving == WindowRulePending.CLEAR,
                        controlId = "targets_budget_clear",
                    ) {
                        Text(stringResource(Res.string.targets_budget_clear))
                    }
                }
                PosatoButton({ onSave(chosen) }, enabled = !busy, busy = saving == WindowRulePending.SAVE, controlId = "action_save_short") {
                    Text(stringResource(Res.string.action_save_short))
                }
            }
        },
        dismissButton = {
            PosatoButton(onDismiss, style = PosatoButtonStyle.Quiet, enabled = !busy, controlId = "action_cancel") {
                Text(stringResource(Res.string.action_cancel))
            }
        },
    )
}

/** The website row's second caption, "Up to 30 min a day", or "Up to 1 h a day" for whole hours. */
@Composable
internal fun limitRowCaption(limit: DailyLimit): String {
    return if (limit.minutes % MINUTES_PER_HOUR == 0) {
        stringResource(Res.string.targets_budget_row_hours, limit.minutes / MINUTES_PER_HOUR)
    } else {
        stringResource(Res.string.targets_budget_row_minutes, limit.minutes)
    }
}

private const val MINUTES_PER_HOUR: Int = 60
