package app.posato.feature.sync.bootstrap

import app.cash.sqldelight.async.coroutines.awaitAsList
import app.cash.sqldelight.async.coroutines.awaitAsOneOrNull
import app.posato.core.database.PosatoDatabase
import app.posato.feature.sync.data.CheckpointChunk
import app.posato.feature.sync.data.SyncCryptoProvider
import app.posato.feature.sync.domain.AuthorId
import app.posato.feature.sync.domain.CheckpointSealResult
import app.posato.feature.sync.domain.SyncIdentifier
import app.posato.feature.sync.domain.SyncWallClock
import app.posato.feature.sync.domain.SyncWriter
import app.posato.feature.sync.domain.WorkspaceId
import app.posato.feature.sync.mailbox.BundleSaveResult
import app.posato.feature.sync.mailbox.MailboxPort
import app.posato.feature.sync.mailbox.RecordLookupResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * Writes a checkpoint from the ordinary exchange (ADR 0006 checkpoint amendment, **Writing**; bounded join phase 2b),
 * after a pass that ended completed, under the synchronization lock and with that pass's writer.
 *
 * In order: this incarnation's author id is recorded, so a later checkpoint can retire it; then the release gate;
 * then a signer applied with its key and nothing pending; at most one sealed attempt per UTC day; due only when no
 * checkpoint is known and at least [DUE_OPERATIONS] operations were accepted, or the newest known one is older than
 * [DUE_AFTER_MILLIS], or at least [DUE_OPERATIONS] accepted operations are newer than it; one lookup of the head names
 * of today back [LOOKUP_DAYS] days; the seal; the chunks, then the head under today's name. The loser of the day
 * deletes its own chunks. Nothing here changes the pass's status: every failure but a cancellation ends writing.
 */
