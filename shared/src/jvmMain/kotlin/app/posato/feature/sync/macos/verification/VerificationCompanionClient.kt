package app.posato.feature.sync.macos.verification

import app.posato.feature.sync.macos.MacOsSyncCompanionProtocol
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Path
import java.security.SecureRandom
import java.util.concurrent.TimeUnit

/** The verification-only companion operations of the ADR 0007 amendment of 2026-10-09, outside the product set. */
internal enum class VerificationSeamOperation(
    val code: Byte,
) {
    DeleteZone(201.toByte()),
    ZoneStats(202.toByte()),

    /** The checkpoint seal's environment check (ADR 0007 amendment, phase 2a); it reads and changes nothing. */
    EnvironmentCheck(203.toByte()),
}

internal enum class VerificationSeamOutcome {
    DeletedAndAbsent,
    AlreadyAbsent,
    AnchorPresent,
    Refused,
    Retryable,
    AccountChanged,
    Unknown,
}

/** One counted change page of the zone: counts by record type and deletions, never a record name or field. */
internal sealed interface ZoneStatsPageResult {
    class Page(
        val anchors: Long,
        val bundles: Long,
        val others: Long,
        val deleted: Long,
        val moreComing: Boolean,
        val token: ByteArray,
    ) : ZoneStatsPageResult

    data object ZoneMissing : ZoneStatsPageResult

    data class Failed(
        val outcome: VerificationSeamOutcome,
    ) : ZoneStatsPageResult
}

/**
 * Talks to the companion for verification-only operations with its own framing and decoder, so the product
 * client and its operation set never see these codes. Every response must carry the seam marker; a release
 * companion rejects the code, which reads here as [VerificationSeamOutcome.Unknown].
 */
