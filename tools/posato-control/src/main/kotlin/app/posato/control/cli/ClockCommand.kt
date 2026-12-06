package app.posato.control.cli

import app.posato.control.core.ControlException
import app.posato.control.core.ControlJson
import app.posato.control.core.ErrorCode
import app.posato.control.core.Target
import app.posato.control.model.Actions
import app.posato.control.model.LaunchConfiguration
import app.posato.control.model.Scenario
import app.posato.control.model.Step
import com.github.ajalt.clikt.parameters.options.flag
import com.github.ajalt.clikt.parameters.options.option
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.time.Duration
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import kotlin.math.abs

/**
 * Moves the test iPhone's clock through Settings > General > Date & Time, as `vm clock` does for a macOS guest:
 * `--set` turns Set Automatically off and picks the local date and time, `--network` turns it back on. The driver
 * reads the device clock afterwards; `--network` also checks it against the host's clock.
 */
class ClockCommand : ControlCommand("clock", "Set the test iPhone's local time in Settings, or return it to automatic time.") {
    private val set by option("--set", help = "Device local time, YYYY-MM-DDTHH:MM.")
    private val network by option("--network", help = "Turn Set Automatically back on.").flag()

    override fun execute(session: Session): JsonElement {
        val request = request(session)
        val step = Step(action = Actions.CLOCK, text = request, timeoutSeconds = STEP_TIMEOUT_SECONDS)
        val run = session.backend().runScenario(Scenario(launch = LaunchConfiguration(skip = true), steps = listOf(step)))
        val result = try {
            failIfStepFailed(run)
        } catch (failure: ControlException) {
            throw ControlException(failure.code, failure.message ?: failure.code.name, RESTORE_HINT, failure)
        }
        val observed = result.steps.firstOrNull()?.observed
            ?: throw ControlException(ErrorCode.COMMAND_FAILED, "The driver reported no clock reading.")
        val report = ControlJson.lenient.parseToJsonElement(observed).jsonObject
        val skewSeconds = (report.text("deviceEpochMs").toLong() - System.currentTimeMillis()) / MILLIS_PER_SECOND
        requireSynchronized(skewSeconds)
        return buildJsonObject {
            put("requested", request)
            put("automatic", report.text("automatic"))
            put("picker", report.text("picker"))
            put("deviceTime", report.text("deviceTime"))
            put("timeZone", report.text("timeZone"))
            put("skewSeconds", skewSeconds)
            put("evidence", buildJsonArray { result.steps.first().artifacts.forEach { add(JsonPrimitive(it)) } })
        }
    }

    /** The driver's request, `network` or a local minute, once the options and the target allow one. */
    private fun request(session: Session): String {
        if ((set == null) == !network) throw ControlException(ErrorCode.USAGE, "Pass either --set or --network.")
        if (session.target() != Target.DEVICE) {
            throw ControlException(
                ErrorCode.UNSUPPORTED_ON_TARGET,
                "clock moves the test iPhone's clock; a Simulator follows the host's clock.",
                "Use -t device; for a macOS guest use vm clock, for Linux and Windows see the skill's Waits and time.",
            )
        }
        return set?.let { text -> withinReach(parse(text)).format(MINUTE) } ?: NETWORK
    }

    /** A date outside the development profile's validity stops the driver from launching, and with it `--network`. */
    private fun withinReach(target: LocalDateTime): LocalDateTime {
        if (abs(Duration.between(LocalDateTime.now(), target).toDays()) >= MAX_DAYS) {
            throw ControlException(
                ErrorCode.USAGE,
                "--set moves the clock less than $MAX_DAYS days from now.",
                "A farther date can fall outside the development profile's validity, so the driver could not restore the clock.",
            )
        }
        return target
    }

    private fun requireSynchronized(skewSeconds: Long) {
        if (network && abs(skewSeconds) > NETWORK_TOLERANCE_SECONDS) {
            throw ControlException(
                ErrorCode.ASSERTION_FAILED,
                "Set Automatically is on, but the iPhone's clock is $skewSeconds s away from the host's.",
                "Check the iPhone's network connection and run clock --network again.",
            )
        }
    }

    private fun parse(text: String): LocalDateTime = try {
        LocalDateTime.parse(text, MINUTE)
    } catch (_: DateTimeParseException) {
        throw ControlException(ErrorCode.USAGE, "--set is YYYY-MM-DDTHH:MM.")
    }

    private fun JsonObject.text(name: String): String = this[name]?.jsonPrimitive?.content
        ?: throw ControlException(ErrorCode.COMMAND_FAILED, "The driver's clock reading has no $name.")

    private companion object {
        val MINUTE: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm")
        const val NETWORK = "network"
        const val MAX_DAYS = 7L
        const val RESTORE_HINT = "The driver tried to turn Set Automatically back on; " +
            "confirm with clock -t device --network before the phone is handed on."
        const val STEP_TIMEOUT_SECONDS = 20.0
        const val MILLIS_PER_SECOND = 1_000L
        const val NETWORK_TOLERANCE_SECONDS = 90L
    }
}
