package app.posato.feature.about

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

@Composable
internal actual fun applicationVersion(): String? {
    return remember { System.getProperty("jpackage.app-version") }
}
