package app.posato.control.cli

import app.posato.control.apple.DeviceBackend
import app.posato.control.apple.DeviceSession
import app.posato.control.apple.Devicectl
import app.posato.control.apple.PhysicalDevice
import app.posato.control.apple.onlyDevice
import app.posato.control.backend.Backend
import app.posato.control.core.ConfigurationKey
import app.posato.control.core.ControlException
import app.posato.control.core.ErrorCode
import app.posato.control.core.Target
import app.posato.control.model.Query
import app.posato.control.vm.DESTROY_FIXTURE_OPTION
import app.posato.control.vm.ICLOUD_FLOW_TIMEOUT_SECONDS
import app.posato.control.vm.loadProtectedFixtures
import app.posato.control.vm.protectedFixtureRefusal
import app.posato.control.vm.protectedFixturesFile
import com.github.ajalt.clikt.parameters.arguments.argument
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.flag
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.types.choice
import com.github.ajalt.clikt.parameters.types.long
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit

/**
 * Links this device to the iCloud workspace or removes it, and waits for the outcome. A link that waits for the
 * workspace key presses Check again; a removal that did not finish is pressed again, as a person would. A link returns
 * only once the first sync after it has settled, since the row offers Remove workspace, disabled, while that sync
 * still runs. Which buttons are offered is read from the row's buttons, never from its sentence, since "Sync with
 * iCloud is running." also names the action.
 */
