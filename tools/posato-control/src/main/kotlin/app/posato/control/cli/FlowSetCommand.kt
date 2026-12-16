package app.posato.control.cli

import app.posato.control.backend.Backend
import app.posato.control.core.ControlException
import app.posato.control.core.ErrorCode
import app.posato.control.model.Query
import app.posato.control.model.States
import app.posato.control.model.Step
import app.posato.control.scenario.QueryMatcher
import com.github.ajalt.clikt.parameters.options.flag
import com.github.ajalt.clikt.parameters.options.multiple
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.options.required
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/**
 * Creates a pause set, or renames one with --rename-from, and with --make-default makes it the default, all from
 * Pause sets and its set menus. Renaming the unnamed first set uses its shown name, "My set". --window sets or
 * clears a website's window rule (TARGETS-013) through the website row's Open briefly… dialog, and --budget its daily
 * limit (TARGETS-015) through the row's Daily limit… dialog. --website adds websites to the new set, or to the renamed
 * one; for a set that already exists it adds only those the set does not list yet, so a guide's setup (QUALITY-029)
 * can repeat the set with more options.
 */
class FlowSetCommand : ControlCommand("set", "Create, rename, or make default a pause set, and set its window rules and daily limits.") {
    private val name by option("--name", help = "Set name; the new name with --rename-from.").required()
    private val websites by option("--website", help = "A website to add to a new or renamed set; repeat for more.").multiple()
    private val renameFrom by option("--rename-from", help = "Rename the set shown with this name, such as \"My set\", to --name.")
    private val makeDefault by option("--make-default", help = "Make the set named --name the default.").flag()
    private val windows by option(
        "--window",
        help = "A website's window rule in the set, <website>=<period>/<length> (30, 60, or 120 and 5, 10, or 15) or <website>=off; repeat for more.",
    ).multiple()
    private val budgets by option(
        "--budget",
        help = "A website's daily limit in the set, <website>=<minutes> (15, 30, 45, 60, or 120) or <website>=off; repeat for more.",
    ).multiple()

    override fun execute(session: Session): JsonElement {
        val backend = session.backend()
        // The iOS bar keeps the spoken "Back to Pause sets". Other hosts press the in-page Back by its catalog key.
        val apple = session.target().isApple
        val rules = windows.map(WindowRule::parse)
        val limits = budgets.map(BudgetRule::parse)
        val back = FlowControls.pauseSetsBack(apple)
        openList(backend, back)
        val labels = FlowSteps.labels(backend)
        val from = renameFrom
        if (from != null) {
            rename(backend, from, labels, apple)
            addToWebsites(backend, back, websites)
        } else {
            createOrComplete(backend, back, labels, apple, rules.isNotEmpty() || limits.isNotEmpty())
        }
        if (makeDefault && !isDefault(FlowSteps.labels(backend), name)) {
            val opened = if (apple) openSet(backend, back) else emptyList()
            FlowSteps.run(backend, makeDefaultSteps(opened, back, apple, name))
            awaitList { shown -> isDefault(shown, name) }(backend, "Pause sets shows no default set named $name.")
        }
        if (rules.isNotEmpty() || limits.isNotEmpty()) {
            setRules(backend, back, rules, limits, apple)
        }
        return buildJsonObject {
            put("name", name)
            renameFrom?.let { put("renamedFrom", it) }
            put("isDefault", isDefault(FlowSteps.labels(backend), name))
            putJsonArray("websites") { websites.forEach(::add) }
            putJsonArray("windows") { rules.forEach { add(it.toString()) } }
            putJsonArray("budgets") { limits.forEach { add(it.toString()) } }
        }
    }

    private fun openList(
        backend: Backend,
        back: Query,
    ) {
        FlowSteps.run(
            backend,
            listOf(
                FlowControls.buttonId("nav_pause_sets"),
                FlowSteps.tap(back, optional = true, timeoutSeconds = SHORT_SECONDS),
                FlowSteps.waitFor(FlowControls.byId("action_new_set")),
            ),
        )
    }

