package app.posato.feature.transfer

import app.posato.feature.transfer.data.PauseSetFileOutcome
import app.posato.feature.transfer.data.PauseSetFilePick
import app.posato.feature.transfer.data.PauseSetFilePorts
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.FileDialog
import java.awt.Frame
import java.awt.KeyboardFocusManager
import java.io.IOException
import java.nio.file.Files
import java.nio.file.InvalidPathException
import java.nio.file.Path

/**
 * The save and open panels of the Mac and Linux: AWT's file dialog, which is the system panel on macOS and
 * the GTK chooser on Linux. It opens on the event thread, over Posato's window.
 */
internal object DesktopPauseSetFiles : PauseSetFilePorts {
    override suspend fun export(
        bytes: ByteArray,
        fileName: String,
    ): PauseSetFileOutcome {
        val target = when (val chosen = saveTarget(fileName, null)) {
            PanelChoice.Cancelled -> return PauseSetFileOutcome.CANCELLED
            PanelChoice.Failed -> return PauseSetFileOutcome.FAILED
            is PanelChoice.Chosen -> chosen.path
        }
        return withContext(Dispatchers.IO) {
            try {
                Files.write(target, bytes)
                PauseSetFileOutcome.DONE
            } catch (_: IOException) {
                PauseSetFileOutcome.FAILED
            } catch (_: SecurityException) {
                PauseSetFileOutcome.FAILED
            }
        }
    }

    /**
     * The chosen path with the extension. When adding it lands on an existing file, the panel approved a name it
     * never checked, so it opens again on the full name and asks itself before an earlier export is replaced.
     */
    private suspend fun saveTarget(
        fileName: String,
        directory: String?,
    ): PanelChoice {
        val choice = withContext(Dispatchers.Main) { choose("Export pause sets", FileDialog.SAVE, fileName, directory) }
        val chosen = (choice as? PanelChoice.Chosen)?.path ?: return choice
        val target = if (chosen.fileName.toString().endsWith(EXTENSION)) chosen else chosen.resolveSibling(chosen.fileName.toString() + EXTENSION)
        return if (target != chosen && withContext(Dispatchers.IO) { Files.exists(target) }) {
            saveTarget(target.fileName.toString(), target.parent?.toString())
        } else {
            PanelChoice.Chosen(target)
        }
    }

    override suspend fun pick(limit: Int): PauseSetFilePick {
        val chosen = when (val choice = withContext(Dispatchers.Main) { choose("Import pause sets", FileDialog.LOAD, null, null) }) {
            PanelChoice.Cancelled -> return PauseSetFilePick.Cancelled
            PanelChoice.Failed -> return PauseSetFilePick.Failed
            is PanelChoice.Chosen -> choice.path
        }
        return withContext(Dispatchers.IO) {
            try {
                PauseSetFilePick.Picked(Files.newInputStream(chosen).use { stream -> stream.readNBytes(limit + 1) })
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: IOException) {
                PauseSetFilePick.Failed
            } catch (_: SecurityException) {
                PauseSetFilePick.Failed
            }
        }
    }

    /** A panel's answer: a path, closed without one, or a name that is no path here. */
    private sealed interface PanelChoice {
        class Chosen(
            val path: Path,
        ) : PanelChoice

        data object Cancelled : PanelChoice

        data object Failed : PanelChoice
    }

    private fun choose(
        title: String,
        mode: Int,
        fileName: String?,
        directory: String?,
    ): PanelChoice {
        val owner = KeyboardFocusManager.getCurrentKeyboardFocusManager().activeWindow as? Frame
            ?: Frame.getFrames().firstOrNull { frame -> frame.isVisible }
        val dialog = FileDialog(owner, title, mode)
        directory?.let { path -> dialog.directory = path }
        fileName?.let { name -> dialog.file = name }
        dialog.isVisible = true
        val file = dialog.file ?: return PanelChoice.Cancelled
        return try {
            PanelChoice.Chosen(Path.of(dialog.directory, file))
        } catch (_: InvalidPathException) {
            PanelChoice.Failed
        } finally {
            dialog.dispose()
            // On Linux the window manager can leave keyboard focus nowhere after the chooser closes, so the code
            // field that follows would take no typing until a click.
            owner?.toFront()
            owner?.requestFocus()
        }
    }

    private const val EXTENSION: String = ".posato"
}
