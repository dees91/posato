package app.posato.buildlogic

import groovy.json.JsonOutput
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.snakeyaml.engine.v2.api.Load
import org.snakeyaml.engine.v2.api.LoadSettings
import java.io.File

/** One run of text in a help answer: plain, bold, or code, and the `guide:`, `faq:`, or web link it carries. */
data class HelpSpan(
    val text: String,
    val style: String,
    val link: String?,
) {
    companion object {
        const val PLAIN = "plain"
        const val BOLD = "bold"
        const val CODE = "code"
    }
}

data class HelpTopic(
    val id: String,
    val name: String,
)

data class HelpFaqEntry(
    val id: String,
    val topic: String,
    val order: Int,
    val question: String,
    val guide: String?,
    val paragraphs: List<List<HelpSpan>>,
    val notes: Map<String, List<List<HelpSpan>>>,
)

data class HelpGuide(
    val id: String,
    val title: String,
    val platforms: List<String>,
)

data class HelpFeature(
    val id: String,
    val title: String,
    val text: String,
    val platforms: List<String>,
    val guide: String?,
    val screen: String?,
)

data class HelpWhatsNew(
    val version: String,
    val features: List<HelpFeature>,
)

/**
 * What one language of the application bundles from `docs/help/`. [urlLanguage] is the language of the site's help
 * pages that links open: the language itself once `docs/help/<code>/` exists, English before.
 */
data class HelpBundleData(
    val version: String,
    val urlLanguage: String,
    val topics: List<HelpTopic>,
    val faq: List<HelpFaqEntry>,
    val guides: List<HelpGuide>,
    val whatsNew: List<HelpWhatsNew>,
)

/**
 * Reads the help source of [root] (`docs/help/`) for the language [code]. The format is `docs/help/README.md`.
 * Unlike the site, which stops on a missing translation, the application takes the English file wherever a
 * translation lacks one, so a language that `HELP-004` has not finished still shows every question.
 */
fun helpBundle(
    root: File,
    code: String,
    version: String,
): HelpBundleData {
    val english = File(root, ENGLISH)
    val translation = File(root, code).takeIf { code != ENGLISH && it.isDirectory }
    val structure = yamlMap(File(root, "help.yaml").readText())
    val topicOrder = stringList(structure["topics"])

    fun translated(path: String): File? = translation?.let { File(it, path) }?.takeIf(File::isFile)

    val topicNames = topicNames(File(english, "topics.yaml")) + translated("topics.yaml")?.let(::topicNames).orEmpty()
    val topics = topicOrder.map { id -> HelpTopic(id, topicNames[id] ?: throw GradleException("docs/help: topic $id has no name.")) }

    val faq = files(File(english, "faq"), ".md").map { file ->
        val source = frontMatter(file)
        val local = translated("faq/${file.name}")?.let(::frontMatter)
        val meta = source.meta
        val body = blocks(local?.body ?: source.body)
        val topic = required(meta, "topic", file)
        if (topic !in topicOrder) throw GradleException("${file.path}: topic $topic is not in help.yaml, so the FAQ would hide it.")
        HelpFaqEntry(
            id = file.nameWithoutExtension,
            topic = topic,
            order = (meta["order"] as? Number)?.toInt() ?: throw GradleException("${file.path}: order is missing."),
            question = local?.meta?.get("question") as? String ?: required(meta, "question", file),
            guide = meta["guide"] as? String,
            paragraphs = body.paragraphs,
            notes = body.notes,
        )
    }.sortedWith(compareBy({ topicOrder.indexOf(it.topic) }, { it.order }))

    val guides = File(english, "guides").listFiles().orEmpty().filter(File::isDirectory).sortedBy(File::getName).mapNotNull { directory ->
        val index = File(directory, "index.md").takeIf(File::isFile) ?: return@mapNotNull null
        val local = translated("guides/${directory.name}/index.md")?.let(::frontMatter)
        HelpGuide(
            id = directory.name,
            title = local?.meta?.get("title") as? String ?: required(frontMatter(index).meta, "title", index),
            platforms = stringList(structure["platforms"]).filter { File(directory, "$it.md").isFile },
        )
    }

    val whatsNew = files(File(english, "whats-new"), ".md").map { file ->
        val meta = frontMatter(file).meta
        val local = translated("whats-new/${file.name}")?.let { frontMatter(it).meta }
        val localFeatures = mapList(local?.get("features")).associateBy { it["id"] }
        // YAML reads an unquoted 1.10 as the number 1.1, so the release must be a string that names its file.
        val release = meta["version"] as? String
        if (release != file.nameWithoutExtension) {
            throw GradleException("${file.path}: version must be the quoted string \"${file.nameWithoutExtension}\".")
        }
        HelpWhatsNew(
            version = release,
            features = mapList(meta["features"]).map { feature ->
                val id = feature["id"] as? String ?: throw GradleException("${file.path}: a feature has no id.")
                val target = feature["target"] as? Map<*, *> ?: throw GradleException("${file.path}: $id has no target.")
                val guide = target["guide"] as? String
                val screen = target["screen"] as? String
                if (guide != null &&
                    guides.none { it.id == guide }
                ) {
                    throw GradleException("${file.path}: $id leads to guide $guide, which does not exist.")
                }
                if (screen != null &&
                    screen !in SCREENS
                ) {
                    throw GradleException("${file.path}: $id leads to screen $screen; the application opens $SCREENS.")
                }
                if ((guide == null) == (screen == null)) throw GradleException("${file.path}: $id needs a guide or a screen as its target.")
                HelpFeature(
                    id = id,
                    title = localFeatures[id]?.get("title") as? String ?: required(feature, "title", file),
                    text = localFeatures[id]?.get("text") as? String ?: required(feature, "text", file),
                    platforms = stringList(feature["platforms"]),
                    guide = guide,
                    screen = screen,
                )
            },
        )
    }

    return HelpBundleData(version, if (translation != null) code else ENGLISH, topics, faq, guides, whatsNew)
}

