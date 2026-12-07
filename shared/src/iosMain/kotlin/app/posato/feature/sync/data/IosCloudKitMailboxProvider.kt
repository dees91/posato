package app.posato.feature.sync.data

import app.posato.feature.sync.bootstrap.AccountBinding
import app.posato.feature.sync.bootstrap.AnchorCreateResult
import app.posato.feature.sync.bootstrap.AnchorReadResult
import app.posato.feature.sync.bootstrap.BootstrapCloudPort
import app.posato.feature.sync.bootstrap.WorkspaceAnchor
import app.posato.feature.sync.bootstrap.ZoneFetchResult
import app.posato.feature.sync.bootstrap.ZoneSaveResult
import app.posato.feature.sync.domain.KeyEpochId
import app.posato.feature.sync.domain.SyncIdentifier
import app.posato.feature.sync.domain.TransportEpochId
import app.posato.feature.sync.domain.WorkspaceId
import app.posato.feature.sync.mailbox.BundleSaveResult
import app.posato.feature.sync.mailbox.BundleSweepResult
import app.posato.feature.sync.mailbox.ChangeFetchResult
import app.posato.feature.sync.mailbox.ChangePage
import app.posato.feature.sync.mailbox.ChunkDeleteResult
import app.posato.feature.sync.mailbox.MAILBOX_BUNDLE_BYTES
import app.posato.feature.sync.mailbox.MAILBOX_BUNDLE_IDENTIFIER_BYTES
import app.posato.feature.sync.mailbox.MAILBOX_CHECKPOINT_CHUNKS
import app.posato.feature.sync.mailbox.MAILBOX_CURSOR_BYTES
import app.posato.feature.sync.mailbox.MAILBOX_LOOKUP_NAMES
import app.posato.feature.sync.mailbox.MAILBOX_PAGE_BUNDLES
import app.posato.feature.sync.mailbox.MailboxBundle
import app.posato.feature.sync.mailbox.MailboxCursor
import app.posato.feature.sync.mailbox.MailboxPort
import app.posato.feature.sync.mailbox.RecordDeleteResult
import app.posato.feature.sync.mailbox.RecordLookupResult
import app.posato.feature.sync.mailbox.RemovalBudget
import app.posato.feature.sync.mailbox.RemovalOperation
import app.posato.feature.sync.mailbox.RemovalPass
import app.posato.feature.sync.mailbox.RemovalResumeStore
import app.posato.feature.sync.mailbox.ResumableRemoval
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import platform.Foundation.NSData
import platform.Foundation.create
import platform.posix.memcpy

enum class IosCloudZoneFetchStatus {
    Found,
    Missing,
    Retryable,
    AccountChanged,
    UnknownOutcome,
}

enum class IosCloudZoneSaveStatus {
    Created,
    AlreadyExists,
    Retryable,
    AccountChanged,
    UnknownOutcome,
}

enum class IosCloudAnchorReadStatus {
    Found,
    Missing,
    Retryable,
    AccountChanged,
    UnknownOutcome,
    IntegrityFailure,
}

class IosCloudAnchorRead(
    val status: IosCloudAnchorReadStatus,
    val fields: NSData?,
) {
    override fun toString(): String {
        return "IosCloudAnchorRead(redacted)"
    }
}

enum class IosCloudAnchorCreateStatus {
    Created,
    Conflict,
    Retryable,
    AccountChanged,
    UnknownOutcome,
    IntegrityFailure,
}

enum class IosCloudBundleSaveStatus {
    Saved,
    Identical,
    Conflict,
    Retryable,
    AccountChanged,
    UnknownOutcome,
    IntegrityFailure,
}

enum class IosCloudChangeFetchStatus {
    TokenExpired,
    Page,
    ZoneMissing,
    Retryable,
    AccountChanged,
    UnknownOutcome,
    IntegrityFailure,
}

/** One bundle record of a change page: its 16-byte identifier and payload. */
class IosCloudBundle(
    val identifier: NSData,
    val payload: NSData,
) {
    override fun toString(): String {
        return "IosCloudBundle(redacted)"
    }
}

