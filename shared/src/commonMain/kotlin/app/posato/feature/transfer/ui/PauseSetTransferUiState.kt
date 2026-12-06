package app.posato.feature.transfer.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import app.posato.feature.transfer.data.ExportCode
import app.posato.feature.transfer.data.PauseSetFileOutcome
import app.posato.feature.transfer.data.PauseSetFilePick
import app.posato.feature.transfer.data.PauseSetFilePorts
import app.posato.feature.transfer.data.PauseSetTransfer
import app.posato.feature.transfer.data.TransferImport
import app.posato.feature.transfer.data.TransferRead
import app.posato.feature.transfer.domain.ImportMode
import app.posato.feature.transfer.domain.PauseSetFileLimits
import app.posato.generated.resources.Res
import app.posato.generated.resources.action_import_word
import app.posato.generated.resources.transfer_changed_since
import app.posato.generated.resources.transfer_code_failed
import app.posato.generated.resources.transfer_code_mismatch
import app.posato.generated.resources.transfer_damaged
import app.posato.generated.resources.transfer_export_title
import app.posato.generated.resources.transfer_exported
import app.posato.generated.resources.transfer_exported_body
import app.posato.generated.resources.transfer_file_failed
import app.posato.generated.resources.transfer_file_name
import app.posato.generated.resources.transfer_import_failed
import app.posato.generated.resources.transfer_invalid
import app.posato.generated.resources.transfer_newer
import app.posato.generated.resources.transfer_not_posato
import app.posato.generated.resources.transfer_over_limit
import app.posato.generated.resources.transfer_read_failed
import app.posato.generated.resources.transfer_save_failed
import app.posato.generated.resources.transfer_send_code
import app.posato.generated.resources.transfer_too_large
import app.posato.generated.resources.transfer_unreadable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString

/**
 * Export and import from the Pause sets menu, one dialog at a time. Each step shows that it is working until its
 * result, cannot be closed meanwhile so a late result never reopens a dialog the person closed, and turns a failure,
 * even an unexpected one, into text on the dialog rather than a silent end.
 */
