package app.posato.control.cli

import app.posato.control.android.AndroidDevice
import app.posato.control.core.ControlException
import app.posato.control.core.ErrorCode
import app.posato.control.core.Target
import app.posato.control.linux.LinuxGuest
import app.posato.control.vm.shellQuote
import app.posato.control.windows.WindowsGuest
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.deleteRecursively

/**
 * Empties a sync folder before `flow folder link --clear`, so the link creates a workspace instead of finding the one
 * an earlier run left and waiting for its code. Only the `Posato` folder that a workspace writes is removed, and the
 * folder is created when it is missing; on the iPhone the driver host's folder is reset, since it is the only one the
 * host reaches.
 */
internal object FolderClearing {
    /** Refuses a folder [clear] would not empty, before anything changes. */
    fun requireSupported(
        target: Target,
        folder: String,
    ) {
        when (target) {
            Target.DEVICE -> if (folder != IPHONE_HOST_FOLDER) {
                throw ControlException(
                    ErrorCode.UNSUPPORTED_ON_TARGET,
                    "On the iPhone --clear empties only the driver host's folder, $IPHONE_HOST_FOLDER.",
                    "Link --path $IPHONE_HOST_FOLDER.",
                )
            }

            Target.SIMULATOR -> throw ControlException(
                ErrorCode.UNSUPPORTED_ON_TARGET,
                "The Simulator has no driver host folder to empty.",
                "Use -t device.",
            )

            Target.WINDOWS -> requireAbsolute(folder, WINDOWS_ABSOLUTE.matches(folder))

            // The picker opens only a folder below a shared-storage root, so any other path is refused now.
            Target.ANDROID -> AndroidDocumentsUi.sharedStorageFolders(folder)

            else -> requireAbsolute(folder, folder.startsWith("/"))
        }
    }

    private fun requireAbsolute(
        folder: String,
        absolute: Boolean,
    ) {
        if (!absolute || folder.trimEnd('/', '\\').isEmpty()) {
            throw ControlException(ErrorCode.USAGE, "--clear needs an absolute folder path, not \"$folder\".")
        }
    }

    @OptIn(ExperimentalPathApi::class)
    fun clear(
        session: Session,
        folder: String,
    ) {
        val workspace = "${folder.trimEnd('/', '\\')}/$WORKSPACE_FOLDER"
        when (session.target()) {
            // A desktop command with --vm already runs inside the guest, so its folder is local.
            Target.DESKTOP -> {
                Path.of(folder, WORKSPACE_FOLDER).takeIf(Files::exists)?.deleteRecursively()
                Files.createDirectories(Path.of(folder))
            }

            Target.ANDROID -> {
                AndroidDevice(session.context, session.options.udid)
                    .shell("rm -rf ${shellQuote(workspace)} && mkdir -p ${shellQuote(folder)}")
                    .requireSuccess(ErrorCode.COMMAND_FAILED, "Emptying $workspace")
            }

            Target.LINUX -> {
                LinuxGuest(session.context)
                    .exec("rm -rf ${shellQuote(workspace)} && mkdir -p ${shellQuote(folder)}")
                    .requireSuccess(ErrorCode.COMMAND_FAILED, "Emptying $workspace")
            }

            Target.WINDOWS -> {
                WindowsGuest(session.context)
                    .powershell(windowsClearScript(folder))
                    .requireSuccess(ErrorCode.COMMAND_FAILED, "Emptying $workspace")
            }

            Target.DEVICE, Target.SIMULATOR -> {
                requireSupported(session.target(), folder)
                clearIphoneHostFolder(session)
            }
        }
    }

    /**
     * A locked file must fail the command rather than leave part of the old workspace, which the link would then join
     * instead of creating a fresh one; so removal errors stop the script, and the folder must be gone before it goes on.
     */
    private fun windowsClearScript(folder: String): String {
        val workspace = WindowsGuest.psQuote("${folder.trimEnd('\\', '/')}\\$WORKSPACE_FOLDER")
        return listOf(
            "\$ErrorActionPreference = 'Stop'",
            "if (Test-Path -LiteralPath $workspace) { Remove-Item -LiteralPath $workspace -Recurse -Force }",
            "if (Test-Path -LiteralPath $workspace) { throw 'The workspace folder is still there after its removal.' }",
            "New-Item -ItemType Directory -Force -Path ${WindowsGuest.psQuote(folder)} | Out-Null",
        ).joinToString("\n")
    }

    const val WORKSPACE_FOLDER = "Posato"
    const val IPHONE_HOST_FOLDER = "PosatoDriverHost"
    private val WINDOWS_ABSOLUTE = Regex("^[A-Za-z]:[\\\\/].*")
}
