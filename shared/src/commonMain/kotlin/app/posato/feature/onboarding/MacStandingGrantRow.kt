package app.posato.feature.onboarding

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import app.posato.core.designsystem.PosatoCaption
import app.posato.core.designsystem.PosatoSwitchRow
import app.posato.generated.resources.Res
import app.posato.generated.resources.mac_standing_grant
import app.posato.generated.resources.mac_standing_grant_blocked
import app.posato.generated.resources.mac_standing_grant_changing
import app.posato.generated.resources.mac_standing_grant_failed
import app.posato.generated.resources.mac_standing_grant_supporting
import app.posato.generated.resources.mac_standing_grant_unknown
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun StandingGrantRow(
    presentation: MacSetupPresentation,
    running: Boolean,
    sessionBlocks: Boolean,
    onChange: (Boolean) -> Unit,
) {
    val state = presentation.standingGrant
    if (state == null || state == MacStandingGrantState.UNSUPPORTED) {
        return
    }
    val known = state != MacStandingGrantState.UNKNOWN
    PosatoSwitchRow(
        checked = state == MacStandingGrantState.ON,
        onCheckedChange = onChange,
        enabled = known && !running && !sessionBlocks && !presentation.standingGrantChanging,
        supportingContent = {
            PosatoCaption(
                stringResource(
                    when {
                        presentation.standingGrantChanging -> Res.string.mac_standing_grant_changing
                        sessionBlocks -> Res.string.mac_standing_grant_blocked
                        !known -> Res.string.mac_standing_grant_unknown
                        presentation.standingGrantFailed -> Res.string.mac_standing_grant_failed
                        else -> Res.string.mac_standing_grant_supporting
                    },
                ),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        },
        controlId = "mac_standing_grant",
    ) {
        Text(stringResource(Res.string.mac_standing_grant), style = MaterialTheme.typography.bodyLarge)
    }
}
