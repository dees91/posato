package app.posato.android

import android.content.ActivityNotFoundException
import app.posato.feature.transfer.data.PauseSetFileOutcome
import app.posato.feature.transfer.data.PauseSetFilePick
import app.posato.feature.transfer.data.PauseSetFilePorts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * Export and import through the system's document picker: a file the person names and places, or opens. Without an
 * activity in front there is no picker to show, which is a failure and not a cancel.
 */
internal class AndroidPauseSetFiles(
    private val activity: () -> MainActivity?,
) : PauseSetFilePorts {
    override suspend fun export(
        bytes: ByteArray,
        fileName: String,
    ): PauseSetFileOutcome {
        val front = activity() ?: return PauseSetFileOutcome.FAILED
        val uri = try {
            front.createDocument(fileName)
        } catch (_: ActivityNotFoundException) {
            return PauseSetFileOutcome.FAILED
        } ?: return PauseSetFileOutcome.CANCELLED
        return withContext(Dispatchers.IO) {
            try {
                val written = front.contentResolver.openOutputStream(uri, "wt")?.use { stream -> stream.write(bytes) } != null
                if (written) PauseSetFileOutcome.DONE else PauseSetFileOutcome.FAILED
            } catch (_: IOException) {
                PauseSetFileOutcome.FAILED
            } catch (_: SecurityException) {
                PauseSetFileOutcome.FAILED
            }
        }
    }

    override suspend fun pick(limit: Int): PauseSetFilePick {
        val front = activity() ?: return PauseSetFilePick.Failed
        val uri = try {
            front.openDocument()
        } catch (_: ActivityNotFoundException) {
            return PauseSetFilePick.Failed
        } ?: return PauseSetFilePick.Cancelled
        return withContext(Dispatchers.IO) {
            try {
                front.contentResolver.openInputStream(uri)?.use { stream -> PauseSetFilePick.Picked(stream.readNBytes(limit + 1)) }
                    ?: PauseSetFilePick.Failed
            } catch (_: IOException) {
                PauseSetFilePick.Failed
            } catch (_: SecurityException) {
                PauseSetFilePick.Failed
            }
        }
    }
}