    private fun rename(
        backend: Backend,
        from: String,
        labels: List<String>,
        apple: Boolean,
    ) {
        // A rerun after a rename that went through finds the new name and has nothing left to do.
        if (!hasSetNamed(labels, from) && hasSetNamed(labels, name)) return
        if (!hasSetNamed(labels, from)) {
            throw ControlException(ErrorCode.ELEMENT_NOT_FOUND, "Pause sets shows no set named $from.", "Check --rename-from.")
        }
        if (from != name && hasSetNamed(labels, name)) {
            throw ControlException(ErrorCode.ALREADY_EXISTS, "Pause sets already lists a set named $name.", "Choose another --name.")
        }
        FlowSteps.run(
            backend,
            listOf(
                FlowSteps.button(menuFor(from)),
                FlowSteps.button("Rename"),
                FlowSteps.typeInto(name, submit = false),
                FlowControls.alertButton("action_save_short", "Save", apple),
            ),
        )
        awaitList { current -> hasSetNamed(current, name) }(backend, "Pause sets shows no set named $name after the rename.")
    }

    private fun create(
        backend: Backend,
        back: Query,
        labels: List<String>,
        apple: Boolean,
    ) {
        // Posato accepts a second set with the same name, so a rerun would leave two rows the later steps cannot tell apart.
        if (hasSetNamed(labels, name)) {
            throw ControlException(
                ErrorCode.ALREADY_EXISTS,
                "Pause sets already lists a set named $name.",
                "Choose another --name, or remove the existing set first.",
            )
        }
        val steps = mutableListOf<Step>(
            FlowControls.buttonId("action_new_set"),
            FlowSteps.typeInto(name, submit = false),
            FlowControls.alertButton("action_save_short", "Save", apple),
            FlowSteps.waitFor(back),
        )
        steps += websiteSteps()
        steps += listOf(FlowSteps.tap(back), FlowSteps.screenshot("set-created"))
        FlowSteps.run(backend, steps)
        // The list redraws after Back; a screen read while it does shows the list before the save.
        awaitList { current -> hasSetNamed(current, name) }(backend, "Pause sets shows no set named $name.")
    }

    /**
     * Creates the set, or for one that exists adds the websites it lacks. An existing set that is only made default or
     * given rules or limits gets nothing created.
     */
    private fun createOrComplete(
        backend: Backend,
        back: Query,
        labels: List<String>,
        apple: Boolean,
        hasRules: Boolean,
    ) {
        when {
            hasSetNamed(labels, name) && websites.isEmpty() && (makeDefault || hasRules) -> Unit
            hasSetNamed(labels, name) && websites.isNotEmpty() -> addMissing(backend, back)
            else -> create(backend, back, labels, apple)
        }
    }

    /**
     * Opens the existing set and adds the --website values it does not show yet. A website counts as listed when its
     * row's menu button is there, found with [FlowControls.websiteMenu].
     */
    private fun addMissing(
        backend: Backend,
        back: Query,
    ) {
        FlowSteps.run(backend, openSet(backend, back) + FlowSteps.sleep(SETTLE_SECONDS))
        val shown = backend.snapshot(null, null)
        val missing = websites.filter { website -> QueryMatcher.find(shown, FlowControls.websiteMenu(website)) == null }
        FlowSteps.run(backend, listOf(FlowSteps.tap(back)))
        awaitList { current -> hasSetNamed(current, name) }(backend, "Pause sets shows no set named $name.")
        addToWebsites(backend, back, missing)
    }

