package app.posato.control.guide

import app.posato.control.core.ControlException
import app.posato.control.core.ErrorCode

/** A language Posato ships, as `PosatoLocales` lists it at build time: its code and its region, such as `pl` and `PL`. */
data class GuideLanguage(
    val code: String,
    val region: String,
) {
    /** The tag a launch argument or a JVM property takes, such as `pl_PL`. */
    val localeId: String
        get() = "${code}_$region"

    val isEnglish: Boolean
        get() = code == ENGLISH

    companion object {
        const val ENGLISH = "en"
        private const val RESOURCE = "/app/posato/control/shipped-languages.properties"

        /** English first, then the shipped languages in `PosatoLocales.SHIPPED` order. */
        val SHIPPED: List<GuideLanguage> by lazy {
            val text = checkNotNull(GuideLanguage::class.java.getResource(RESOURCE)) { "The driver was built without $RESOURCE." }.readText()
            text.lines().filter { it.isNotBlank() }.map { line ->
                val (code, store) = line.split('=', limit = 2)
                GuideLanguage(code, store.substringAfter('-'))
            }
        }

        /** The shipped language [code] names. */
        fun one(code: String): GuideLanguage = SHIPPED.firstOrNull { it.code == code } ?: throw ControlException(
            ErrorCode.USAGE,
            "Posato ships no language '$code'.",
            "Pass one of ${SHIPPED.joinToString { it.code }}.",
        )

        /** The languages [codes] name, in the order given, or every shipped one for `all` or no code. */
        fun select(codes: List<String>): List<GuideLanguage> {
            if (codes.isEmpty() || codes == listOf("all")) return SHIPPED
            return codes.flatMap { it.split(',') }.map { it.trim() }.filter { it.isNotEmpty() }.distinct().map(::one)
        }
    }
}
