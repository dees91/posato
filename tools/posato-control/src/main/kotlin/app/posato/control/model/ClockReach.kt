package app.posato.control.model

import app.posato.control.core.ControlException
import app.posato.control.core.ErrorCode
import java.time.Duration
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import kotlin.math.abs

/**
 * The host's check on every move of the test iPhone's clock, from the `clock` command or a scenario `clock` step. A
 * date outside the development profile's validity stops the driver from launching, and with it `clock --network`, so
 * a move must stay within a week of the host's clock. Each step is checked against the host, so several steps cannot
 * add up to a farther move.
 */
object ClockReach {
    const val NETWORK = "network"
    const val MAX_DAYS = 7L
    val MINUTE: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm")

    /** `network`, or the local minute [text] names once it is within reach of [now]. */
    fun request(
        text: String,
        now: LocalDateTime = LocalDateTime.now(),
    ): String {
        if (text == NETWORK) return NETWORK
        val target = try {
            LocalDateTime.parse(text, MINUTE)
        } catch (_: DateTimeParseException) {
            throw ControlException(ErrorCode.USAGE, "clock takes $NETWORK or YYYY-MM-DDTHH:MM, not '$text'.")
        }
        if (abs(Duration.between(now, target).toDays()) >= MAX_DAYS) {
            throw ControlException(
                ErrorCode.USAGE,
                "clock moves the iPhone's clock less than $MAX_DAYS days from the host's clock.",
                "A farther date can fall outside the development profile's validity, so the driver could not restore the clock.",
            )
        }
        return target.format(MINUTE)
    }

    /** Refuses [scenario] before it reaches the driver when one of its `clock` steps is out of reach. */
    fun requireWithinReach(
        scenario: Scenario,
        now: LocalDateTime = LocalDateTime.now(),
    ) {
        scenario.steps.filter { it.action == Actions.CLOCK }.forEach { step ->
            request(step.text ?: throw ControlException(ErrorCode.USAGE, "clock needs text: $NETWORK or YYYY-MM-DDTHH:MM."), now)
        }
    }
}
