package app.posato.feature.onboarding

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext

/**
 * The Open at login switch as the setup screen changes it. The system call can wait, so a change runs in [context],
 * off the window's thread; the switch stays disabled while it runs, and a change that did not take, such as one
 * waiting for approval in System Settings, is shown.
 */
@Stable
internal class MacLoginItemSwitch(
    private val item: MacLoginItem,
    private val scope: CoroutineScope,
    private val context: CoroutineContext,
) : MacLoginItem {
    var changing by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set

    override val enabled: StateFlow<Boolean> = item.enabled

    override fun setEnabled(enabled: Boolean) {
        if (changing) {
            return
        }
        changing = true
        failed = false
        scope.launch {
            try {
                withContext(context) { item.setEnabled(enabled) }
                failed = item.enabled.value != enabled
            } finally {
                changing = false
            }
        }
    }

    override fun refresh() {
        item.refresh()
    }
}
