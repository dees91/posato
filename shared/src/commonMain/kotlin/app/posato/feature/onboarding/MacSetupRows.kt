package app.posato.feature.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import app.posato.core.designsystem.PosatoActivityIndicator
import app.posato.core.designsystem.PosatoCaption
import app.posato.core.designsystem.PosatoDisclosureRow
import app.posato.core.designsystem.PosatoIcon
import app.posato.core.designsystem.PosatoIcons
import app.posato.core.designsystem.PosatoSpace
import app.posato.core.designsystem.PosatoSwitchRow
import app.posato.generated.resources.Res
import app.posato.generated.resources.mac_setup_settings_failed
import app.posato.generated.resources.mac_setup_title
import app.posato.generated.resources.presence_login_item
import app.posato.generated.resources.presence_login_item_changing
import app.posato.generated.resources.presence_login_item_failed
import app.posato.generated.resources.presence_login_item_supporting
import app.posato.generated.resources.setup_hide_options
import app.posato.generated.resources.setup_show_options
import org.jetbrains.compose.resources.stringResource

/** The This Mac row. A running check, enable, or removal shows here too, so it stays visible while collapsed. */
@Composable
internal fun MacSetupRow(
    presentation: MacSetupPresentation,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    PosatoDisclosureRow(
        onClick = onToggle,
        onClickLabel = stringResource(if (expanded) Res.string.setup_hide_options else Res.string.setup_show_options),
        headlineContent = { Text(stringResource(Res.string.mac_setup_title)) },
        supportingContent = {
            Row(horizontalArrangement = Arrangement.spacedBy(PosatoSpace.Small), verticalAlignment = Alignment.CenterVertically) {
                if (presentation.activity != null) PosatoActivityIndicator()
                PosatoCaption(
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    text = stringResource(presentation.activity?.label() ?: presentation.readiness.summary()),
                )
            }
        },
        leadingContent = { PosatoIcon(PosatoIcons.Mac, null) },
        trailingContent = { PosatoIcon(if (expanded) PosatoIcons.ChevronUp else PosatoIcons.ChevronDown, null) },
        controlId = "mac_setup_row",
    )
}

/** Open at login: disabled while a change runs, and saying so when the change did not take. */
@Composable
internal fun LoginItemRow(
    presentation: MacSetupPresentation,
    checked: Boolean,
    running: Boolean,
    onChange: (Boolean) -> Unit,
) {
    PosatoSwitchRow(
        checked = checked,
        onCheckedChange = onChange,
        enabled = !running && !presentation.loginItemChanging,
        supportingContent = {
            val caption = when {
                presentation.loginItemChanging -> Res.string.presence_login_item_changing
                presentation.loginItemFailed -> Res.string.presence_login_item_failed
                else -> Res.string.presence_login_item_supporting
            }
            PosatoCaption(stringResource(caption), modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        },
    ) {
        Text(stringResource(Res.string.presence_login_item), style = MaterialTheme.typography.bodyLarge)
    }
}

/** System Settings did not open for the approval, so the way there is named instead. */
@Composable
internal fun SettingsFailure(presentation: MacSetupPresentation) {
    if (presentation.settingsFailed) {
        PosatoCaption(stringResource(Res.string.mac_setup_settings_failed), modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    }
}
