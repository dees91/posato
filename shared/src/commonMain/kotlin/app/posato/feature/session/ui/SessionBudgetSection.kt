package app.posato.feature.session.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import app.posato.core.designsystem.PosatoButton
import app.posato.core.designsystem.PosatoButtonStyle
import app.posato.core.designsystem.PosatoCaption
import app.posato.core.designsystem.PosatoChoiceGroup
import app.posato.core.designsystem.PosatoDevice
import app.posato.core.designsystem.PosatoNotice
import app.posato.core.designsystem.PosatoSectionHeader
import app.posato.core.designsystem.PosatoSpace
import app.posato.core.designsystem.PosatoToggleButton
import app.posato.core.designsystem.PosatoTone
import app.posato.core.designsystem.controlId
import app.posato.core.designsystem.platformDevice
import app.posato.feature.enforcement.BudgetStatus
import app.posato.feature.enforcement.WebsiteBudget
import app.posato.feature.help.PosatoHelpButton
import app.posato.feature.session.domain.SessionClock
import app.posato.feature.session.domain.SessionTimeFormat
import app.posato.feature.targets.data.BudgetOpenResult
import app.posato.generated.resources.Res
import app.posato.generated.resources.session_budget_blocked
import app.posato.generated.resources.session_budget_choice
import app.posato.generated.resources.session_budget_choice_a11y
import app.posato.generated.resources.session_budget_close
import app.posato.generated.resources.session_budget_left
import app.posato.generated.resources.session_budget_open_until
import app.posato.generated.resources.session_budget_progress
import app.posato.generated.resources.session_budget_refused
import app.posato.generated.resources.session_budget_rest
import app.posato.generated.resources.session_budget_row_blocked
import app.posato.generated.resources.session_budget_row_left
import app.posato.generated.resources.session_budget_row_open
import app.posato.generated.resources.session_budget_row_used_up
import app.posato.generated.resources.session_budget_title
import app.posato.generated.resources.session_budget_used_up
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** What one budgeted website's Session row shows (DESIGN.md, Release 1.9 daily limits). */
@Immutable
internal sealed interface SessionBudgetState {
    /** Blocked with [left] minutes; [choices] are the lengths a press may ask for. */
    data class Choices(
        val left: Int,
        val choices: BudgetChoices,
    ) : SessionBudgetState

    /** Open since [sinceEpochMillis] until [untilEpochMillis], shown as [until]; [left] minutes remain after it. */
    data class Open(
        val until: String,
        val left: Int,
        val sinceEpochMillis: Long,
        val untilEpochMillis: Long,
    ) : SessionBudgetState

    data object UsedUp : SessionBudgetState

    /** Another running part keeps the website blocked; [left] minutes wait for later. */
    data class Blocked(
        val left: Int,
    ) : SessionBudgetState

    /** A break runs: the row names what is left and offers nothing. */
    data class OnBreak(
        val left: Int,
    ) : SessionBudgetState
}

/** One paused website with a daily limit, by its first held entry and its website [key]. */
@Immutable
internal data class SessionBudgetRow(
    val domain: String,
    val key: String,
    val state: SessionBudgetState,
) {
    override fun toString(): String {
        return "SessionBudgetRow(redacted)"
    }
}

/** The rows for [budgets]; during a break of the scheduled pause a website that cannot open offers nothing. */
internal fun sessionBudgetRows(
    budgets: List<WebsiteBudget>,
    onBreak: Boolean,
    nowEpochMillis: Long,
    timeFormat: SessionTimeFormat,
): List<SessionBudgetRow> {
    return budgets.sortedBy(WebsiteBudget::domain).map { budget ->
        val state = when (val status = budget.status) {
            is BudgetStatus.MinutesLeft -> {
                SessionBudgetState.Choices(status.minutes, budgetChoices(status.minutes))
            }

            is BudgetStatus.OpenUntil -> {
                SessionBudgetState.Open(
                    timeFormat.formatTime(status.epochMillis, nowEpochMillis),
                    status.minutesLeft,
                    status.sinceEpochMillis,
                    status.epochMillis,
                )
            }

            BudgetStatus.UsedUp -> {
                SessionBudgetState.UsedUp
            }

            is BudgetStatus.CannotOpenNow -> {
                if (onBreak) SessionBudgetState.OnBreak(status.minutesLeft) else SessionBudgetState.Blocked(status.minutesLeft)
            }
        }
        SessionBudgetRow(budget.domain, budget.key, state)
    }
}

