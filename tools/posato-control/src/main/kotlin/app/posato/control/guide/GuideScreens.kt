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
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.snakeyaml.engine.v2.api.Load
import org.snakeyaml.engine.v2.api.LoadSettings
import org.snakeyaml.engine.v2.exceptions.YamlEngineException

/**
 * The screens of one guide variant: the front matter of `docs/help/en/guides/<guide-id>/<platform>.md` in the
 * `HELP-001` format (`docs/help/README.md`). Each screen has the commands that create its data, the steps that reach it
 * from the screen the application opens on, and the numbered markers to draw; a screen with a gap cannot be taken yet.
 */
@Serializable
data class GuideVariant(
    val screens: List<GuideScreen> = emptyList(),
) {
    companion object {
        /** The platform file name of [target], such as `mac` for the desktop target. */
        fun platformOf(target: Target): String = when (target) {
            Target.DESKTOP -> "mac"
            Target.SIMULATOR, Target.DEVICE -> "iphone"
            Target.ANDROID -> "android"
            Target.LINUX -> "linux"
            Target.WINDOWS -> "windows"
        }

        /** Whether [value] is lower-case words joined by hyphens, as the format's screen and guide ids are. */
        fun isIdentifier(value: String): Boolean = ID.matches(value)

        /** Reads the front matter of a platform file; the Markdown body after it belongs to the site and is ignored. */
        fun parse(
            text: String,
            source: String,
        ): GuideVariant {
            fun invalid(
                message: String,
                cause: Exception? = null
            ): Nothing = throw ControlException(ErrorCode.SCENARIO_INVALID, "$source: $message", cause = cause)
            val lines = text.replace("\r\n", "\n").lines()
            if (lines.firstOrNull()?.trim() != FENCE) invalid("it does not start with a --- front matter block.")
            val end = lines.drop(1).indexOfFirst { it.trim() == FENCE }.takeIf { it >= 0 } ?: invalid("its front matter has no closing ---.")
            val yaml = lines.subList(1, end + 1).joinToString("\n")
            val tree = try {
                Load(LoadSettings.builder().build()).loadFromString(yaml)
            } catch (exception: YamlEngineException) {
                invalid("its front matter is not valid YAML: ${exception.message}", exception)
            }
            val variant = try {
                ControlJson.lenient.decodeFromJsonElement(serializer(), toJson(tree))
            } catch (exception: SerializationException) {
                invalid("its screens do not follow docs/help/README.md: ${exception.message}", exception)
            } catch (exception: IllegalArgumentException) {
                invalid("its screens do not follow docs/help/README.md: ${exception.message}", exception)
            }
            variant.validate(::invalid)
            return variant
        }

        private const val FENCE = "---"

        /** YAML's maps, lists, and scalars as JSON, so the scenario model decodes the steps and queries unchanged. */
        private fun toJson(value: Any?): JsonElement = when (value) {
            null -> JsonNull
            is Map<*, *> -> JsonObject(value.entries.associate { (key, item) -> key.toString() to toJson(item) })
            is List<*> -> JsonArray(value.map(::toJson))
            is Boolean -> JsonPrimitive(value)
            is Number -> JsonPrimitive(value)
            else -> JsonPrimitive(value.toString())
        }
    }

    private fun validate(invalid: (String, Exception?) -> Nothing) {
        screens.groupBy { it.id }.filterValues { it.size > 1 }.keys.firstOrNull()?.let { invalid("the screen '$it' is listed twice.", null) }
        val numbers = screens.flatMap { it.markers }.map { it.n }
        numbers.groupBy { it }.filterValues { it.size > 1 }.keys.firstOrNull()?.let { invalid("marker $it is numbered twice.", null) }
        screens.forEach { screen ->
            if (!ID.matches(screen.id)) invalid("the screen id '${screen.id}' is not lower-case words joined by hyphens.", null)
            screen.reach.firstOrNull { it.action !in Actions.all }?.let { invalid("screen ${screen.id}: unknown action '${it.action}'.", null) }
            screen.markers.firstOrNull { it.query.isEmpty }?.let { invalid("screen ${screen.id}: marker ${it.n} has an empty query.", null) }
            screen.markers.firstOrNull { it.action !in MarkerShape.names }?.let {
                invalid("screen ${screen.id}: marker ${it.n} has the action '${it.action}'; use ${MarkerShape.names.joinToString(" or ")}.", null)
            }
        }
    }
}

@Serializable
data class GuideScreen(
    /** The screen's name and the file name of its image. */
    val id: String,
    /** `posato-control` commands, as they follow `posato-control`, without the target options. */
    val setup: List<String> = emptyList(),
    /** Scenario steps from the screen the application opens on to this one. */
    val reach: List<Step> = emptyList(),
    /** Why the screen cannot be taken yet; such a screen is reported and left out. */
    val gap: String? = null,
    val markers: List<GuideMarker> = emptyList(),
)

@Serializable
data class GuideMarker(
    /** The number on the badge, unique within the platform file. */
    val n: Int,
    val query: Query,
    /** `tap` draws a ring; `swipeLeft` adds an arrow pointing left across the element. */
    val action: String = MarkerShape.TAP.id,
)

enum class MarkerShape(
    val id: String,
) {
    TAP("tap"),
    SWIPE_LEFT("swipeLeft"),
    ;

    companion object {
        val names: List<String> = entries.map { it.id }

        fun of(action: String): MarkerShape = entries.first { it.id == action }
    }
}

/**
 * Splits a setup command into words as a shell would for the quoting the guide sources use: double or single quotes
 * around a word with spaces, such as `flow set --name "Deep work"`.
 */
fun commandWords(command: String): List<String> {
    val words = mutableListOf<String>()
    val word = StringBuilder()
    var quote: Char? = null
    var started = false
    command.forEach { char ->
        when {
            quote != null && char == quote -> {
                quote = null
            }

            quote != null -> {
                word.append(char)
            }

            char == '"' || char == '\'' -> {
                quote = char
                started = true
            }

            char.isWhitespace() -> {
                if (started) words += word.toString()
                word.clear()
                started = false
            }

            else -> {
                word.append(char)
                started = true
            }
        }
    }
    if (quote != null) throw ControlException(ErrorCode.SCENARIO_INVALID, "The setup command '$command' has an unclosed quote.")
    if (started) words += word.toString()
    return words
}

private val ID = Regex("[a-z0-9]+(-[a-z0-9]+)*")