/** A change page: [bundles] in transport order, at most `MAILBOX_PAGE_BUNDLES`, all covered by [nextCursor]. */
class IosCloudChangePage(
    val status: IosCloudChangeFetchStatus,
    val moreChanges: Boolean,
    val nextCursor: NSData?,
    val bundles: List<IosCloudBundle>,
) {
    override fun toString(): String {
        return "IosCloudChangePage(redacted)"
    }
}

enum class IosCloudRecordLookupStatus {
    Found,
    NotFound,
    ZoneMissing,
    Retryable,
    AccountChanged,
    UnknownOutcome,
    IntegrityFailure,
}

/** The first existing bundle record of a list of names: its 16-byte [identifier] and [payload] when [status] is Found. */
class IosCloudRecordLookup(
    val status: IosCloudRecordLookupStatus,
    val identifier: NSData?,
    val payload: NSData?,
) {
    override fun toString(): String {
        return "IosCloudRecordLookup(redacted)"
    }
}

enum class IosCloudChunkDeleteStatus {
    Deleted,
    Refused,
    Retryable,
    AccountChanged,
    UnknownOutcome,
}

enum class IosCloudRecordDeleteStatus {
    DeletedAndAbsent,
    Incomplete,
    Retryable,
    AccountChanged,
    UnknownOutcome,
}

enum class IosCloudBundleSweepStatus {
    Swept,
    AnchorPresent,
    Incomplete,
    Retryable,
    AccountChanged,
    UnknownOutcome,
}

/** One bounded removal pass: [resumeToken] is where the next pass continues, or null when the outcome is final. */
class IosCloudRecordDeletePass(
    val status: IosCloudRecordDeleteStatus,
    val resumeToken: NSData?,
) {
    override fun toString(): String {
        return "IosCloudRecordDeletePass(redacted)"
    }
}

/** One bounded sweep pass: [resumeToken] is where the next pass continues, or null when the outcome is final. */
class IosCloudBundleSweepPass(
    val status: IosCloudBundleSweepStatus,
    val resumeToken: NSData?,
) {
    override fun toString(): String {
        return "IosCloudBundleSweepPass(redacted)"
    }
}

/**
 * One in-flight call per instance: implementations keep a single CloudKit
 * operation handle, so callers must not overlap calls on one instance and
 * [cancelInflight] aborts whichever call is current. Overlapping calls may
 * observe `UnknownOutcome`. Caller serialization stays with the future
 * coordinator; adapters already leave the calling thread.
 */
interface IosCloudKitMailboxProvider {
    fun fetchZone(binding: NSData): IosCloudZoneFetchStatus

    fun saveZone(binding: NSData): IosCloudZoneSaveStatus

    fun readAnchor(binding: NSData): IosCloudAnchorRead

    fun createAnchor(
        binding: NSData,
        fields: NSData,
    ): IosCloudAnchorCreateStatus

    fun saveBundle(
        binding: NSData,
        identifier: NSData,
        payload: NSData,
    ): IosCloudBundleSaveStatus

    fun fetchChanges(
        binding: NSData,
        cursor: NSData,
    ): IosCloudChangePage

    /**
     * The first of [identifiers] (16-byte bundle names, at most `MAILBOX_LOOKUP_NAMES`), in list order, that names an
     * existing bundle record, with its payload; a record that is not a valid bundle record is passed over.
     */
    fun fetchFirstRecord(
        binding: NSData,
        identifiers: List<NSData>,
    ): IosCloudRecordLookup

    /**
     * Deletes the chunks of a checkpoint its writer lost (at most nine 16-byte names): every named record is read
     * first, and the existing ones are deleted only when each is a checkpoint chunk carrying [checkpointId].
     */
    fun deleteCheckpointChunks(
        binding: NSData,
        checkpointId: NSData,
        identifiers: List<NSData>,
    ): IosCloudChunkDeleteStatus

