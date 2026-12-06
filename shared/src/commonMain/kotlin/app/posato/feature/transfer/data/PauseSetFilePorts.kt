package app.posato.feature.transfer.data

import app.posato.feature.sync.data.SyncCryptoProvider

/** How a save or open panel ended: done, closed by the person, or failed, which is never reported as a cancel. */
public enum class PauseSetFileOutcome { DONE, CANCELLED, FAILED }

/** What opening a file gave: its bytes, nothing because the person closed the panel, or a file that could not be read. */
public sealed interface PauseSetFilePick {
    public class Picked(
        public val bytes: ByteArray,
    ) : PauseSetFilePick {
        override fun toString(): String {
            return "Picked(redacted)"
        }
    }

    public data object Cancelled : PauseSetFilePick

    public data object Failed : PauseSetFilePick
}

/** Where an export goes and where an import comes from: the platform's save, share, and open panels. */
public interface PauseSetFilePorts {
    /** Whether this device can save and open export files at all. */
    public val available: Boolean
        get() = true

    /** Saves or shares [bytes] as [fileName]. */
    public suspend fun export(
        bytes: ByteArray,
        fileName: String,
    ): PauseSetFileOutcome

    /** The chosen file, read to at most [limit] bytes plus one so that a larger file is refused by size. */
    public suspend fun pick(limit: Int): PauseSetFilePick
}

/** A device without file panels, such as a build without a host for them. */
internal object NoPauseSetFiles : PauseSetFilePorts {
    override val available: Boolean
        get() = false

    override suspend fun export(
        bytes: ByteArray,
        fileName: String,
    ): PauseSetFileOutcome {
        return PauseSetFileOutcome.FAILED
    }

    override suspend fun pick(limit: Int): PauseSetFilePick {
        return PauseSetFilePick.Failed
    }
}

/** What each platform gives export and import: its file panels and its cryptography. */
internal class TransferPlatform(
    val files: PauseSetFilePorts,
    val crypto: SyncCryptoProvider,
)
