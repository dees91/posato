package app.posato.control.cli

import app.posato.control.android.AndroidDevice
import app.posato.control.backend.Backend
import app.posato.control.core.ControlException
import app.posato.control.core.ErrorCode
import app.posato.control.core.Target
import app.posato.control.model.Query
import app.posato.control.model.SnapshotNode
import com.github.ajalt.clikt.parameters.arguments.argument
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.flag
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.types.choice
import com.github.ajalt.clikt.parameters.types.long
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Drives the folder workspace of ADR 0010 on Session's sync row: `link` chooses the folder and links (creating a
 * workspace in an empty folder, or ending in "waiting for a code" when the folder already holds one), `offer` shows a
 * pairing code and returns it with its dialog left open, `done` closes that dialog and withdraws the offer, `join`
 * enters a code (the app joins by itself once its offer reaches the folder), and `remove` removes the workspace. Each
 * waits for the row to show the outcome.
 */
class FlowFolderCommand : ControlCommand("folder", "Link a folder workspace, show or enter a pairing code, or remove the workspace.") {
    private val action by argument(help = "link | offer | done | join | remove").choice(LINK, OFFER, DONE_ACTION, JOIN, REMOVE)
    private val path by option("--path", help = "The folder to type, or on Android to pick, and link (link); omit it to keep a chosen folder.")
    private val code by option("--code", help = "The pairing code from another device (join).")
    private val clear by option(
        "--clear",
        help = "Start fresh (link): remove a linked workspace, empty the folder's Posato folder, then link, which creates a workspace. " +
            "On the iPhone only PosatoDriverHost.",
    ).flag()
    private val timeoutSeconds by option("--timeout-seconds", help = "How long to wait for the outcome.").long().default(DEFAULT_TIMEOUT_SECONDS)

    override fun execute(session: Session): JsonElement {
        val backend = session.backend()
        if (action == DONE_ACTION) {
            FlowSteps.run(backend, listOf(FlowControls.buttonId("sync_folder_code_done", optional = true, timeoutSeconds = 2.0)))
            return buildJsonObject { put("action", action) }
        }
        // The folder is checked before anything changes, so a refused --clear leaves a linked workspace in place.
        val cleared = if (action == LINK && clear) {
            requireOption(path, "--path").also { FolderClearing.requireSupported(session.target(), it) }
        } else {
            null
        }
        FolderSection(backend).expand()
        if (cleared != null) {
            // A fresh link: a linked workspace is removed in the app first, so the app never syncs into a deleted one. The
            // removal waits until the section reads as unlinked, so a section still loading never passes for that.
            remove(backend, System.currentTimeMillis() + timeoutSeconds * MILLIS_PER_SECOND)
            FolderClearing.clear(session, cleared)
            FolderSection(backend).expand()
        }
        // Opening the section on a phone can take minutes, so the wait for the outcome starts once it is open.
        val deadline = System.currentTimeMillis() + timeoutSeconds * MILLIS_PER_SECOND
        return when (action) {
            LINK -> when (session.target()) {
                Target.ANDROID -> linkWithPicker(session, backend, path, deadline)
                Target.DEVICE, Target.SIMULATOR -> linkWithFiles(backend, path, deadline)
                else -> link(backend, path, deadline)
            }

            OFFER -> offer(backend)

            JOIN -> join(backend, requireOption(code, "--code"), deadline)

            else -> remove(backend, deadline)
        }
    }

    private fun link(
        backend: Backend,
        folder: String?,
        deadline: Long,
    ): JsonElement {
        // With --path an unlinked device types its folder again, as a person would, so no earlier choice carries over.
        // Without it (iPhone, where the folder comes from the Files picker) the folder already chosen is kept.
        if (folder != null && FolderSection(backend).shows(CHANGE)) {
            FlowSteps.run(backend, listOf(FlowSteps.reveal(control(CHANGE)), FlowSteps.tap(control(CHANGE))))
        }
        if (folder != null && FolderSection(backend).shows(USE_FOLDER)) {
            FlowSteps.run(
                backend,
                // The keyboard that typing raises can cover the button, so it is revealed again before the tap.
                listOf(
                    FlowSteps.reveal(control(USE_FOLDER)),
                    FlowSteps.typeInto(folder, submit = false),
                    FlowSteps.reveal(control(USE_FOLDER)),
                    FlowSteps.tap(control(USE_FOLDER)),
                ),
            )
        }
        return awaitLink(backend, deadline)
    }

