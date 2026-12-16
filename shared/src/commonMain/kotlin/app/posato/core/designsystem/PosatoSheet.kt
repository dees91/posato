package app.posato.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign

/**
 * Choices about one item that need more room than an alert, with the slots of a dialog: the system sheet on iOS and
 * iPadOS, and a dialog drawn in the app's palette elsewhere (DESIGN.md, Release 1.6 website windows). While
 * [dismissEnabled] is false, as during a save, the iOS sheet cannot be pulled down; [onDismissRequest] decides
 * whether a tap outside the dialog closes it.
 */
@Composable
internal fun PosatoSheet(
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: @Composable () -> Unit,
    dismissEnabled: Boolean = true,
) {
    PlatformSheet(onDismissRequest, title, text, confirmButton, dismissButton, dismissEnabled)
}

/** The host's own sheet where it has one, otherwise a dialog. */
@Composable
internal expect fun PlatformSheet(
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: @Composable () -> Unit,
    dismissEnabled: Boolean,
)

/**
 * The inside of a system sheet: the title centred under the grabber, the content, then the actions in the dialog's
 * order, scrolling only when larger text needs more than the sheet's height.
 */
@Composable
internal fun SheetLayout(
    title: @Composable () -> Unit,
    text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: @Composable () -> Unit,
) {
    val scroll = rememberScrollState()
    Column(
        Modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            // Scrolling takes the drag only when the content overflows; otherwise a drag on the content pulls the sheet
            // down, as on any system sheet (observed 2026-12-15: with scrolling always on, only the grabber did).
            .verticalScroll(scroll, enabled = scroll.canScrollForward || scroll.canScrollBackward)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
            .padding(horizontal = PosatoBarInset, vertical = PosatoSpace.Section),
        verticalArrangement = Arrangement.spacedBy(PosatoSpace.Section),
    ) {
        ProvideTextStyle(PosatoTypography.BarTitle.copy(textAlign = TextAlign.Center)) {
            Column(Modifier.fillMaxWidth().semantics { heading() }, horizontalAlignment = Alignment.CenterHorizontally) { title() }
        }
        ProvideTextStyle(MaterialTheme.typography.bodyMedium) { text() }
        PosatoActionRow {
            dismissButton()
            confirmButton()
        }
    }
}
