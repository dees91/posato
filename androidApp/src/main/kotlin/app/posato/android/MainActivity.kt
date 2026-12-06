package app.posato.android

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.lifecycle.lifecycleScope
import app.posato.feature.targets.ui.loadSetNameText
import app.posato.openPosatoLink
import kotlinx.coroutines.launch

/** The window of Posato for Android. Sessions and schedules run in the guard service, so the window never hosts them. */
class MainActivity : ComponentActivity() {
    // The launchers answer the process-wide requests, so the activity recreated after a rotation, or a language or theme
    // change, completes a request its predecessor launched.
    private val folderPicker = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        ActivityRequests.folder.answer(uri?.toString())
    }

    private val documentCreator = registerForActivityResult(ActivityResultContracts.CreateDocument(PAUSE_SET_FILE_TYPE)) { uri ->
        ActivityRequests.createdDocument.answer(uri)
    }

    private val documentOpener = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        ActivityRequests.openedDocument.answer(uri)
    }

    private val grantScreen = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        ActivityRequests.grant.answer(Unit)
    }

    private val notificationRequest = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        ActivityRequests.notifications.answer(Unit)
    }

    private var disclosureDialog: AlertDialog? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        // Posato draws behind the status and navigation bars on every release, as Android 15 and later require; the
        // shared screens keep their content inside the safe drawing area.
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Before the screens build names, and again after a per-app language change recreates the activity.
        loadSetNameText()
        val app = application as PosatoAndroidApp
        GuardService.start(this)
        lifecycleScope.launch { runCatching { app.runtime.preparePauseSets() } }
        if (savedInstanceState == null) intent?.dataString?.let(::openPosatoLink)
        lifecycleScope.launch {
            ActivityRequests.disclosureText.collect { text ->
                disclosureDialog?.dismiss()
                disclosureDialog = text?.let { showDisclosure(it) }
            }
        }
        setContent {
            // The main window's test tags become resource ids, so a flow can press a control by its catalog key.
            Box(Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }) {
                app.runtime.application.Content(hostsSession = false)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.dataString?.let(::openPosatoLink)
    }

    // Rotation, size, density, and dark mode changes reach the window without recreating it (the manifest's
    // configChanges), so open pickers, grants, and dialogs keep their waiting callers; the system bars follow the mode.
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        enableEdgeToEdge()
    }

    override fun onDestroy() {
        // A recreated activity, as after a language change, shows the open disclosure again; a finishing one leaves
        // nothing to answer what is open.
        disclosureDialog?.dismiss()
        disclosureDialog = null
        if (isFinishing) ActivityRequests.abandonAll()
        super.onDestroy()
    }

    /** The folder the person picks, as the tree URI the shared folder access takes a persistable grant for. */
    suspend fun browseFolder(): String? = ActivityRequests.folder.request { front().folderPicker.launch(null) }

    /** Where the person saves an export, from the system's document picker. */
    suspend fun createDocument(fileName: String): Uri? = ActivityRequests.createdDocument.request { front().documentCreator.launch(fileName) }

    /** The file the person opens for an import; any type, since a file is recognized by its first bytes. */
    suspend fun openDocument(): Uri? = ActivityRequests.openedDocument.request { front().documentOpener.launch(arrayOf("*/*")) }

    /** Opens one grant screen and returns when the person comes back. */
    suspend fun openGrant(intent: Intent) = ActivityRequests.grant.request { front().grantScreen.launch(intent) }

    /**
     * Says what a Settings grant is for before Android opens it, as Google Play's prominent disclosure asks; true when
     * the person chooses to continue.
     */
    suspend fun disclose(
        @StringRes title: Int,
        @StringRes body: Int,
    ): Boolean {
        if (ActivityRequests.disclosure.isOpen) return false
        return try {
            ActivityRequests.disclosure.request { ActivityRequests.disclosureText.value = DisclosureText(title, body) }
        } finally {
            ActivityRequests.disclosureText.value = null
        }
    }

    suspend fun requestNotifications() {
        ActivityRequests.notifications.request { front().notificationRequest.launch(android.Manifest.permission.POST_NOTIFICATIONS) }
    }

    /** The activity in front, whose launchers are registered; a caller may still hold one that a recreation destroyed. */
    private fun front(): MainActivity = (application as PosatoAndroidApp).activity?.takeUnless(MainActivity::isDestroyed) ?: this

    private companion object {
        const val PAUSE_SET_FILE_TYPE = "application/vnd.posato.pause-sets"
    }
}

/** Shows the disclosure that is open, answered through its request. */
private fun Activity.showDisclosure(text: DisclosureText): AlertDialog {
    val night = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    val theme = if (night) android.R.style.Theme_DeviceDefault_Dialog_Alert else android.R.style.Theme_DeviceDefault_Light_Dialog_Alert
    return AlertDialog.Builder(this, theme)
        .setTitle(text.title)
        .setMessage(text.body)
        .setPositiveButton(R.string.disclosure_continue) { _, _ -> ActivityRequests.disclosure.answer(true) }
        .setNegativeButton(R.string.disclosure_not_now) { _, _ -> ActivityRequests.disclosure.answer(false) }
        .setOnCancelListener { ActivityRequests.disclosure.answer(false) }
        .show()
}