    /** Opens the set, adds [added], and returns to the list. */
    private fun addToWebsites(
        backend: Backend,
        back: Query,
        added: List<String>,
    ) {
        if (added.isEmpty()) return
        val steps = openSet(backend, back)
        steps += websiteSteps(added)
        steps += listOf(FlowSteps.tap(back), FlowSteps.screenshot("set-websites"))
        FlowSteps.run(backend, steps)
        awaitList { current -> hasSetNamed(current, name) }(backend, "Pause sets shows no set named $name after its websites.")
    }

    /** Types [added] into the open set's entry field as one batch; nothing when it is empty. */
    private fun websiteSteps(added: List<String> = websites): List<Step> = if (added.isEmpty()) {
        emptyList()
    } else {
        listOf(
            FlowSteps.waitFor(Query(text = "Search", role = FlowSteps.ROLE_BUTTON)),
            FlowSteps.typeInto(added.joinToString(", "), submit = true),
            FlowControls.buttonId("sync_folder_code_done", optional = true, timeoutSeconds = SHORT_SECONDS),
        )
    }

    /**
     * Opens the set named --name on its Websites tab. A set opens on the tab it last showed, so a set left on Apps
     * would show no website rows. The row is tapped by its exact label, found with [setRowLabel], so "Deep Work" is
     * never opened for --name Work.
     */
    private fun openSet(
        backend: Backend,
        back: Query,
    ): MutableList<Step> {
        val row = setRowLabel(FlowSteps.labels(backend), name)
            ?: throw ControlException(ErrorCode.ELEMENT_NOT_FOUND, "Pause sets shows no set named $name.", "Check --name.")
        return mutableListOf(
            FlowSteps.tap(Query(text = row, role = FlowSteps.ROLE_BUTTON)),
            FlowSteps.waitFor(back),
            FlowSteps.tap(Query(id = "websites_title")),
        )
    }

    /**
     * Opens the set, then each website's Open briefly… dialog for --window and Daily limit… dialog for --budget,
     * chooses the rule, the limit, Don't open, or No limit, and returns to the list.
     */
    private fun setRules(
        backend: Backend,
        back: Query,
        rules: List<WindowRule>,
        limits: List<BudgetRule>,
        apple: Boolean,
    ) {
        FlowSteps.run(backend, openSet(backend, back))
        rules.forEach { rule ->
            val steps = openRowAction(rule.website, "targets_open_briefly", apple).toMutableList()
            // The dialog stays open, busy, until the rule is saved, so the next row is reached only once it closed.
            if (rule.period == null || rule.length == null) {
                steps += FlowControls.buttonId("targets_window_clear")
                steps += FlowSteps.waitFor(FlowControls.byId("targets_window_clear"), States.ABSENT)
                FlowSteps.run(backend, steps)
            } else {
                steps += FlowControls.buttonId("targets_window_period_${rule.period}")
                steps += FlowControls.buttonId("targets_window_length_${rule.length}")
                steps += FlowControls.buttonId("action_save_short")
                steps += FlowSteps.waitFor(FlowControls.byId("targets_window_period_${rule.period}"), States.ABSENT)
                FlowSteps.run(backend, steps)
                awaitRowCaption(backend, rule.website, rule.caption())
            }
        }
        limits.forEach { limit ->
            val steps = openRowAction(limit.website, "targets_daily_limit", apple).toMutableList()
            val minutes = limit.minutes
            if (minutes == null) {
                steps += FlowControls.buttonId("targets_budget_clear")
                steps += FlowSteps.waitFor(FlowControls.byId("targets_budget_clear"), States.ABSENT)
                FlowSteps.run(backend, steps)
            } else {
                steps += FlowControls.buttonId("targets_budget_$minutes")
                steps += FlowControls.buttonId("action_save_short")
                steps += FlowSteps.waitFor(FlowControls.byId("targets_budget_$minutes"), States.ABSENT)
                FlowSteps.run(backend, steps)
                awaitRowCaption(backend, limit.website, limit.caption())
            }
        }
        FlowSteps.run(backend, listOf(FlowSteps.screenshot("set-rules"), FlowSteps.tap(back)))
        awaitList { current -> hasSetNamed(current, name) }(backend, "Pause sets shows no set named $name after its rules.")
    }