internal class AppleCheckpointWriting(
    private val mailbox: MailboxPort,
    private val store: CheckpointWritingStore,
    private val clock: SyncWallClock,
    /** The release gate ([CheckpointWritingGate]), decided once per process. */
    private val writingAllowed: Boolean,
) {
    suspend fun afterCompletedPass(
        workspace: EstablishedWorkspace,
        writer: SyncWriter,
    ): CheckpointWritingOutcome {
        return try {
            write(workspace, writer)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            CheckpointWritingOutcome.FAILED
        }
    }

    private suspend fun write(
        workspace: EstablishedWorkspace,
        writer: SyncWriter,
    ): CheckpointWritingOutcome {
        val workspaceId = workspace.context.workspaceId
        val author = writer.authoringAuthorId ?: return CheckpointWritingOutcome.NOT_AUTHORED
        if (!store.recordOwnAuthor(workspaceId, author)) return CheckpointWritingOutcome.STORE_FAILED
        if (!writingAllowed) return CheckpointWritingOutcome.GATED
        if (!writer.checkpoints.canSeal) return CheckpointWritingOutcome.NOT_READY
        val record = store.read(workspaceId) ?: return CheckpointWritingOutcome.STORE_FAILED
        val now = clock.currentEpochMillis()
        val today = now.floorDiv(DAY_MILLIS)
        if (record.attemptDay == today) return CheckpointWritingOutcome.ATTEMPTED_TODAY
        var known = listOfNotNull(record.knownHorizon, writer.checkpoints.newestMergedHorizon).maxOrNull()
        if (!isDue(writer, known, now)) return CheckpointWritingOutcome.NOT_DUE
        val names = writer.checkpoints.recentHeadNames(LOOKUP_DAYS)
        if (names.isEmpty()) return CheckpointWritingOutcome.FAILED
        when (val lookup = mailbox.fetchFirstRecord(workspace.binding, names.map(SyncIdentifier::copyBytes))) {
            RecordLookupResult.Unsupported -> {
                return CheckpointWritingOutcome.UNSUPPORTED
            }

            // No head in the last days: the local due check stands.
            RecordLookupResult.NotFound -> {}

            is RecordLookupResult.Found -> {
                if (lookup.copyIdentifier().contentEquals(names.first().copyBytes())) {
                    store.recordAttempt(workspaceId, today)
                    return CheckpointWritingOutcome.HEAD_EXISTS
                }
                // An older head counts as known only when its horizon is not ahead of this device's clock.
                val horizon = writer.checkpoints.readCheckpointHead(lookup.copyPayload())?.header?.horizonMillis
                if (horizon != null && horizon <= now + FUTURE_HORIZON_MILLIS) {
                    store.raiseKnownHorizon(workspaceId, horizon)
                    known = maxOf(known ?: horizon, horizon)
                    if (!isDue(writer, known, now)) return CheckpointWritingOutcome.NOT_DUE
                }
            }

            else -> {
                return CheckpointWritingOutcome.LOOKUP_FAILED
            }
        }
        val ownEarlier = store.ownAuthors(workspaceId) ?: return CheckpointWritingOutcome.STORE_FAILED
        val sealed = writer.checkpoints.sealCheckpoint(writer.revision, ownEarlier)
        // The attempt counts once sealed or refused, so a failing day does not seal again on every pass.
        if (!store.recordAttempt(workspaceId, today)) return CheckpointWritingOutcome.STORE_FAILED
        if (sealed !is CheckpointSealResult.Sealed) return CheckpointWritingOutcome.REFUSED
        return save(workspace, sealed)
    }

    private fun isDue(
        writer: SyncWriter,
        knownHorizon: Long?,
        now: Long,
    ): Boolean {
        return when {
            knownHorizon == null -> writer.checkpoints.operationsAfter(null) >= DUE_OPERATIONS
            now - knownHorizon > DUE_AFTER_MILLIS -> true
            else -> writer.checkpoints.operationsAfter(knownHorizon) >= DUE_OPERATIONS
        }
    }

    private suspend fun save(
        workspace: EstablishedWorkspace,
        sealed: CheckpointSealResult.Sealed,
    ): CheckpointWritingOutcome {
        val chunks = sealed.chunks.dropLast(1)
        val saved = mutableListOf<CheckpointChunk>()
        try {
            for (chunk in chunks) {
                val result = mailbox.saveBundle(workspace.binding, chunk.name.copyBytes(), chunk.bundle.copyBytes())
                if (result != BundleSaveResult.Saved && result != BundleSaveResult.Identical) {
                    deleteChunks(workspace, sealed, saved)
                    return CheckpointWritingOutcome.CHUNK_FAILED
                }
                saved += chunk
            }
        } catch (cancellation: CancellationException) {
            withContext(NonCancellable) { deleteChunks(workspace, sealed, saved) }
            throw cancellation
        }
        val head = sealed.chunks.last()
        return when (mailbox.saveBundle(workspace.binding, sealed.headName.copyBytes(), head.bundle.copyBytes())) {
            BundleSaveResult.Saved, BundleSaveResult.Identical -> {
                store.raiseKnownHorizon(workspace.context.workspaceId, sealed.horizonMillis)
                CheckpointWritingOutcome.WRITTEN
            }

            BundleSaveResult.Conflict -> {
                // Another device wrote today's head first: its checkpoint stands and these chunks are nobody's.
                deleteChunks(workspace, sealed, saved)
                CheckpointWritingOutcome.LOST
            }

            // The head may have landed: its chunks stay.
            else -> {
                CheckpointWritingOutcome.HEAD_UNKNOWN
            }
        }
    }

    /** Best effort; a process that dies first leaves the chunks for the removal walk. */
    private suspend fun deleteChunks(
        workspace: EstablishedWorkspace,
        sealed: CheckpointSealResult.Sealed,
        saved: List<CheckpointChunk>,
    ) {
        if (saved.isEmpty()) return
        try {
            mailbox.deleteCheckpointChunks(workspace.binding, sealed.checkpointId.copyBytes(), saved.map { chunk -> chunk.name.copyBytes() })
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            // Left for the removal walk, like the chunks of a process that died.
        }
    }

    companion object {
        const val DUE_OPERATIONS: Int = 100
        const val DUE_AFTER_MILLIS: Long = 7 * DAY_MILLIS
        const val LOOKUP_DAYS: Int = 8
        const val FUTURE_HORIZON_MILLIS: Long = 3_600_000L
    }
}

private const val DAY_MILLIS = 86_400_000L

/** What one writing step did; for tests and the verification log, never shown. */
internal enum class CheckpointWritingOutcome {
    NOT_AUTHORED,
    GATED,
    NOT_READY,
    ATTEMPTED_TODAY,
    NOT_DUE,
    UNSUPPORTED,
    LOOKUP_FAILED,
    HEAD_EXISTS,
    REFUSED,
    WRITTEN,
    LOST,
    HEAD_UNKNOWN,
    CHUNK_FAILED,
    STORE_FAILED,
    FAILED,
}

/**
 * The device marker of own author ids: SHA-256 of a domain and [platformDeviceId], a value the platform keeps per
 * device and that a backup or a migration does not carry (`identifierForVendor` on iOS, the Mac's platform UUID).
 * Null when the platform gives none; the raw identifier is never stored.
 */
internal fun checkpointDeviceMarker(
    crypto: SyncCryptoProvider,
    platformDeviceId: String?,
): ByteArray? {
    val id = platformDeviceId?.takeIf(String::isNotBlank) ?: return null
    return crypto.sha256(DEVICE_MARKER_DOMAIN.encodeToByteArray() + id.encodeToByteArray())?.takeIf { it.size == DEVICE_MARKER_BYTES }
}

