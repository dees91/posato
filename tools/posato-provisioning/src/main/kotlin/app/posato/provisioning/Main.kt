package app.posato.provisioning

import app.posato.provisioning.cli.CapabilitiesCommand
import app.posato.provisioning.cli.CapabilitiesDisableCommand
import app.posato.provisioning.cli.CapabilitiesEnsureCommand
import app.posato.provisioning.cli.CertificatesCommand
import app.posato.provisioning.cli.CertificatesEnsureCommand
import app.posato.provisioning.cli.DevicesCommand
import app.posato.provisioning.cli.DevicesRegisterCommand
import app.posato.provisioning.cli.DoctorCommand
import app.posato.provisioning.cli.PlayCommand
import app.posato.provisioning.cli.PlayListingCommand
import app.posato.provisioning.cli.PlayPromoteCommand
import app.posato.provisioning.cli.PlayStatusCommand
import app.posato.provisioning.cli.PlayUploadCommand
import app.posato.provisioning.cli.ProfilesCommand
import app.posato.provisioning.cli.ProfilesDeveloperIdCommand
import app.posato.provisioning.cli.ProfilesEnsureCommand
import app.posato.provisioning.cli.StoreCommand
import app.posato.provisioning.cli.StorePrepareCommand
import app.posato.provisioning.cli.StoreStatusCommand
import app.posato.provisioning.cli.StoreSubmitCommand
import app.posato.provisioning.cli.StoreWithdrawCommand
import app.posato.provisioning.core.ErrorCode
import app.posato.provisioning.core.ProvisioningJson
import app.posato.provisioning.model.Envelope
import app.posato.provisioning.model.ErrorPayload
import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.CliktError
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.core.ProgramResult
import com.github.ajalt.clikt.core.UsageError
import com.github.ajalt.clikt.core.parse
import com.github.ajalt.clikt.core.subcommands
import com.github.ajalt.clikt.output.ParameterFormatter
import kotlin.system.exitProcess

private const val EXIT_USAGE = 2

class PosatoProvisioning : CliktCommand(name = "posato-provisioning") {
    override fun help(context: Context): String =
        "Provisions Apple development resources for the Posato App IDs through the App Store Connect API: report " +
            "readiness, register this Mac and the connected iPhone, ensure a development certificate, install " +
            "development profiles, prepare and submit the iOS App Store release, and upload, promote, and list the " +
            "Android app on Google Play through the Play Developer API. Every command prints a JSON envelope " +
            "and never prints a credential or identifier."

    override fun run() = Unit
}

fun buildCommand(): PosatoProvisioning = PosatoProvisioning().subcommands(
    DoctorCommand(),
    DevicesCommand().subcommands(DevicesRegisterCommand()),
    CertificatesCommand().subcommands(CertificatesEnsureCommand()),
    ProfilesCommand().subcommands(ProfilesEnsureCommand(), ProfilesDeveloperIdCommand()),
    CapabilitiesCommand().subcommands(CapabilitiesEnsureCommand(), CapabilitiesDisableCommand()),
    StoreCommand().subcommands(StoreStatusCommand(), StorePrepareCommand(), StoreSubmitCommand(), StoreWithdrawCommand()),
    PlayCommand().subcommands(PlayStatusCommand(), PlayUploadCommand(), PlayPromoteCommand(), PlayListingCommand()),
)

fun run(args: Array<String>): Int {
    val command = buildCommand()
    return try {
        command.parse(args.toList())
        0
    } catch (result: ProgramResult) {
        result.statusCode
    } catch (error: UsageError) {
        emitUsageError(error)
        command.echoFormattedHelp(error)
        EXIT_USAGE
    } catch (error: CliktError) {
        command.echoFormattedHelp(error)
        error.statusCode
    }
}

private fun emitUsageError(error: UsageError) {
    val message = error.context?.let { context -> error.formatMessage(context.localization, ParameterFormatter.Plain) }
        ?: error.message
        ?: "Invalid usage."
    val envelope = Envelope(
        ok = false,
        command = "posato-provisioning",
        durationMs = 0,
        error = ErrorPayload(ErrorCode.USAGE.name, message, "Run `posato-provisioning --help` or `posato-provisioning <command> --help`."),
    )
    println(ProvisioningJson.pretty.encodeToString(Envelope.serializer(), envelope))
}

fun main(args: Array<String>) {
    exitProcess(run(args))
}