    /**
     * Opens one of a website row's actions through the row's menu button, chosen with [FlowControls.websiteMenu]: the
     * shared id and the label for [website], matched exactly, so neither a subdomain's row nor the header of a set
     * named like the website is pressed instead.
     */
    private fun openRowAction(
        website: String,
        actionId: String,
        apple: Boolean,
    ): List<Step> {
        // The menu opens once the keyboard is down, and the dialog once the menu has closed; on Android an item or a
        // choice pressed at once was not there yet (observed 2026-12-15), so the steps wait for each.
        val open = listOf(
            FlowSteps.tap(FlowControls.websiteMenu(website)),
            FlowSteps.waitFor(FlowControls.byId(actionId)),
            FlowControls.buttonId(actionId),
            FlowSteps.waitFor(FlowControls.byId("action_save_short")),
        )
        if (!apple) return open
        // Right after --website the entry field keeps the keyboard open, and on the iPhone a first touch only closed it
        // (observed 2026-12-12), so Done closes it first.
        return listOf(FlowSteps.tap(Query(text = "Done", role = FlowSteps.ROLE_BUTTON), optional = true, timeoutSeconds = SHORT_SECONDS)) + open
    }

    /** One --budget value: a website and its daily limit in minutes, or off when [minutes] is null. */
    private class BudgetRule(
        val website: String,
        val minutes: Int?,
    ) {
        /** The row's caption for the limit, as English shows it. */
        fun caption(): String = if (minutes != null && minutes % MINUTES_PER_HOUR == 0) {
            "Up to ${minutes / MINUTES_PER_HOUR} h a day"
        } else {
            "Up to $minutes min a day"
        }

        override fun toString(): String = "$website=${minutes ?: "off"}"

        companion object {
            private val choices = setOf(15, 30, 45, 60, 120)
            private const val MINUTES_PER_HOUR = 60

            fun parse(value: String): BudgetRule {
                val website = value.substringBefore('=', "").trim()
                val limit = value.substringAfter('=', "").trim()
                if (website.isEmpty()) throw usage(value)
                if (limit == "off") return BudgetRule(website, null)
                val minutes = limit.toIntOrNull()?.takeIf { it in choices } ?: throw usage(value)
                return BudgetRule(website, minutes)
            }

            private fun usage(value: String): ControlException = ControlException(
                ErrorCode.USAGE,
                "--budget $value is not <website>=<minutes> or <website>=off.",
                "Daily limits are 15, 30, 45, 60, or 120 minutes.",
            )
        }
    }

    /** One --window value: a website and its rule, or off when [period] and [length] are null. */
    private class WindowRule(
        val website: String,
        val period: Int?,
        val length: Int?,
    ) {
        /** The row's caption for the rule, as English shows it. */
        fun caption(): String {
            val every = when (period) {
                30 -> "every 30 min"
                60 -> "every hour"
                else -> "every 2 hours"
            }
            return "Opens $every for $length min"
        }

        override fun toString(): String = if (period == null) "$website=off" else "$website=$period/$length"

        companion object {
            private val periods = setOf(30, 60, 120)
            private val lengths = setOf(5, 10, 15)

            fun parse(value: String): WindowRule {
                val website = value.substringBefore('=', "").trim()
                val rule = value.substringAfter('=', "").trim()
                if (website.isEmpty()) throw usage(value)
                if (rule == "off") return WindowRule(website, null, null)
                val period = rule.substringBefore('/').toIntOrNull()?.takeIf { it in periods }
                val length = rule.substringAfter('/', "").toIntOrNull()?.takeIf { it in lengths }
                return if (period != null && length != null) WindowRule(website, period, length) else throw usage(value)
            }

            private fun usage(value: String): ControlException = ControlException(
                ErrorCode.USAGE,
                "--window $value is not <website>=<period>/<length> or <website>=off.",
                "Periods are 30, 60, or 120 minutes; lengths are 5, 10, or 15.",
            )
        }
    }