    /**
     * Android has no typed path: `--path` is picked in the system folder picker after **Choose folder…** (pressing
     * the chip's **Change** first), or after **Choose the folder again** when a linked workspace's folder needs a
     * new grant, such as one Posato 1.6.0 stored as a path.
     */
    private fun linkWithPicker(
        session: Session,
        backend: Backend,
        folder: String?,
        deadline: Long,
    ): JsonElement {
        if (folder != null) {
            val picker = AndroidDocumentsUi(AndroidDevice(session.context, session.options.udid))
            val section = FolderSection(backend)
            val opener = if (section.shows(CHOOSE_AGAIN)) CHOOSE_AGAIN else BROWSE
            if (opener == BROWSE && section.shows(CHANGE)) {
                FlowSteps.run(backend, listOf(FlowSteps.reveal(control(CHANGE)), FlowSteps.tap(control(CHANGE))))
            }
            FlowSteps.run(backend, listOf(FlowSteps.reveal(control(opener)), FlowSteps.tap(control(opener))))
            picker.pickFolder(backend, folder)
        }
        // The picker's own steps do not count against the wait for the app's outcome.
        return awaitLink(backend, maxOf(deadline, System.currentTimeMillis() + timeoutSeconds * MILLIS_PER_SECOND))
    }

    /**
     * The iPhone chooses its folder in the Files picker after **Choose folder…** (pressing **Change** first).
     * `--path` names a folder of On My iPhone, such as the driver host's own `PosatoDriverHost`; the picker is
     * brought there from wherever it opens, and **Open** chooses it.
     */
    private fun linkWithFiles(
        backend: Backend,
        folder: String?,
        deadline: Long,
    ): JsonElement {
        if (folder != null) {
            val section = FolderSection(backend)
            if (section.shows(CHANGE)) FlowSteps.run(backend, listOf(FlowSteps.reveal(control(CHANGE)), FlowSteps.tap(control(CHANGE))))
            FlowSteps.run(
                backend,
                listOf(
                    FlowSteps.reveal(FlowControls.byId(BROWSE_ID)),
                    FlowControls.buttonId(BROWSE_ID),
                    FlowSteps.waitFor(Query(text = OPEN, role = FlowSteps.ROLE_BUTTON)),
                ),
            )
            FilesPicker.open(backend, folder)
            FlowSteps.run(backend, listOf(FlowSteps.tap(Query(text = OPEN, role = FlowSteps.ROLE_BUTTON))))
        }
        // As on Android, the picker's own steps do not count against the wait for the app's outcome.
        return awaitLink(backend, maxOf(deadline, System.currentTimeMillis() + timeoutSeconds * MILLIS_PER_SECOND))
    }

    private fun awaitLink(
        backend: Backend,
        deadline: Long,
    ): JsonElement {
        // The section reads what the folder holds: an empty one offers Create workspace, one with a workspace the code.
        var created = false
        val outcome = waitFor(backend, deadline, "link", listOf(ADD_DEVICE, CREATE, JOIN_LABEL)) { labels ->
            when {
                ADD_DEVICE in labels -> "linked"

                labels.any { it.startsWith(REMOVED_COPY) } -> "removedCopy"

                CREATE in labels && !created -> null.also {
                    FlowSteps.run(backend, listOf(FlowSteps.reveal(control(CREATE)), FlowSteps.tap(control(CREATE))))
                    created = true
                }

                // The code field also shows before a folder is chosen, so it counts only once the folder is chosen and read.
                JOIN_LABEL in labels && CHANGE in labels && READING !in labels -> "waitingForCode"

                else -> null
            }
        }
        return buildJsonObject {
            put("action", action)
            put("outcome", outcome)
        }
    }

    private fun offer(backend: Backend): JsonElement {
        FlowSteps.run(backend, listOf(FlowSteps.reveal(control(ADD_DEVICE)), FlowSteps.tap(control(ADD_DEVICE)), FlowSteps.sleep(DIALOG_SECONDS)))
        val shown = FlowSteps.nodes(backend).flatMap { listOfNotNull(it.label, it.value) }.firstNotNullOfOrNull { CODE_PATTERN.find(it)?.value }
            ?: throw ControlException(ErrorCode.ELEMENT_NOT_FOUND, "No pairing code was shown after Add a device.")
        // The offer stays in the folder while its dialog is open; `flow folder done` (or Done) withdraws it.
        return buildJsonObject {
            put("action", action)
            put("code", shown.replace(" ", ""))
        }
    }

