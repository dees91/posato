package app.posato.control.cli

import app.posato.control.core.ControlException
import app.posato.control.core.ErrorCode
import app.posato.control.vm.Tart
import app.posato.control.vm.VmLine
import app.posato.control.vm.requireGuestRoom
import app.posato.control.vm.shellQuote
import app.posato.control.vm.vmAdminPassword
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.flag
import com.github.ajalt.clikt.parameters.options.option
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

/**
 * Moves the macOS guest's clock, for runs that need a day to pass, such as the history of scheduled pauses
 * (`HISTORY-002`): `--set` turns network time off and sets the guest's local time; `--network` turns network time
 * back on and syncs at once. Run `--network` before the clone is destroyed or reused.
 */
class VmClockCommand : ControlCommand("clock", "Set the macOS guest's local time with network time off, or return to network time.") {
    private val lineOption by option("--line", help = "VM line: primary, peer, legacy, or ventura.").default(VmLine.PRIMARY.id)
    private val set by option("--set", help = "Guest local time, YYYY-MM-DDTHH:MM.")
    private val network by option("--network", help = "Turn network time back on and sync now.").flag()

    override fun execute(session: Session): JsonElement {
        if ((set == null) == !network) throw ControlException(ErrorCode.USAGE, "Pass either --set or --network.")
        val line = VmLine.parse(lineOption)
        requireGuestRoom(session.layout.root, line)
        val script = set?.let { text -> setScript(parse(text)) } ?: NETWORK_SCRIPT
        // `&&` makes a refused sudo or a failed `date` the command's exit code; the network script always ends in `true`.
        val output = Tart(session.context).exec(
            line.cloneName,
            "sudo -S -p '' /bin/sh -c ${shellQuote(script)} && date +'%Y-%m-%dT%H:%M:%S %z'",
            stdin = vmAdminPassword(session.context) + "\n",
        )
        if (!output.succeeded) {
            throw ControlException(ErrorCode.COMMAND_FAILED, "The guest clock did not change (exit code ${output.exitCode}): ${output.stderr.trim()}")
        }
        return buildJsonObject {
            put("vm", line.cloneName)
            put("networkTime", network)
            put("guestTime", output.stdout.trim().lines().last())
        }
    }

    private fun parse(text: String): LocalDateTime = try {
        LocalDateTime.parse(text)
    } catch (_: DateTimeParseException) {
        throw ControlException(ErrorCode.USAGE, "--set is YYYY-MM-DDTHH:MM.")
    }

    private fun setScript(time: LocalDateTime): String {
        return "/usr/sbin/systemsetup -setusingnetworktime off >/dev/null && /bin/date ${time.format(BSD_DATE)} >/dev/null"
    }

    private companion object {
        /** BSD `date` takes `mmddHHMMccyy`. */
        val BSD_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("MMddHHmmyyyy")
        const val NETWORK_SCRIPT = "/usr/sbin/systemsetup -setusingnetworktime on >/dev/null; /usr/bin/sntp -sS time.apple.com >/dev/null 2>&1; true"
    }
}
