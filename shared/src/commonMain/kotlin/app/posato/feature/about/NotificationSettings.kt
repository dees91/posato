package app.posato.feature.about

import androidx.compose.runtime.Composable

/**
 * Opens the system's notification settings for Posato, where notifications that were turned off can be turned on
 * again; null where the system has no such page to open.
 */
@Composable
internal expect fun rememberNotificationSettingsOpener(): (() -> Unit)?
