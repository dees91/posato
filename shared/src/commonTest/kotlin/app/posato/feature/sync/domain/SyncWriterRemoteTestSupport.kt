package app.posato.feature.sync.domain

/**
 * The single-bundle form the writer tests were written against: one remote bundle as a page of one, with the
 * projection after the commit.
 */
internal suspend fun SyncWriter.acceptRemote(
    bundleBytes: ByteArray,
    receipt: RemoteTransportReceipt,
): RemoteAcceptanceResult {
    return when (val result = acceptRemotePage(listOf(bundleBytes), receipt.progress, receipt.exactRefetchAvailable)) {
        is RemotePageResult.Failure -> RemoteAcceptanceResult.Failure(result.reason)

        is RemotePageResult.Accepted -> when (result.kinds.single()) {
            RemoteStepKind.ACCEPTED -> RemoteAcceptanceResult.Accepted(projection())
            RemoteStepKind.STAGED -> RemoteAcceptanceResult.Staged(projection())
            RemoteStepKind.DUPLICATE -> RemoteAcceptanceResult.Duplicate(projection())
        }
    }
}
