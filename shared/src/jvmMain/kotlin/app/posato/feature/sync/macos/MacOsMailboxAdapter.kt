package app.posato.feature.sync.macos

import app.posato.feature.sync.bootstrap.AccountBinding
import app.posato.feature.sync.mailbox.BundleSaveResult
import app.posato.feature.sync.mailbox.BundleSweepResult
import app.posato.feature.sync.mailbox.ChangeFetchResult
import app.posato.feature.sync.mailbox.ChunkDeleteResult
import app.posato.feature.sync.mailbox.ChangePage
import app.posato.feature.sync.mailbox.MAILBOX_BUNDLE_BYTES
import app.posato.feature.sync.mailbox.MAILBOX_CHECKPOINT_CHUNKS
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
import kotlinx.coroutines.CancellationException
import java.nio.BufferUnderflowException
import java.nio.ByteBuffer
import java.nio.ByteOrder

internal class MacOsMailboxAdapter(
    private val transport: SyncCompanionTransport,
    private val resume: RemovalResumeStore,
    private val deadlineMilliseconds: Int = DEFAULT_DEADLINE_MILLISECONDS,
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
        return try {
            val response = exchange(
                operation = SyncCompanionOperation.SaveBundle,
                payload = MacOsSyncCompanionProtocol.bundlePayload(binding, identifierCopy, payloadCopy),
            )
            when (response) {
                CompanionExchange.Unknown -> BundleSaveResult.UnknownOutcome
                is CompanionExchange.Message -> mapBundleSave(response.message)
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
        return try {
            val response = exchange(
                operation = SyncCompanionOperation.FetchChanges,
                payload = MacOsSyncCompanionProtocol.cursorPayload(binding, cursorBytes),
            )
            when (response) {
                CompanionExchange.Unknown -> ChangeFetchResult.UnknownOutcome
                is CompanionExchange.Message -> mapFetchChanges(response.message)
            }
        } finally {
            binding.fill(0)
            cursorBytes.fill(0)
        }
    }

    /** The companion answers a missing zone as not found; the change fetch that follows reports it. */
    override suspend fun fetchFirstRecord(
        expectedBinding: AccountBinding,
        identifiers: List<ByteArray>,
    ): RecordLookupResult {
        val valid = identifiers.size in 1..MAILBOX_LOOKUP_NAMES &&
            identifiers.all { name -> name.size == MacOsSyncCompanionProtocol.BUNDLE_IDENTIFIER_BYTES }
        if (!valid) return RecordLookupResult.UnknownOutcome
        val binding = expectedBinding.copyBytes()
        return try {
            val payload = identifiers.fold(binding.copyOf()) { joined, name -> joined + name }
            when (val response = exchange(SyncCompanionOperation.FetchFirstRecord, payload)) {
                CompanionExchange.Unknown -> RecordLookupResult.UnknownOutcome
                is CompanionExchange.Message -> mapLookup(response.message, identifiers)
            }
        } finally {
            binding.fill(0)
        }
    }

    /** The companion reads every named record and deletes only chunks of [checkpointId] (operation 14). */
    override suspend fun deleteCheckpointChunks(
        expectedBinding: AccountBinding,
        checkpointId: ByteArray,
        identifiers: List<ByteArray>,
    ): ChunkDeleteResult {
        val size = MacOsSyncCompanionProtocol.BUNDLE_IDENTIFIER_BYTES
        val valid = checkpointId.size == size && identifiers.size in 1..MAILBOX_CHECKPOINT_CHUNKS && identifiers.all { name -> name.size == size }
        if (!valid) return ChunkDeleteResult.REFUSED
        val binding = expectedBinding.copyBytes()
        return try {
            val payload = identifiers.fold(binding.copyOf() + checkpointId) { joined, name -> joined + name }
            when (val response = exchange(SyncCompanionOperation.DeleteCheckpointChunks, payload)) {
                CompanionExchange.Unknown -> {
                    ChunkDeleteResult.FAILED
                }

                is CompanionExchange.Message -> {
                    when (response.message.outcome) {
                        SyncCompanionOutcome.DeletedAndAbsent -> ChunkDeleteResult.DELETED
                        SyncCompanionOutcome.IntegrityFailure -> ChunkDeleteResult.REFUSED
                        else -> ChunkDeleteResult.FAILED
                    }
                }
            }
        } finally {
            binding.fill(0)
        }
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
                val payload = if (checkpoint == null) {
                    MacOsSyncCompanionProtocol.cloudPayload(binding)
                } else {
                    MacOsSyncCompanionProtocol.deleteResumePayload(binding, checkpoint)
                }
                when (val response = exchange(SyncCompanionOperation.DeleteWorkspaceRecords, payload)) {
                    CompanionExchange.Unknown -> {
                        RemovalPass.Lost
                    }

                    is CompanionExchange.Message -> {
                        if (response.message.outcome == SyncCompanionOutcome.Incomplete) {
                            RemovalPass.Advanced(parseResumeCursor(response.message.payload, MacOsSyncCompanionProtocol.DELETE_RESUME_TOKEN_BYTES))
                        } else {
                            val result = mapRecordDelete(response.message)
                            RemovalPass.Ended(result, keepCheckpoint = result == RecordDeleteResult.Retryable)
                        }
                    }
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
                val payload = if (checkpoint == null) {
                    MacOsSyncCompanionProtocol.cloudPayload(binding)
                } else {
                    MacOsSyncCompanionProtocol.cursorPayload(binding, checkpoint)
                }
                when (val response = exchange(SyncCompanionOperation.SweepBundlesIfAnchorMissing, payload)) {
                    CompanionExchange.Unknown -> {
                        RemovalPass.Lost
                    }

                    is CompanionExchange.Message -> {
                        if (response.message.outcome == SyncCompanionOutcome.Incomplete) {
                            RemovalPass.Advanced(parseResumeCursor(response.message.payload, MacOsSyncCompanionProtocol.CURSOR_BYTES))
                        } else {
                            val result = mapSweep(response.message.outcome)
                            RemovalPass.Ended(result, keepCheckpoint = result == BundleSweepResult.Retryable)
                        }
                    }
                }
            }
        } finally {
            binding.fill(0)
        }
    }

    override suspend fun clearRemovalResumeState(expectedBinding: AccountBinding) {
        resume.clear(RemovalOperation.DELETE_WORKSPACE_RECORDS)
        resume.clear(RemovalOperation.SWEEP_BUNDLES)
    }

    private suspend fun exchange(
        operation: SyncCompanionOperation,
        payload: ByteArray,
    ): CompanionExchange {
        val message = SyncCompanionMessage(
            operation = operation,
            requestIdentifier = transport.newRequestIdentifier(),
            deadlineMilliseconds = deadlineMilliseconds,
            capabilities = MacOsSyncCompanionProtocol.CLOUDKIT_CAPABILITY,
            outcome = null,
            payload = payload,
        )
        return try {
            transport.transact(message)
        } catch (error: CancellationException) {
            throw error
        } catch (_: IllegalArgumentException) {
            CompanionExchange.Unknown
        } catch (_: IllegalStateException) {
            CompanionExchange.Unknown
        } finally {
            payload.fill(0)
        }
    }

    private fun mapBundleSave(message: SyncCompanionMessage): BundleSaveResult {
        return when (message.outcome) {
            SyncCompanionOutcome.Created -> {
                BundleSaveResult.Saved
            }

            SyncCompanionOutcome.Identical -> {
                BundleSaveResult.Identical
            }

            SyncCompanionOutcome.Conflict -> {
                BundleSaveResult.Conflict
            }

            SyncCompanionOutcome.Retryable -> {
                BundleSaveResult.Retryable
            }

            SyncCompanionOutcome.AccountChanged -> {
                BundleSaveResult.AccountChanged
            }

            SyncCompanionOutcome.UnknownOutcome -> {
                BundleSaveResult.UnknownOutcome
            }

            SyncCompanionOutcome.IntegrityFailure -> {
                BundleSaveResult.IntegrityFailure
            }

            SyncCompanionOutcome.Found,
            SyncCompanionOutcome.Missing,
            SyncCompanionOutcome.Unavailable,
            SyncCompanionOutcome.Restricted,
            SyncCompanionOutcome.Undetermined,
            SyncCompanionOutcome.DeletedAndAbsent,
            SyncCompanionOutcome.AlreadyExists,
            SyncCompanionOutcome.TokenExpired,
            SyncCompanionOutcome.Swept,
            SyncCompanionOutcome.AnchorPresent,
            SyncCompanionOutcome.Incomplete,
            null -> {
                BundleSaveResult.UnknownOutcome
            }
        }
    }

    private fun mapFetchChanges(message: SyncCompanionMessage): ChangeFetchResult {
        return when (message.outcome) {
            SyncCompanionOutcome.TokenExpired -> {
                ChangeFetchResult.TokenExpired
            }

            SyncCompanionOutcome.Found -> {
                val page = parsePage(message.payload)
                if (page == null) {
                    ChangeFetchResult.IntegrityFailure
                } else {
                    ChangeFetchResult.Page(page)
                }
            }

            SyncCompanionOutcome.Missing -> {
                ChangeFetchResult.ZoneMissing
            }

            SyncCompanionOutcome.Retryable -> {
                ChangeFetchResult.Retryable
            }

            SyncCompanionOutcome.AccountChanged -> {
                ChangeFetchResult.AccountChanged
            }

            SyncCompanionOutcome.UnknownOutcome -> {
                ChangeFetchResult.UnknownOutcome
            }

            SyncCompanionOutcome.IntegrityFailure -> {
                ChangeFetchResult.IntegrityFailure
            }

            SyncCompanionOutcome.Created,
            SyncCompanionOutcome.Identical,
            SyncCompanionOutcome.Unavailable,
            SyncCompanionOutcome.Restricted,
            SyncCompanionOutcome.Undetermined,
            SyncCompanionOutcome.DeletedAndAbsent,
            SyncCompanionOutcome.AlreadyExists,
            SyncCompanionOutcome.Conflict,
            SyncCompanionOutcome.Swept,
            SyncCompanionOutcome.AnchorPresent,
            SyncCompanionOutcome.Incomplete,
            null -> {
                ChangeFetchResult.UnknownOutcome
            }
        }
    }

    private fun mapSweep(outcome: SyncCompanionOutcome?): BundleSweepResult {
        return when (outcome) {
            SyncCompanionOutcome.Swept -> BundleSweepResult.Swept
            SyncCompanionOutcome.AnchorPresent -> BundleSweepResult.AnchorPresent
            SyncCompanionOutcome.Retryable -> BundleSweepResult.Retryable
            SyncCompanionOutcome.AccountChanged -> BundleSweepResult.AccountChanged
            else -> BundleSweepResult.UnknownOutcome
        }
    }

    private fun mapRecordDelete(message: SyncCompanionMessage): RecordDeleteResult {
        return when (message.outcome) {
            SyncCompanionOutcome.DeletedAndAbsent -> {
                RecordDeleteResult.DeletedAndAbsent
            }

            SyncCompanionOutcome.Retryable -> {
                RecordDeleteResult.Retryable
            }

            SyncCompanionOutcome.AccountChanged -> {
                RecordDeleteResult.AccountChanged
            }

            SyncCompanionOutcome.UnknownOutcome -> {
                RecordDeleteResult.UnknownOutcome
            }

            SyncCompanionOutcome.Found,
            SyncCompanionOutcome.Missing,
            SyncCompanionOutcome.Created,
            SyncCompanionOutcome.Identical,
            SyncCompanionOutcome.IntegrityFailure,
            SyncCompanionOutcome.Unavailable,
            SyncCompanionOutcome.Restricted,
            SyncCompanionOutcome.Undetermined,
            SyncCompanionOutcome.AlreadyExists,
            SyncCompanionOutcome.Conflict,
            SyncCompanionOutcome.TokenExpired,
            SyncCompanionOutcome.Swept,
            SyncCompanionOutcome.AnchorPresent,
            SyncCompanionOutcome.Incomplete,
            null -> {
                RecordDeleteResult.UnknownOutcome
            }
        }
    }

    private companion object {
        const val DEFAULT_DEADLINE_MILLISECONDS: Int = 30_000
    }
}