private const val DEVICE_MARKER_DOMAIN = "app.posato.sync.own-author-device.v1"
private const val DEVICE_MARKER_BYTES = 32

/** The writing state of one workspace on this device. */
internal data class CheckpointWritingRecord(
    val attemptDay: Long?,
    val knownHorizon: Long?,
)

/** Device-local writing state (migration 21), never synchronized; a failure answers null or false and skips writing. */
internal interface CheckpointWritingStore {
    suspend fun read(workspaceId: WorkspaceId): CheckpointWritingRecord?

    suspend fun recordAttempt(
        workspaceId: WorkspaceId,
        day: Long,
    ): Boolean

    suspend fun raiseKnownHorizon(
        workspaceId: WorkspaceId,
        horizonMillis: Long,
    ): Boolean

    suspend fun recordOwnAuthor(
        workspaceId: WorkspaceId,
        authorId: AuthorId,
    ): Boolean

    suspend fun ownAuthors(workspaceId: WorkspaceId): Set<AuthorId>?

    /** No store: writing never starts. */
    object None : CheckpointWritingStore {
        override suspend fun read(workspaceId: WorkspaceId): CheckpointWritingRecord? = null

        override suspend fun recordAttempt(
            workspaceId: WorkspaceId,
            day: Long,
        ): Boolean = false

        override suspend fun raiseKnownHorizon(
            workspaceId: WorkspaceId,
            horizonMillis: Long,
        ): Boolean = false

        override suspend fun recordOwnAuthor(
            workspaceId: WorkspaceId,
            authorId: AuthorId,
        ): Boolean = false

        override suspend fun ownAuthors(workspaceId: WorkspaceId): Set<AuthorId>? = null
    }
}

/** Removing the workspace clears these rows with the rest of its state (`SqlBootstrapStore.clearEstablished`). */
internal class SqlCheckpointWritingStore(
    private val database: PosatoDatabase,
    private val databaseDispatcher: CoroutineDispatcher,
    /**
     * A 32-byte value of this device that a backup or a migration does not carry ([checkpointDeviceMarker]), or null
     * when the platform gives none: own author ids are kept and returned only under it, so a database copied from
     * another device never offers that device's live incarnations for retirement. Null keeps none.
     */
    private val deviceMarker: ByteArray?,
) : CheckpointWritingStore {
    private val queries get() = database.syncCheckpointWritingQueries

    override suspend fun read(workspaceId: WorkspaceId): CheckpointWritingRecord? {
        return quietly {
            val row = queries.selectCheckpointWriting(workspaceId.value.copyBytes()).awaitAsOneOrNull()
            CheckpointWritingRecord(row?.attempt_day, row?.known_horizon)
        }
    }

    override suspend fun recordAttempt(
        workspaceId: WorkspaceId,
        day: Long,
    ): Boolean {
        return quietly {
            queries.insertCheckpointWritingRow(workspaceId.value.copyBytes())
            queries.updateAttemptDay(day, workspaceId.value.copyBytes())
        } != null
    }

    override suspend fun raiseKnownHorizon(
        workspaceId: WorkspaceId,
        horizonMillis: Long,
    ): Boolean {
        return quietly {
            queries.insertCheckpointWritingRow(workspaceId.value.copyBytes())
            queries.raiseKnownHorizon(horizonMillis, workspaceId.value.copyBytes())
        } != null
    }

    override suspend fun recordOwnAuthor(
        workspaceId: WorkspaceId,
        authorId: AuthorId,
    ): Boolean {
        val marker = deviceMarker ?: return true
        return quietly {
            queries.insertOwnAuthor(workspaceId.value.copyBytes(), authorId.value.copyBytes(), marker.copyOf())
            queries.evictOwnAuthorsBeyond(OWN_AUTHORS_KEPT)
        } != null
    }

    override suspend fun ownAuthors(workspaceId: WorkspaceId): Set<AuthorId>? {
        val marker = deviceMarker ?: return emptySet()
        return quietly {
            queries.selectOwnAuthors(workspaceId.value.copyBytes(), marker.copyOf()).awaitAsList().mapTo(HashSet()) { bytes ->
                AuthorId(checkNotNull(SyncIdentifier.fromExactBytes(bytes)))
            }
        }
    }

    /** One transaction; a failure answers null. */
    private suspend fun <T> quietly(block: suspend () -> T): T? {
        return withContext(databaseDispatcher) {
            try {
                database.transactionWithResult { block() }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                null
            }
        }
    }

    private companion object {
        /** An incarnation dropped beyond this is never retired; it stays among the authors, which is harmless. */
        const val OWN_AUTHORS_KEPT = 512L
    }
}