class FlowICloudCommand :
    ControlCommand(
        "icloud",
        "Link this Mac (in a Tart guest) or the test iPhone to the iCloud workspace, or remove the workspace, and wait for the outcome.",
    ) {
    private val action by argument(help = "link | remove").choice(LINK, REMOVE)
    private val timeoutSeconds by option("--timeout-seconds", help = "How long to wait for the outcome.").long().default(ICLOUD_FLOW_TIMEOUT_SECONDS)
    private val destroyFixture by option(
        DESTROY_FIXTURE_OPTION,
        help = "Remove the workspace even when the host lists its Apple Account as a protected fixture; the host checks the list before relaying.",
    ).flag()

    override fun execute(session: Session): JsonElement {
        // A Mac in a Tart guest, or the test iPhone, where `launch -t device --system-log` keeps CloudKit's lines.
        if (session.target() != Target.DEVICE) requireDesktopInVirtualMachine(session)
        val phone = if (session.target() == Target.DEVICE) requireNamedPhone(session) else null
        if (phone != null && action == REMOVE) requireRemovablePhoneWorkspace(session, destroyFixture)
        // By identifier: the backend lists the phones again, and the given name may match another phone by then.
        val backend = if (phone != null) DeviceBackend.create(session.context, phone.udid) else session.backend()
        val deadline = System.currentTimeMillis() + timeoutSeconds * MILLIS_PER_SECOND
        val started = LocalDateTime.now()
        try {
            val presses = if (action == LINK) link(backend, deadline) else remove(backend, deadline)
            return outcome(presses, ICloudRow.state(read(backend)))
        } finally {
            keepApplicationLog(session, backend)
            if (backend.target == Target.DESKTOP) keepSystemLog(session, started)
        }
    }

    /** The row's labels; the iPhone, which lists only what is on screen, scrolls to its buttons first. */
    private fun read(backend: Backend): ICloudRow.Labels =
        if (backend.target == Target.DEVICE) PhoneICloudRow(backend).read() else ICloudRow.read(backend)

    /**
     * Appends the guest's unified log since [started] for Posato, its synchronization companion, and `cloudd` to the
     * run: the application writes little to its own log, and CloudKit's errors are only there. The host runs a long
     * flow in slices under one run id, so each slice appends its own window.
     */
    private fun keepSystemLog(
        session: Session,
        started: LocalDateTime,
    ) {
        val file = session.context.artifactPath(SYSTEM_LOG)
        try {
            val command = listOf("/usr/bin/log", "show", "--style", "compact", "--start", started.format(LOG_TIME), "--predicate", LOG_PREDICATE)
            val reader = session.context.subprocess.startDetached(command, file)
            if (!reader.waitFor(LOG_SHOW_MINUTES, TimeUnit.MINUTES)) reader.destroyForcibly()
            session.context.recordArtifact(file)
        } catch (exception: ControlException) {
            session.context.log("Keeping the system log of the flow failed: ${exception.message}")
        }
    }

    /**
     * Copies the log of the instance this flow drove into the flow's own run, also after a timeout: the instance was
     * often launched by an earlier run, and a two-press Mac removal on 2026-12-06 left no log with its evidence. The
     * relay then brings it to the host under `guest/`.
     */
    private fun keepApplicationLog(
        session: Session,
        backend: Backend,
    ) {
        // It runs in `finally`, so nothing it meets may replace the flow's own outcome.
        try {
            val tracked = backend.logs(1, null).logPath?.let { path -> session.layout.root.resolve(path) } ?: return
            val kept = session.context.artifactPath(APPLICATION_LOG)
            if (!Files.isRegularFile(tracked) || tracked == kept) return
            Files.copy(tracked, kept, StandardCopyOption.REPLACE_EXISTING)
            session.context.recordArtifact(kept)
        } catch (exception: IOException) {
            session.context.log("Keeping the application log of the flow failed: ${exception.message}")
        } catch (exception: ControlException) {
            session.context.log("Keeping the application log of the flow failed: ${exception.message}")
        }
    }

    private fun outcome(
        presses: Int,
        row: String?,
    ) = buildJsonObject {
        put("action", action)
        put("presses", presses)
        if (destroyFixture) put("destroyFixture", true)
        row?.let { put("row", it) }
    }

    private fun link(
        backend: Backend,
        deadline: Long,
    ): Int {
        expand(backend)
        // A folder workspace offers the same Sync now and Remove workspace, which would read as a linked iCloud one.
        SyncRow.require(backend, SyncRow.Mode.ICLOUD)
        var presses = 0
        var labels = read(backend)
        while (System.currentTimeMillis() < deadline) {
            if (ICloudRow.linked(labels)) {
                if (ICloudRow.settled(labels)) return presses
            } else {
                // A join already pending, also from a run that timed out, offers Check again instead of Sync with iCloud.
                val next = listOf(CHECK_AGAIN, SYNC_WITH_ICLOUD).firstOrNull { it in labels.texts }
                if (next != null) {
                    FlowSteps.run(backend, listOf(FlowSteps.reveal(button(next)), FlowSteps.tap(button(next))))
                    presses++
                }
            }
            Thread.sleep(POLL_MILLIS)
            labels = read(backend)
        }
        val what = if (ICloudRow.linked(labels)) "first sync after the link" else "link"
        throw timedOut(what, presses, labels)
    }

    private fun remove(
        backend: Backend,
        deadline: Long,
    ): Int {
        expand(backend)
        SyncRow.require(backend, SyncRow.Mode.ICLOUD)
        var presses = 0
        var labels = read(backend)
        while (System.currentTimeMillis() < deadline) {
            if (SYNC_WITH_ICLOUD in labels.texts) return presses
            if (ICloudRow.settled(labels)) {
                confirmRemoval(backend)
                presses++
            }
            Thread.sleep(POLL_MILLIS)
            labels = read(backend)
        }
        throw timedOut("removal", presses, labels)
    }

    /**
     * Opens the confirmation and presses its Remove workspace, which is the match that is not the row's own button. On
     * the iPhone the confirmation is a native alert whose button has no identifier and hides the row, so it is pressed
     * by its title.
     */
    private fun confirmRemoval(backend: Backend) {
        if (backend.target == Target.DEVICE) {
            val open = listOf(FlowSteps.reveal(button(REMOVE_WORKSPACE)), FlowSteps.tap(button(REMOVE_WORKSPACE)), FlowSteps.sleep(DIALOG_SECONDS))
            return FlowSteps.run(backend, open + FlowSteps.button(REMOVE_WORKSPACE))
        }
        val row = backend.snapshot(button(REMOVE_WORKSPACE), null).path
        FlowSteps.run(
            backend,
            listOf(FlowSteps.reveal(button(REMOVE_WORKSPACE)), FlowSteps.tap(button(REMOVE_WORKSPACE)), FlowSteps.sleep(DIALOG_SECONDS)),
        )
        val matches = mutableListOf<String>()
        backend.snapshot(null, null).walk { node ->
            if (node.label == REMOVE_WORKSPACE &&
                node.role == FlowSteps.ROLE_BUTTON
            ) {
                node.path?.let(matches::add)
            }
        }
        val confirm = matches.firstOrNull { it != row }
        val query = if (confirm != null) Query(path = confirm) else button(REMOVE_WORKSPACE)
        FlowSteps.run(backend, listOf(FlowSteps.tap(query)))
    }

    /** Session's iCloud row starts collapsed, also after every relaunch; its actions appear once it is opened. */
    private fun expand(backend: Backend) {
        if (backend.target == Target.DEVICE) return PhoneICloudRow(backend).expand()
        FlowSteps.run(
            backend,
            listOf(
                FlowControls.buttonId("action_back_to_pause_sets", optional = true, timeoutSeconds = 2.0),
                FlowControls.buttonId("session_title"),
            ),
        )
        val labels = FlowSteps.labels(backend)
        if (labels.none { label -> label in ACTIONS }) {
            val row = FlowControls.byId(FolderSection.SYNC_ROW_ID)
            FlowSteps.run(backend, listOf(FlowSteps.reveal(row), FlowSteps.tap(row), FlowSteps.sleep(DIALOG_SECONDS)))
        }
    }

    private fun button(text: String): Query = when (text) {
        CHECK_AGAIN -> FlowControls.byId("action_check_again")
        SYNC_WITH_ICLOUD -> FlowControls.byId("action_sync_with_icloud")
        REMOVE_WORKSPACE -> FlowControls.byId("sync_remove_workspace")
        else -> Query(text = text, role = FlowSteps.ROLE_BUTTON)
    }

    /**
     * The presses and the row's last state go with the timeout, since the host waits in slices and the next slice may
     * find the outcome, and a removal that keeps failing reads differently from one that is still syncing.
     */
    private fun timedOut(
        what: String,
        presses: Int,
        labels: ICloudRow.Labels,
    ): ControlException {
        val row = ICloudRow.state(labels)
        return ControlException(
            ErrorCode.WAIT_TIMEOUT,
            "The iCloud $what did not finish within $timeoutSeconds s after $presses presses; the row reads ${row ?: "unknown"}.",
            "On a Tart guest, check `vm icloud --line <line>`; a paused iCloud Keychain never delivers the workspace key. " +
                "A workspace with a long history can take more than 10 minutes to sync or remove; rerun with a longer --timeout-seconds.",
            result = outcome(presses, row),
        )
    }

    private companion object {
        const val LINK = "link"
        const val REMOVE = "remove"
        const val SYNC_WITH_ICLOUD = ICloudRow.SYNC_WITH_ICLOUD
        const val CHECK_AGAIN = "Check again"
        const val REMOVE_WORKSPACE = ICloudRow.REMOVE_WORKSPACE
        const val POLL_MILLIS = 15_000L
        const val DIALOG_SECONDS = 2.0
        const val MILLIS_PER_SECOND = 1_000L
        const val APPLICATION_LOG = "desktop-app.log"
        const val SYSTEM_LOG = "desktop-system.log"
        const val LOG_SHOW_MINUTES = 3L
        const val LOG_PREDICATE = "process == \"Posato\" OR process == \"PosatoMacOSSync\" OR process == \"cloudd\""
        val LOG_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
        val ACTIONS = setOf(SYNC_WITH_ICLOUD, ICloudRow.SYNC_NOW, CHECK_AGAIN, REMOVE_WORKSPACE)
    }
}