/** The companion's answer to a record lookup: a found record must be one of [identifiers] and fit a bundle. */
private fun mapLookup(
    message: SyncCompanionMessage,
    identifiers: List<ByteArray>,
): RecordLookupResult {
    return when (message.outcome) {
        SyncCompanionOutcome.Found -> {
            val bytes = message.payload
            val name = bytes.copyOfRange(0, minOf(bytes.size, MacOsSyncCompanionProtocol.BUNDLE_IDENTIFIER_BYTES))
            val payload = bytes.copyOfRange(name.size, bytes.size)
            val asked = identifiers.any { identifier -> identifier.contentEquals(name) }
            if (asked && payload.size in 1..MAILBOX_BUNDLE_BYTES) {
                RecordLookupResult.Found(name, payload)
            } else {
                RecordLookupResult.UnknownOutcome
            }
        }

        SyncCompanionOutcome.Missing -> {
            RecordLookupResult.NotFound
        }

        SyncCompanionOutcome.Retryable -> {
            RecordLookupResult.Retryable
        }

        SyncCompanionOutcome.AccountChanged -> {
            RecordLookupResult.AccountChanged
        }

        else -> {
            RecordLookupResult.UnknownOutcome
        }
    }
}

private fun parseResumeCursor(
    payload: ByteArray,
    limit: Int,
): ByteArray? {
    if (payload.size !in 1..limit) {
        return null
    }
    return payload.copyOf()
}

