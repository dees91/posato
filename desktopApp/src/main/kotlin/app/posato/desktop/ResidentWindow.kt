package app.posato.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.ApplicationScope
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowState
import androidx.compose.ui.window.rememberWindowState
import app.posato.ApplicationNavigation
import app.posato.desktop.resident.FirstCloseMarker
import app.posato.desktop.resident.LOADING_MENU
import app.posato.desktop.resident.StatusMenuRefreshEffect
import app.posato.desktop.resident.windowRequestOf
import app.posato.desktop.update.MacUpdateSettings
import app.posato.desktop.update.MacUpdater
import app.posato.desktop.update.UpdaterController
import app.posato.di.DesktopApplicationComponents
import app.posato.feature.about.ApplicationUpdates
import app.posato.feature.presence.DesktopPresence
import app.posato.feature.presence.PresenceCopy
import app.posato.feature.presence.PresenceMenu
import app.posato.feature.presence.quitPromptFor
import app.posato.feature.update.loadUpdaterCopy
import kotlinx.coroutines.launch
import java.awt.Desktop
import java.awt.Dimension
import java.awt.desktop.AppReopenedListener
import java.awt.desktop.QuitResponse

@Stable
internal class ResidentWindow(
    initiallyVisible: Boolean
) {
    var visible by mutableStateOf(initiallyVisible)
        private set

    fun show() {
        visible = true
        MacPresenceNative.setMainWindowVisible(true)
    }

    fun hide() {
        visible = false
    }
}

/**
 * The quit confirmation that is open: Command-Q, the menu's Quit, and the first close's Quit each ask once, and a quit
 * requested while the question is open is dropped rather than asked again after Keep. Used on the main thread only.
 */
internal class QuitConfirmation {
    private var open = false

    suspend fun confirm(ask: suspend () -> Boolean): Boolean {
        if (open) return false
        open = true
        return try {
            ask()
        } finally {
            open = false
        }
    }
}

@Composable
internal fun ApplicationScope.MacResidentPosato(
    graph: DesktopApplicationComponents,
    updater: UpdaterController,
    copy: PresenceCopy,
    firstClose: FirstCloseMarker,
    launchedAtLogin: Boolean,
) {
    val presence = graph.presence
    val window = remember { ResidentWindow(!launchedAtLogin) }
    val menu by presence.menu.collectAsState(LOADING_MENU)
    var powerOffEpochMillis by remember { mutableStateOf<Long?>(null) }
    var updates by remember { mutableStateOf<ApplicationUpdates?>(null) }
    val scope = rememberCoroutineScope()
    val quitPrompt = remember { QuitConfirmation() }
    val confirmQuit: suspend () -> Boolean = {
        quitPrompt.confirm { confirmsQuit(copy, quitPromptFor(menu, powerOffEpochMillis, System.currentTimeMillis())) }
    }
    val confirmSystemQuit: suspend () -> Boolean = {
        quitPrompt.confirm {
            val systemTermination = listOfNotNull(powerOffEpochMillis, MacUpdater.takeRelaunchRequest()).maxOrNull()
            confirmsQuit(copy, quitPromptFor(menu, systemTermination, System.currentTimeMillis()))
        }
    }
    val quit: suspend () -> Unit = { if (confirmQuit()) exitApplication() }
    LaunchedEffect(Unit) { presence.runWhileResident() }
    LaunchedEffect(Unit) {
        MacPresenceNative.start(copy.closeWindow)
        if (MacUpdater.start(updater, loadUpdaterCopy())) updates = MacUpdateSettings
    }
    LaunchedEffect(window.visible) { MacPresenceNative.setMainWindowVisible(window.visible) }
    val linkRequests by MacLinks.windowRequests.collectAsState()
    LaunchedEffect(linkRequests) { if (linkRequests > 0) window.show() }
    StatusMenuEffects(presence, copy, menu, window, onPowerOff = { powerOffEpochMillis = it }, onQuit = quit)
    ApplicationEventsEffect(window, onQuitRequest = { response ->
        scope.launch { if (confirmSystemQuit()) response.performQuit() else response.cancelQuit() }
    })
    val navigation = remember { ApplicationNavigation() }
    val windowState = rememberWindowState(width = 1060.dp, height = 780.dp)
    if (window.visible) {
        PosatoWindow(graph, windowState, navigation, updates, onCloseRequest = {
            scope.launch {
                when (firstCloseChoice(menu, copy, firstClose)) {
                    FirstCloseChoice.HIDE -> window.hide()
                    FirstCloseChoice.QUIT -> quit()
                }
            }
        })
    }
}

