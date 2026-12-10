package app.posato.feature.sync.data

import app.posato.feature.sync.mailbox.ZoneSubscriptionPort
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext

/**
 * Saves the account-wide CloudKit subscription of the workspace zone (`SYNC-028`). The Swift CloudKit mailbox provider
 * implements it next to [IosCloudKitMailboxProvider]; it blocks while it waits.
 */
interface IosZoneSubscriptionProvider {
    /** True once the subscription is saved. */
    fun saveZoneSubscription(): Boolean
}

/** The zone subscription saved through the app's own CloudKit provider, off the caller's thread. */
internal class IosZoneSubscription(
    private val provider: IosZoneSubscriptionProvider?,
) : ZoneSubscriptionPort {
    override suspend fun ensure(): Boolean {
        val saver = provider ?: return false
        return withContext(Dispatchers.IO) { saver.saveZoneSubscription() }
    }
}