// Wire page parsing: pure payload decoding shared by fetch mapping.
private const val ABSENT_FLAG: Byte = 0
private const val PRESENT_FLAG: Byte = 1
private const val LENGTH_BYTES: Int = 4
private const val MINIMUM_PAGE_BYTES: Int = 6
private const val MINIMUM_TAIL_BYTES: Int = 1

private fun parsePage(payload: ByteArray): ChangePage? {
    return try {
        readPage(payload)
    } catch (_: IllegalArgumentException) {
        null
    } catch (_: BufferUnderflowException) {
        null
    }
}

/** More flag, cursor, a one-byte bundle count (at most [MAILBOX_PAGE_BUNDLES]), then each bundle in page order. */
private fun readPage(payload: ByteArray): ChangePage {
    require(payload.size >= MINIMUM_PAGE_BYTES)
    val buffer = ByteBuffer.wrap(payload).order(ByteOrder.BIG_ENDIAN)
    val more = buffer.get()
    require(more == ABSENT_FLAG || more == PRESENT_FLAG)
    val cursorLength = buffer.int
    require(cursorLength in 0..MacOsSyncCompanionProtocol.CURSOR_BYTES)
    require(buffer.remaining() >= cursorLength + MINIMUM_TAIL_BYTES)
    val cursor = ByteArray(cursorLength).also(buffer::get)
    val count = buffer.get().toInt() and 0xFF
    require(count <= MAILBOX_PAGE_BUNDLES)
    val bundles = List(count) { readBundled(buffer) }
    require(buffer.remaining() == 0)
    val cursorValue = requireNotNull(MailboxCursor.fromBytes(cursor))
    return ChangePage(
        bundles = bundles,
        moreChanges = more == PRESENT_FLAG,
        nextCursor = cursorValue,
    )
}

private fun readBundled(buffer: ByteBuffer): MailboxBundle {
    require(buffer.remaining() >= MacOsSyncCompanionProtocol.BUNDLE_IDENTIFIER_BYTES + LENGTH_BYTES)
    val identifier = ByteArray(MacOsSyncCompanionProtocol.BUNDLE_IDENTIFIER_BYTES).also(buffer::get)
    val bundleLength = buffer.int
    require(bundleLength in 1..MacOsSyncCompanionProtocol.BUNDLE_BYTES)
    require(buffer.remaining() >= bundleLength)
    val bytes = ByteArray(bundleLength).also(buffer::get)
    return requireNotNull(MailboxBundle.fromParts(identifier, bytes))
}