/** [data] as the JSON the application reads (`HelpContent` in `shared`). */
fun helpBundleJson(data: HelpBundleData): String {
    fun spans(paragraphs: List<List<HelpSpan>>) = paragraphs.map { paragraph ->
        paragraph.map { span -> mapOf("text" to span.text, "style" to span.style, "link" to span.link) }
    }
    val tree = mapOf(
        "version" to data.version,
        "urlLanguage" to data.urlLanguage,
        "topics" to data.topics.map { mapOf("id" to it.id, "name" to it.name) },
        "faq" to data.faq.map { entry ->
            mapOf(
                "id" to entry.id,
                "topic" to entry.topic,
                "question" to entry.question,
                "guide" to entry.guide,
                "paragraphs" to spans(entry.paragraphs),
                "notes" to entry.notes.mapValues { (_, note) -> spans(note) },
            )
        },
        "guides" to data.guides.map { mapOf("id" to it.id, "title" to it.title, "platforms" to it.platforms) },
        "whatsNew" to data.whatsNew.map { release ->
            mapOf(
                "version" to release.version,
                "features" to release.features.map { feature ->
                    mapOf(
                        "id" to feature.id,
                        "title" to feature.title,
                        "text" to feature.text,
                        "platforms" to feature.platforms,
                        "guide" to feature.guide,
                        "screen" to feature.screen,
                    )
                },
            )
        },
    )
    return JsonOutput.toJson(tree)
}

/** Writes `files/help/<code>.json` for English and every shipped language into the shared Compose resources. */
abstract class GenerateHelpBundle : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val helpDirectory: DirectoryProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val versionFile: RegularFileProperty

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun generate() {
        val root = helpDirectory.get().asFile
        val version = PosatoVersion.marketingVersion(versionFile.get().asFile)
        val output = outputDirectory.get().asFile.resolve("files/help")
        output.deleteRecursively()
        output.mkdirs()
        PosatoLocales.DECLARED_CODES.forEach { code ->
            val data = helpBundle(root, code, version)
            if (data.urlLanguage == code && code != ENGLISH) {
                missingTranslations(root, code).forEach { logger.warn("docs/help/$code lacks $it; the application shows the English text.") }
            }
            output.resolve("$code.json").writeText(helpBundleJson(data))
        }
    }

    private fun missingTranslations(
        root: File,
        code: String,
    ): List<String> {
        val english = File(root, ENGLISH)
        val paths = listOf("topics.yaml") +
            files(File(english, "faq"), ".md").map { "faq/${it.name}" } +
            files(File(english, "whats-new"), ".md").map { "whats-new/${it.name}" } +
            File(english, "guides").listFiles().orEmpty().filter(File::isDirectory).map { "guides/${it.name}/index.md" }
        return paths.filterNot { File(root, "$code/$it").isFile }.sorted()
    }
}

