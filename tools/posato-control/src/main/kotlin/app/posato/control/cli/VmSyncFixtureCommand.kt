package app.posato.control.cli

import app.posato.control.core.ConfigurationKey
import app.posato.control.core.ControlException
import app.posato.control.core.ErrorCode
import app.posato.control.core.LocalConfiguration
import app.posato.control.core.RepoLayout
import app.posato.control.linux.LinuxLine
import app.posato.control.vm.ACCOUNT_ID
import app.posato.control.vm.GUEST_ROOT
import app.posato.control.vm.Tart
import app.posato.control.vm.TartVm
import app.posato.control.vm.VmLine
import app.posato.control.vm.requireGuestRoom
import app.posato.control.windows.WindowsGuest
import com.github.ajalt.clikt.parameters.arguments.argument
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.types.choice
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.time.Duration
import java.time.Instant

/**
 * Runs a verification seam of a development package with `-PposatoMacOsVerificationSeams=true` (ADR 0007
 * amendment of 2026-10-09): `status` reads whether this clone's Mac is local-only and whether the zone's anchor
 * exists; `stats` counts, read only, the changes a fresh token reads and the live records by type; `delete-zone`
 * deletes the test Apple Account's Posato zone. Before deleting it checks, itself, that no other Tart VM exists
 * than this clone and stopped golden images (see [zoneDeletionBlockers]), that the guest is signed in to the
 * configured test account, and that the anchor is absent; the companion then refuses outside Development. `stats`
 * also requires the test account. `checkpoint` (bounded join, phase 2a) seals and saves a checkpoint of the clone's
 * established workspace after a pass that reads to the end; the companion must answer Development first.
 */