/**
 * The flow links or removes a workspace by itself, so it never falls back to the first connected phone, which may be
 * the maintainer's own: the test iPhone must be named by `--udid` or `posato.control.device`, and a name that several
 * paired phones share is refused. The flow then drives the phone found here by its identifier.
 */
private fun requireNamedPhone(session: Session): PhysicalDevice {
    val devicectl = Devicectl(session.context)
    val preference = DeviceSession(session.context, devicectl, session.options.udid).preference
        ?: throw ControlException(
            ErrorCode.PRECONDITION_NOT_MET,
            "flow icloud -t device needs the test iPhone named, and neither --udid nor posato.control.device is set.",
            "Rerun with --udid <test iPhone>, or set posato.control.device in local.properties.",
        )
    return onlyDevice(preference, devicectl.listDevices())
}

/**
 * The fixture guard of a Mac removal (retro of release 1.5) for the test iPhone, whose Apple Account the host cannot
 * read: the phone is signed in to the configured test account, as the guests are, and an unset account refuses while
 * fixtures are listed.
 */
private fun requireRemovablePhoneWorkspace(
    session: Session,
    destroyFixture: Boolean,
) {
    val account = session.context.configuration.value(ConfigurationKey.VM_ACCOUNT_KEYCHAIN_ACCOUNT)
    protectedFixtureRefusal(loadProtectedFixtures(protectedFixturesFile()), destroyFixture) { account?.let(::listOf) }?.let { throw it }
}
