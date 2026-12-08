package app.posato.feature.sync.bootstrap

/**
 * Whether this build writes checkpoints (decision D1 of the bounded-join design): writing starts one release after
 * the release that first reads them, so no device of the previous release meets a checkpoint it cannot read.
 * `verifyCheckpointReleaseGate`, part of `quality`, reads both constants from this file.
 */
internal object CheckpointWritingGate {
    /** The first release that reads checkpoints (phase 2a). */
    const val READER_RELEASE = "1.8.0"

    /** The first release that writes them: the reader release with the minor raised by one. */
    const val FIRST_WRITING_RELEASE = "1.9.0"

    /** The launch environment variable that switches a verification build on. */
    const val VERIFICATION_SWITCH = "POSATO_VERIFICATION_CHECKPOINT_WRITING"
    const val SWITCHED_ON = "1"

    /**
     * True when [applicationVersion], the running application's `major.minor.patch`, is at least
     * [FIRST_WRITING_RELEASE], or when a verification build is switched on ([verificationWriting]). An absent or
     * malformed version never writes.
     */
    fun allows(
        applicationVersion: String?,
        verificationWriting: Boolean,
    ): Boolean {
        if (verificationWriting) return true
        val running = applicationVersion?.let(::parseRelease) ?: return false
        val first = checkNotNull(parseRelease(FIRST_WRITING_RELEASE))
        return compareValuesBy(running, first, { it[0] }, { it[1] }, { it[2] }) >= 0
    }

    /** `major.minor.patch` as three numbers, each without a leading zero; anything else is null. */
    private fun parseRelease(version: String): List<Int>? {
        val parts = version.split('.')
        if (parts.size != RELEASE_PARTS) return null
        return parts.map { part ->
            if (!isCanonicalPart(part)) return null
            part.toInt()
        }
    }

    private fun isCanonicalPart(part: String): Boolean {
        val digits = part.isNotEmpty() && part.length <= MAX_PART_DIGITS && part.all(Char::isDigit)
        return digits && (part.length == 1 || part[0] != '0')
    }

    private const val RELEASE_PARTS = 3
    private const val MAX_PART_DIGITS = 4
}
