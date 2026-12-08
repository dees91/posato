package app.posato.feature.sync.data

import app.posato.feature.sync.domain.HybridLogicalClock
import app.posato.feature.sync.domain.SyncContext
import app.posato.feature.sync.domain.TransportKey

/**
 * The compacted base's authentication (bounded join phase 3): HMAC-SHA-256 under the workspace key over a domain
 * string, the context, the horizon, the clock at compaction, and the base state as the replica stores it. A fact in
 * the base therefore needs workspace-key possession, like a fact in a row.
 */
internal class ReplicaBaseCodec(
    private val crypto: SyncCryptoProvider,
) {
    /**
     * The base of [state] in its canonical form (as the replica reads it back), or null when its stored form exceeds
     * the checkpoint state bound, it is not a well-formed base, or the MAC fails.
     */
    fun seal(
        context: SyncContext,
        transportKey: TransportKey,
        horizonMillis: Long,
        clock: HybridLogicalClock,
        state: CheckpointState,
    ): ReplicaBase? {
        val stored = encodeStoredCheckpointState(state) ?: return null
        val canonical = decodeStoredCheckpointState(stored) ?: return null
        if (replicaBaseStateFailure(canonical, horizonMillis, clock)) return null
        val mac = mac(context, transportKey, horizonMillis, clock, stored) ?: return null
        return ReplicaBase(horizonMillis, clock, canonical, ImmutableBytes(mac))
    }

    /** Whether [base] is well formed and carries the workspace key's MAC for [context]. */
    fun isAuthentic(
        base: ReplicaBase,
        context: SyncContext,
        transportKey: TransportKey,
    ): Boolean {
        if (replicaBaseStateFailure(base.state, base.horizonMillis, base.clock)) return false
        val stored = encodeStoredCheckpointState(base.state) ?: return false
        val expected = mac(context, transportKey, base.horizonMillis, base.clock, stored) ?: return false
        return constantTimeEquals(expected, base.mac.copyBytes())
    }

    private fun mac(
        context: SyncContext,
        transportKey: TransportKey,
        horizonMillis: Long,
        clock: HybridLogicalClock,
        stored: ByteArray,
    ): ByteArray? {
        val writer = CanonicalWriter()
        val message = try {
            writer.writeOwnedBytes(baseDomain.copyOf())
            writer.writeOwnedBytes(context.workspaceId.value.copyBytes())
            writer.writeOwnedBytes(context.transportEpochId.value.copyBytes())
            writer.writeOwnedBytes(context.keyEpochId.value.copyBytes())
            writer.writeLong(horizonMillis)
            writer.writeLong(clock.physicalMillis)
            writer.writeU16(clock.logicalCounter)
            writer.writeBlobs(listOf(stored))
            writer.consumeBytes()
        } finally {
            writer.clear()
        }
        val mac = transportKey.useBytes { key -> crypto.hmacSha256(key, message) ?: ByteArray(0) }
        return mac?.takeIf { bytes -> bytes.size == MAC_BYTES }
    }
}

/** The content the base row adds to the replica's content summary. */
internal fun ReplicaBase.rowContent(): ByteArray? {
    val stored = encodeStoredCheckpointState(state) ?: return null
    val writer = CanonicalWriter()
    return try {
        writer.writeLong(horizonMillis)
        writer.writeLong(clock.physicalMillis)
        writer.writeU16(clock.logicalCounter)
        writer.writeBlobs(listOf(stored, mac.copyBytes()))
        writer.consumeBytes()
    } finally {
        writer.clear()
    }
}

private fun constantTimeEquals(
    left: ByteArray,
    right: ByteArray,
): Boolean {
    if (left.size != right.size) return false
    var difference = 0
    left.indices.forEach { index -> difference = difference or (left[index].toInt() xor right[index].toInt()) }
    return difference == 0
}

private val baseDomain = "app.posato.sync.replica-base.v1".encodeToByteArray()
internal const val REPLICA_BASE_MAC_BYTES = 32
private const val MAC_BYTES = REPLICA_BASE_MAC_BYTES
