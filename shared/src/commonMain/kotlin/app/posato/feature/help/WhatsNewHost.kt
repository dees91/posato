package app.posato.feature.help

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.posato.feature.onboarding.data.LocalSetupResult
import app.posato.feature.onboarding.data.LocalSetupStore

/**
 * Shows "What's new" once after an update. A device that finished setup in this run records the version and shows
 * nothing, so a new installation starts without the sheet. Otherwise the sheet shows when the bundle has features
 * for this system and this device last recorded an older version, or none, as a device updated from 1.8 has. The
 * record is written when the sheet shows, so a crash or a closed window does not show it again; it stays on the
 * device.
 */
@Composable
internal fun WhatsNewHost(
    help: HelpContent?,
    setupStore: LocalSetupStore,
    setUpInThisRun: Boolean,
    onOpenScreen: (String) -> Unit,
) {
    var shown by remember { mutableStateOf<HelpWhatsNew?>(null) }
    LaunchedEffect(help, setUpInThisRun) {
        val content = help ?: return@LaunchedEffect
        val current = featureVersion(content.version)
        // A record that cannot be read shows nothing, so a failing store never shows the sheet at every launch.
        val seen = (setupStore.readWhatsNewVersion() as? LocalSetupResult.Success ?: return@LaunchedEffect).value
        if (setUpInThisRun) {
            if (seen == null) setupStore.markWhatsNewVersion(current)
            return@LaunchedEffect
        }
        if (seen != null && !isOlder(seen, current)) return@LaunchedEffect
        setupStore.markWhatsNewVersion(current)
        shown = content.currentWhatsNew()
    }
    val whatsNew = shown ?: return
    val content = help ?: return
    WhatsNewSheet(
        whatsNew = whatsNew,
        help = content,
        onOpenScreen = { screen ->
            shown = null
            onOpenScreen(screen)
        },
        onDismiss = { shown = null },
    )
}

/** "1.8" is older than "1.9" and "1.10"; a version that does not parse is never older, so it shows nothing. */
private fun isOlder(
    seen: String,
    current: String,
): Boolean {
    val a = seen.split('.').map { it.toIntOrNull() ?: return false }
    val b = current.split('.').map { it.toIntOrNull() ?: return false }
    for (index in 0 until maxOf(a.size, b.size)) {
        val difference = a.getOrElse(index) { 0 } - b.getOrElse(index) { 0 }
        if (difference != 0) return difference < 0
    }
    return false
}
