package app.posato.control.cli

import app.posato.control.android.AndroidDevice
import app.posato.control.core.ControlException
import app.posato.control.core.ErrorCode
import app.posato.control.core.Target
import app.posato.control.linux.LinuxGuest
import app.posato.control.windows.WindowsGuest
import java.time.LocalTime
import java.time.format.DateTimeParseException

/**
 * The target's local time of day, which a schedule's times are read against. A desktop command with `--vm` already
 * runs inside the guest, and the test iPhone keeps network time in the host's zone, so both read this process's
 * clock; Android, Linux, and Windows are asked, since their zone can differ from the host's.
 */
internal object DeviceClock {
    fun now(session: Session): LocalTime {
        val text = when (session.target()) {
            Target.DESKTOP, Target.SIMULATOR, Target.DEVICE -> return LocalTime.now()
            Target.ANDROID -> AndroidDevice(session.context, session.options.udid).shell("date +%H:%M:%S").stdout
            Target.LINUX -> LinuxGuest(session.context).exec("date +%H:%M:%S").stdout
            Target.WINDOWS -> WindowsGuest(session.context).powershell("Get-Date -Format HH:mm:ss").stdout
        }
        return parse(text)
    }

    private fun parse(text: String): LocalTime {
        val line = text.lineSequence().map(String::trim).lastOrNull { it.isNotEmpty() }.orEmpty()
        return try {
            LocalTime.parse(line)
        } catch (failure: DateTimeParseException) {
            throw ControlException(ErrorCode.COMMAND_FAILED, "The device's clock read '$line', not HH:MM:SS.", cause = failure)
        }
    }
}
