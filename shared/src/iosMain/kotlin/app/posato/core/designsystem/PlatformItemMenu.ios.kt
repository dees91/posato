package app.posato.core.designsystem

import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.viewinterop.UIKitInteropProperties
import androidx.compose.ui.viewinterop.UIKitView
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSSelectorFromString
import platform.Foundation.setValue
import platform.UIKit.UIAction
import platform.UIKit.UIButton
import platform.UIKit.UIButtonTypeSystem
import platform.UIKit.UIColor
import platform.UIKit.UIContextMenuConfigurationElementOrderFixed
import platform.UIKit.UIControlEventMenuActionTriggered
import platform.UIKit.UIControlStateNormal
import platform.UIKit.UIImage
import platform.UIKit.UIImageSymbolConfiguration
import platform.UIKit.UIImageSymbolWeightMedium
import platform.UIKit.UIMenu
import platform.UIKit.UIMenuElement
import platform.UIKit.UIMenuElementAttributesDestructive
import platform.UIKit.UIMenuElementAttributesDisabled
import platform.UIKit.UIMenuOptionsDisplayInline
import platform.UIKit.accessibilityLabel

@OptIn(ExperimentalForeignApi::class, ExperimentalComposeUiApi::class)
@Composable
internal actual fun PlatformItemMenu(
    label: String,
    items: List<PosatoMenuItem>,
    onOpen: () -> Unit,
    modifier: Modifier,
    controlId: String?,
) {
    val tint = MaterialTheme.colorScheme.primary.toUIColor()
    val opened = rememberUpdatedState(onOpen)
    NativeButtonHost(
        modifier = modifier.size(PosatoSize.Control),
        configure = { button ->
            val configuration = UIImageSymbolConfiguration.configurationWithPointSize(MENU_SYMBOL_POINTS, UIImageSymbolWeightMedium)
            button.setImage(UIImage.systemImageNamed("ellipsis.circle", configuration), UIControlStateNormal)
            button.showsMenuAsPrimaryAction = true
            button.preferredMenuElementOrder = UIContextMenuConfigurationElementOrderFixed
            button.addAction(UIAction.actionWithHandler { _ -> opened.value() }, UIControlEventMenuActionTriggered)
        },
        update = { button ->
            button.tintColor = tint
            button.accessibilityLabel = label
            // Kotlin exposes no accessibilityIdentifier on UIButton, and a cast to its protocol fails at run time, so the
            // identifier is set by key.
            button.setValue(controlId, forKey = "accessibilityIdentifier")
            button.menu = UIMenu.menuWithChildren(items.toMenuElements())
        },
    )
}

/** The items as menu elements; each group after the first is an inline menu, which the system sets apart with a gap. */
private fun List<PosatoMenuItem>.toMenuElements(): List<UIMenuElement> {
    if (none { it.startsGroup }) return map { it.toAction() }
    val groups = mutableListOf<MutableList<PosatoMenuItem>>()
    forEach { item -> if (item.startsGroup || groups.isEmpty()) groups += mutableListOf(item) else groups.last() += item }
    return groups.map { group -> UIMenu.menuWithTitle("", null, null, UIMenuOptionsDisplayInline, group.map { it.toAction() }) }
}

private fun PosatoMenuItem.toAction(): UIAction {
    val action = UIAction.actionWithTitle(title, symbol?.let { UIImage.systemImageNamed(it.systemName) }, controlId) { _ -> onClick() }
    action.attributes = when {
        !enabled -> UIMenuElementAttributesDisabled
        destructive -> UIMenuElementAttributesDestructive
        else -> 0u
    }
    detail?.let { action.subtitle = it }
    if (controlId != null && action.respondsToSelector(NSSelectorFromString("setAccessibilityIdentifier:"))) {
        action.setValue(controlId, forKey = "accessibilityIdentifier")
    }
    return action
}

private const val MENU_SYMBOL_POINTS = 20.0