/** The Daily limit section's actions: ask for a window, Close now where [closeAvailable], and the refusal notice. */
internal class SessionBudgetActions(
    val pending: String? = null,
    val refused: String? = null,
    val closeAvailable: Boolean = false,
    val onOpen: (key: String, minutes: Int?) -> Unit = { _, _ -> },
    val onClose: (key: String) -> Unit = {},
    /** Moves an open window's progress; without it, as in previews, the progress shows the window half elapsed. */
    val clock: SessionClock? = null,
)

/**
 * Asks for windows and closes them from Session. One request runs at a time; a request that opens nothing names the
 * website in a Caution notice until the next request, and spends nothing.
 */
@Stable
internal class SessionBudgetRequests(
    private val budgets: () -> SessionBudgets?,
    private val current: () -> List<WebsiteBudget>,
    private val scope: CoroutineScope,
) {
    private var pending by mutableStateOf<String?>(null)
    private var refused by mutableStateOf<String?>(null)

    fun actions(
        closeAvailable: Boolean,
        clock: SessionClock,
    ): SessionBudgetActions {
        return SessionBudgetActions(pending, refused, closeAvailable, ::open, ::close, clock)
    }

    private fun open(
        key: String,
        minutes: Int?,
    ) {
        val source = budgets() ?: return
        val budget = current().firstOrNull { it.key == key } ?: return
        if (pending != null) {
            return
        }
        pending = key
        refused = null
        scope.launch {
            val opened = try {
                source.open(budget, minutes) is BudgetOpenResult.Opened
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                false
            } finally {
                pending = null
            }
            if (!opened) refused = budget.domain
        }
    }

    private fun close(key: String) {
        val source = budgets() ?: return
        if (pending != null) {
            return
        }
        pending = key
        refused = null
        scope.launch {
            try {
                source.close(key)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                // A close that failed leaves the window open; the row still offers Close now.
            } finally {
                pending = null
            }
        }
    }
}

/** Session's daily-limit rows and actions from [budgets]; Close now is offered on the Mac only (DESIGN.md). */
@Composable
internal fun rememberSessionBudgetView(
    budgets: SessionBudgets?,
    onBreak: Boolean,
    clock: SessionClock,
    timeFormat: SessionTimeFormat,
): Pair<List<SessionBudgetRow>, SessionBudgetActions> {
    val scope = rememberCoroutineScope()
    val list = budgets?.budgets?.collectAsState(emptyList())?.value.orEmpty()
    val current by rememberUpdatedState(list)
    val requests = remember(budgets) { SessionBudgetRequests({ budgets }, { current }, scope) }
    val rows = sessionBudgetRows(list, onBreak, clock.currentEpochMillis(), timeFormat)
    return rows to requests.actions(closeAvailable = platformDevice() == PosatoDevice.Mac, clock)
}

/** While a pause runs, below the running parts: one row per paused website with a daily limit. */
@Composable
internal fun SessionBudgetSection(
    rows: List<SessionBudgetRow>,
    actions: SessionBudgetActions,
    shown: Boolean = true,
) {
    if (!shown || rows.isEmpty()) {
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(PosatoSpace.Medium)) {
        PosatoSectionHeader(
            titleContent = {
                Text(stringResource(Res.string.session_budget_title), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall)
            },
            actionContent = { PosatoHelpButton("daily-limit") },
        )
        actions.refused?.let { domain ->
            PosatoNotice(tone = PosatoTone.Caution, announceChanges = true) {
                Text(stringResource(Res.string.session_budget_refused, domain))
            }
        }
        rows.forEach { row -> SessionBudgetLine(row, actions) }
    }
}

@Composable
private fun SessionBudgetLine(
    row: SessionBudgetRow,
    actions: SessionBudgetActions,
) {
    val busy = actions.pending != null
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(PosatoSpace.Small)) {
        val (caption, spoken) = budgetRowText(row)
        Row(
            Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = spoken },
            horizontalArrangement = Arrangement.spacedBy(PosatoSpace.Medium),
        ) {
            Text(row.domain, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            caption?.let { PosatoCaption(it) }
        }
        when (val state = row.state) {
            is SessionBudgetState.Choices -> {
                BudgetChoiceGroup(state.choices, enabled = !busy) { minutes -> actions.onOpen(row.key, minutes) }
            }

            is SessionBudgetState.Open -> {
                BudgetWindowProgress(state, actions.clock)
                if (actions.closeAvailable) {
                    PosatoButton(
                        { actions.onClose(row.key) },
                        style = PosatoButtonStyle.Secondary,
                        enabled = !busy,
                        busy = actions.pending == row.key,
                        controlId = "session_budget_close",
                    ) { Text(stringResource(Res.string.session_budget_close)) }
                }
            }

            SessionBudgetState.UsedUp, is SessionBudgetState.Blocked, is SessionBudgetState.OnBreak -> {}
        }
    }
}