    /**
     * Runs one bounded removal pass from [resumeToken] (null starts at the
     * beginning of the history). The provider keeps no position between
     * calls: the caller stores the returned token and passes it back.
     */
    fun deleteWorkspaceRecords(
        binding: NSData,
        resumeToken: NSData?,
    ): IosCloudRecordDeletePass

    /** Runs one bounded leftover sweep pass from [resumeToken], like [deleteWorkspaceRecords]. */
    fun sweepBundlesIfAnchorMissing(
        binding: NSData,
        resumeToken: NSData?,
    ): IosCloudBundleSweepPass

    fun cancelInflight()
}

internal class IosBootstrapCloudAdapter(
    private val provider: IosCloudKitMailboxProvider,
) : BootstrapCloudPort {
    override suspend fun fetchZone(expectedBinding: AccountBinding): ZoneFetchResult {
        val binding = expectedBinding.copyBytes()
        try {
            return when (provider.cancellableCall { fetchZone(binding.toNSData()) }) {
                IosCloudZoneFetchStatus.Found -> {
                    ZoneFetchResult.Found
                }

                IosCloudZoneFetchStatus.Missing -> {
                    ZoneFetchResult.Missing
                }

                IosCloudZoneFetchStatus.Retryable -> {
                    ZoneFetchResult.Retryable
                }

                IosCloudZoneFetchStatus.AccountChanged -> {
                    ZoneFetchResult.AccountChanged
                }

                IosCloudZoneFetchStatus.UnknownOutcome -> {
                    ZoneFetchResult.UnknownOutcome
                }
            }
        } finally {
            binding.fill(0)
        }
    }

    override suspend fun saveZone(expectedBinding: AccountBinding): ZoneSaveResult {
        val binding = expectedBinding.copyBytes()
        try {
            return when (provider.cancellableCall { saveZone(binding.toNSData()) }) {
                IosCloudZoneSaveStatus.Created -> {
                    ZoneSaveResult.Created
                }

                IosCloudZoneSaveStatus.AlreadyExists -> {
                    ZoneSaveResult.AlreadyExists
                }

                IosCloudZoneSaveStatus.Retryable -> {
                    ZoneSaveResult.Retryable
                }

                IosCloudZoneSaveStatus.AccountChanged -> {
                    ZoneSaveResult.AccountChanged
                }

                IosCloudZoneSaveStatus.UnknownOutcome -> {
                    ZoneSaveResult.UnknownOutcome
                }
            }
        } finally {
            binding.fill(0)
        }
    }

    override suspend fun readAnchor(expectedBinding: AccountBinding): AnchorReadResult {
        val binding = expectedBinding.copyBytes()
        try {
            val result = provider.cancellableCall { readAnchor(binding.toNSData()) }
            val bytes = result.fields?.toByteArray(ANCHOR_FIELDS_BYTES)
            try {
                return when (result.status) {
                    IosCloudAnchorReadStatus.Found -> {
                        val anchor = bytes?.let(::decodeAnchor)

                        if (anchor == null) {
                            AnchorReadResult.IntegrityFailure
                        } else {
                            AnchorReadResult.Found(anchor)
                        }
                    }

                    IosCloudAnchorReadStatus.Missing -> {
                        AnchorReadResult.Missing
                    }

                    IosCloudAnchorReadStatus.Retryable -> {
                        AnchorReadResult.Retryable
                    }

                    IosCloudAnchorReadStatus.AccountChanged -> {
                        AnchorReadResult.AccountChanged
                    }

                    IosCloudAnchorReadStatus.UnknownOutcome -> {
                        AnchorReadResult.UnknownOutcome
                    }

                    IosCloudAnchorReadStatus.IntegrityFailure -> {
                        AnchorReadResult.IntegrityFailure
                    }
                }
            } finally {
                bytes?.fill(0)
            }
        } finally {
            binding.fill(0)
        }
    }

    override suspend fun createAnchor(
        expectedBinding: AccountBinding,
        anchor: WorkspaceAnchor,
    ): AnchorCreateResult {
        val binding = expectedBinding.copyBytes()
        val fields = encodeAnchor(anchor)
        try {
            return when (provider.cancellableCall { createAnchor(binding.toNSData(), fields.toNSData()) }) {
                IosCloudAnchorCreateStatus.Created -> {
                    AnchorCreateResult.Created
                }

                IosCloudAnchorCreateStatus.Conflict -> {
                    AnchorCreateResult.Conflict
                }

                IosCloudAnchorCreateStatus.Retryable -> {
                    AnchorCreateResult.Retryable
                }

                IosCloudAnchorCreateStatus.AccountChanged -> {
                    AnchorCreateResult.AccountChanged
                }

                IosCloudAnchorCreateStatus.UnknownOutcome -> {
                    AnchorCreateResult.UnknownOutcome
                }

                IosCloudAnchorCreateStatus.IntegrityFailure -> {
                    AnchorCreateResult.IntegrityFailure
                }
            }
        } finally {
            binding.fill(0)
            fields.fill(0)
        }
    }

    private fun encodeAnchor(anchor: WorkspaceAnchor): ByteArray {
        val result = ByteArray(ANCHOR_FIELDS_BYTES)
        anchor.workspaceId.value.copyBytes().copyInto(result, WORKSPACE_OFFSET)
        anchor.transportEpochId.value.copyBytes().copyInto(result, TRANSPORT_EPOCH_OFFSET)
        anchor.keyEpochId.value.copyBytes().copyInto(result, KEY_EPOCH_OFFSET)
        return result
    }

    private fun decodeAnchor(bytes: ByteArray): WorkspaceAnchor? {
        if (bytes.size != ANCHOR_FIELDS_BYTES) {
            return null
        }
        val workspaceId = SyncIdentifier.fromUuidV4Bytes(bytes.copyOfRange(WORKSPACE_OFFSET, TRANSPORT_EPOCH_OFFSET))
            ?: return null
        val transportEpochId = SyncIdentifier.fromUuidV4Bytes(bytes.copyOfRange(TRANSPORT_EPOCH_OFFSET, KEY_EPOCH_OFFSET))
            ?: return null
        val keyEpochId = SyncIdentifier.fromUuidV4Bytes(bytes.copyOfRange(KEY_EPOCH_OFFSET, ANCHOR_FIELDS_BYTES))
            ?: return null
        return WorkspaceAnchor(
            workspaceId = WorkspaceId(workspaceId),
            transportEpochId = TransportEpochId(transportEpochId),
            keyEpochId = KeyEpochId(keyEpochId),
        )
    }

    private companion object {
        const val ANCHOR_FIELDS_BYTES: Int = 48
        const val IDENTIFIER_BYTES: Int = 16
        const val WORKSPACE_OFFSET: Int = 0
        const val TRANSPORT_EPOCH_OFFSET: Int = IDENTIFIER_BYTES
        const val KEY_EPOCH_OFFSET: Int = 2 * IDENTIFIER_BYTES
    }
}

