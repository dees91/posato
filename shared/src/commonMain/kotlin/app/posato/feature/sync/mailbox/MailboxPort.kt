package app.posato.feature.sync.mailbox

import app.posato.feature.sync.bootstrap.AccountBinding

internal interface MailboxPort {
    suspend fun saveBundle(
        expectedBinding: AccountBinding,
        identifier: ByteArray,
        payload: ByteArray
    ): BundleSaveResult

    suspend fun fetchChanges(
        expectedBinding: AccountBinding,
        cursor: MailboxCursor
    ): ChangeFetchResult

    suspend fun deleteWorkspaceRecords(
        expectedBinding: AccountBinding,
        budget: RemovalBudget,
    ): RecordDeleteResult

    suspend fun sweepBundlesIfAnchorMissing(
        expectedBinding: AccountBinding,
        budget: RemovalBudget,
    ): BundleSweepResult

    /**
     * Drops any retained removal resume state after the workspace of
     * [expectedBinding] is gone locally; an implementation may drop all of it. Infallible: performs no provider operations
     * and reports no outcome. Called exactly once per completed removal,
     * never while the established row is kept.
     */
    suspend fun clearRemovalResumeState(expectedBinding: AccountBinding)
}
