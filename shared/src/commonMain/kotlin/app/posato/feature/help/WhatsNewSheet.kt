package app.posato.feature.help

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.window.Dialog
import app.posato.core.designsystem.PosatoBody
import app.posato.core.designsystem.PosatoButton
import app.posato.core.designsystem.PosatoButtonStyle
import app.posato.core.designsystem.PosatoDevice
import app.posato.core.designsystem.PosatoSize
import app.posato.core.designsystem.PosatoSpace
import app.posato.core.designsystem.controlId
import app.posato.core.designsystem.platformDevice
import app.posato.generated.resources.Res
import app.posato.generated.resources.faq_read_guide
import app.posato.generated.resources.whats_new_continue
import app.posato.generated.resources.whats_new_show
import app.posato.generated.resources.whats_new_title
import org.jetbrains.compose.resources.stringResource

/**
 * "What's new" after an update (DESIGN.md, Help and what's new): a sheet on a phone and a dialog on a computer, with
 * the version, each feature's title and sentence and a quiet button to its target, and one **Continue**. A feature
 * that leads to a screen of Posato closes the sheet and opens it through [onOpenScreen].
 */
@Composable
internal fun WhatsNewSheet(
    whatsNew: HelpWhatsNew,
    help: HelpContent,
    onOpenScreen: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val content: @Composable () -> Unit = { WhatsNewContent(whatsNew, help, onOpenScreen, onDismiss) }
    if (platformDevice() in setOf(PosatoDevice.Mac, PosatoDevice.Linux, PosatoDevice.Windows)) {
        Dialog(onDismissRequest = onDismiss) {
            Surface(
                modifier = Modifier.widthIn(max = PosatoSize.Content).fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
            ) { content() }
        }
    } else {
        ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            content()
        }
    }
}

@Composable
private fun WhatsNewContent(
    whatsNew: HelpWhatsNew,
    help: HelpContent,
    onOpenScreen: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(PosatoSpace.Section),
        verticalArrangement = Arrangement.spacedBy(PosatoSpace.Section),
    ) {
        Text(
            stringResource(Res.string.whats_new_title, whatsNew.version),
            Modifier.controlId("whats_new_title").semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
        )
        whatsNew.features.forEach { feature ->
            Column(verticalArrangement = Arrangement.spacedBy(PosatoSpace.Tiny)) {
                Text(feature.title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                PosatoBody(feature.text)
                val url = feature.guide?.let(help::guideUrl)
                val screen = feature.screen
                val id = "whats_new_feature_" + feature.id.replace('-', '_')
                if (url != null) {
                    PosatoButton(onClick = { uriHandler.openQuietly(url) }, style = PosatoButtonStyle.Quiet, controlId = id) {
                        Text(stringResource(Res.string.faq_read_guide))
                    }
                } else if (screen != null) {
                    PosatoButton(onClick = { onOpenScreen(screen) }, style = PosatoButtonStyle.Quiet, controlId = id) {
                        Text(stringResource(Res.string.whats_new_show))
                    }
                }
            }
        }
        PosatoButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth(), controlId = "whats_new_continue") {
            Text(stringResource(Res.string.whats_new_continue))
        }
    }
}
