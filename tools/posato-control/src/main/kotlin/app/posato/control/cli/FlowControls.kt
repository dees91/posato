package app.posato.control.cli

import app.posato.control.model.Query
import app.posato.control.model.Step

/** Presses Posato controls by catalog key. The key is the accessibility identifier, not the visible label. */
internal object FlowControls {
    fun buttonId(
        id: String,
        optional: Boolean = false,
        timeoutSeconds: Double? = null,
    ): Step = FlowSteps.tap(byId(id), optional, timeoutSeconds)

    fun byId(id: String): Query = Query(id = id, role = FlowSteps.ROLE_BUTTON)

    /**
     * The menu button of [website]'s row (DESIGN-007): the id and the exact label in one query. Every row's button
     * shares the id, and the set's own header button reads "More actions for <set>", so a label alone, or the id near
     * that label, picks another row when the set has the website's name.
     */
    fun websiteMenu(website: String): Query = Query(
        id = WEBSITE_MENU_ID,
        text = "More actions for $website",
        role = FlowSteps.ROLE_BUTTON,
    )

    const val WEBSITE_MENU_ID = "targets_website_menu"

    /**
     * A button of a Posato alert. iOS shows the alert as a native `UIAlertController`, whose actions carry no
     * identifier, so on Apple targets it is pressed by its English [title], like the iOS bar's back button.
     */
    fun alertButton(
        id: String,
        title: String,
        apple: Boolean,
    ): Step = if (apple) FlowSteps.button(title) else buttonId(id)

    /**
     * The in-page Back on Mac, Android, Linux, and Windows, and the iOS bar's back button. The iOS bar keeps its
     * spoken phrase, because that phrase and a machine identifier share one accessibility field.
     */
    fun pauseSetsBack(apple: Boolean): Query = if (apple) {
        Query(text = "Back to Pause sets", role = FlowSteps.ROLE_BUTTON)
    } else {
        byId("action_back_to_pause_sets")
    }

    /** Same split as [pauseSetsBack], for the Schedules screen. */
    fun schedulesBack(apple: Boolean): Query = if (apple) {
        Query(text = "Back to Schedules", role = FlowSteps.ROLE_BUTTON)
    } else {
        byId("action_back_to_schedules")
    }
}