/** The row's visible status line and its full spoken label ("example.com, 20 minutes left today"). */
@Composable
private fun budgetRowText(row: SessionBudgetRow): Pair<String?, String> {
    return when (val state = row.state) {
        is SessionBudgetState.Choices -> {
            pluralStringResource(Res.plurals.session_budget_left, state.left, state.left) to
                pluralStringResource(Res.plurals.session_budget_row_left, state.left, row.domain, state.left)
        }

        is SessionBudgetState.OnBreak -> {
            pluralStringResource(Res.plurals.session_budget_left, state.left, state.left) to
                pluralStringResource(Res.plurals.session_budget_row_left, state.left, row.domain, state.left)
        }

        is SessionBudgetState.Open -> {
            pluralStringResource(Res.plurals.session_budget_open_until, state.left, state.until, state.left) to
                pluralStringResource(Res.plurals.session_budget_row_open, state.left, row.domain, state.until, state.left)
        }

        SessionBudgetState.UsedUp -> {
            stringResource(Res.string.session_budget_used_up) to stringResource(Res.string.session_budget_row_used_up, row.domain)
        }

        is SessionBudgetState.Blocked -> {
            stringResource(Res.string.session_budget_blocked) to
                pluralStringResource(Res.plurals.session_budget_row_blocked, state.left, row.domain, state.left)
        }
    }
}

/** One radio group: 5, 10, and 15 minutes, those longer than what is left disabled, or only the rest below five. */
@Composable
private fun BudgetChoiceGroup(
    choices: BudgetChoices,
    enabled: Boolean,
    onChoose: (Int?) -> Unit,
) {
    PosatoChoiceGroup {
        choices.lengths.forEach { length ->
            val spoken = pluralStringResource(Res.plurals.session_budget_choice_a11y, length.minutes, length.minutes)
            PosatoToggleButton(
                selected = false,
                onClick = { onChoose(length.minutes) },
                // The id comes first, so on a verification host it replaces the spoken label as every control id does.
                modifier = Modifier.controlId("session_budget_open_${length.minutes}").semantics { contentDescription = spoken },
                enabled = enabled && length.enabled,
            ) { Text(stringResource(Res.string.session_budget_choice, length.minutes)) }
        }
        choices.rest?.let { rest ->
            PosatoToggleButton(
                selected = false,
                onClick = { onChoose(null) },
                modifier = Modifier.controlId("session_budget_open_rest"),
                enabled = enabled,
            ) { Text(pluralStringResource(Res.plurals.session_budget_rest, rest, rest)) }
        }
    }
}

/** The open window's elapsed time, read as the minutes it has left. */
@Composable
private fun BudgetWindowProgress(
    state: SessionBudgetState.Open,
    clock: SessionClock?,
) {
    val now by produceState(clock?.currentEpochMillis() ?: ((state.sinceEpochMillis + state.untilEpochMillis) / 2), state, clock) {
        while (clock != null) {
            value = clock.currentEpochMillis()
            if (value >= state.untilEpochMillis) return@produceState
            delay(PROGRESS_TICK_MILLIS)
        }
    }
    val length = (state.untilEpochMillis - state.sinceEpochMillis).coerceAtLeast(1)
    val elapsed = ((now - state.sinceEpochMillis).toFloat() / length).coerceIn(0f, 1f)
    val minutesLeft = ((state.untilEpochMillis - now + MINUTE_MILLIS - 1) / MINUTE_MILLIS).toInt().coerceAtLeast(0)
    val spoken = pluralStringResource(Res.plurals.session_budget_progress, minutesLeft, minutesLeft)
    LinearProgressIndicator(
        progress = { elapsed },
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = spoken },
    )
}

private const val PROGRESS_TICK_MILLIS: Long = 1_000L
private const val MINUTE_MILLIS: Long = 60_000L
