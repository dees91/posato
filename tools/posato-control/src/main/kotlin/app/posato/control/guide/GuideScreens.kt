package app.posato.control.guide

import app.posato.control.core.ControlException
import app.posato.control.core.ControlJson
import app.posato.control.core.ErrorCode
import app.posato.control.core.Target
import app.posato.control.model.Actions
import app.posato.control.model.Query
import app.posato.control.model.Step
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException

/**
 * One guide's screen list: for each platform, the commands that prepare the state and the screens a guide shows,
 * each with the steps that reach it from the one before and the elements its numbered markers point at. Steps and
 * markers address controls by id or by synthetic data such as `example.com`, never by translated text, so one list
 * serves every language.
 */
@Serializable
data class GuideScreens(
    val version: Int = 1,
    /** The guide's identifier, which names its output directory, such as `daily-limit`. */
    val guide: String,
    /** Keyed by platform: `iphone`, `mac`, `android`, `linux`, or `windows`. */
    val platforms: Map<String, PlatformScreens>,
) {
    /** The block for [target]'s platform; a guide that does not cover it is a usage error. */
    fun forTarget(target: Target): PlatformScreens {
        val platform = platformOf(target)
        return platforms[platform] ?: throw ControlException(
            ErrorCode.USAGE,
            "The guide $guide has no screens for $platform.",
            "Its platforms are ${platforms.keys.joinToString()}; pick a target of one of them.",
        )
    }

    companion object {
        val PLATFORMS: Set<String> = setOf("iphone", "mac", "android", "linux", "windows")

        fun platformOf(target: Target): String = when (target) {
            Target.DESKTOP -> "mac"
            Target.SIMULATOR, Target.DEVICE -> "iphone"
            Target.ANDROID -> "android"
            Target.LINUX -> "linux"
            Target.WINDOWS -> "windows"
        }

        fun parse(text: String): GuideScreens {
            val parsed = try {
                ControlJson.lenient.decodeFromString(serializer(), text)
            } catch (exception: SerializationException) {
                throw ControlException(ErrorCode.SCENARIO_INVALID, "The guide screen list is not valid: ${exception.message}", cause = exception)
            }
            parsed.validate()
            return parsed
        }
    }

    private fun validate() {
        fun invalid(message: String): Nothing = throw ControlException(ErrorCode.SCENARIO_INVALID, message)
        if (version != 1) invalid("Guide screen list version $version is not supported; this driver reads version 1.")
        if (!NAME.matches(guide)) invalid("The guide id '$guide' must be lower case letters, digits, and hyphens.")
        (platforms.keys - PLATFORMS).firstOrNull()?.let { invalid("Unknown platform '$it'; use ${PLATFORMS.joinToString()}.") }
        platforms.forEach { (platform, block) ->
            if (block.screens.isEmpty()) invalid("$platform lists no screens.")
            block.prepare.firstOrNull { it.isEmpty() }?.let { invalid("$platform has an empty prepare command.") }
            val names = block.screens.map { it.name }
            names.groupBy { it }.filterValues { it.size > 1 }.keys.firstOrNull()?.let { invalid("$platform lists the screen '$it' twice.") }
            block.screens.forEach { screen ->
                if (!NAME.matches(screen.name)) invalid("The screen name '${screen.name}' must be lower case letters, digits, and hyphens.")
                screen.reach.firstOrNull { it.action !in Actions.all }?.let { invalid("Screen ${screen.name}: unknown action '${it.action}'.") }
                screen.markers.firstOrNull { it.isEmpty }?.let { invalid("Screen ${screen.name} has an empty marker query.") }
            }
        }
    }
}

@Serializable
data class PlatformScreens(
    /**
     * `posato-control` commands that bring a freshly onboarded Posato to the state the screens need, without the target
     * options, such as `["flow", "set", "--name", "Work", "--website", "example.com"]`. They run once, in English.
     */
    val prepare: List<List<String>> = emptyList(),
    /** The screens in the order a reader meets them; each one is reached from the one before. */
    val screens: List<GuideScreen>,
)

@Serializable
data class GuideScreen(
    /** The file name without `.png`, such as `01-row-menu`. */
    val name: String,
    /** Scenario steps from the previous screen, or from Session after a launch for the first one. */
    val reach: List<Step> = emptyList(),
    /** The elements to mark, numbered 1, 2, ... in this order; each must match exactly one element on screen. */
    val markers: List<Query> = emptyList(),
    /** How long to let animations finish before the capture. */
    val settleSeconds: Double = DEFAULT_SETTLE_SECONDS,
) {
    private companion object {
        const val DEFAULT_SETTLE_SECONDS = 1.5
    }
}

private val NAME = Regex("[a-z0-9][a-z0-9-]*")
