package app.posato.feature.sync.mailbox

/**
 * Saves the account-wide CloudKit subscription of the workspace zone, whose silent pushes start an exchange on every
 * Apple device of the account (`SYNC-028`, ADR 0007 amendment). The subscription has one fixed identifier, so a save
 * from any device is the same subscription and a repeated save changes nothing. It carries no workspace data.
 */
internal fun interface ZoneSubscriptionPort {
    /** True once the subscription is saved; false when it could not be, such as before the zone exists. */
    suspend fun ensure(): Boolean

    companion object {
        val None: ZoneSubscriptionPort = ZoneSubscriptionPort { false }
    }
}
