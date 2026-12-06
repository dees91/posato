package app.posato.feature.transfer

import app.posato.feature.sync.folder.toByteArray
import app.posato.feature.sync.folder.toData
import app.posato.feature.transfer.data.PauseSetFileOutcome
import app.posato.feature.transfer.data.PauseSetFilePick
import app.posato.feature.transfer.data.PauseSetFilePorts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import platform.Foundation.NSData
import kotlin.coroutines.resume

/**
 * The iPhone's share sheet and document picker, presented by the app's Swift side: an export is shared as a
 * temporary file that is deleted when the sheet closes, and an import is a copy of the chosen file. A sheet or picker
 * that cannot be shown, or a file that cannot be written or read, answers [PauseSetFileOutcome.FAILED], never a cancel.
 */
interface IosPauseSetFilePicker {
    fun exportFile(
        data: NSData,
        fileName: String,
        completion: (PauseSetFileOutcome) -> Unit,
    )

    /** Reads at most [maxBytes] of the chosen file, so a file that is too large is refused by its size alone; [NSData] only with DONE. */
    fun pickFile(
        maxBytes: Int,
        completion: (PauseSetFileOutcome, NSData?) -> Unit,
    )
}

internal object NoPauseSetFilePicker : IosPauseSetFilePicker {
    override fun exportFile(
        data: NSData,
        fileName: String,
        completion: (PauseSetFileOutcome) -> Unit,
    ) {
        completion(PauseSetFileOutcome.FAILED)
    }

    override fun pickFile(
        maxBytes: Int,
        completion: (PauseSetFileOutcome, NSData?) -> Unit,
    ) {
        completion(PauseSetFileOutcome.FAILED, null)
    }
}

internal class IosPauseSetFiles(
    private val picker: IosPauseSetFilePicker,
) : PauseSetFilePorts {
    override val available: Boolean
        get() = picker !== NoPauseSetFilePicker

    override suspend fun export(
        bytes: ByteArray,
        fileName: String,
    ): PauseSetFileOutcome {
        val data = bytes.toData()
        return withContext(Dispatchers.Main) {
            suspendCancellableCoroutine { continuation ->
                picker.exportFile(data, fileName) { outcome -> if (continuation.isActive) continuation.resume(outcome) }
            }
        }
    }

    override suspend fun pick(limit: Int): PauseSetFilePick {
        val (outcome, data) = withContext(Dispatchers.Main) {
            suspendCancellableCoroutine<Pair<PauseSetFileOutcome, NSData?>> { continuation ->
                picker.pickFile(limit + 1) { outcome, file -> if (continuation.isActive) continuation.resume(outcome to file) }
            }
        }
        return when (outcome) {
            PauseSetFileOutcome.DONE -> data?.let { PauseSetFilePick.Picked(it.toByteArray()) } ?: PauseSetFilePick.Failed
            PauseSetFileOutcome.CANCELLED -> PauseSetFilePick.Cancelled
            PauseSetFileOutcome.FAILED -> PauseSetFilePick.Failed
        }
    }
}
