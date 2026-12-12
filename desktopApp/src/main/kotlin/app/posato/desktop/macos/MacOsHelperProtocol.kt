@file:Suppress("MagicNumber")

package app.posato.desktop.macos

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest

internal object MacOsHelperProtocol {
    const val MAXIMUM_FRAME_BYTES: Int = 512 * 1024
    const val IDENTIFIER_BYTES: Int = 16
    const val MAXIMUM_OPERATIONS: Int = 256
    const val HEADER_BYTES: Int = 68
    const val MAXIMUM_LIFECYCLE_DEADLINE_MILLISECONDS: Int = 120_000
    const val MAXIMUM_CONFIGURE_DEADLINE_MILLISECONDS: Int = 10_000
    const val MAXIMUM_SELECTION_DEADLINE_MILLISECONDS: Int = 1_800_000
    const val LIFECYCLE_CAPABILITY: Long = 1L
    const val APPLICATION_SELECTION_CAPABILITY: Long = 2L
    const val BROWSER_DOMAIN_CONFIGURE_CAPABILITY: Long = 4L
    const val APPLICATION_ENFORCEMENT_CAPABILITY: Long = 8L

    private val CONFIGURE_OPERATIONS = setOf(
        HelperOperation.ConfigureBrowserDomains,
        HelperOperation.ConfigureApplications,
        HelperOperation.ReplaceBrowserDomains,
    )

    /** A running pause's websites replaced on the live listener (MACOS-025). */
    const val BROWSER_DOMAIN_REPLACE_CAPABILITY: Long = 16L

    /** Open segments and the remaining-minutes section of a daily limit (TARGETS-015). */
    const val BUDGET_WINDOW_CAPABILITY: Long = 32L
    const val REQUIRED_PARENT_HELPER_CAPABILITIES: Long =
        LIFECYCLE_CAPABILITY or APPLICATION_SELECTION_CAPABILITY or BROWSER_DOMAIN_CONFIGURE_CAPABILITY or
            APPLICATION_ENFORCEMENT_CAPABILITY or BROWSER_DOMAIN_REPLACE_CAPABILITY or BUDGET_WINDOW_CAPABILITY
    private const val MAGIC: Int = 0x5053544F
    private const val MAJOR_VERSION: Short = 1

    fun encode(message: HelperMessage): ByteArray {
        require(message.connectionIdentifier.size == IDENTIFIER_BYTES)
        require(message.sessionIdentifier.size == IDENTIFIER_BYTES)
        require(message.requestIdentifier.size == IDENTIFIER_BYTES)
        require(message.payload.size + HEADER_BYTES <= MAXIMUM_FRAME_BYTES)
        return ByteBuffer.allocate(HEADER_BYTES + message.payload.size)
            .order(ByteOrder.BIG_ENDIAN)
            .putInt(MAGIC)
            .putShort(MAJOR_VERSION)
            .put(message.kind.code)
            .put(message.operation.code)
            .putInt(message.sequence)
            .putInt(message.deadlineMilliseconds)
            .put(message.connectionIdentifier)
            .put(message.sessionIdentifier)
            .put(message.requestIdentifier)
            .putInt(message.payload.size)
            .put(message.payload)
            .array()
    }

    fun decode(encoded: ByteArray): HelperMessage {
        require(encoded.size in HEADER_BYTES..MAXIMUM_FRAME_BYTES)
        val buffer = ByteBuffer.wrap(encoded).order(ByteOrder.BIG_ENDIAN)
        require(buffer.int == MAGIC)
        require(buffer.short == MAJOR_VERSION)
        val kindCode = buffer.get()
        val kind = HelperMessageKind.entries.singleOrNull { it.code == kindCode }
            ?: error("Unknown message kind")
        val operationCode = buffer.get()
        val operation = HelperOperation.entries.singleOrNull { it.code == operationCode }
            ?: error("Unknown operation")
        val sequence = buffer.int
        val deadline = buffer.int
        val maximumDeadline = when (operation) {
            HelperOperation.SelectApplications -> MAXIMUM_SELECTION_DEADLINE_MILLISECONDS
            in CONFIGURE_OPERATIONS -> MAXIMUM_CONFIGURE_DEADLINE_MILLISECONDS
            else -> MAXIMUM_LIFECYCLE_DEADLINE_MILLISECONDS
        }
        require(deadline in 0..maximumDeadline)
        val connection = ByteArray(IDENTIFIER_BYTES).also(buffer::get)
        val session = ByteArray(IDENTIFIER_BYTES).also(buffer::get)
        val request = ByteArray(IDENTIFIER_BYTES).also(buffer::get)
        val payloadSize = buffer.int
        require(payloadSize >= 0 && payloadSize == buffer.remaining())
        val payload = ByteArray(payloadSize).also(buffer::get)
        return HelperMessage(
            kind = kind,
            operation = operation,
            sequence = sequence,
            deadlineMilliseconds = deadline,
            connectionIdentifier = connection,
            sessionIdentifier = session,
            requestIdentifier = request,
            payload = payload,
        )
    }

    fun canonicalInputDigest(
        operation: HelperOperation,
        payload: ByteArray,
    ): ByteArray {
        return MessageDigest.getInstance("SHA-256").digest(byteArrayOf(operation.code) + payload)
    }

    fun capabilityPayload(): ByteArray {
        return ByteBuffer.allocate(Long.SIZE_BYTES)
            .order(ByteOrder.BIG_ENDIAN)
            .putLong(REQUIRED_PARENT_HELPER_CAPABILITIES)
            .array()
    }

    fun supportsRequiredParentCapabilities(payload: ByteArray): Boolean {
        if (payload.size != Long.SIZE_BYTES) {
            return false
        }
        val offered = ByteBuffer.wrap(payload).order(ByteOrder.BIG_ENDIAN).long
        return offered and REQUIRED_PARENT_HELPER_CAPABILITIES == REQUIRED_PARENT_HELPER_CAPABILITIES
    }
}

internal enum class HelperMessageKind(
    val code: Byte,
) {
    Hello(1),
    Welcome(2),
    Request(3),
    Response(4),
    Cancel(5),
}

internal enum class HelperOperation(
    val code: Byte,
) {
    None(0),
    Status(1),
    Enable(2),
    Repair(3),
    Apply(4),
    Restore(5),
    Disable(6),
    Remove(7),
    Reconcile(8),
    Renew(9),
    SelectApplications(10),
    ConfigureBrowserDomains(11),
    ConfigureApplications(12),
    PrepareGrant(13),
    Grant(14),
    RevokeGrant(15),
    ApplyWithGrant(16),
    ReplaceBrowserDomains(17),
}

internal data class HelperMessage(
    val kind: HelperMessageKind,
    val operation: HelperOperation,
    val sequence: Int,
    val deadlineMilliseconds: Int,
    val connectionIdentifier: ByteArray,
    val sessionIdentifier: ByteArray,
    val requestIdentifier: ByteArray,
    val payload: ByteArray,
) {
    override fun equals(other: Any?): Boolean {
        return other is HelperMessage &&
            kind == other.kind &&
            operation == other.operation &&
            sequence == other.sequence &&
            deadlineMilliseconds == other.deadlineMilliseconds &&
            connectionIdentifier.contentEquals(other.connectionIdentifier) &&
            sessionIdentifier.contentEquals(other.sessionIdentifier) &&
            requestIdentifier.contentEquals(other.requestIdentifier) &&
            payload.contentEquals(other.payload)
    }

    override fun hashCode(): Int {
        return sequence
    }
}
