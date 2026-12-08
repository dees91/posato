package app.posato.feature.sync.mailbox

internal const val MAILBOX_BUNDLE_IDENTIFIER_BYTES: Int = 16
internal const val MAILBOX_BUNDLE_BYTES: Int = 65_536
internal const val MAILBOX_CURSOR_BYTES: Int = 16_384

internal class MailboxBundle private constructor(
    private val identifier: ByteArray,
    private val payload: ByteArray,
) {
    fun copyIdentifier(): ByteArray {
        return identifier.copyOf()
    }

    fun copyPayload(): ByteArray {
        return payload.copyOf()
    }

    override fun equals(other: Any?): Boolean {
        return other is MailboxBundle &&
            identifier.contentEquals(other.identifier) &&
            payload.contentEquals(other.payload)
    }

    override fun hashCode(): Int {
        return 31 * identifier.contentHashCode() + payload.contentHashCode()
    }

    override fun toString(): String {
        return "MailboxBundle(redacted)"
    }

    companion object {
        fun fromParts(
            identifier: ByteArray,
            payload: ByteArray,
        ): MailboxBundle? {
            if (identifier.size != MAILBOX_BUNDLE_IDENTIFIER_BYTES) {
                return null
            }
            if (payload.size !in 1..MAILBOX_BUNDLE_BYTES) {
                return null
            }
            return MailboxBundle(identifier.copyOf(), payload.copyOf())
        }
    }
}

internal class MailboxCursor private constructor(
    private val bytes: ByteArray,
) {
    fun copyBytes(): ByteArray {
        return bytes.copyOf()
    }

    fun isFirstPage(): Boolean {
        return bytes.isEmpty()
    }

    override fun equals(other: Any?): Boolean {
        return other is MailboxCursor && bytes.contentEquals(other.bytes)
    }

    override fun hashCode(): Int {
        return bytes.contentHashCode()
    }

    override fun toString(): String {
        return "MailboxCursor(redacted)"
    }

    companion object {
        fun fromBytes(bytes: ByteArray): MailboxCursor? {
            if (bytes.size > MAILBOX_CURSOR_BYTES) {
                return null
            }
            return MailboxCursor(bytes.copyOf())
        }
    }
}

/** The most bundles one applying change page carries (ADR 0007 amendment of 2026-12-07). */
internal const val MAILBOX_PAGE_BUNDLES: Int = 100

/** One change page in transport order; [nextCursor] covers every bundle in it and is committed only with all of them. */
internal data class ChangePage(
    val bundles: List<MailboxBundle>,
    val moreChanges: Boolean,
    val nextCursor: MailboxCursor,
) {
    constructor(
        bundle: MailboxBundle?,
        moreChanges: Boolean,
        nextCursor: MailboxCursor,
    ) : this(listOfNotNull(bundle), moreChanges, nextCursor)

    override fun toString(): String {
        return "ChangePage(redacted)"
    }
}

internal sealed interface BundleSaveResult {
    data object Saved : BundleSaveResult

    data object Identical : BundleSaveResult

    data object Conflict : BundleSaveResult

    data object Retryable : BundleSaveResult

    data object AccountChanged : BundleSaveResult

    data object UnknownOutcome : BundleSaveResult

    data object IntegrityFailure : BundleSaveResult
}

internal sealed interface ChangeFetchResult {
    data object TokenExpired : ChangeFetchResult

    data class Page(
        val page: ChangePage,
    ) : ChangeFetchResult

    data object ZoneMissing : ChangeFetchResult

    data object Retryable : ChangeFetchResult

    data object AccountChanged : ChangeFetchResult

    data object UnknownOutcome : ChangeFetchResult

    data object IntegrityFailure : ChangeFetchResult
}

/** The most record names one lookup takes: tomorrow and the 730 days before it, newest first, and today twice over. */
internal const val MAILBOX_LOOKUP_NAMES: Int = 732

internal sealed interface RecordLookupResult {
    class Found(
        identifier: ByteArray,
        payload: ByteArray,
    ) : RecordLookupResult {
        private val identifierBytes = identifier.copyOf()
        private val payloadBytes = payload.copyOf()

        fun copyIdentifier(): ByteArray {
            return identifierBytes.copyOf()
        }

        fun copyPayload(): ByteArray {
            return payloadBytes.copyOf()
        }

        override fun toString(): String {
            return "RecordLookupResult.Found(redacted)"
        }
    }

    data object NotFound : RecordLookupResult

    data object Unsupported : RecordLookupResult

    data object ZoneMissing : RecordLookupResult

    data object Retryable : RecordLookupResult

    data object AccountChanged : RecordLookupResult

    data object UnknownOutcome : RecordLookupResult
}

/** The most chunks of one checkpoint, so the most names one chunk deletion takes. */
internal const val MAILBOX_CHECKPOINT_CHUNKS: Int = 9

/** The outcome of deleting a lost checkpoint's chunks; nothing retries it. */
internal enum class ChunkDeleteResult {
    /** Every named chunk is gone. */
    DELETED,

    /** A named record is not a chunk of that checkpoint, or the request was malformed: nothing was deleted. */
    REFUSED,

    /** The transport has no checkpoints. */
    UNSUPPORTED,

    /** The provider failed or gave no outcome. */
    FAILED,
}

internal sealed interface RecordDeleteResult {
    data object DeletedAndAbsent : RecordDeleteResult

    data object Retryable : RecordDeleteResult

    data object AccountChanged : RecordDeleteResult

    data object UnknownOutcome : RecordDeleteResult
}

internal sealed interface BundleSweepResult {
    data object Swept : BundleSweepResult

    data object AnchorPresent : BundleSweepResult

    data object Retryable : BundleSweepResult

    data object AccountChanged : BundleSweepResult

    data object UnknownOutcome : BundleSweepResult
}
