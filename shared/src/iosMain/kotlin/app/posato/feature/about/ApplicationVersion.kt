package app.posato.feature.about

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import platform.Foundation.NSBundle

@Composable
internal actual fun applicationVersion(): String? {
    return remember { NSBundle.mainBundle.objectForInfoDictionaryKey("CFBundleShortVersionString") as? String }
}
