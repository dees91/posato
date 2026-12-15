package app.posato.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.AnchoredDraggableDefaults
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.DraggableAnchors
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.anchoredDraggable
import androidx.compose.foundation.gestures.animateTo
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.roundToInt

private enum class SwipeState {
    Closed,
    Open,
}

/** The swipe rows of one list, so that something else in the list, such as a row's menu, can close an open one. */
@Stable
internal class PosatoSwipeGroup {
    private val closers = mutableSetOf<() -> Unit>()

    fun closeAll() {
        closers.toList().forEach { close -> close() }
    }

    fun register(close: () -> Unit) {
        closers += close
    }

    fun unregister(close: () -> Unit) {
        closers -= close
    }
}

/**
 * A list row that slides left under the finger to reveal its actions, as Mail and Messages rows do. A fling settles
 * it open or closed, a tap on the open row closes it, and screen readers reach the same actions from the row itself.
 * A row in a [group] closes when the group closes its rows.
 */
@Composable
internal fun PosatoSwipeRow(
    actions: List<PosatoSwipeAction>,
    modifier: Modifier = Modifier,
    group: PosatoSwipeGroup? = null,
    content: @Composable (rowActions: List<CustomAccessibilityAction>) -> Unit,
) {
    val openOffset = -with(LocalDensity.current) { SwipeActionWidth.toPx() } * actions.size
    val state = remember { AnchoredDraggableState(SwipeState.Closed) }
    LaunchedEffect(openOffset) {
        state.updateAnchors(
            DraggableAnchors {
                SwipeState.Closed at 0f
                if (actions.isNotEmpty()) SwipeState.Open at openOffset
            },
        )
    }
    val scope = rememberCoroutineScope()
    val close: () -> Unit = remember(state, scope) { { scope.launch { state.animateTo(SwipeState.Closed) } } }
    if (group != null) {
        DisposableEffect(group, close) {
            group.register(close)
            onDispose { group.unregister(close) }
        }
    }
    val rowActions = actions.filter { it.enabled }.map { action ->
        CustomAccessibilityAction(action.label) {
            action.onClick()
            true
        }
    }
    val revealed = state.targetValue == SwipeState.Open || state.currentValue == SwipeState.Open
    Box(modifier.fillMaxWidth().height(IntrinsicSize.Min).clipToBounds()) {
        Row(
            Modifier.matchParentSize().then(if (revealed) Modifier else Modifier.clearAndSetSemantics {}),
            horizontalArrangement = Arrangement.End,
        ) {
            actions.forEach { action ->
                SwipeActionButton(action, revealed) {
                    close()
                    action.onClick()
                }
            }
        }
        Box(
            Modifier.offset { IntOffset(state.offset.takeUnless { it.isNaN() }?.roundToInt() ?: 0, 0) }
                .anchoredDraggable(state, Orientation.Horizontal, flingBehavior = AnchoredDraggableDefaults.flingBehavior(state))
                .background(MaterialTheme.colorScheme.surface),
        ) {
            content(rowActions)
            if (revealed) {
                Box(
                    Modifier.matchParentSize().clearAndSetSemantics {}
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { close() },
                )
            }
        }
    }
}

@Composable
private fun SwipeActionButton(
    action: PosatoSwipeAction,
    revealed: Boolean,
    onClick: () -> Unit,
) {
    val palette = MaterialTheme.colorScheme
    Box(
        Modifier.width(SwipeActionWidth).fillMaxHeight()
            .let { base -> action.controlId?.let { base.controlId(it) } ?: base }
            .background(if (action.destructive) palette.error else palette.primary)
            .graphicsLayer { alpha = if (action.enabled) 1f else PosatoControlDefaults.DISABLED_ALPHA }
            .focusProperties { canFocus = revealed && action.enabled }
            .clickable(enabled = action.enabled) { if (action.enabled) onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            action.label,
            modifier = Modifier.padding(horizontal = SwipeLabelInset),
            color = if (action.destructive) palette.onError else palette.onPrimary,
            style = swipeLabelStyle(action.label),
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * The label style, smaller when a word of [label] would not fit the action's width, so a label wraps between words.
 * It shrinks to three quarters of its size at most; a word still too wide after that breaks inside.
 */
@Composable
private fun swipeLabelStyle(label: String): TextStyle {
    val style = MaterialTheme.typography.labelLarge
    val measurer = rememberTextMeasurer()
    val available = with(LocalDensity.current) { (SwipeActionWidth - SwipeLabelInset * 2).toPx() }
    return remember(label, style, available, measurer) {
        val widest = label.split(' ').maxOf { word -> measurer.measure(word, style, softWrap = false, maxLines = 1).size.width }
        if (widest <= available) style else style.copy(fontSize = style.fontSize * max(available / widest, MIN_LABEL_SCALE))
    }
}

private val SwipeActionWidth = 84.dp
private val SwipeLabelInset = 4.dp
private const val MIN_LABEL_SCALE = 0.75f
