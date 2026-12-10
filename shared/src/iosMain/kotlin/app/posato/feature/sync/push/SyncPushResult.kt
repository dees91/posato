package app.posato.feature.sync.push

/** The answer iOS receives for a remote notification, mapped by Swift to `UIBackgroundFetchResult`. */
enum class SyncPushResult {
    NewData,
    NoData,
    Failed,
}