class VmSyncFixtureCommand :
    ControlCommand(
        "sync-fixture",
        "Verification seams of a seams-enabled development package: status, stats (the zone's change history, read " +
            "only), delete-zone for the test Apple Account after its workspace is removed (SYNC-021), or checkpoint " +
            "(seal a checkpoint of the established workspace, bounded join phase 2a).",
    ) {
    private val lineOption by option("--line", help = "VM line; the iCloud fixture uses primary.").default(VmLine.PRIMARY.id)
    private val action by argument(help = "status, stats, delete-zone, or checkpoint").choice(STATUS, STATS, DELETE_ZONE, CHECKPOINT)

    override fun execute(session: Session): JsonElement {
        val line = VmLine.parse(lineOption)
        val tart = Tart(session.context)
        // A missing clone is named first: without one no guest can grow, so the disk guard would only mislead.
        requireRunningClone(tart, line)
        requireGuestRoom(session.layout.root, line)
        if (action == DELETE_ZONE) requireOnlyThisClone(session, tart, line)
        if (action != STATUS) requireTestAccount(session, tart, line)
        return when (action) {
            STATUS -> withLine(line, seam(tart, line, STATUS))
            STATS -> stats(tart, line)
            CHECKPOINT -> checkpoint(tart, line)
            else -> deleteZone(tart, line)
        }
    }

    private fun deleteZone(
        tart: Tart,
        line: VmLine,
    ): JsonElement {
        val status = seam(tart, line, STATUS)
        if (status.field("outcome") == "local-only" && status.field("anchor") == ZONE_ABSENT) return deleted(line, ZONE_ALREADY_ABSENT)
        if (status.field("outcome") != "local-only" || status.field("anchor") != "absent") {
            throw ControlException(
                ErrorCode.PRECONDITION_NOT_MET,
                "The zone may be deleted only while this Mac is local-only and the anchor is absent; status was $status.",
                "Remove the workspace on every device first, then run vm sync-fixture status.",
            )
        }
        val deletion = seam(tart, line, DELETE_ZONE)
        return when (deletion.field("outcome")) {
            "zone-deleted" -> deleted(line, "zone-deleted")
            ZONE_ALREADY_ABSENT -> deleted(line, ZONE_ALREADY_ABSENT)
            else -> throw ControlException(ErrorCode.COMMAND_FAILED, "The zone deletion did not finish: $deletion.")
        }
    }

    /**
     * Counts the zone of the clone's account: `changes` is what a fresh token reads (live records plus the deletions
     * CloudKit reports to it), `pages` how many 100-change pages that takes. It needs this Mac local-only, like
     * `status`, and changes nothing.
     */
    private fun stats(
        tart: Tart,
        line: VmLine,
    ): JsonElement {
        val counted = seam(tart, line, STATS, STATS_TIMEOUT)
        return when (counted.field("outcome")) {
            "counted", ZONE_ABSENT -> {
                JsonObject(withLine(line, counted).jsonObject + ("checkedAt" to JsonPrimitive(Instant.now().toString())))
            }

            "workspace-established" -> {
                throw ControlException(
                    ErrorCode.PRECONDITION_NOT_MET,
                    "This Mac has an established workspace; the zone is counted only while it is local-only.",
                    "Count before linking this clone or after its Remove workspace.",
                )
            }

            else -> {
                throw ControlException(ErrorCode.COMMAND_FAILED, "The zone could not be counted: $counted.")
            }
        }
    }

    /** Seals and saves a checkpoint of the clone's established workspace; it reports the chunks, bytes, and authors. */
    private fun checkpoint(
        tart: Tart,
        line: VmLine,
    ): JsonElement {
        val sealed = seam(tart, line, CHECKPOINT, STATS_TIMEOUT)
        return when (sealed.field("outcome")) {
            "checkpoint-saved" -> {
                JsonObject(withLine(line, sealed).jsonObject + ("checkedAt" to JsonPrimitive(Instant.now().toString())))
            }

            "workspace-not-ready" -> {
                throw ControlException(
                    ErrorCode.PRECONDITION_NOT_MET,
                    "This Mac has no established workspace ready to sync; a checkpoint is sealed only from one.",
                    "Link this clone to the workspace and let a sync complete, then retry.",
                )
            }

            else -> {
                throw ControlException(ErrorCode.COMMAND_FAILED, "No checkpoint was saved: $sealed.")
            }
        }
    }

    /**
     * Always names the earliest next link, also when the zone was already absent: a lost reply or a rerun after a
     * deletion must not invite an immediate link inside the purge window.
     */
    private fun deleted(
        line: VmLine,
        outcome: String,
    ): JsonElement {
        val now = Instant.now()
        return buildJsonObject {
            put("vm", line.cloneName)
            put("outcome", outcome)
            put("checkedAt", now.toString())
            put("nextLinkNotBefore", now.plusSeconds(WAIT_AFTER_DELETE_SECONDS).toString())
        }
    }

    /**
     * Every seam runs in this line's clone, so a missing or stopped clone is named as such: the account check would
     * otherwise read no account and report a guest that is not signed in (`RELEASE-012`, with every clone destroyed).
     */
    private fun requireRunningClone(
        tart: Tart,
        line: VmLine,
    ) {
        val clone = tart.list().firstOrNull { vm -> vm.name == line.cloneName }
        if (clone?.running == true) return
        throw ControlException(
            ErrorCode.VM_UNAVAILABLE,
            "vm sync-fixture runs in a running ${line.id} clone signed in to the test Apple Account, and " +
                "'${line.cloneName}' ${if (clone == null) "does not exist" else "is stopped"}.",
            if (clone == null) {
                "Create one with `posato-control vm create --line ${line.id}`; its golden image signs it in, and no " +
                    "onboarding is needed. " +
                    if (action == DELETE_ZONE) "Run delete-zone while it is the only clone, before `vm destroy`." else "Then rerun $action."
            } else {
                "Start it again with `posato-control vm boot --line ${line.id}`, then rerun $action."
            },
        )
    }

    private fun requireOnlyThisClone(
        session: Session,
        tart: Tart,
        line: VmLine,
    ) {
        val others = zoneDeletionBlockers(tart.list(), line.cloneName, session.context.configuration)
        if (others.isNotEmpty()) {
            throw ControlException(
                ErrorCode.PRECONDITION_NOT_MET,
                "Other Tart VMs exist or run: ${others.joinToString()}. Zone deletion needs this clone and stopped " +
                    "golden images only.",
                "Destroy the other clones and stop any running golden image first, or wait for the sessions that own them.",
            )
        }
    }

    private fun requireTestAccount(
        session: Session,
        tart: Tart,
        line: VmLine,
    ) {
        val expected = session.context.configuration.value(ConfigurationKey.VM_ACCOUNT_KEYCHAIN_ACCOUNT)
            ?: throw ControlException(ErrorCode.PRECONDITION_NOT_MET, "posato.vm.accountKeychainAccount names no test Apple Account.")
        val accounts = tart.exec(line.cloneName, "/usr/bin/defaults read MobileMeAccounts Accounts 2>/dev/null").stdout
        val signedIn = ACCOUNT_ID.findAll(accounts).map { match -> match.groupValues[1] }.toList()
        if (signedIn != listOf(expected)) {
            val found = when {
                signedIn.isEmpty() -> "no Apple Account"
                expected in signedIn -> "${signedIn.size} Apple Accounts"
                else -> "another Apple Account"
            }
            throw ControlException(
                ErrorCode.PRECONDITION_NOT_MET,
                "${line.cloneName} is signed in to $found, and the seams run only for the configured test Apple Account alone.",
                "The clone takes its sign-in from the golden image; check it with `posato-control vm icloud --line ${line.id}`.",
            )
        }
    }

    /** Quits Posato in the guest, then runs one seam with the launch argument and reads its JSON line. */
    private fun seam(
        tart: Tart,
        line: VmLine,
        command: String,
        timeout: Duration = SEAM_TIMEOUT,
    ): JsonObject {
        val application = "app=\$(cat \"$GUEST_ROOT/$INSTALLED_MARKER\" 2>/dev/null || echo \"$GUEST_ROOT/$STAGED_APPLICATION\")"
        val script = "$application; /usr/bin/pkill -TERM -x Posato; " +
            "i=0; while /usr/bin/pgrep -x Posato >/dev/null && [ \$i -lt 30 ]; do sleep 1; i=\$((i+1)); done; " +
            "\"\$app/Contents/MacOS/Posato\" --posato-verification $command"
        val output = tart.exec(line.cloneName, script, timeout = timeout)
        val json = output.stdout.lines().lastOrNull { text -> text.startsWith("{") }
            ?: throw ControlException(
                ErrorCode.COMMAND_FAILED,
                "The verification seam '$command' printed no result (exit ${output.exitCode}).",
                "Build the package with posato-control build --verification-seams and vm sync it.",
            )
        val result = Json.parseToJsonElement(json) as JsonObject
        if (result.field("outcome") == "inert") {
            throw ControlException(
                ErrorCode.PRECONDITION_NOT_MET,
                "The package in ${line.cloneName} has no verification seams.",
                "Build with posato-control build --verification-seams, then vm sync.",
            )
        }
        return result
    }

    private fun withLine(
        line: VmLine,
        result: JsonObject,
    ): JsonElement {
        return JsonObject(mapOf("vm" to Json.parseToJsonElement("\"${line.cloneName}\"")) + result)
    }

    private fun JsonObject.field(name: String): String? = this[name]?.jsonPrimitive?.content

    private companion object {
        const val STATUS = "status"
        const val STATS = "stats"
        const val DELETE_ZONE = "delete-zone"
        const val CHECKPOINT = "checkpoint"
        const val ZONE_ABSENT = "zone-absent"
        const val ZONE_ALREADY_ABSENT = "zone-already-absent"
        const val INSTALLED_MARKER = "build/verification/desktop-application"
        const val STAGED_APPLICATION = "desktopApp/build/compose/binaries/main/${RepoLayout.STAGED_PACKAGE_DIRECTORY}/Posato.app"
        const val WAIT_AFTER_DELETE_SECONDS = 15L * 60L
        val SEAM_TIMEOUT: Duration = Duration.ofMinutes(3)

        /** A long history reads about a page a second; 15 minutes covers far more than any zone met so far. */
        val STATS_TIMEOUT: Duration = Duration.ofMinutes(15)
    }
}

/**
 * The Tart VMs other than [clone] that could be signed in to the test Apple Account while its zone is deleted: every
 * other clone, and a golden image that runs. A stopped golden image of any platform (the macOS lines, both Linux
 * lines, Windows, under their configured or default names) runs no Posato and is accepted.
 */
internal fun zoneDeletionBlockers(
    vms: List<TartVm>,
    clone: String,
    configuration: LocalConfiguration,
): List<String> {
    val macGoldens = VmLine.entries.mapNotNull { vmLine -> configuration.value(vmLine.goldenKey) }
    val linuxGoldens = LinuxLine.entries.map { linuxLine -> configuration.value(linuxLine.key) ?: linuxLine.defaultGolden }
    val windowsGolden = configuration.value(ConfigurationKey.VM_WINDOWS_GOLDEN) ?: WindowsGuest.DEFAULT_GOLDEN
    val goldens = (macGoldens + linuxGoldens + windowsGolden).toSet()
    return vms.filterNot { vm -> vm.name == clone || (vm.name in goldens && !vm.running) }.map { vm -> vm.name }
}
