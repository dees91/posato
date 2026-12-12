package app.posato.helper.dns

/**
 * Which looked-up names a listed website covers (PLATFORM-007 on Linux and Windows, the rule of TARGETS-014): the
 * listed host without one leading `www.`, its `www` name, and every name below it. Labels compare whole, so
 * `notyoutube.com` and `youtube.com.evil.net` stay open. A later change may move this rule into shared code.
 */
object CoverRule {
    private const val WWW = "www."

    /** [entry] without a leading `www.`, kept when only a top-level domain would remain (`www.com`). */
    fun base(entry: String): String = entry.removePrefix(WWW).takeIf { '.' in it } ?: entry

    fun covers(
        entry: String,
        name: String,
    ): Boolean {
        val base = base(entry)
        val looked = name.lowercase().removeSuffix(".")
        return looked == base || looked.endsWith(".$base")
    }
}
