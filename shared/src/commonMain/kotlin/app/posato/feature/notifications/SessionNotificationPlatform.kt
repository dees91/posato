package app.posato.feature.notifications

public enum class NotificationPermission {
    NOT_DETERMINED,
    ALLOWED,
    DENIED,
}

/**
 * The device's local notification center. Nothing leaves the device: notices are scheduled and
 * posted locally, and the preference and the asked-once marker live in the device's own defaults.
 */
public interface SessionNotificationPlatform {
    public val receivedPauseNeedsResume: Boolean

    public fun permission(handler: (NotificationPermission) -> Unit)

    public fun requestPermission(handler: (NotificationPermission) -> Unit)

    public fun scheduleEnd(
        atEpochMillis: Long,
        title: String,
        body: String,
    )

    public fun cancelEnd()

    /** The daily-limit close notices (TARGETS-015); null where the device has no local notices for them. */
    public val windowCloses: WindowCloseNotifications?
        get() = null

    public fun post(
        title: String,
        body: String,
    )

    public fun isEnabled(): Boolean

    public fun setEnabled(enabled: Boolean)

    public fun wasPermissionAsked(): Boolean

    public fun markPermissionAsked()

    /**
     * Whether this device already showed another device's push notice of a pause start at or after
     * [sinceEpochMillis] (`SYNC-028`); only the iPhone receives them.
     */
    public fun remoteStartNoticeShown(
        sinceEpochMillis: Long,
        handler: (Boolean) -> Unit,
    ) {
        handler(false)
    }
}

/**
 * The notices that a daily-limit window opened on this device ended (TARGETS-015). Each is scheduled under an
 * identifier that names the window, never the website.
 */
public interface WindowCloseNotifications {
    /**
     * Whether a notice may name the minutes left. True where Posato's process stays running to keep the scheduled
     * text current until the close, as on the Mac; elsewhere the notice is scheduled without them.
     */
    public val readsAmount: Boolean

    public fun schedule(
        identifier: String,
        atEpochMillis: Long,
        title: String,
        body: String,
    )

    public fun cancel(identifier: String)
}

public object UnavailableSessionNotifications : SessionNotificationPlatform {
    override val receivedPauseNeedsResume: Boolean = false

    override fun permission(handler: (NotificationPermission) -> Unit) {
        handler(NotificationPermission.DENIED)
    }

    override fun requestPermission(handler: (NotificationPermission) -> Unit) {
        handler(NotificationPermission.DENIED)
    }

    override fun scheduleEnd(
        atEpochMillis: Long,
        title: String,
        body: String,
    ) = Unit

    override fun cancelEnd() = Unit

    override fun post(
        title: String,
        body: String,
    ) = Unit

    override fun isEnabled(): Boolean {
        return false
    }

    override fun setEnabled(enabled: Boolean) = Unit

    override fun wasPermissionAsked(): Boolean {
        return true
    }

    override fun markPermissionAsked() = Unit
}
