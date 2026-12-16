package app.posato.core.designsystem

import androidx.compose.ui.Modifier

/**
 * Marks a clickable control with the name of its string resource.
 * iOS and Android carry it as a test tag, off the spoken description. Desktop has no such field and publishes it as
 * the accessibility description only on a verification host, because screen readers announce that description.
 */
internal expect fun Modifier.controlId(id: String): Modifier

/**
 * [controlId] for a button that shows only an icon, which takes [label] as its description, so the icon itself gets
 * none. On desktop the id and a description would merge into one string, so a verification host publishes the label
 * as the button's text.
 */
internal expect fun Modifier.iconControlId(
    id: String,
    label: String,
): Modifier
