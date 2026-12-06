package app.posato.android

import android.app.AlertDialog
import android.content.Intent
import android.provider.Settings
import android.telecom.TelecomManager
import android.view.WindowManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import app.posato.feature.targets.data.ApplicationCatalog
import app.posato.feature.targets.data.CatalogChoice
import app.posato.feature.targets.data.CatalogEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

/**
 * The apps on the home screen, by package. The launcher, Settings, the phone app, and Posato are never offered, so a
 * pause cannot cover what the person needs to leave it or to call.
 */
internal class LauncherCatalog(
    private val app: PosatoAndroidApp,
) : ApplicationCatalog {
    override suspend fun installed(): List<CatalogEntry> {
        return withContext(Dispatchers.IO) {
            val manager = app.packageManager
            val protected = protectedPackages()
            manager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
                .map { it.activityInfo.packageName to it.loadLabel(manager).toString() }
                .filter { (name, _) -> name !in protected }
                .distinctBy { it.first }
                .map { (name, label) -> CatalogEntry(name, label, name) }
                .sortedBy { it.name.lowercase() }
        }
    }

    override suspend fun choose(
        entries: List<CatalogEntry>,
        chosen: Set<String>,
    ): CatalogChoice {
        // Without an activity in front there is nowhere to show the list: a failure, never a cancel.
        val activity = app.activity?.takeUnless { it.isFinishing || it.isDestroyed } ?: return CatalogChoice.Failed
        return withContext(Dispatchers.Main) {
            suspendCancellableCoroutine { continuation ->
                val checked = BooleanArray(entries.size) { entries[it].key in chosen }
                val dialog = try {
                    AlertDialog.Builder(activity)
                        .setTitle(activity.getString(R.string.catalog_title))
                        .setMultiChoiceItems(entries.map { it.name }.toTypedArray(), checked) { _, index, isChecked -> checked[index] = isChecked }
                        .setPositiveButton(activity.getString(R.string.catalog_choose)) { _, _ ->
                            if (continuation.isActive) continuation.resume(CatalogChoice.Picked(entries.filterIndexed { index, _ -> checked[index] }))
                        }
                        .setNegativeButton(activity.getString(R.string.catalog_cancel)) { _, _ ->
                            if (continuation.isActive) continuation.resume(CatalogChoice.Cancelled)
                        }
                        .setOnCancelListener { if (continuation.isActive) continuation.resume(CatalogChoice.Cancelled) }
                        .show()
                } catch (_: WindowManager.BadTokenException) {
                    continuation.resume(CatalogChoice.Failed)
                    return@suspendCancellableCoroutine
                }
                // An activity destroyed under the list, as on a language change, removes its window without a
                // dismissal, so the list is closed first and the caller is told instead of waiting forever.
                val closeOnDestroy = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_DESTROY) dialog.dismiss() }
                activity.lifecycle.addObserver(closeOnDestroy)
                dialog.setOnDismissListener {
                    activity.lifecycle.removeObserver(closeOnDestroy)
                    if (continuation.isActive) continuation.resume(CatalogChoice.Failed)
                }
                continuation.invokeOnCancellation { dialog.dismiss() }
            }
        }
    }

    private fun protectedPackages(): Set<String> {
        val manager = app.packageManager
        val home = manager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0).map { it.activityInfo.packageName }
        val settings = manager.queryIntentActivities(Intent(Settings.ACTION_SETTINGS), 0).map { it.activityInfo.packageName }
        val dialer = app.getSystemService(TelecomManager::class.java)?.defaultDialerPackage
        return (home + settings + listOfNotNull(dialer, app.packageName)).toSet()
    }
}
