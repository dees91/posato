package app.posato.feature.targets.domain

/** A website's daily limit (ADR 0006 kind 23): minutes a day that windows may open it, from the fixed choices only. */
internal class DailyLimit private constructor(
    val minutes: Int,
) {
    override fun equals(other: Any?): Boolean {
        return other is DailyLimit && other.minutes == minutes
    }

    override fun hashCode(): Int {
        return minutes
    }

    override fun toString(): String {
        return "DailyLimit(redacted)"
    }

    companion object {
        val MINUTES: List<Int> = listOf(15, 30, 45, 60, 120)

        val ALL: List<DailyLimit> = MINUTES.map(::DailyLimit)

        fun of(minutes: Int): DailyLimit? {
            return if (minutes in MINUTES) DailyLimit(minutes) else null
        }
    }
}

/** The website a stored entry names (`TARGETS-006`): the entry without one leading `www` label when two labels remain. */
internal fun websiteKey(domain: String): String {
    val labels = domain.split('.')
    return if (labels.size > MIN_KEY_LABELS && labels.first() == WWW) labels.drop(1).joinToString(".") else domain
}

private const val MIN_KEY_LABELS: Int = 2
private const val WWW: String = "www"
