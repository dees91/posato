package app.posato.core.designsystem

import androidx.compose.foundation.LocalIndication
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.window.ComposeUIViewController
import kotlinx.coroutines.delay
import platform.UIKit.UIAdaptivePresentationControllerDelegateProtocol
import platform.UIKit.UIModalPresentationPageSheet
import platform.UIKit.UIPresentationController
import platform.UIKit.UISheetPresentationControllerDetent
import platform.UIKit.UIViewController
import platform.UIKit.modalInPresentation
import platform.UIKit.presentationController
import platform.UIKit.sheetPresentationController
import platform.darwin.NSObject

/**
 * Presents the system sheet, with a grabber and medium and large detents, while this composable is in the
 * composition, and withdraws it when it leaves. The sheet is a second Compose view controller: it takes the theme of
 * the screen below and always draws the latest slots, so a choice or a busy button shows at once. Pulling it down
 * counts as [onDismissRequest]; while [dismissEnabled] is false the sheet stays. When UIKit cannot present the sheet,
 * as while another presentation is under way, the same content opens as a dialog drawn in the app instead.
 */
@Composable
internal actual fun PlatformSheet(
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: @Composable () -> Unit,
    dismissEnabled: Boolean,
) {
    val latestDismiss by rememberUpdatedState(onDismissRequest)
    val presentation = remember { SheetPresentation() }
    if (presentation.drawn) {
        AlertDialog(onDismissRequest = onDismissRequest, title = title, text = text, confirmButton = confirmButton, dismissButton = dismissButton)
        return
    }
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val shapes = MaterialTheme.shapes
    val contentColor = LocalContentColor.current
    val minimumSize = LocalMinimumInteractiveComponentSize.current
    val indication = LocalIndication.current
    val ripple = LocalRippleConfiguration.current
    // The sheet's composition reads this state, so every recomposition here reaches it with the current slots.
    val body by rememberUpdatedState<@Composable () -> Unit> {
        CompositionLocalProvider(LocalContentColor provides contentColor, LocalMinimumInteractiveComponentSize provides minimumSize) {
            MaterialTheme(colorScheme = colors, typography = typography, shapes = shapes) {
                CompositionLocalProvider(LocalIndication provides indication, LocalRippleConfiguration provides ripple) {
                    SheetLayout(title, text, confirmButton, dismissButton)
                }
            }
        }
    }
    LaunchedEffect(presentation) {
        delay(PRESENTATION_CHECK_MILLIS)
        if (!presentation.closed && presentation.controller?.presentingViewController == null) presentation.drawn = true
    }
    DisposableEffect(presentation) {
        val controller = ComposeUIViewController { body() }
        presentation.controller = controller
        controller.view.backgroundColor = colors.surface.toUIColor()
        controller.modalPresentationStyle = UIModalPresentationPageSheet
        controller.sheetPresentationController?.let { sheet ->
            sheet.detents = listOf(UISheetPresentationControllerDetent.mediumDetent(), UISheetPresentationControllerDetent.largeDetent())
            sheet.prefersGrabberVisible = true
        }
        val delegate = SheetDismissal {
            presentation.closed = true
            latestDismiss()
        }
        // UIKit keeps its delegate weakly, so the presentation holds it for as long as the sheet is up.
        presentation.delegate = delegate
        controller.presentationController?.delegate = delegate
        val presenter = topViewController()
        if (presenter == null) {
            presentation.drawn = true
        } else {
            presenter.presentViewController(controller, animated = true, completion = null)
        }
        onDispose {
            presentation.closed = true
            if (controller.presentingViewController != null && !controller.isBeingDismissed()) {
                controller.dismissViewControllerAnimated(true, completion = null)
            }
        }
    }
    SideEffect { presentation.controller?.modalInPresentation = !dismissEnabled }
}

/** One presentation of the system sheet: its controller and delegate, and whether it fell back to a dialog. */
private class SheetPresentation {
    var controller: UIViewController? = null
    var delegate: SheetDismissal? = null
    var closed = false
    var drawn by mutableStateOf(false)
}

/** Reports a sheet the person pulled down, which UIKit closes without the app's help. */
private class SheetDismissal(
    private val onDismissed: () -> Unit,
) : NSObject(),
    UIAdaptivePresentationControllerDelegateProtocol {
    override fun presentationControllerDidDismiss(presentationController: UIPresentationController) {
        onDismissed()
    }
}

private const val PRESENTATION_CHECK_MILLIS = 1_000L
