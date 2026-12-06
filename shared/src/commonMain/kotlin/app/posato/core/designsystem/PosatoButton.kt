package app.posato.core.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

@Composable
internal fun PosatoButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: PosatoButtonStyle = PosatoButtonStyle.Primary,
    enabled: Boolean = true,
    busy: Boolean = false,
    controlId: String? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val tagged = controlId?.let { modifier.controlId(it) } ?: modifier
    if (style == PosatoButtonStyle.Quiet) {
        PosatoTextButton(onClick = onClick, modifier = tagged, enabled = enabled, busy = busy, content = content)
    } else {
        // Assistive technologies can still press a disabled control on some hosts, so the press checks it too.
        val pressable = enabled && !busy
        val press = { if (pressable) onClick() }
        PosatoFilledButton(onClick = press, style = style, modifier = tagged, enabled = pressable, busy = busy, content = content)
    }
}

@Composable
private fun RowScope.BusyContent(
    busy: Boolean,
    content: @Composable RowScope.() -> Unit,
) {
    if (busy) {
        PosatoActivityIndicator(Modifier.size(BusyIndicatorSize), color = LocalContentColor.current)
        Spacer(Modifier.width(PosatoSpace.Small))
    }
    content()
}

private val BusyIndicatorSize = 16.dp

@Composable
private fun PosatoFilledButton(
    onClick: () -> Unit,
    style: PosatoButtonStyle,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    busy: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    val palette = MaterialTheme.colorScheme
    val container = when (style) {
        PosatoButtonStyle.Primary -> palette.primary
        PosatoButtonStyle.Destructive -> palette.error
        PosatoButtonStyle.Secondary, PosatoButtonStyle.Quiet, PosatoButtonStyle.Compact -> PosatoControlDefaults.Transparent
    }
    val foreground = when (style) {
        PosatoButtonStyle.Primary -> palette.onPrimary
        PosatoButtonStyle.Destructive -> palette.onError
        PosatoButtonStyle.Quiet -> palette.primary
        PosatoButtonStyle.Secondary, PosatoButtonStyle.Compact -> palette.onSurface
    }
    val border = when (style) {
        PosatoButtonStyle.Secondary, PosatoButtonStyle.Compact -> BorderStroke(PosatoSpace.Hairline, palette.outlineVariant)
        PosatoButtonStyle.Primary, PosatoButtonStyle.Quiet, PosatoButtonStyle.Destructive -> null
    }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val keyboardFocused by interaction.collectIsKeyboardFocusedAsState()
    Button(
        modifier = modifier.heightIn(min = PosatoSize.Control)
            .graphicsLayer { alpha = if (pressed && !platformUsesMaterialRipple) PosatoControlDefaults.PRESSED_ALPHA else 1f }
            .keyboardFocusRing({ keyboardFocused && !platformUsesMaterialRipple }, palette.primary, MaterialTheme.shapes.medium),
        onClick = onClick,
        enabled = enabled,
        shape = MaterialTheme.shapes.medium,
        elevation = null,
        border = border,
        interactionSource = interaction,
        colors = ButtonDefaults.buttonColors(
            containerColor = container,
            contentColor = foreground,
            disabledContainerColor = container.copy(alpha = container.alpha * PosatoControlDefaults.DISABLED_ALPHA),
            disabledContentColor = foreground.copy(alpha = foreground.alpha * PosatoControlDefaults.DISABLED_ALPHA),
        ),
        contentPadding = if (style == PosatoButtonStyle.Compact) PosatoControlDefaults.CompactPadding else PosatoControlDefaults.ContentPadding,
    ) {
        BusyContent(busy, content)
    }
}

/**
 * A text-only action. Its label sits on the content edge like the text around it: there is no container and no
 * side padding, the label dims while pressed, and keyboard focus underlines it. A [destructive] action reads in the
 * error color, as iOS lists a delete at the foot of an editor.
 */
@Composable
internal fun PosatoTextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    busy: Boolean = false,
    destructive: Boolean = false,
    controlId: String? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val tagged = controlId?.let { modifier.controlId(it) } ?: modifier
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val keyboardFocused by interaction.collectIsKeyboardFocusedAsState()
    val color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    Row(
        modifier = tagged.heightIn(min = PosatoSize.Control).widthIn(min = PosatoSize.Control)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled && !busy, role = Role.Button) {
                if (enabled && !busy) onClick()
            }
            .graphicsLayer {
                alpha = when {
                    !enabled || busy -> PosatoControlDefaults.DISABLED_ALPHA
                    pressed -> PosatoControlDefaults.PRESSED_ALPHA
                    else -> 1f
                }
            }
            .drawBehind {
                if (keyboardFocused) {
                    val stroke = PosatoSpace.Hairline.toPx() * 2
                    val y = size.height - PosatoSpace.Small.toPx()
                    drawLine(color, Offset(0f, y), Offset(size.width, y), stroke)
                }
            },
        horizontalArrangement = Arrangement.spacedBy(PosatoSpace.Small, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val style = if (platformUsesCupertinoChrome) PosatoTypography.BarAction else MaterialTheme.typography.labelLarge
        CompositionLocalProvider(LocalContentColor provides color, LocalTextStyle provides style) {
            BusyContent(busy, content)
        }
    }
}

@Preview(name = "Button styles", widthDp = 390)
@Preview(name = "Button styles · dark", widthDp = 390, uiMode = 0x20)
@Composable
private fun PosatoButtonPreview() {
    PosatoComponentPreview {
        PosatoButtonStyle.entries.forEach { style ->
            PosatoActionRow {
                PosatoButton(onClick = {}, style = style) { Text(style.name) }
                PosatoButton(onClick = {}, style = style, enabled = false) { Text("Disabled") }
            }
        }
    }
}
