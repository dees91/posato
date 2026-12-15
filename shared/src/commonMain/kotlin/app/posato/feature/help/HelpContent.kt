package app.posato.feature.help

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.text.intl.Locale
import app.posato.core.designsystem.PosatoDevice
import app.posato.core.designsystem.platformDevice
import app.posato.generated.resources.Res
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** A system as `docs/help/` names it in file names, notes, and the site's URLs. */
internal enum class HelpPlatform(
    val id: String,
) {
    IPHONE("iphone"),
    MAC("mac"),
    ANDROID("android"),
    LINUX("linux"),
    WINDOWS("windows"),
    ;

    companion object {
        fun of(device: PosatoDevice): HelpPlatform = when (device) {
            PosatoDevice.Mac -> MAC
            PosatoDevice.IPhone, PosatoDevice.IPad -> IPHONE
            PosatoDevice.Android -> ANDROID
            PosatoDevice.Linux -> LINUX
            PosatoDevice.Windows -> WINDOWS
        }
    }
}

@Immutable
internal data class HelpSpan(
    val text: String,
    val style: HelpSpanStyle,
    val link: String?,
)

internal enum class HelpSpanStyle {
    PLAIN,
    BOLD,
    CODE,
}

@Immutable
internal data class HelpTopic(
    val id: String,
    val name: String,
)

/** One FAQ entry with only this system's note; [paragraphs] are the shared answer. */
@Immutable
internal data class HelpFaqEntry(
    val id: String,
    val topic: String,
    val question: String,
    val guide: String?,
    val paragraphs: List<List<HelpSpan>>,
    val note: List<List<HelpSpan>>,
)

@Immutable
internal data class HelpGuide(
    val id: String,
    val title: String,
    val platforms: List<String>,
)

@Immutable
internal data class HelpFeature(
    val id: String,
    val title: String,
    val text: String,
    val guide: String?,
    val screen: String?,
)

/** The features of one version that this system shows, in display order. */
@Immutable
internal data class HelpWhatsNew(
    val version: String,
    val features: List<HelpFeature>,
)

/**
 * The help bundled from `docs/help/` at build time (`GenerateHelpBundle`) for the application's language, with
 * English wherever the translation has no entry. [version] is the version the bundle was built for.
 */
@Immutable
internal data class HelpContent(
    val version: String,
    val platform: HelpPlatform,
    val urlLanguage: String,
    val topics: List<HelpTopic>,
    val faq: List<HelpFaqEntry>,
    val guides: Map<String, HelpGuide>,
    val whatsNew: List<HelpWhatsNew>,
) {
    /**
     * The guide's page on `posato.app` for this system, in the language of the bundle's help. A guide that does not
     * cover this system opens its overview, and a guide for one system only opens that system's page. The link
     * carries no query or identifier. A link that names a [variant] (`guide:<id>/<platform>`) opens that one. Null
     * when the guide is not bundled.
     */
    fun guideUrl(
        id: String,
        variant: String? = null,
    ): String? {
        val guide = guides[id] ?: return null
        val prefix = if (urlLanguage == ENGLISH) "" else "/$urlLanguage"
        val path = when {
            variant != null && variant in guide.platforms -> "$variant/"
            platform.id in guide.platforms -> "${platform.id}/"
            guide.platforms.size == 1 -> "${guide.platforms.single()}/"
            else -> ""
        }
        return "$SITE$prefix/help/$id/$path"
    }

    /** The features of the version this bundle belongs to, compared by major and minor version. */
    fun currentWhatsNew(): HelpWhatsNew? = whatsNew.firstOrNull { it.version == featureVersion(version) }?.takeIf { it.features.isNotEmpty() }

    companion object {
        private const val SITE = "https://posato.app"
        private const val ENGLISH = "en"

        /** Reads the bundle of the application's language, or the English one when the language has none. */
        suspend fun load(
            platform: HelpPlatform,
            language: String,
        ): HelpContent? = read(language, platform) ?: read(ENGLISH, platform)

        private suspend fun read(
            language: String,
            platform: HelpPlatform,
        ): HelpContent? {
            return try {
                parse(Res.readBytes("files/help/$language.json").decodeToString(), platform)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
        }

        fun parse(
            json: String,
            platform: HelpPlatform,
        ): HelpContent {
            val root = Json.parseToJsonElement(json).jsonObject
            return HelpContent(
                version = root.string("version"),
                platform = platform,
                urlLanguage = root.string("urlLanguage"),
                topics = root.array("topics").map { HelpTopic(it.jsonObject.string("id"), it.jsonObject.string("name")) },
                faq = root.array("faq").map { element ->
                    val entry = element.jsonObject
                    HelpFaqEntry(
                        id = entry.string("id"),
                        topic = entry.string("topic"),
                        question = entry.string("question"),
                        guide = entry.optional("guide"),
                        paragraphs = paragraphs(entry.getValue("paragraphs")),
                        note = (entry.getValue("notes").jsonObject[platform.id])?.let(::paragraphs).orEmpty(),
                    )
                },
                guides = root.array("guides").map { element ->
                    val guide = element.jsonObject
                    HelpGuide(guide.string("id"), guide.string("title"), guide.array("platforms").map { it.jsonPrimitive.content })
                }.associateBy { it.id },
                whatsNew = root.array("whatsNew").map { element ->
                    val release = element.jsonObject
                    HelpWhatsNew(
                        version = release.string("version"),
                        features = release.array("features").map { it.jsonObject }
                            .filter { feature -> feature.array("platforms").any { it.jsonPrimitive.content == platform.id } }
                            .map { feature ->
                                HelpFeature(
                                    id = feature.string("id"),
                                    title = feature.string("title"),
                                    text = feature.string("text"),
                                    guide = feature.optional("guide"),
                                    screen = feature.optional("screen"),
                                )
                            },
                    )
                },
            )
        }

        private fun paragraphs(element: JsonElement): List<List<HelpSpan>> = element.jsonArray.map { paragraph ->
            paragraph.jsonArray.map { span ->
                val value = span.jsonObject
                HelpSpan(
                    text = value.string("text"),
                    style = when (value.string("style")) {
                        "bold" -> HelpSpanStyle.BOLD
                        "code" -> HelpSpanStyle.CODE
                        else -> HelpSpanStyle.PLAIN
                    },
                    link = value.optional("link"),
                )
            }
        }

        private fun JsonObject.string(key: String): String = getValue(key).jsonPrimitive.content

        private fun JsonObject.optional(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

        private fun JsonObject.array(key: String): JsonArray = getValue(key).jsonArray
    }
}

/** "1.9.2" and "1.9" both belong to the features of "1.9". */
internal fun featureVersion(version: String): String = version.split('.').take(2).joinToString(".")

/**
 * The help bundled with this build, read once per process: it never changes while Posato runs, so every screen that
 * shows a "?" or the FAQ shares one copy instead of reading the file again.
 */
internal object BundledHelp {
    private val loaded = MutableStateFlow<Map<String, HelpContent?>>(emptyMap())
    private val reading = Mutex()

    private suspend fun load(
        platform: HelpPlatform,
        language: String,
    ) {
        reading.withLock {
            if (language !in loaded.value) loaded.value += language to HelpContent.load(platform, language)
        }
    }

    /**
     * The bundled help for this system in the application's language, or null until it is read or when it cannot be
     * read. It is kept per language, since Android changes an application's language without ending its process.
     */
    @Composable
    fun current(): HelpContent? {
        val language = Locale.current.language
        val content by loaded.collectAsState()
        LaunchedEffect(language) { load(HelpPlatform.of(platformDevice()), language) }
        return content[language]
    }
}