    private companion object {
        const val SHORT_SECONDS = 3.0
        const val SETTLE_SECONDS = 1.0
        const val LIST_SECONDS = 10L
        const val MILLIS_PER_SECOND = 1_000L
        const val POLL_MILLIS = 500L

        const val SET_MENU_ID = "pause_set_menu"
        const val MAKE_DEFAULT = "Make default"

        fun menuFor(set: String): String = "More actions for $set"

        /**
         * Makes [set] the default from its menu. An iOS row has no menu button, only the swipe, so there the set is
         * [opened] and its page's own menu is used, as a person on an iPhone does, before going [back] to the list.
         */
        fun makeDefaultSteps(
            opened: List<Step>,
            back: Query,
            apple: Boolean,
            set: String,
        ): List<Step> = if (apple) {
            opened + listOf(
                FlowControls.buttonId(SET_MENU_ID),
                FlowSteps.button(MAKE_DEFAULT),
                FlowSteps.sleep(SETTLE_SECONDS),
                FlowSteps.tap(back),
            )
        } else {
            listOf(FlowSteps.tap(setMenu(set)), FlowSteps.button(MAKE_DEFAULT))
        }

        /** The menu button of [set]'s row, by its id and exact label, so "Deep Work" is never taken for Work. */
        fun setMenu(set: String): Query = Query(id = SET_MENU_ID, text = menuFor(set), role = FlowSteps.ROLE_BUTTON)

        /**
         * A row reads "<name>, [Default set, Default, ]<n> websites · …". Matching through the website count keeps
         * "Deep Work" and "Work, personal" from counting as a set named "Work".
         */
        fun hasSetNamed(
            labels: List<String>,
            set: String,
        ): Boolean = setRowLabel(labels, set) != null

        /** The first row label that names [set], matched as in [hasSetNamed]. */
        fun setRowLabel(
            labels: List<String>,
            set: String,
        ): String? {
            val row = Regex("^${Regex.escape(set)}, (Default set, )?(Default, )?\\d+ websites?\\b")
            return labels.firstOrNull { label -> row.containsMatchIn(label) }
        }

        /**
         * A website row reads "<website>, [Also pauses www.<website>, ]<rule caption>". The row must start with the
         * website itself, so "a.example.com, … Up to 30 min a day" does not count for example.com.
         */
        fun rowShowsCaption(
            labels: List<String>,
            website: String,
            caption: String,
        ): Boolean = labels.any { label -> label.startsWith("$website, ") && label.contains(caption) }

        /** Waits until [website]'s own row shows [caption], so a rule saved on another row does not pass for it. */
        fun awaitRowCaption(
            backend: Backend,
            website: String,
            caption: String,
        ) {
            awaitList { labels -> rowShowsCaption(labels, website, caption) }(backend, "The row of $website does not show \"$caption\".")
        }

        fun isDefault(
            labels: List<String>,
            set: String,
        ): Boolean {
            val row = Regex("^${Regex.escape(set)}, (Default set, |Default, )+\\d+ websites?\\b")
            return labels.any { label -> row.containsMatchIn(label) }
        }

        /** Polls the list until [shows] holds, since it redraws after a dialog or Back closes. */
        fun awaitList(shows: (List<String>) -> Boolean): (Backend, String) -> Unit = { backend, failure ->
            val deadline = System.currentTimeMillis() + LIST_SECONDS * MILLIS_PER_SECOND
            while (!shows(FlowSteps.labels(backend))) {
                if (System.currentTimeMillis() > deadline) throw ControlException(ErrorCode.ASSERTION_FAILED, failure)
                Thread.sleep(POLL_MILLIS)
            }
        }
    }
}
