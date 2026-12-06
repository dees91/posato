package app.posato.feature.sync.mailbox

import kotlin.time.TimeMark

/**
 * Decides whether one removal or sweep call may run another bounded pass. A pass counts as progress only when its
 * checkpoint was not seen before in this call, so a stalled or looping cursor ends the call after
 * [RemovalBudget.NO_PROGRESS_LIMIT] passes; the ceiling bounds a cursor that keeps advancing. Only 64-bit digests of
 * checkpoints are kept: a collision costs at most one pass counted as no progress.
 */
internal class PassGovernor(
    budget: RemovalBudget,
) {
    private val limits: RemovalBudget.WhileProgressing = when (budget) {
        is RemovalBudget.WhileProgressing -> budget
    }
    private var passesWithoutProgress = 0
    private var started: TimeMark? = null
    private val seen = mutableSetOf<Long>()

    fun mayRun(): Boolean {
        val mark = started ?: limits.timeSource.markNow().also { started = it }
        return passesWithoutProgress < RemovalBudget.NO_PROGRESS_LIMIT && mark.elapsedNow() < limits.ceiling
    }

    /** The cursor a call resumes from counts as seen, so a stalled resumed call ends after the usual passes. */
    fun resumeFrom(cursor: ByteArray?) {
        if (cursor != null) seen.add(digest(cursor))
    }

    fun recordCheckpoint(cursor: ByteArray) {
        if (seen.add(digest(cursor))) passesWithoutProgress = 0 else passesWithoutProgress += 1
    }

    fun recordNoProgress() {
        passesWithoutProgress += 1
    }

    /** FNV-1a, 64 bit. */
    private fun digest(cursor: ByteArray): Long {
        var hash = FNV_OFFSET_BASIS
        for (byte in cursor) {
            hash = (hash xor (byte.toLong() and BYTE_MASK)) * FNV_PRIME
        }
        return hash
    }

    private companion object {
        const val FNV_OFFSET_BASIS: Long = -0x340d631b7bdddcdbL
        const val FNV_PRIME: Long = 0x100000001b3L
        const val BYTE_MASK: Long = 0xff
    }
}