private const val ENGLISH = "en"

/** The screens a What's new feature may lead to: the ones `ApplicationNavigation.openScreen` in `shared` opens. */
private val SCREENS = setOf("session", "pause-sets", "schedules", "about")

private class FrontMatter(
    val meta: Map<*, *>,
    val body: String,
)

private class Blocks(
    val paragraphs: List<List<HelpSpan>>,
    val notes: Map<String, List<List<HelpSpan>>>,
)

private val NOTE_START = Regex("""^>\s*\[!only\s+([a-z]+)]\s*$""")
private val INLINE = Regex("""\*\*(.+?)\*\*|`([^`]+)`|\[([^\]]+)]\(([^)\s]+)\)""")

private fun files(
    directory: File,
    extension: String,
): List<File> = directory.listFiles().orEmpty().filter { it.isFile && it.name.endsWith(extension) }.sortedBy(File::getName)

private fun frontMatter(file: File): FrontMatter {
    val text = file.readText().replace("\r\n", "\n")
    if (!text.startsWith("---\n")) throw GradleException("${file.path}: the front matter must open the file.")
    val end = text.indexOf("\n---", startIndex = 3)
    if (end < 0) throw GradleException("${file.path}: the front matter is not closed.")
    val meta = yamlMap(text.substring(4, end + 1))
    val body = text.substring(end + 4).trimStart('-').trim('\n')
    return FrontMatter(meta, body)
}

private fun yamlMap(text: String): Map<*, *> = Load(LoadSettings.builder().build()).loadFromString(text) as? Map<*, *> ?: emptyMap<Any, Any>()

private fun topicNames(file: File): Map<String, String> {
    val list = Load(LoadSettings.builder().build()).loadFromString(file.readText()) as? List<*> ?: emptyList<Any>()
    return list.filterIsInstance<Map<*, *>>().mapNotNull { topic ->
        val id = topic["id"] as? String ?: return@mapNotNull null
        val name = topic["name"] as? String ?: return@mapNotNull null
        id to name
    }.toMap()
}

private fun required(
    meta: Map<*, *>,
    key: String,
    file: File,
): String = meta[key] as? String ?: throw GradleException("${file.path}: $key is missing.")

private fun stringList(value: Any?): List<String> = (value as? List<*>).orEmpty().map { it.toString() }

private fun mapList(value: Any?): List<Map<*, *>> = (value as? List<*>).orEmpty().filterIsInstance<Map<*, *>>()

/** Splits a Markdown body into its shared paragraphs and its `[!only <platform>]` notes. */
private fun blocks(body: String): Blocks {
    val paragraphs = mutableListOf<List<HelpSpan>>()
    val notes = linkedMapOf<String, MutableList<List<HelpSpan>>>()
    body.split(Regex("""\n\s*\n""")).map(String::trim).filter(String::isNotEmpty).forEach { block ->
        val lines = block.lines()
        val platform = NOTE_START.matchEntire(lines.first().trim())?.groupValues?.get(1)
        if (platform == null) {
            paragraphs += spans(lines.joinToString(" ") { it.trim() })
        } else {
            val quoted = lines.drop(1).joinToString("\n") { it.trim().removePrefix(">").trim() }
            quoted.split(Regex("""\n\s*\n""")).map { it.lines().joinToString(" ").trim() }.filter(String::isNotEmpty).forEach { paragraph ->
                notes.getOrPut(platform) { mutableListOf() } += spans(paragraph)
            }
        }
    }
    return Blocks(paragraphs, notes)
}

private fun spans(text: String): List<HelpSpan> {
    val result = mutableListOf<HelpSpan>()
    var position = 0
    INLINE.findAll(text).forEach { match ->
        if (match.range.first > position) result += HelpSpan(text.substring(position, match.range.first), HelpSpan.PLAIN, null)
        val (bold, code, label, target) = match.destructured
        result += when {
            bold.isNotEmpty() -> HelpSpan(bold, HelpSpan.BOLD, null)
            code.isNotEmpty() -> HelpSpan(code, HelpSpan.CODE, null)
            else -> HelpSpan(label.replace("**", ""), HelpSpan.PLAIN, target)
        }
        position = match.range.last + 1
    }
    if (position < text.length) result += HelpSpan(text.substring(position), HelpSpan.PLAIN, null)
    return result
}
