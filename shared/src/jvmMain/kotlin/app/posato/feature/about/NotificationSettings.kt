package app.posato.feature.about

import androidx.compose.runtime.Composable
import java.io.IOException

/** On the Mac, System Settings' Notifications page; Linux and Windows notices have no Posato page to open. */
@Composable
internal actual fun rememberNotificationSettingsOpener(): (() -> Unit)? {
    return if (System.getProperty("os.name").orEmpty().startsWith("Mac")) ::openNotificationSettings else null
}

private fun openNotificationSettings() {
    try {
        ProcessBuilder("/usr/bin/open", NOTIFICATION_SETTINGS).start()
    } catch (_: IOException) {
        // System Settings stays closed; the switch's caption still says where notifications are turned on.
    }
}

private const val NOTIFICATION_SETTINGS = "x-apple.systempreferences:com.apple.Notifications-Settings.extension"
