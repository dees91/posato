package app.posato.control.core

/**
 * A file in the guest user's home that tells Posato it runs on a verification host. Only then does the desktop app
 * publish its control ids to accessibility, where a screen reader would otherwise read them.
 */
const val CONTROL_IDS_MARKER: String = ".posato-control-ids"

/**
 * The shape of a control id, such as `help_daily_limit`: lower case words joined by underscores. On a desktop an
 * icon button has no name and publishes its id as its description; a description in words is a label instead.
 */
private val CONTROL_ID_SHAPE: Regex = Regex("[a-z][a-z0-9]*(_[a-z0-9]+)+")

/**
 * A desktop button's control id from its accessible [name] and [description]: a named button's description, or a
 * nameless icon button's description when it has an id's shape. Anything else has no id.
 */
fun desktopControlId(
    isButton: Boolean,
    name: String?,
    description: String?,
): String? = description?.takeIf { isButton && (name != null || it.matches(CONTROL_ID_SHAPE)) }