internal class IosMailboxAdapter(
    private val provider: IosCloudKitMailboxProvider,
    private val resume: RemovalResumeStore,
) : MailboxPort {
    /** Removal and sweep positions survive a relaunch in [resume], so the next press continues past handled pages. */
    private val removal = ResumableRemoval(resume)

    override suspend fun saveBundle(
        expectedBinding: AccountBinding,
        identifier: ByteArray,
        payload: ByteArray,
    ): BundleSaveResult {
        val binding = expectedBinding.copyBytes()
        val identifierCopy = identifier.copyOf()
        val payloadCopy = payload.copyOf()
        try {
            return when (
                provider.cancellableCall { saveBundle(binding.toNSData(), identifierCopy.toNSData(), payloadCopy.toNSData()) }
            ) {
                IosCloudBundleSaveStatus.Saved -> {
                    BundleSaveResult.Saved
                }

                IosCloudBundleSaveStatus.Identical -> {
                    BundleSaveResult.Identical
                }

                IosCloudBundleSaveStatus.Conflict -> {
                    BundleSaveResult.Conflict
                }

                IosCloudBundleSaveStatus.Retryable -> {
                    BundleSaveResult.Retryable
                }

                IosCloudBundleSaveStatus.AccountChanged -> {
                    BundleSaveResult.AccountChanged
                }

                IosCloudBundleSaveStatus.UnknownOutcome -> {
                    BundleSaveResult.UnknownOutcome
                }

                IosCloudBundleSaveStatus.IntegrityFailure -> {
                    BundleSaveResult.IntegrityFailure
                }
            }
        } finally {
            binding.fill(0)
            identifierCopy.fill(0)
            payloadCopy.fill(0)
        }
    }

    override suspend fun fetchChanges(
        expectedBinding: AccountBinding,
        cursor: MailboxCursor,
    ): ChangeFetchResult {
        val binding = expectedBinding.copyBytes()
        val cursorBytes = cursor.copyBytes()
        try {
            val page = provider.cancellableCall { fetchChanges(binding.toNSData(), cursorBytes.toNSData()) }
            return page.toChangeFetchResult()
        } finally {
            binding.fill(0)
            cursorBytes.fill(0)
        }
    }

    override suspend fun fetchFirstRecord(
        expectedBinding: AccountBinding,
        identifiers: List<ByteArray>,
    ): RecordLookupResult {
        if (identifiers.isEmpty() || identifiers.size > MAILBOX_LOOKUP_NAMES) return RecordLookupResult.UnknownOutcome
        if (identifiers.any { name -> name.size != MAILBOX_BUNDLE_IDENTIFIER_BYTES }) return RecordLookupResult.UnknownOutcome
        val binding = expectedBinding.copyBytes()
        try {
            val names = identifiers.map { name -> name.toNSData() }
            val lookup = provider.cancellableCall { fetchFirstRecord(binding.toNSData(), names) }
            return when (lookup.status) {
                IosCloudRecordLookupStatus.Found -> lookup.read()
                IosCloudRecordLookupStatus.NotFound -> RecordLookupResult.NotFound
                IosCloudRecordLookupStatus.ZoneMissing -> RecordLookupResult.ZoneMissing
                IosCloudRecordLookupStatus.Retryable -> RecordLookupResult.Retryable
                IosCloudRecordLookupStatus.AccountChanged -> RecordLookupResult.AccountChanged
                IosCloudRecordLookupStatus.UnknownOutcome, IosCloudRecordLookupStatus.IntegrityFailure -> RecordLookupResult.UnknownOutcome
            }
        } finally {
            binding.fill(0)
        }
    }

    override suspend fun deleteCheckpointChunks(
        expectedBinding: AccountBinding,
        checkpointId: ByteArray,
        identifiers: List<ByteArray>,
    ): ChunkDeleteResult {
        val valid = checkpointId.size == MAILBOX_BUNDLE_IDENTIFIER_BYTES && identifiers.size in 1..MAILBOX_CHECKPOINT_CHUNKS &&
            identifiers.all { name -> name.size == MAILBOX_BUNDLE_IDENTIFIER_BYTES }
        if (!valid) return ChunkDeleteResult.REFUSED
        val binding = expectedBinding.copyBytes()
        try {
            val names = identifiers.map { name -> name.toNSData() }
            return when (provider.cancellableCall { deleteCheckpointChunks(binding.toNSData(), checkpointId.toNSData(), names) }) {
                IosCloudChunkDeleteStatus.Deleted -> ChunkDeleteResult.DELETED
                IosCloudChunkDeleteStatus.Refused -> ChunkDeleteResult.REFUSED
                else -> ChunkDeleteResult.FAILED
            }
        } finally {
            binding.fill(0)
        }
    }

    /** A found record whose name is one of the names asked for, with a bounded payload. */
    private fun IosCloudRecordLookup.read(): RecordLookupResult {
        val name = identifier?.copyExact(MAILBOX_BUNDLE_IDENTIFIER_BYTES) ?: return RecordLookupResult.UnknownOutcome
        val bytes = payload?.copyBoundedRange(1, MAILBOX_BUNDLE_BYTES) ?: return RecordLookupResult.UnknownOutcome
        return RecordLookupResult.Found(name, bytes)
    }

    override suspend fun deleteWorkspaceRecords(
        expectedBinding: AccountBinding,
        budget: RemovalBudget,
    ): RecordDeleteResult {
        val binding = expectedBinding.copyBytes()
        try {
            return removal.run(
                operation = RemovalOperation.DELETE_WORKSPACE_RECORDS,
                binding = expectedBinding,
                budget = budget,
                exhausted = RecordDeleteResult.Retryable,
                malformed = RecordDeleteResult.UnknownOutcome,
            ) { checkpoint ->
                val pass = provider.cancellableCall { deleteWorkspaceRecords(binding.toNSData(), checkpoint?.toNSData()) }
                val token = pass.resumeToken?.copyBounded(RemovalOperation.DELETE_WORKSPACE_RECORDS.maximumCheckpointBytes)
                when (pass.status) {
                    IosCloudRecordDeleteStatus.Incomplete -> RemovalPass.Advanced(token)
                    IosCloudRecordDeleteStatus.Retryable -> retryable(pass.resumeToken, token, RecordDeleteResult.Retryable)
                    IosCloudRecordDeleteStatus.DeletedAndAbsent -> RemovalPass.Ended(RecordDeleteResult.DeletedAndAbsent, keepCheckpoint = false)
                    IosCloudRecordDeleteStatus.AccountChanged -> RemovalPass.Ended(RecordDeleteResult.AccountChanged, keepCheckpoint = false)
                    IosCloudRecordDeleteStatus.UnknownOutcome -> RemovalPass.Ended(RecordDeleteResult.UnknownOutcome, keepCheckpoint = false)
                }
            }
        } finally {
            binding.fill(0)
        }
    }

    override suspend fun sweepBundlesIfAnchorMissing(
        expectedBinding: AccountBinding,
        budget: RemovalBudget,
    ): BundleSweepResult {
        val binding = expectedBinding.copyBytes()
        try {
            return removal.run(
                operation = RemovalOperation.SWEEP_BUNDLES,
                binding = expectedBinding,
                budget = budget,
                exhausted = BundleSweepResult.Retryable,
                malformed = BundleSweepResult.UnknownOutcome,
            ) { checkpoint ->
                val pass = provider.cancellableCall { sweepBundlesIfAnchorMissing(binding.toNSData(), checkpoint?.toNSData()) }
                val token = pass.resumeToken?.copyBounded(RemovalOperation.SWEEP_BUNDLES.maximumCheckpointBytes)
                when (pass.status) {
                    IosCloudBundleSweepStatus.Incomplete -> RemovalPass.Advanced(token)
                    IosCloudBundleSweepStatus.Retryable -> retryable(pass.resumeToken, token, BundleSweepResult.Retryable)
                    IosCloudBundleSweepStatus.Swept -> RemovalPass.Ended(BundleSweepResult.Swept, keepCheckpoint = false)
                    IosCloudBundleSweepStatus.AnchorPresent -> RemovalPass.Ended(BundleSweepResult.AnchorPresent, keepCheckpoint = false)
                    IosCloudBundleSweepStatus.AccountChanged -> RemovalPass.Ended(BundleSweepResult.AccountChanged, keepCheckpoint = false)
                    IosCloudBundleSweepStatus.UnknownOutcome -> RemovalPass.Ended(BundleSweepResult.UnknownOutcome, keepCheckpoint = false)
                }
            }
        } finally {
            binding.fill(0)
        }
    }

    /** A retryable end that still carries a token stopped at a bound after progress; without one it keeps the last. */
    private fun <T> retryable(
        returned: NSData?,
        token: ByteArray?,
        result: T,
    ): RemovalPass<T> {
        return if (returned == null) RemovalPass.Ended(result, keepCheckpoint = true) else RemovalPass.Advanced(token)
    }

    override suspend fun clearRemovalResumeState(expectedBinding: AccountBinding) {
        resume.clear(RemovalOperation.DELETE_WORKSPACE_RECORDS)
        resume.clear(RemovalOperation.SWEEP_BUNDLES)
    }

    private fun IosCloudChangePage.toChangeFetchResult(): ChangeFetchResult {
        if (status != IosCloudChangeFetchStatus.Page) {
            return mapTerminalStatus()
        }
        val nextCursor = nextCursor?.copyBounded(MAILBOX_CURSOR_BYTES)?.let(MailboxCursor::fromBytes)
            ?: return ChangeFetchResult.IntegrityFailure
        if (bundles.size > MAILBOX_PAGE_BUNDLES) return ChangeFetchResult.IntegrityFailure
        val read = bundles.map { entry -> entry.read() ?: return ChangeFetchResult.IntegrityFailure }
        return ChangeFetchResult.Page(
            ChangePage(
                bundles = read,
                moreChanges = moreChanges,
                nextCursor = nextCursor,
            ),
        )
    }

    private fun IosCloudChangePage.mapTerminalStatus(): ChangeFetchResult {
        return when (status) {
            IosCloudChangeFetchStatus.TokenExpired -> {
                ChangeFetchResult.TokenExpired
            }

            IosCloudChangeFetchStatus.ZoneMissing -> {
                ChangeFetchResult.ZoneMissing
            }

            IosCloudChangeFetchStatus.Retryable -> {
                ChangeFetchResult.Retryable
            }

            IosCloudChangeFetchStatus.AccountChanged -> {
                ChangeFetchResult.AccountChanged
            }

            IosCloudChangeFetchStatus.UnknownOutcome -> {
                ChangeFetchResult.UnknownOutcome
            }

            IosCloudChangeFetchStatus.IntegrityFailure -> {
                ChangeFetchResult.IntegrityFailure
            }

            IosCloudChangeFetchStatus.Page -> {
                ChangeFetchResult.IntegrityFailure
            }
        }
    }

    private fun IosCloudBundle.read(): MailboxBundle? {
        val identifier = identifier.copyExact(MAILBOX_BUNDLE_IDENTIFIER_BYTES) ?: return null
        val payload = payload.copyBoundedRange(1, MAILBOX_BUNDLE_BYTES) ?: return null
        return MailboxBundle.fromParts(identifier, payload)
    }
}

