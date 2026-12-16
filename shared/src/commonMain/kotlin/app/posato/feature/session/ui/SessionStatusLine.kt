package app.posato.feature.session.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import app.posato.core.designsystem.PosatoCaption
import app.posato.core.designsystem.PosatoSpace

/**
 * A website's name with its status, such as "Open until 10:35", beside it when both fit on one line and below it
 * otherwise. A name that fits the row keeps one line, so a long translation or a larger text size moves the status
 * down instead of breaking the name inside a word. A name wider than the whole row wraps at the row's width and is
 * never cut short, so two long names that differ only at the end stay distinguishable before a choice spends the
 * website's daily limit.
 */
@Composable
internal fun SessionStatusLine(
    name: String,
    status: String?,
    modifier: Modifier = Modifier,
) {
    Layout(
        content = {
            Text(name, style = MaterialTheme.typography.bodyMedium)
            status?.let { PosatoCaption(it) }
        },
        modifier = modifier,
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val namePlaceable = measurables[0].measure(loose)
        val statusMeasurable = measurables.getOrNull(1)
        if (statusMeasurable == null) {
            return@Layout layout(constraints.constrainWidth(namePlaceable.width), constraints.constrainHeight(namePlaceable.height)) {
                namePlaceable.placeRelative(0, 0)
            }
        }
        val gap = PosatoSpace.Medium.roundToPx()
        val statusWidth = statusMeasurable.maxIntrinsicWidth(Constraints.Infinity)
        val nameWidth = measurables[0].maxIntrinsicWidth(Constraints.Infinity)
        val besideWidth = nameWidth + gap + statusWidth
        if (!constraints.hasBoundedWidth || besideWidth <= constraints.maxWidth) {
            val statusPlaceable = statusMeasurable.measure(loose.copy(maxWidth = statusWidth))
            val width = constraints.constrainWidth(if (constraints.hasBoundedWidth) constraints.maxWidth else besideWidth)
            val height = constraints.constrainHeight(maxOf(namePlaceable.height, statusPlaceable.height))
            layout(width, height) {
                namePlaceable.placeRelative(0, 0)
                statusPlaceable.placeRelative(width - statusPlaceable.width, 0)
            }
        } else {
            val statusPlaceable = statusMeasurable.measure(loose)
            val below = namePlaceable.height + PosatoSpace.Tiny.roundToPx()
            val width = constraints.constrainWidth(maxOf(namePlaceable.width, statusPlaceable.width))
            layout(width, constraints.constrainHeight(below + statusPlaceable.height)) {
                namePlaceable.placeRelative(0, 0)
                statusPlaceable.placeRelative(0, below)
            }
        }
    }
}