@Stable
internal class PauseSetTransferUiState(
    private val transfer: PauseSetTransfer,
    private val files: PauseSetFilePorts,
    private val linked: () -> Boolean,
    private val scope: CoroutineScope,
) {
    var dialog by mutableStateOf<TransferDialog?>(null)
        private set

    /** Whether the export contents are being read, or a file is being chosen or read before any dialog shows. */
    var working by mutableStateOf(false)
        private set

    val available: Boolean
        get() = files.available

    fun close() {
        if (dialog?.isWorking == true) return
        dialog = null
    }

    fun startExport() {
        if (working || dialog != null) return
        working = true
        scope.launch {
            dialog = try {
                transfer.exportContents()?.let { contents -> TransferDialog.Export(contents, code = null) }
                    ?: exportFailure(Res.string.transfer_read_failed)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                exportFailure(Res.string.transfer_read_failed)
            } finally {
                working = false
            }
        }
    }

    /** Turns the code on or off; a new code is drawn each time it is turned on, and a code that cannot be drawn says so. */
    fun protect(on: Boolean) {
        val export = dialog as? TransferDialog.Export ?: return
        if (export.busy) return
        val code = if (on) transfer.newCode() else null
        dialog = export.copy(code = code, failure = Res.string.transfer_code_failed.takeIf { on && code == null })
    }

    fun export() {
        val export = dialog as? TransferDialog.Export ?: return
        if (export.busy) return
        dialog = export.copy(busy = true, failure = null)
        step({ export.copy(busy = false, failure = Res.string.transfer_save_failed) }) {
            val file = transfer.export(export.code)
            dialog = if (file == null) {
                export.copy(busy = false, failure = Res.string.transfer_file_failed)
            } else {
                // The save sheet takes over the screen; on iOS a dialog left on screen would sit above it and take its taps.
                dialog = export.copy(busy = true, saving = true)
                when (files.export(file.bytes, getString(Res.string.transfer_file_name))) {
                    PauseSetFileOutcome.DONE -> exported(export.code)
                    PauseSetFileOutcome.CANCELLED -> export.copy(busy = false)
                    PauseSetFileOutcome.FAILED -> export.copy(busy = false, failure = Res.string.transfer_save_failed)
                }
            }
        }
    }

    fun startImport() {
        if (working || dialog != null) return
        working = true
        scope.launch {
            try {
                when (val picked = files.pick(PauseSetFileLimits.MAX_FILE_BYTES)) {
                    PauseSetFilePick.Cancelled -> Unit

                    PauseSetFilePick.Failed -> dialog = failure(Res.string.transfer_unreadable)

                    is PauseSetFilePick.Picked -> if (picked.bytes.size > PauseSetFileLimits.MAX_FILE_BYTES) {
                        dialog = failure(Res.string.transfer_too_large)
                    } else {
                        // Reading and planning can take a moment, so the person sees the file is being opened.
                        dialog = TransferDialog.Opening
                        open(picked.bytes, code = null)
                    }
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                dialog = failure(Res.string.transfer_unreadable)
            } finally {
                working = false
            }
        }
    }

    fun enterCode(code: String) {
        val entry = dialog as? TransferDialog.Code ?: return
        if (entry.busy) return
        dialog = entry.copy(busy = true, failure = null)
        step({ entry.copy(busy = false, failure = Res.string.transfer_unreadable) }) { open(entry.file, code) }
    }

    /** Plans the import again for [mode]; the review stays while it plans, and a plan that cannot be made says so in it. */
    fun choose(mode: ImportMode) {
        val review = dialog as? TransferDialog.Review ?: return
        if (review.isWorking || review.preview.mode == mode) return
        dialog = review.copy(previewing = true, notice = null)
        val failed = review.copy(notice = Res.string.transfer_read_failed)
        step({ failed }) {
            val preview = transfer.preview(review.preview.file, mode, review.preview.ids)
            dialog = if (preview == null) failed else review.copy(preview = preview, notice = null)
        }
    }

    fun import() {
        val review = dialog as? TransferDialog.Review ?: return
        if (review.isWorking) return
        dialog = review.copy(busy = true, notice = null)
        step({ review.copy(notice = Res.string.transfer_import_failed) }) {
            dialog = when (val result = transfer.import(review.preview)) {
                is TransferImport.Imported -> TransferDialog.Result(result.summary, result.schedules, transfer.openNow(result.schedules))

                is TransferImport.Changed -> review.copy(
                    preview = result.preview,
                    notice = Res.string.transfer_changed_since,
                )

                TransferImport.Failed -> review.copy(notice = Res.string.transfer_import_failed)
            }
        }
    }

    fun turnOnSchedules() {
        val result = dialog as? TransferDialog.Result ?: return
        if (result.busy) return
        dialog = result.copy(busy = true, failed = false)
        step({ result.copy(failed = true) }) {
            val done = transfer.turnOn(result.schedules)
            dialog = result.copy(turnedOn = done, failed = !done)
        }
    }

    /** Runs one dialog's step; an unexpected failure shows [failed] instead of ending the step without a word. */
    private fun step(
        failed: () -> TransferDialog,
        work: suspend () -> Unit,
    ) {
        scope.launch {
            try {
                work()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                dialog = failed()
            }
        }
    }

    private suspend fun open(
        bytes: ByteArray,
        code: String?,
    ) {
        dialog = when (val read = transfer.read(bytes, code)) {
            is TransferRead.File -> transfer.preview(read.file, ImportMode.COMBINE)
                ?.let { preview -> TransferDialog.Review(preview, linked()) }
                ?: failure(Res.string.transfer_read_failed)

            TransferRead.CodeNeeded -> TransferDialog.Code(bytes)

            TransferRead.CodeMismatch -> TransferDialog.Code(bytes, failure = Res.string.transfer_code_mismatch)

            TransferRead.Damaged -> failure(Res.string.transfer_damaged)

            TransferRead.NewerVersion -> failure(Res.string.transfer_newer)

            TransferRead.NotPosatoFile -> failure(Res.string.transfer_not_posato)

            TransferRead.InvalidContents -> failure(Res.string.transfer_invalid)

            TransferRead.OverLimit -> failure(Res.string.transfer_over_limit)
        }
    }
}

/** Exported: with a code, the code to send; without one, that the file has the pause sets. */
private fun exported(code: String?): TransferDialog {
    return if (code != null) {
        TransferDialog.Message(Res.string.transfer_exported, Res.string.transfer_send_code, ExportCode.grouped(code))
    } else {
        TransferDialog.Message(Res.string.transfer_exported, Res.string.transfer_exported_body)
    }
}

private fun failure(text: StringResource): TransferDialog {
    return TransferDialog.Message(Res.string.action_import_word, text)
}

private fun exportFailure(text: StringResource): TransferDialog {
    return TransferDialog.Message(Res.string.transfer_export_title, text)
}

@Composable
internal fun rememberPauseSetTransferUiState(
    transfer: PauseSetTransfer,
    files: PauseSetFilePorts,
    linked: () -> Boolean,
): PauseSetTransferUiState {
    val scope = rememberCoroutineScope()
    return remember(transfer, files) { PauseSetTransferUiState(transfer, files, linked, scope) }
}
