package app.posato.feature.sync.bootstrap

import app.posato.feature.sync.domain.WorkspaceId
import app.posato.feature.sync.mailbox.ZoneSubscriptionPort

/**
 * Saves the zone subscription after the first completed pass of each workspace in this process, and again after a
 * pass that follows a failed save. A workspace linked anew, also after a removal, saves it again, so a subscription
 * lost with its zone comes back without a restart.
 */
internal class ZoneSubscriptionUpkeep(
    private val port: ZoneSubscriptionPort,
) {
    private var subscribed: WorkspaceId? = null

    suspend fun afterCompletedPass(workspaceId: WorkspaceId) {
        if (subscribed == workspaceId) return
        if (port.ensure()) subscribed = workspaceId
    }
}