    private fun join(
        backend: Backend,
        pairingCode: String,
        deadline: Long,
    ): JsonElement {
        FlowSteps.run(
            backend,
            listOf(
                FlowSteps.reveal(control(JOIN_LABEL)),
                FlowSteps.typeInto(pairingCode, submit = false),
                FlowSteps.reveal(control(JOIN_LABEL)),
                FlowSteps.tap(control(JOIN_LABEL)),
            ),
        )
        // The app keeps checking while the offer has not reached this device's folder, so the flow only waits. A
        // refusal is the outcome, so a run can prove that a wrong code joins nothing.
        val outcome = waitFor(backend, deadline, "join", listOf(ADD_DEVICE, JOIN_LABEL)) { labels ->
            val refusal = REFUSALS.entries.firstOrNull { (message, _) -> labels.any { it.startsWith(message) } }?.value
            when {
                ADD_DEVICE in labels -> "linked"
                refusal != null -> refusal
                else -> null
            }
        }
        return buildJsonObject {
            put("action", action)
            put("outcome", outcome)
        }
    }

    internal fun remove(
        backend: Backend,
        deadline: Long,
    ): JsonElement {
        val section = FolderSection(backend)
        var presses = 0
        waitFor(backend, deadline, "removal", listOf(REMOVE_WORKSPACE, CREATE, CHANGE, USE_FOLDER, BROWSE)) { labels ->
            when {
                UNLINKED.any { it in labels } -> "removed"

                REMOVE_WORKSPACE in labels -> null.also {
                    // An iCloud workspace shares the button, which can appear in any round, so the mode is read right
                    // before the first press. Reading it can scroll a phone to the row, so the button is revealed again.
                    if (presses == 0) {
                        section.requireFolderWorkspace()
                        section.shows(REMOVE_WORKSPACE)
                    }
                    confirmRemoval(backend)
                    presses++
                }

                else -> null
            }
        }
        return buildJsonObject {
            put("action", action)
            put("presses", presses)
        }
    }

    /**
     * Presses the row's Remove workspace, then the confirmation's, which is the match that is not the row's own button.
     * The iPhone gives no paths, but its alert hides the row, so there the confirmation is the button with that text.
     * A round that finds the alert still open presses only the confirmation.
     */
    private fun confirmRemoval(backend: Backend) {
        val confirmation = Query(text = REMOVE_WORKSPACE, role = FlowSteps.ROLE_BUTTON)
        val shown = FlowSteps.nodes(backend)
        val alertOpen = shown.none { it.id == REMOVE_WORKSPACE_ID } && shown.any { it.label == REMOVE_WORKSPACE && it.role == FlowSteps.ROLE_BUTTON }
        if (backend.target in APPLE_PHONE && alertOpen) {
            FlowSteps.run(backend, listOf(FlowSteps.tap(confirmation)))
            return
        }
        val row = backend.snapshot(control(REMOVE_WORKSPACE), null).path
        FlowSteps.run(
            backend,
            listOf(FlowSteps.reveal(control(REMOVE_WORKSPACE)), FlowSteps.tap(control(REMOVE_WORKSPACE)), FlowSteps.sleep(DIALOG_SECONDS)),
        )
        val confirm = FlowSteps.nodes(backend)
            .filter { it.label == REMOVE_WORKSPACE && it.role == FlowSteps.ROLE_BUTTON }
            .mapNotNull { it.path }
            .firstOrNull { it != row }
        val fallback = if (backend.target in APPLE_PHONE) confirmation else control(REMOVE_WORKSPACE)
        FlowSteps.run(backend, listOf(FlowSteps.tap(if (confirm != null) Query(path = confirm) else fallback)))
    }

    private fun waitFor(
        backend: Backend,
        deadline: Long,
        what: String,
        reveal: List<String>,
        outcome: (List<String>) -> String?,
    ): String {
        // Each round reads first and checks the deadline after, so a slow read (scrolling on a phone) still counts.
        var labels: List<String>
        do {
            labels = FolderSection(backend).outcomeLabels(reveal)
            outcome(labels)?.let { return it }
            Thread.sleep(POLL_MILLIS)
        } while (System.currentTimeMillis() < deadline)
        val row = labels.firstOrNull { it.startsWith(FOLDER_ROW) || it.startsWith(ICLOUD_ROW) }
        throw ControlException(ErrorCode.WAIT_TIMEOUT, "The folder $what did not finish within $timeoutSeconds s; the row reads ${row ?: "unknown"}.")
    }

    private fun requireOption(
        value: String?,
        name: String,
    ): String {
        return value ?: throw ControlException(ErrorCode.USAGE, "`flow folder $action` needs $name.")
    }