internal class VerificationCompanionClient(
    private val executable: Path,
    private val random: SecureRandom = SecureRandom(),
) {
    suspend fun run(
        operation: VerificationSeamOperation,
        binding: ByteArray,
    ): VerificationSeamOutcome {
        require(binding.size == MacOsSyncCompanionProtocol.BINDING_BYTES)
        val (outcome, payload) = request(operation, binding) ?: return VerificationSeamOutcome.Unknown
        if (!payload.contentEquals(MARKER)) return VerificationSeamOutcome.Unknown
        return outcome.seamOutcome()
    }

    /**
     * Whether the companion answers that it runs in the Development environment with a Development signature for
     * the account of [binding]: null when it does, otherwise the refusal.
     */
    suspend fun environmentCheck(binding: ByteArray): VerificationSeamOutcome? {
        require(binding.size == MacOsSyncCompanionProtocol.BINDING_BYTES)
        val (outcome, payload) = request(VerificationSeamOperation.EnvironmentCheck, binding) ?: return VerificationSeamOutcome.Unknown
        if (!payload.contentEquals(MARKER)) return VerificationSeamOutcome.Unknown
        return if (outcome == MacOsSyncCompanionProtocol.OUTCOME_FOUND) null else outcome.seamOutcome()
    }

    /** Counts one change page from [cursor]; an empty cursor starts from no token. */
    suspend fun zoneStatsPage(
        binding: ByteArray,
        cursor: ByteArray,
    ): ZoneStatsPageResult {
        val (outcome, payload) = request(VerificationSeamOperation.ZoneStats, MacOsSyncCompanionProtocol.cursorPayload(binding, cursor))
            ?: return ZoneStatsPageResult.Failed(VerificationSeamOutcome.Unknown)
        val marked = payload.size >= MARKER.size && payload.copyOfRange(0, MARKER.size).contentEquals(MARKER)
        return when {
            !marked -> ZoneStatsPageResult.Failed(VerificationSeamOutcome.Unknown)
            outcome == MacOsSyncCompanionProtocol.OUTCOME_FOUND -> statsPage(payload)
            outcome == MacOsSyncCompanionProtocol.OUTCOME_MISSING -> ZoneStatsPageResult.ZoneMissing
            else -> ZoneStatsPageResult.Failed(outcome.seamOutcome())
        }
    }

    private fun statsPage(payload: ByteArray): ZoneStatsPageResult {
        val fixed = MARKER.size + STATS_COUNTS * Int.SIZE_BYTES + 1
        if (payload.size < fixed) return ZoneStatsPageResult.Failed(VerificationSeamOutcome.Unknown)
        val buffer = ByteBuffer.wrap(payload, MARKER.size, payload.size - MARKER.size).order(ByteOrder.BIG_ENDIAN)
        val counts = List(STATS_COUNTS) { buffer.int.toLong() and UNSIGNED_INT_MASK }
        val moreComing = buffer.get() == 1.toByte()
        val token = payload.copyOfRange(fixed, payload.size)
        if (token.size > MacOsSyncCompanionProtocol.CURSOR_BYTES) return ZoneStatsPageResult.Failed(VerificationSeamOutcome.Unknown)
        return ZoneStatsPageResult.Page(counts[0], counts[1], counts[2], counts[STATS_COUNTS - 1], moreComing, token)
    }

    /** The response's outcome byte and payload, or null when no well-formed response to this request came back. */
    private suspend fun request(
        operation: VerificationSeamOperation,
        payload: ByteArray,
    ): Pair<Byte, ByteArray>? {
        val identifier = ByteArray(MacOsSyncCompanionProtocol.IDENTIFIER_BYTES).also(random::nextBytes)
        identifier[0] = (identifier[0].toInt() or 1).toByte()
        val response = withContext(Dispatchers.IO) { exchange(frame(operation, identifier, payload)) } ?: return null
        return decode(response, operation, identifier)
    }

    private fun frame(
        operation: VerificationSeamOperation,
        identifier: ByteArray,
        payload: ByteArray,
    ): ByteArray {
        return ByteBuffer.allocate(MacOsSyncCompanionProtocol.HEADER_BYTES + payload.size)
            .order(ByteOrder.BIG_ENDIAN)
            .putInt(MacOsSyncCompanionProtocol.MAGIC)
            .putShort(MacOsSyncCompanionProtocol.MAJOR_VERSION)
            .put(operation.code)
            .put(identifier)
            .putInt(DEADLINE_MILLISECONDS)
            .putLong(MacOsSyncCompanionProtocol.CLOUDKIT_CAPABILITY)
            .put(0)
            .putInt(payload.size)
            .put(payload)
            .array()
    }

    private fun exchange(frame: ByteArray): ByteArray? {
        val builder = ProcessBuilder(executable.toString())
        builder.environment().clear()
        System.getenv("HOME")?.let { home -> builder.environment()["HOME"] = home }
        val process = builder.start()
        return try {
            process.outputStream.use { stream ->
                stream.write(ByteBuffer.allocate(LENGTH_PREFIX_BYTES).order(ByteOrder.BIG_ENDIAN).putInt(frame.size).array())
                stream.write(frame)
            }
            val finished = process.waitFor(DEADLINE_MILLISECONDS + GRACE_MILLISECONDS, TimeUnit.MILLISECONDS)
            if (finished) unframe(process.inputStream.readAllBytes()) else null
        } catch (_: IOException) {
            null
        } finally {
            process.destroyForcibly()
        }
    }

    private fun unframe(output: ByteArray): ByteArray? {
        if (output.size < LENGTH_PREFIX_BYTES) return null
        val size = ByteBuffer.wrap(output, 0, LENGTH_PREFIX_BYTES).order(ByteOrder.BIG_ENDIAN).int
        val complete = size == output.size - LENGTH_PREFIX_BYTES && size <= MacOsSyncCompanionProtocol.MAXIMUM_FRAME_BYTES
        return if (complete) output.copyOfRange(LENGTH_PREFIX_BYTES, output.size) else null
    }

    private fun decode(
        response: ByteArray,
        operation: VerificationSeamOperation,
        identifier: ByteArray,
    ): Pair<Byte, ByteArray>? {
        if (response.size < MacOsSyncCompanionProtocol.HEADER_BYTES) return null
        val buffer = ByteBuffer.wrap(response).order(ByteOrder.BIG_ENDIAN)
        val matches = buffer.int == MacOsSyncCompanionProtocol.MAGIC &&
            buffer.short == MacOsSyncCompanionProtocol.MAJOR_VERSION &&
            buffer.get() == operation.code &&
            ByteArray(MacOsSyncCompanionProtocol.IDENTIFIER_BYTES).also(buffer::get).contentEquals(identifier)
        if (!matches) return null
        buffer.int
        buffer.long
        val outcome = buffer.get()
        val payload = ByteArray(buffer.int.coerceIn(0, buffer.remaining())).also(buffer::get)
        return outcome to payload
    }

    private fun Byte.seamOutcome(): VerificationSeamOutcome {
        return when (this) {
            MacOsSyncCompanionProtocol.OUTCOME_DELETED -> VerificationSeamOutcome.DeletedAndAbsent
            MacOsSyncCompanionProtocol.OUTCOME_MISSING -> VerificationSeamOutcome.AlreadyAbsent
            MacOsSyncCompanionProtocol.OUTCOME_ANCHOR_PRESENT -> VerificationSeamOutcome.AnchorPresent
            MacOsSyncCompanionProtocol.OUTCOME_RESTRICTED -> VerificationSeamOutcome.Refused
            MacOsSyncCompanionProtocol.OUTCOME_RETRYABLE -> VerificationSeamOutcome.Retryable
            MacOsSyncCompanionProtocol.OUTCOME_ACCOUNT_CHANGED -> VerificationSeamOutcome.AccountChanged
            else -> VerificationSeamOutcome.Unknown
        }
    }

    companion object {
        /** The seam marker; release companions never carry it (ADR 0007 amendment of 2026-10-09). */
        val MARKER: ByteArray = "posato-verification-seams-v1".toByteArray()
        private const val DEADLINE_MILLISECONDS: Int = 60_000
        private const val GRACE_MILLISECONDS: Long = 5_000
        private const val LENGTH_PREFIX_BYTES: Int = 4
        private const val STATS_COUNTS: Int = 4
        private const val UNSIGNED_INT_MASK: Long = 0xFFFF_FFFFL
    }
}
