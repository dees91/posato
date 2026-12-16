package app.posato.control.model

import kotlinx.serialization.Serializable

@Serializable
data class LaunchConfiguration(
    val terminateExisting: Boolean = true,
    val fresh: Boolean = false,
    val arguments: List<String> = emptyList(),
    val environment: Map<String, String> = emptyMap(),
    /** Neither starts nor activates Posato, so a scenario that drives only other apps proves what happens while it stays closed. */
    val skip: Boolean = false,
)

@Serializable
data class ScenarioDefaults(
    val timeoutSeconds: Double = DEFAULT_TIMEOUT_SECONDS,
) {
    companion object {
        const val DEFAULT_TIMEOUT_SECONDS = 10.0
    }
}

@Serializable
data class FailurePolicy(
    val screenshot: Boolean = true,
    val snapshot: Boolean = true,
)

@Serializable
data class Step(
    val action: String,
    val name: String? = null,
    val query: Query? = null,
    val state: String? = null,
    val text: String? = null,
    val clear: Boolean = false,
    val submit: Boolean = false,
    val key: String? = null,
    val modifiers: List<String> = emptyList(),
    val seconds: Double? = null,
    val timeoutSeconds: Double? = null,
    val maxDepth: Int? = null,
    val orientation: String? = null,
    /** `appearance`: the system appearance to switch to, `light` or `dark`; null only reads it. */
    val appearance: String? = null,
    val bundleId: String? = null,
    val url: String? = null,
    val secret: String? = null,
    val optional: Boolean = false,
    val values: List<String> = emptyList(),
    /** `tap`: how many times to tap the element, located once, with [seconds] between taps (a drawn wheel's arrow). */
    val repeat: Int = 1,
    /** `sleepUntil`: the device-clock instant to wait for, in epoch milliseconds. */
    val atEpochMs: Long? = null,
    /** `probeURL`: how many fresh loads to retry at once after one shows nothing within the step's timeout. */
    val retries: Int = 0,
)

@Serializable
data class Scenario(
    val version: Int = 1,
    val launch: LaunchConfiguration = LaunchConfiguration(),
    val defaults: ScenarioDefaults = ScenarioDefaults(),
    val onFailure: FailurePolicy = FailurePolicy(),
    val continueOnFailure: Boolean = false,
    val steps: List<Step> = emptyList(),
)

object Actions {
    const val WAIT_FOR = "waitFor"
    const val PRECONDITION = "precondition"
    const val TAP = "tap"
    const val TYPE = "type"
    const val PRESS = "press"
    const val ASSERT = "assert"
    const val SCREENSHOT = "screenshot"
    const val SNAPSHOT = "snapshot"
    const val SLEEP = "sleep"
    const val SCROLL_TO = "scrollTo"
    const val TERMINATE = "terminate"
    const val RELAUNCH = "relaunch"
    const val ORIENT = "orient"
    const val LAUNCH_APP = "launchApp"
    const val TERMINATE_APP = "terminateApp"
    const val OPEN_URL = "openURL"
    const val PRESS_KEYS = "pressKeys"
    const val SWIPE_BACK = "swipeBack"
    const val SWIPE_LEFT = "swipeLeft"
    const val SWIPE_DOWN = "swipeDown"
    const val ADJUST_WHEELS = "adjustWheels"
    const val APPEARANCE = "appearance"
    const val SLEEP_UNTIL = "sleepUntil"
    const val PROBE_URL = "probeURL"
    const val CLOCK = "clock"
    val iosOnly: Set<String> = setOf(
        ORIENT,
        APPEARANCE,
        LAUNCH_APP,
        TERMINATE_APP,
        OPEN_URL,
        PRESS_KEYS,
        SWIPE_BACK,
        SWIPE_LEFT,
        SWIPE_DOWN,
        ADJUST_WHEELS,
        SLEEP_UNTIL,
        PROBE_URL,
        CLOCK,
    )
    val all: Set<String> =
        setOf(WAIT_FOR, PRECONDITION, TAP, TYPE, PRESS, ASSERT, SCREENSHOT, SNAPSHOT, SLEEP, SCROLL_TO, TERMINATE, RELAUNCH) + iosOnly
}

object Orientations {
    const val PORTRAIT = "portrait"
    const val PORTRAIT_UPSIDE_DOWN = "portraitUpsideDown"
    const val LANDSCAPE_LEFT = "landscapeLeft"
    const val LANDSCAPE_RIGHT = "landscapeRight"
    val all: List<String> = listOf(PORTRAIT, PORTRAIT_UPSIDE_DOWN, LANDSCAPE_LEFT, LANDSCAPE_RIGHT)
}

object Appearances {
    const val LIGHT = "light"
    const val DARK = "dark"
    val all: List<String> = listOf(LIGHT, DARK)
}

object States {
    const val EXISTS = "exists"
    const val ABSENT = "absent"
    const val ENABLED = "enabled"
    const val DISABLED = "disabled"
    const val SETTLED = "settled"
}