    internal companion object {
        const val LINK = "link"
        const val OFFER = "offer"
        const val JOIN = "join"
        const val REMOVE = "remove"
        const val DONE_ACTION = "done"
        const val USE_FOLDER = "Use this folder"
        const val CREATE = "Create workspace"
        const val READING = "Reading the folder…"
        const val REMOVED_COPY = "This folder holds a copy of a workspace you removed"
        const val CHANGE = "Change"
        const val BROWSE = "Choose folder…"
        const val BROWSE_ID = "sync_folder_browse"
        const val OPEN = "Open"
        const val CHOOSE_AGAIN = "Choose the folder again"
        const val ADD_DEVICE = "Add a device"
        const val JOIN_LABEL = "Join"
        const val DONE = "Done"
        val REFUSALS = mapOf(
            "No offer for this code" to "notFound",
            "This code is not valid" to "invalid",
            "This code has expired" to "expired",
            "This code cannot open the offer" to "refused",
            "This code belongs to a workspace in another folder" to "wrongWorkspace",
            "The folder is not available" to "unavailable",
        )
        val UNLINKED = setOf(CREATE, CHANGE, USE_FOLDER, BROWSE)
        const val REMOVE_WORKSPACE = "Remove workspace"
        private const val REMOVE_WORKSPACE_ID = "sync_remove_workspace"
        private val APPLE_PHONE = setOf(Target.DEVICE, Target.SIMULATOR)
        const val FOLDER_ROW = "Folder sync,"
        const val ICLOUD_ROW = "iCloud,"
        const val POLL_MILLIS = 3_000L
        const val DIALOG_SECONDS = 1.5
        const val MILLIS_PER_SECOND = 1_000L
        const val DEFAULT_TIMEOUT_SECONDS = 180L
        val CODE_PATTERN = Regex("(?:[A-Z2-7]{3} ){8}[A-Z2-7]{3}")
        val ACTIONS = UNLINKED + setOf(CHOOSE_AGAIN, ADD_DEVICE, JOIN_LABEL, REMOVE_WORKSPACE, "Sync with iCloud", "Sync now")

        /** Visible English labels the section still reads, and the catalog keys of the buttons behind them. */
        private val CONTROL_IDS = mapOf(
            USE_FOLDER to "sync_folder_use",
            CREATE to "sync_folder_create",
            CHANGE to "sync_folder_change_short",
            BROWSE to "sync_folder_browse",
            CHOOSE_AGAIN to "sync_folder_choose_again",
            ADD_DEVICE to "sync_folder_add_device",
            JOIN_LABEL to "sync_folder_join",
            DONE to "sync_folder_code_done",
            REMOVE_WORKSPACE to REMOVE_WORKSPACE_ID,
            "Sync with iCloud" to "action_sync_with_icloud",
            "Sync now" to "action_sync_now",
        )

        internal fun control(text: String): Query {
            val id = CONTROL_IDS[text]
            return if (id == null) Query(text = text, role = FlowSteps.ROLE_BUTTON) else FlowControls.byId(id)
        }
    }
}

/** The system Files picker on iOS, read from the application's tree, where its remote view appears. */
internal object FilesPicker {
    /**
     * Brings the Files picker to [folder] of On My iPhone. The picker opens wherever it was last, so it climbs back
     * to On My iPhone, or from the locations list into it, and then opens the folder by its name.
     */
    fun open(
        backend: Backend,
        folder: String,
    ) {
        repeat(MAX_MOVES) {
            val nodes = FlowSteps.nodes(backend)
            val move = when {
                shows(nodes, folder) -> {
                    return
                }

                shows(nodes, ON_MY_IPHONE) -> {
                    Query(text = folder)
                }

                nodes.none { it.id == BACK } && nodes.any { it.label == ON_MY_IPHONE } -> {
                    Query(text = ON_MY_IPHONE)
                }

                else -> {
                    Query(id = BACK)
                }
            }
            FlowSteps.run(backend, listOf(FlowSteps.tap(move), FlowSteps.sleep(FlowFolderCommand.DIALOG_SECONDS)))
        }
        if (!shows(FlowSteps.nodes(backend), folder)) {
            throw ControlException(ErrorCode.ELEMENT_NOT_FOUND, "The Files picker did not open the folder $folder of On My iPhone.")
        }
    }

    /** The picker's back button, which leads from a folder to its parent location. */
    const val BACK = "BackButton"
    const val ON_MY_IPHONE = "On My iPhone"

    /** Moves enough to reach a folder of On My iPhone from anywhere the picker can open: up two levels, in, and in. */
    const val MAX_MOVES = 5
    private const val ROOT_PREFIX = "DOC.browsingRoot "

    /** Whether the picker shows [folder]'s contents: its browsing root names the folder as its title. */
    fun shows(
        nodes: List<SnapshotNode>,
        folder: String,
    ): Boolean = nodes.any { node -> node.id?.startsWith(ROOT_PREFIX) == true && node.id.endsWith("Title: $folder") }
}
