package app.posato.feature.sync.data

import app.posato.feature.sync.domain.AuthorId
import app.posato.feature.sync.domain.BundleId
import app.posato.feature.sync.domain.HybridLogicalClock
import app.posato.feature.sync.domain.OperationOrder
import app.posato.feature.sync.domain.PauseSetId
import app.posato.feature.sync.domain.StateEntry
import app.posato.feature.sync.domain.SyncFormatLimits
import app.posato.feature.sync.domain.SyncIdentifier
import app.posato.feature.sync.domain.SyncOperationPayload

internal class RawEntry(
    val clock: HybridLogicalClock?,
    val authorIndex: Int,
    val operationId: BundleId?,
    val payload: SyncOperationPayload,
)

internal class RawState(
    val highestKind: Int,
    val greatestClock: HybridLogicalClock,
    val authors: List<ByteArray>,
    val retired: List<AuthorId>,
    val entries: List<RawEntry>,
    val carried: List<ByteArray>,
    val optional: List<ByteArray>,
    val token: ByteArray,
)

/** Resolves bundles with [open], given each bundle and its position over authors, carried, then optional. */
internal fun RawState.resolve(open: (ByteArray, Int) -> CheckpointBundle?): CheckpointState? {
    var position = 0
    val authors = authors.map { bytes -> open(bytes, position++) ?: return null }
    val carried = carried.map { bytes -> open(bytes, position++) ?: return null }
    val optional = optional.map { bytes -> open(bytes, position++) ?: return null }
    val table = authors.map { author -> author.operation.authorId } + retired
    val entries = entries.map { entry ->
        val order = entry.clock?.let { clock ->
            OperationOrder(clock, table.getOrNull(entry.authorIndex) ?: return null, checkNotNull(entry.operationId))
        }
        StateEntry(order, entry.payload)
    }
    return CheckpointState(highestKind, greatestClock, authors, retired, entries, carried, optional, ImmutableBytes(token))
}

internal fun encodeState(state: CheckpointState): ByteArray? {
    val authors = state.authors.sortedBy { author -> author.operation.authorId.value }
    val retired = state.retired.sortedBy(AuthorId::value)
    val indexes = (authors.map { author -> author.operation.authorId } + retired).withIndex().associate { (index, id) -> id to index }
    val entries = state.entries.map { entry -> encodeEntry(entry, indexes) ?: return null }.sortedWith(::compareBytes)
    val writer = CanonicalWriter()
    return try {
        writer.writeU16(STATE_FORMAT)
        writer.writeU16(state.highestKind)
        writer.writeLong(state.greatestClock.physicalMillis)
        writer.writeU16(state.greatestClock.logicalCounter)
        writer.writeBlobs(authors.map { author -> author.bundle.copyBytes() })
        writer.writeU32(retired.size.toLong())
        retired.forEach { id -> writer.writeOwnedBytes(id.value.copyBytes()) }
        writer.writeBlobs(entries)
        writer.writeBlobs(state.carried.sortedBy { carried -> carried.operation.operationId.value }.map { carried -> carried.bundle.copyBytes() })
        writer.writeBlobs(state.optional.sortedBy { carried -> carried.operation.operationId.value }.map { carried -> carried.bundle.copyBytes() })
        writer.writeU32(state.token.copyBytes().size.toLong())
        writer.writeOwnedBytes(state.token.copyBytes())
        writer.consumeBytes().takeIf { bytes -> bytes.size <= MAX_STATE_BYTES }
    } catch (_: IllegalArgumentException) {
        null
    } finally {
        writer.clear()
    }
}

