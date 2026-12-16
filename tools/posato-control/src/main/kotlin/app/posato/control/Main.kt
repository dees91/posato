package app.posato.control

import app.posato.control.cli.AppearanceCommand
import app.posato.control.cli.ArtifactsCommand
import app.posato.control.cli.BuildCommand
import app.posato.control.cli.CleanupCommand
import app.posato.control.cli.ClockCommand
import app.posato.control.cli.CloseWindowCommand
import app.posato.control.cli.DbCommand
import app.posato.control.cli.DbPathCommand
import app.posato.control.cli.DbQueryCommand
import app.posato.control.cli.DevicesBootCommand
import app.posato.control.cli.DevicesCommand
import app.posato.control.cli.DevicesListCommand
import app.posato.control.cli.DevicesShutdownCommand
import app.posato.control.cli.DoctorCommand
import app.posato.control.cli.FindCommand
import app.posato.control.cli.FlowBreakCommand
import app.posato.control.cli.FlowCommand
import app.posato.control.cli.FlowExportCommand
import app.posato.control.cli.FlowFolderCommand
import app.posato.control.cli.FlowHistoryCommand
import app.posato.control.cli.FlowICloudCommand
import app.posato.control.cli.FlowImportCommand
import app.posato.control.cli.FlowOnboardCommand
import app.posato.control.cli.FlowScheduleAddCommand
import app.posato.control.cli.FlowSessionCommand
import app.posato.control.cli.FlowSetCommand
import app.posato.control.cli.FlowWhatsNewCommand
import app.posato.control.cli.GuideCaptureCommand
import app.posato.control.cli.GuideCommand
import app.posato.control.cli.InstallCommand
import app.posato.control.cli.LaunchCommand
import app.posato.control.cli.LogsCommand
import app.posato.control.cli.MenuCommand
import app.posato.control.cli.MonitorCommand
import app.posato.control.cli.ObserveCommand
import app.posato.control.cli.OrientCommand
import app.posato.control.cli.PrEvidenceCommand
import app.posato.control.cli.PressCommand
import app.posato.control.cli.ProxyCapacityCommand
import app.posato.control.cli.ProxyGapCommand
import app.posato.control.cli.RelayCommand
import app.posato.control.cli.ResetCommand
import app.posato.control.cli.ResizeWindowCommand
import app.posato.control.cli.ResourcesCommand
import app.posato.control.cli.RunCommand
import app.posato.control.cli.ScreenshotCommand
import app.posato.control.cli.SnapshotCommand
import app.posato.control.cli.StatusCommand
import app.posato.control.cli.StoreCaptureCommand
import app.posato.control.cli.StoreCommand
import app.posato.control.cli.SwipeBackCommand
import app.posato.control.cli.TapCommand
import app.posato.control.cli.TerminateCommand
import app.posato.control.cli.TypeCommand
import app.posato.control.cli.UpdateConsentCommand
import app.posato.control.cli.VmAllowNotificationsCommand
import app.posato.control.cli.VmBootCommand
import app.posato.control.cli.VmClickCommand
import app.posato.control.cli.VmClockCommand
import app.posato.control.cli.VmCommand
import app.posato.control.cli.VmCreateCommand
import app.posato.control.cli.VmDestroyCommand
import app.posato.control.cli.VmDialogsCommand
import app.posato.control.cli.VmDragCommand
import app.posato.control.cli.VmExecCommand
import app.posato.control.cli.VmICloudCommand
import app.posato.control.cli.VmInstallCommand
import app.posato.control.cli.VmKillCommand
import app.posato.control.cli.VmLeasesCommand
import app.posato.control.cli.VmNetworkCommand
import app.posato.control.cli.VmOnboardCommand
import app.posato.control.cli.VmPressCommand
import app.posato.control.cli.VmPromptCommand
import app.posato.control.cli.VmPushCommand
import app.posato.control.cli.VmScreenshotCommand
import app.posato.control.cli.VmScrollCommand
import app.posato.control.cli.VmShutdownCommand
import app.posato.control.cli.VmStallCommand
import app.posato.control.cli.VmSyncCommand
import app.posato.control.cli.VmSyncFixtureCommand
import app.posato.control.cli.VmTextCommand
import app.posato.control.cli.VmTypeCommand
import app.posato.control.cli.VmVncHoldCommand
import app.posato.control.cli.VmWaitTextCommand
import app.posato.control.cli.WaitCommand
import app.posato.control.cli.WindowProbeCommand
import app.posato.control.cli.androidCommand
import app.posato.control.cli.linuxCommand
import app.posato.control.cli.windowsCommand
import app.posato.control.core.ControlJson
import app.posato.control.core.ErrorCode
import app.posato.control.model.Envelope
import app.posato.control.model.ErrorPayload
import app.posato.control.vm.GuestRelay
import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.CliktError
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.core.MultiUsageError
import com.github.ajalt.clikt.core.PrintHelpMessage
import com.github.ajalt.clikt.core.ProgramResult
import com.github.ajalt.clikt.core.UsageError
import com.github.ajalt.clikt.core.parse
import com.github.ajalt.clikt.core.subcommands
import com.github.ajalt.clikt.output.Localization
import com.github.ajalt.clikt.output.ParameterFormatter
import kotlin.system.exitProcess

private const val EXIT_USAGE = 2

