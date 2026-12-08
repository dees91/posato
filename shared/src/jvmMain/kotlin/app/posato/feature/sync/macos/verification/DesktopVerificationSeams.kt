package app.posato.feature.sync.macos.verification

import app.posato.feature.sync.bootstrap.AccountBinding
import app.posato.feature.sync.bootstrap.AnchorReadResult
import app.posato.feature.sync.bootstrap.AppleBootstrap
import app.posato.feature.sync.bootstrap.BindingResolution
import app.posato.feature.sync.bootstrap.CheckpointSeamOutcome
import app.posato.feature.sync.bootstrap.ZoneFetchResult
import app.posato.feature.sync.macos.MacOsBootstrapCloudAdapter
import app.posato.feature.sync.macos.MacOsBootstrapKeychainAdapter
import app.posato.feature.sync.macos.MacOsSyncCompanionProtocol
import app.posato.feature.sync.macos.MacOsSyncCompanionVerifier
import app.posato.feature.sync.macos.SyncCompanionTransport
import java.nio.file.Files
import java.nio.file.Path

/**
 * The launch-argument entry of the verification seams (ADR 0007 amendment of 2026-10-09). It ships in every
 * build and stays inert unless the running package carries the development-only `Info.plist` key.
 */
interface DesktopVerificationSeams {
    /** Whether this package carries the seams; false in every release build. */
    fun available(): Boolean

    /** Runs `status`, `stats`, `delete-zone`, or `checkpoint` and returns one line of JSON for the verification driver. */
    suspend fun run(command: String): String
}

/** Whether the package at [applicationRoot] carries the development-only seams key; release packaging refuses it. */
internal fun hasVerificationSeams(applicationRoot: Path): Boolean {
    val info = applicationRoot.resolve("Contents/Info.plist")
    return Files.isRegularFile(info) &&
        String(Files.readAllBytes(info), Charsets.UTF_8).contains("<key>${MacOsDesktopVerificationSeams.INFO_PLIST_KEY}</key>")
}