private suspend fun <T> IosCloudKitMailboxProvider.cancellableCall(call: IosCloudKitMailboxProvider.() -> T): T {
    val provider = this
    // Like the JVM peer, hop off the calling thread: the provider blocks
    // in CloudKit waits, and the hop also makes cancellation deliverable
    // from any dispatcher.
    return withContext(Dispatchers.IO) {
        suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation { provider.cancelInflight() }
            val result = provider.call()
            continuation.resumeWith(Result.success(result))
        }
    }
}

@OptIn(BetaInteropApi::class)
private fun ByteArray.toNSData(): NSData {
    if (isEmpty()) return NSData.create(bytes = null, length = 0uL)
    return usePinned { pinned ->
        NSData.create(bytes = pinned.addressOf(0), length = size.toULong())
    }
}

private fun NSData.toByteArray(expectedSize: Int): ByteArray? {
    if (expectedSize < 0 || length != expectedSize.toULong()) {
        return null
    }
    return toByteArray()
}

private fun NSData.copyBounded(maximumSize: Int): ByteArray? {
    if (maximumSize < 0 || length > maximumSize.toULong()) {
        return null
    }
    return toByteArray()
}

private fun NSData.copyExact(expectedSize: Int): ByteArray? {
    return toByteArray(expectedSize)
}

private fun NSData.copyBoundedRange(
    minimumSize: Int,
    maximumSize: Int,
): ByteArray? {
    if (minimumSize < 0 || length < minimumSize.toULong() || length > maximumSize.toULong()) {
        return null
    }
    return toByteArray()
}

private fun NSData.toByteArray(): ByteArray {
    val result = ByteArray(length.toInt())
    if (result.isNotEmpty()) {
        result.usePinned { pinned ->
            memcpy(pinned.addressOf(0), bytes, length)
        }
    }

    return result
}