/** Clikt's default English messages, for an error that carries no context of its own. */
private val englishLocalization = object : Localization {}

class PosatoControl : CliktCommand(name = "posato-control") {
    override fun help(context: Context): String =
        "Agent-facing driver for the Posato macOS and iOS applications: build, launch, drive, inspect, screenshot, and reset. " +
            "Every command prints a JSON envelope and accepts --target/-t desktop|simulator|device|android|linux|windows."

    override fun run() = Unit
}

private fun vmCommand(): VmCommand {
    return VmCommand().subcommands(
        VmCreateCommand(),
        VmSyncCommand(),
        VmBootCommand(),
        VmShutdownCommand(),
        VmTypeCommand(),
        VmInstallCommand(),
        VmDestroyCommand(),
        VmLeasesCommand(),
        VmPromptCommand(),
        VmClickCommand(),
        VmDragCommand(),
        VmScrollCommand(),
        VmAllowNotificationsCommand(),
        VmPressCommand(),
        VmScreenshotCommand(),
        VmVncHoldCommand(),
        VmICloudCommand(),
        VmNetworkCommand(),
        VmSyncFixtureCommand(),
        VmTextCommand(),
        VmWaitTextCommand(),
        VmExecCommand(),
        VmPushCommand(),
        VmKillCommand(),
        VmStallCommand(),
        VmClockCommand(),
        VmDialogsCommand(),
        VmOnboardCommand(),
    )
}

private fun flowCommand(): FlowCommand {
    return FlowCommand().subcommands(
        FlowOnboardCommand(),
        FlowScheduleAddCommand(),
        FlowSetCommand(),
        FlowSessionCommand(),
        FlowBreakCommand(),
        FlowHistoryCommand(),
        FlowWhatsNewCommand(),
        FlowICloudCommand(),
        FlowFolderCommand(),
        FlowExportCommand(),
        FlowImportCommand(),
    )
}

fun buildCommand(): PosatoControl = PosatoControl().subcommands(
    DoctorCommand(),
    DevicesCommand().subcommands(DevicesListCommand(), DevicesBootCommand(), DevicesShutdownCommand()),
    BuildCommand(),
    InstallCommand(),
    LaunchCommand(),
    TerminateCommand(),
    StatusCommand(),
    ScreenshotCommand(),
    SnapshotCommand(),
    FindCommand(),
    TapCommand(),
    TypeCommand(),
    PressCommand(),
    OrientCommand(),
    AppearanceCommand(),
    ClockCommand(),
    WaitCommand(),
    RunCommand(),
    LogsCommand(),
    DbCommand().subcommands(DbPathCommand(), DbQueryCommand()),
    ResetCommand(),
    CleanupCommand(),
    ArtifactsCommand(),
    PrEvidenceCommand(),
    ObserveCommand(),
    WindowProbeCommand(),
    ProxyCapacityCommand(),
    ProxyGapCommand(),
    MonitorCommand(),
    MenuCommand(),
    CloseWindowCommand(),
    ResizeWindowCommand(),
    SwipeBackCommand(),
    ResourcesCommand(),
    UpdateConsentCommand(),
    RelayCommand(),
    linuxCommand(),
    windowsCommand(),
    androidCommand(),
    flowCommand(),
    StoreCommand().subcommands(StoreCaptureCommand()),
    GuideCommand().subcommands(GuideCaptureCommand()),
    vmCommand(),
)

fun run(args: Array<String>): Int {
    GuestRelay.lineIn(args.toList())?.let { line -> return GuestRelay.forward(args.toList(), line) }
    val command = buildCommand()
    return try {
        command.parse(args.toList())
        0
    } catch (result: ProgramResult) {
        result.statusCode
    } catch (error: UsageError) {
        emitUsageError(usageMessage(error))
        command.echoFormattedHelp(error)
        EXIT_USAGE
    } catch (help: PrintHelpMessage) {
        val group = help.context?.command
        // A group without its subcommand is a usage error, not a request for help, so standard output keeps an envelope.
        if (!help.error || group == null) {
            command.echoFormattedHelp(help)
            return help.statusCode
        }
        val name = help.context?.commandNameWithParents()?.joinToString(" ") ?: group.commandName
        emitUsageError("missing subcommand: $name takes one of ${group.registeredSubcommandNames().joinToString(", ")}")
        group.getFormattedHelp()?.let { text -> System.err.println(text) }
        EXIT_USAGE
    } catch (error: CliktError) {
        command.echoFormattedHelp(error)
        error.statusCode
    }
}

/** Clikt's own wording, also for several errors at once, whose combined error carries no context of its own. */
private fun usageMessage(error: UsageError): String {
    if (error is MultiUsageError) return error.errors.joinToString("; ", transform = ::usageMessage)
    return error.formatMessage(error.context?.localization ?: englishLocalization, ParameterFormatter.Plain)
}

private fun emitUsageError(message: String) {
    val envelope = Envelope(
        ok = false,
        command = "posato-control",
        runId = "none",
        durationMs = 0,
        error = ErrorPayload(ErrorCode.USAGE.name, message, "Run `posato-control --help` or `posato-control <command> --help`."),
    )
    println(ControlJson.pretty.encodeToString(Envelope.serializer(), envelope))
}

fun main(args: Array<String>) {
    exitProcess(run(args))
}