@Composable
private fun StatusMenuEffects(
    presence: DesktopPresence,
    copy: PresenceCopy,
    menu: PresenceMenu,
    window: ResidentWindow,
    onPowerOff: (Long) -> Unit,
    onQuit: suspend () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val latestQuit by rememberUpdatedState(onQuit)
    val latestPowerOff by rememberUpdatedState(onPowerOff)
    StatusMenuRefreshEffect(menu, copy, ticking = menuOpen, publish = MacPresenceNative::updateMenu)
    LaunchedEffect(Unit) {
        MacPresenceEvents.menuEvents.collect { event ->
            when (event) {
                PresenceEvent.MENU_OPENED -> {
                    menuOpen = true
                    launch { presence.onMenuOpened() }
                }

                PresenceEvent.MENU_CLOSED -> {
                    menuOpen = false
                }

                PresenceEvent.POWER_OFF -> {
                    latestPowerOff(System.currentTimeMillis())
                }
            }
        }
    }
    LaunchedEffect(Unit) {
        MacPresenceEvents.menuActions.collect { code ->
            val action = PresenceMenuActionId.of(code) ?: return@collect
            handleMenuAction(action, presence, window, latestQuit)
        }
    }
}

private suspend fun handleMenuAction(
    action: PresenceMenuActionId,
    presence: DesktopPresence,
    window: ResidentWindow,
    quit: suspend () -> Unit,
) {
    if (action == PresenceMenuActionId.QUIT) return quit()
    window.show()
    windowRequestOf(action)?.let(presence::request)
}

@Composable
private fun ApplicationEventsEffect(
    window: ResidentWindow,
    onQuitRequest: (QuitResponse) -> Unit,
) {
    val latestQuitRequest by rememberUpdatedState(onQuitRequest)
    DisposableEffect(Unit) {
        val desktop = Desktop.getDesktop()
        desktop.setQuitHandler { _, response -> latestQuitRequest(response) }
        desktop.addAppEventListener(AppReopenedListener { window.show() })
        onDispose { desktop.setQuitHandler(null) }
    }
}

@Composable
private fun PosatoWindow(
    graph: DesktopApplicationComponents,
    state: WindowState,
    navigation: ApplicationNavigation,
    updates: ApplicationUpdates?,
    onCloseRequest: () -> Unit,
) {
    var highContrast by remember { mutableStateOf(false) }
    val backInput = remember { MacBackInput() }
    Window(onCloseRequest = onCloseRequest, title = "Posato", state = state, onPreviewKeyEvent = backInput::onKeyEvent) {
        SideEffect {
            this.window.rootPane.putClientProperty("apple.awt.fullWindowContent", true)
            this.window.rootPane.putClientProperty("apple.awt.transparentTitleBar", true)
            this.window.rootPane.putClientProperty("apple.awt.windowTitleVisible", false)
            // A height floor keeps the window from shrinking to its toolbar, and enlarges a remembered size below it.
            this.window.minimumSize = Dimension(MINIMUM_WINDOW_WIDTH, MINIMUM_WINDOW_HEIGHT)
        }
        WindowChrome(this.window, state.placement == WindowPlacement.Fullscreen, onContrastChange = { highContrast = it })
        MacBackInputEffect(backInput)
        graph.application.Content(
            highContrast = highContrast,
            onAnnouncement = MacWindow::announce,
            updates = updates,
            hostsSession = false,
            windowRequests = graph.presence.windowRequests,
            navigation = navigation,
        )
    }
}

private const val MINIMUM_WINDOW_WIDTH: Int = 614
private const val MINIMUM_WINDOW_HEIGHT: Int = 480
