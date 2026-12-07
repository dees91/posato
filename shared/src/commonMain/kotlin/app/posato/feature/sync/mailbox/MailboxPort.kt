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

    /**
     * The first of [identifiers], in order, that names an existing bundle record of the workspace, with its payload
     * (ADR 0007 amendment, phase 2a: checkpoint lookup). A transport without lookups answers [RecordLookupResult.Unsupported].
     * Every transport and every delegate implements it: a delegate that fell back to a default would hide the lookup.
     */
    suspend fun fetchFirstRecord(
        expectedBinding: AccountBinding,
        identifiers: List<ByteArray>,
    ): RecordLookupResult

    /**
     * Deletes the chunks a checkpoint writer just saved and lost (ADR 0007 amendment, phase 2b): at most
     * [MAILBOX_CHECKPOINT_CHUNKS] names, never the anchor. The transport first reads every named record and deletes
     * only when each one that exists is a checkpoint chunk of [checkpointId]; otherwise it deletes nothing.
     */
    suspend fun deleteCheckpointChunks(
        expectedBinding: AccountBinding,
        checkpointId: ByteArray,
        identifiers: List<ByteArray>,
    ): ChunkDeleteResult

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