internal class MacOsDesktopVerificationSeams(
    private val bootstrap: AppleBootstrap,
    private val transport: SyncCompanionTransport,
    private val applicationRoot: () -> Path,
    /** The checkpoint seal of an established workspace (ADR 0007 amendment, phase 2a), under its own lock. */
    private val sealCheckpoint: suspend () -> CheckpointSeamOutcome,
) : DesktopVerificationSeams {
    override fun available(): Boolean {
        return hasVerificationSeams(applicationRoot())
    }

    override suspend fun run(command: String): String {
        if (!available()) return result("inert")
        if (command == CHECKPOINT) return checkpoint()
        if (command != STATUS && command != STATS && command != DELETE_ZONE) return result("unknown-command")
        // The synchronization lock is held for the whole operation, and it runs only while this Mac has no
        // established workspace; the companion then checks the environment, the signature, and the anchor.
        return bootstrap.whileLocalOnly {
            val binding = when (val resolution = MacOsBootstrapKeychainAdapter(transport).resolveBinding()) {
                is BindingResolution.Available -> resolution.binding
                else -> return@whileLocalOnly result("account-unavailable")
            }
            if (command == STATUS) {
                result("local-only", anchorState(MacOsBootstrapCloudAdapter(transport), binding))
            } else if (command == STATS) {
                val bytes = binding.copyBytes()
                try {
                    zoneStats(VerificationCompanionClient(MacOsSyncCompanionVerifier().verify(applicationRoot())), bytes)
                } finally {
                    bytes.fill(0)
                }
            } else {
                val bytes = binding.copyBytes()
                try {
                    val executable = MacOsSyncCompanionVerifier().verify(applicationRoot())
                    result(VerificationCompanionClient(executable).run(VerificationSeamOperation.DeleteZone, bytes).label())
                } finally {
                    bytes.fill(0)
                }
            }
        } ?: result("workspace-established")
    }

    /**
     * Seals and saves a checkpoint of the established workspace. Before anything is written, the companion must
     * answer that it runs in the Development environment with a Development signature for the signed-in account.
     */
    private suspend fun checkpoint(): String {
        val binding = when (val resolution = MacOsBootstrapKeychainAdapter(transport).resolveBinding()) {
            is BindingResolution.Available -> resolution.binding.copyBytes()
            else -> return result("account-unavailable")
        }
        val refusal = try {
            VerificationCompanionClient(MacOsSyncCompanionVerifier().verify(applicationRoot())).environmentCheck(binding)
        } finally {
            binding.fill(0)
        }
        if (refusal != null) return result("environment-${refusal.label()}")
        val sealed = sealCheckpoint()
        if (sealed.outcome != "checkpoint-saved") return result(sealed.outcome)
        return "{\"seam\":\"${MacOsSyncCompanionProtocol.COMPANION_EXECUTABLE}\",\"outcome\":\"${sealed.outcome}\"," +
            "\"chunks\":${sealed.chunks},\"bytes\":${sealed.bytes},\"authors\":${sealed.authors}}"
    }

    /**
     * Reads the zone's changes from no token to the end, one companion page at a time, and counts them: what a
     * fresh link or removal has to read. Records changed from no token are the live records, so their types are
     * the zone's live records by type; deletions are those CloudKit reports to a fresh token.
     */
    private suspend fun zoneStats(
        client: VerificationCompanionClient,
        binding: ByteArray,
    ): String {
        val totals = LongArray(STATS_FIELDS.size)
        var cursor = ByteArray(0)
        var pages = 0
        var outcome: String? = null
        while (outcome == null) {
            outcome = when (val page = client.zoneStatsPage(binding, cursor)) {
                ZoneStatsPageResult.ZoneMissing -> {
                    if (pages == 0) result("zone-absent") else result("unknown")
                }

                is ZoneStatsPageResult.Failed -> {
                    result("stats-${page.outcome.label()}")
                }

                is ZoneStatsPageResult.Page -> {
                    pages++
                    listOf(page.anchors, page.bundles, page.others, page.deleted).forEachIndexed { index, count -> totals[index] += count }
                    val repeated = page.token.contentEquals(cursor)
                    cursor = page.token
                    when {
                        !page.moreComing -> countedResult(pages, totals)
                        page.token.isEmpty() || repeated -> result("unknown")
                        pages >= MAXIMUM_STATS_PAGES -> result("too-many-pages")
                        else -> null
                    }
                }
            }
        }
        return outcome
    }

    private fun countedResult(
        pages: Int,
        totals: LongArray,
    ): String {
        val live = totals[0] + totals[1] + totals[2]
        val fields = STATS_FIELDS.zip(totals.toList()).joinToString(",") { (name, value) -> "\"$name\":$value" }
        return "{\"seam\":\"${MacOsSyncCompanionProtocol.COMPANION_EXECUTABLE}\",\"outcome\":\"counted\"," +
            "\"pages\":$pages,\"changes\":${live + totals[STATS_FIELDS.size - 1]},\"liveRecords\":$live,$fields}"
    }

    private suspend fun anchorState(
        cloud: MacOsBootstrapCloudAdapter,
        binding: AccountBinding,
    ): String {
        if (cloud.fetchZone(binding) == ZoneFetchResult.Missing) return "zone-absent"
        return when (cloud.readAnchor(binding)) {
            is AnchorReadResult.Found -> "present"
            AnchorReadResult.Missing -> "absent"
            else -> "unknown"
        }
    }

    private fun VerificationSeamOutcome.label(): String {
        return when (this) {
            VerificationSeamOutcome.DeletedAndAbsent -> "zone-deleted"
            VerificationSeamOutcome.AlreadyAbsent -> "zone-already-absent"
            VerificationSeamOutcome.AnchorPresent -> "anchor-present"
            VerificationSeamOutcome.Refused -> "refused"
            VerificationSeamOutcome.Retryable -> "retryable"
            VerificationSeamOutcome.AccountChanged -> "account-changed"
            VerificationSeamOutcome.Unknown -> "unknown"
        }
    }

    private fun result(
        outcome: String,
        anchor: String? = null,
    ): String {
        val anchorField = anchor?.let { ",\"anchor\":\"$it\"" }.orEmpty()
        return "{\"seam\":\"${MacOsSyncCompanionProtocol.COMPANION_EXECUTABLE}\",\"outcome\":\"$outcome\"$anchorField}"
    }

    companion object {
        const val INFO_PLIST_KEY: String = "PosatoVerificationSeams"
        const val STATUS: String = "status"
        const val DELETE_ZONE: String = "delete-zone"
        const val STATS: String = "stats"
        const val CHECKPOINT: String = "checkpoint"

        /** The anchor, bundle, and other live records, then the deletions, in the companion's page order. */
        private val STATS_FIELDS = listOf("liveAnchors", "liveBundles", "liveOthers", "deleted")

        /** 100 changes a page: 90,000 changes, about the pages the driver's 15-minute wait can read. */
        private const val MAXIMUM_STATS_PAGES = 900
    }
}
