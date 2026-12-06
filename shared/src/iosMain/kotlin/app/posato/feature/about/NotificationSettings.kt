package app.posato.feature.about

import androidx.compose.runtime.Composable
import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationOpenNotificationSettingsURLString

@Composable
internal actual fun rememberNotificationSettingsOpener(): (() -> Unit)? {
    return ::openNotificationSettings
}

private fun openNotificationSettings() {
    val url = NSURL.URLWithString(UIApplicationOpenNotificationSettingsURLString) ?: return
    UIApplication.sharedApplication.openURL(url, emptyMap<Any?, Any?>(), null)
}
