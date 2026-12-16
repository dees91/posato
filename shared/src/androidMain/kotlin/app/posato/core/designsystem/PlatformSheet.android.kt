package app.posato.core.designsystem

import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable

@Composable
internal actual fun PlatformSheet(
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: @Composable () -> Unit,
    dismissEnabled: Boolean,
) {
    AlertDialog(onDismissRequest = onDismissRequest, title = title, text = text, confirmButton = confirmButton, dismissButton = dismissButton)
}