internal fun decodeRawState(bytes: ByteArray): RawState? {
    val reader = CanonicalReader(bytes)
    if (reader.readU16() != STATE_FORMAT) return null
    val highestKind = reader.readU16() ?: return null
    val physical = reader.readLong()?.takeIf { value -> value in 0..SyncFormatLimits.MAX_PHYSICAL_MILLIS } ?: return null
    val logical = reader.readU16() ?: return null
    val authors = reader.readBlobs() ?: return null
    val retired = reader.readRetired() ?: return null
    val entries = reader.readEntries() ?: return null
    val carried = reader.readBlobs() ?: return null
    val optional = reader.readBlobs() ?: return null
    val tokenLength = reader.readU32()?.takeIf { value -> value <= reader.remaining }?.toInt() ?: return null
    val token = reader.readBytes(tokenLength) ?: return null
    if (reader.remaining != 0) return null
    return RawState(highestKind, HybridLogicalClock(physical, logical), authors, retired, entries, carried, optional, token)
}

private fun CanonicalReader.readRetired(): List<AuthorId>? {
    val retiredCount = readCount(SyncFormatLimits.IDENTIFIER_BYTES) ?: return null
    return List(retiredCount) {
        readBytes(SyncFormatLimits.IDENTIFIER_BYTES)?.let(SyncIdentifier::fromUuidV4Bytes)?.let(::AuthorId) ?: return null
    }
}

private fun CanonicalReader.readEntries(): List<RawEntry>? {
    val entryBytes = readBlobs() ?: return null
    if (!entryBytes.isStrictlyAscendingBytes()) return null
    return entryBytes.map { entry -> decodeEntry(entry) ?: return null }
}

private fun encodeEntry(
    entry: StateEntry,
    indexes: Map<AuthorId, Int>,
): ByteArray? {
    val payload = SyncOperationCodec.encodePayload(entry.payload.withExplicitSet()) ?: return null
    val writer = CanonicalWriter()
    return try {
        val order = entry.order
        if (order == null) {
            writer.writeByte(0)
        } else {
            writer.writeByte(1)
            writer.writeLong(order.clock.physicalMillis)
            writer.writeU16(order.clock.logicalCounter)
            writer.writeU32((indexes[order.authorId] ?: return null).toLong())
            writer.writeOwnedBytes(order.operationId.value.copyBytes())
        }
        writer.writeOwnedBytes(payload)
        writer.consumeBytes()
    } finally {
        writer.clear()
    }
}

private fun decodeEntry(bytes: ByteArray): RawEntry? {
    val reader = CanonicalReader(bytes)
    return when (reader.readByte()) {
        0 -> reader.readBytes(reader.remaining)?.let(SyncOperationCodec::decodePayload)
            ?.let { payload -> RawEntry(null, 0, null, payload) }

        1 -> reader.readOrderedEntry()

        else -> null
    }
}

private fun CanonicalReader.readOrderedEntry(): RawEntry? {
    val physical = readLong()?.takeIf { value -> value in 0..SyncFormatLimits.MAX_PHYSICAL_MILLIS } ?: return null
    val logical = readU16() ?: return null
    val index = readU32()?.takeIf { value -> value <= Int.MAX_VALUE }?.toInt() ?: return null
    val operationId = readBytes(SyncFormatLimits.IDENTIFIER_BYTES)?.let(SyncIdentifier::fromUuidV4Bytes)?.let(::BundleId) ?: return null
    val payload = readBytes(remaining)?.let(SyncOperationCodec::decodePayload) ?: return null
    return RawEntry(HybridLogicalClock(physical, logical), index, operationId, payload)
}

/** Entries name their set explicitly, so the reader never meets the legacy kinds 2, 3, 6, and 8. */
private fun SyncOperationPayload.withExplicitSet(): SyncOperationPayload {
    return when (this) {
        is SyncOperationPayload.DomainPresent -> if (setId == null) copy(setId = PauseSetId.FIRST) else this
        is SyncOperationPayload.DomainAbsent -> if (setId == null) copy(setId = PauseSetId.FIRST) else this
        is SyncOperationPayload.SchedulePut -> if (setId == null) copy(setId = PauseSetId.FIRST) else this
        is SyncOperationPayload.SessionStart -> if (setId == null) copy(setId = PauseSetId.FIRST) else this
        else -> this
    }
}

private const val STATE_FORMAT = 1
private const val MAX_STATE_BYTES = 512 * 1_024 - Int.SIZE_BYTES
