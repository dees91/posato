package app.posato.feature.schedules.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import app.posato.core.designsystem.PosatoAlert
import app.posato.core.designsystem.PosatoAlertAction
import app.posato.core.designsystem.PosatoAlertRole
import app.posato.core.designsystem.PosatoButton
import app.posato.core.designsystem.PosatoButtonStyle
import app.posato.core.designsystem.PosatoCaption
import app.posato.core.designsystem.PosatoDisclosureRow
import app.posato.core.designsystem.PosatoIcon
import app.posato.core.designsystem.PosatoIcons
import app.posato.core.designsystem.PosatoNotice
import app.posato.core.designsystem.PosatoSpace
import app.posato.core.designsystem.PosatoTone
import app.posato.feature.schedules.domain.HistoryOutcome
import app.posato.feature.schedules.domain.ScheduleDate
import app.posato.generated.resources.Res
import app.posato.generated.resources.action_cancel
import app.posato.generated.resources.action_retry
import app.posato.generated.resources.history_caption
import app.posato.generated.resources.history_clear
import app.posato.generated.resources.history_clear_body
import app.posato.generated.resources.history_clear_confirm
import app.posato.generated.resources.history_clear_failed
import app.posato.generated.resources.history_clear_title
import app.posato.generated.resources.history_empty
import app.posato.generated.resources.history_ended
import app.posato.generated.resources.history_hide
import app.posato.generated.resources.history_kept
import app.posato.generated.resources.history_none
import app.posato.generated.resources.history_show
import app.posato.generated.resources.history_title
import app.posato.generated.resources.history_week
import app.posato.generated.resources.history_week_ended
import app.posato.generated.resources.history_week_kept
import app.posato.generated.resources.history_week_none
import org.jetbrains.compose.resources.stringResource

private const val DAYS_PER_WEEK: Int = 7
private const val MAX_WEEKS: Int = 53
private const val GROUP_SEPARATOR: String = "; "
private const val DAY_SEPARATOR: String = ", "
private val CellSize = 20.dp
private val CellGap = 4.dp
private val DayMark = 14.dp
private val Dot = 4.dp
private val RingWidth = 1.5.dp
private val DayShape = RoundedCornerShape(4.dp)
private val WeekdayColumn = 40.dp

/** History below the Schedules list (`DESIGN.md`, "Calm history of scheduled pauses"). */
@Composable
internal fun ScheduleHistorySection(
    history: ScheduleHistoryUiState,
    actions: ScheduleActions,
) {
    val today = history.today ?: return
    Column(verticalArrangement = Arrangement.spacedBy(PosatoSpace.Small)) {
        PosatoDisclosureRow(
            onClick = actions.onToggleHistory,
            onClickLabel = stringResource(if (history.expanded) Res.string.history_hide else Res.string.history_show),
            headlineContent = { Text(stringResource(Res.string.history_title)) },
            trailingContent = { PosatoIcon(if (history.expanded) PosatoIcons.ChevronUp else PosatoIcons.ChevronDown, null) },
            controlId = "history_title",
        )
        if (history.expanded) {
            PosatoCaption(stringResource(Res.string.history_caption))
            HistoryGrid(history, today)
            HistoryLegend()
            if (history.days.isEmpty()) {
                PosatoCaption(stringResource(Res.string.history_empty))
            } else {
                PosatoButton(
                    onClick = { actions.onConfirmClearHistory(true) },
                    style = PosatoButtonStyle.Quiet,
                    busy = history.clearing,
                    controlId = "history_clear",
                ) { Text(stringResource(Res.string.history_clear)) }
            }
            if (history.clearFailed && !history.clearing) {
                PosatoNotice(tone = PosatoTone.Caution, actionContent = {
                    PosatoButton(onClick = actions.onClearHistory, controlId = "action_retry_clear_history") {
                        Text(stringResource(Res.string.action_retry))
                    }
                }) {
                    Text(stringResource(Res.string.history_clear_failed))
                }
            }
        }
    }
    if (history.confirmingClear) {
        ClearHistoryAlert(actions)
    }
}

@Composable
private fun ClearHistoryAlert(actions: ScheduleActions) {
    PosatoAlert(
        title = stringResource(Res.string.history_clear_title),
        message = stringResource(Res.string.history_clear_body),
        onDismiss = { actions.onConfirmClearHistory(false) },
        actions = listOf(
            PosatoAlertAction(
                stringResource(Res.string.action_cancel),
                { actions.onConfirmClearHistory(false) },
                PosatoAlertRole.Cancel,
                controlId = "action_cancel",
            ),
            PosatoAlertAction(
                stringResource(Res.string.history_clear_confirm),
                { actions.onClearHistory() },
                PosatoAlertRole.Destructive,
                controlId = "history_clear_confirm",
            ),
        ),
    )
}

/** Seven weekday rows from the device's first weekday and one column per week, the current week at the right. */
@Composable
private fun HistoryGrid(
    history: ScheduleHistoryUiState,
    today: ScheduleDate,
) {
    val first = historyFirstWeekday()
    val currentWeek = today.plusDays(-((today.weekday - first + DAYS_PER_WEEK) % DAYS_PER_WEEK).toLong())
    // Larger text makes the label rows taller and the weekday column wider, so no label is clipped.
    val density = LocalDensity.current
    val label = MaterialTheme.typography.labelSmall
    val rowHeight = with(density) { maxOf(CellSize, (if (label.lineHeight.isSpecified) label.lineHeight else label.fontSize).toDp()) }
    val labelColumn = WeekdayColumn * density.fontScale.coerceAtLeast(1f)
    BoxWithConstraints {
        val step = CellSize + CellGap
        val weeks = ((maxWidth - labelColumn + CellGap) / step).toInt().coerceIn(1, MAX_WEEKS)
        val starts = (weeks - 1 downTo 0).map { back -> currentWeek.plusDays(-back.toLong() * DAYS_PER_WEEK) }
        val grid = GridSize(rowHeight, labelColumn - CellGap)
        Column(verticalArrangement = Arrangement.spacedBy(CellGap)) {
            MonthLabels(starts, grid)
            Row(horizontalArrangement = Arrangement.spacedBy(CellGap)) {
                WeekdayLabels(first, grid)
                starts.forEach { start -> WeekColumn(start, history.days, today, grid) }
            }
        }
    }
}

/** The grid's row height and weekday-label width, both grown with the text size. */
private data class GridSize(
    val rowHeight: Dp,
    val labelWidth: Dp,
)

@Composable
private fun MonthLabels(
    starts: List<ScheduleDate>,
    grid: GridSize,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(CellGap), modifier = Modifier.clearAndSetSemantics {}) {
        Box(Modifier.width(grid.labelWidth))
        starts.forEach { start ->
            val month = (0 until DAYS_PER_WEEK).map { start.plusDays(it.toLong()) }.firstOrNull { it.day == 1 }?.month
            Box(Modifier.width(CellSize).height(grid.rowHeight)) {
                if (month != null) {
                    Text(
                        historyShortMonth(month),
                        modifier = Modifier.wrapContentWidth(Alignment.Start, unbounded = true),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

@Composable
private fun WeekdayLabels(
    first: Int,
    grid: GridSize,
) {
    Column(verticalArrangement = Arrangement.spacedBy(CellGap), modifier = Modifier.width(grid.labelWidth).clearAndSetSemantics {}) {
        repeat(DAYS_PER_WEEK) { row ->
            Box(Modifier.height(grid.rowHeight), contentAlignment = Alignment.CenterStart) {
                Text(
                    shortWeekday((first + row) % DAYS_PER_WEEK),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    softWrap = false,
                )
            }
        }
    }
}

/** One week as one accessibility element, labelled with its week and recorded days. */
@Composable
private fun WeekColumn(
    start: ScheduleDate,
    days: Map<ScheduleDate, HistoryOutcome>,
    today: ScheduleDate,
    grid: GridSize,
) {
    val dates = (0 until DAYS_PER_WEEK).map { start.plusDays(it.toLong()) }
    val label = weekLabel(start, dates, days)
    Column(verticalArrangement = Arrangement.spacedBy(CellGap), modifier = Modifier.clearAndSetSemantics { contentDescription = label }) {
        dates.forEach { date -> DayCell(if (date < today) days[date] else null, grid.rowHeight) }
    }
}

@Composable
private fun weekLabel(
    start: ScheduleDate,
    dates: List<ScheduleDate>,
    days: Map<ScheduleDate, HistoryOutcome>,
): String {
    val kept = dates.filter { days[it] == HistoryOutcome.KEPT }.map { ScheduleDay.entries[it.weekday].fullLabel() }
    val ended = dates.filter { days[it] == HistoryOutcome.ENDED }.map { ScheduleDay.entries[it.weekday].fullLabel() }
    val groups = buildList {
        if (kept.isNotEmpty()) add(stringResource(Res.string.history_week_kept, kept.joinToString(DAY_SEPARATOR)))
        if (ended.isNotEmpty()) add(stringResource(Res.string.history_week_ended, ended.joinToString(DAY_SEPARATOR)))
    }
    val recorded = if (groups.isEmpty()) stringResource(Res.string.history_week_none) else groups.joinToString(GROUP_SEPARATOR)
    return stringResource(Res.string.history_week, historyLongDate(start), recorded)
}

/** Ran as planned is a filled square, ended early a ring, and anything else a small dot; shape carries the state. */
@Composable
private fun DayCell(
    outcome: HistoryOutcome?,
    height: Dp = CellSize,
) {
    Box(Modifier.width(CellSize).height(height), contentAlignment = Alignment.Center) {
        DayMark(outcome)
    }
}

@Composable
private fun DayMark(outcome: HistoryOutcome?) {
    val colors = MaterialTheme.colorScheme
    when (outcome) {
        HistoryOutcome.KEPT -> Box(Modifier.size(DayMark).background(colors.primary, DayShape))
        HistoryOutcome.ENDED -> Box(Modifier.size(DayMark).border(RingWidth, colors.onSurfaceVariant, DayShape))
        null -> Box(Modifier.size(Dot).background(colors.outline, CircleShape))
    }
}

@Composable
private fun HistoryLegend() {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(PosatoSpace.Medium), verticalArrangement = Arrangement.spacedBy(PosatoSpace.Tiny)) {
        listOf(
            HistoryOutcome.KEPT to Res.string.history_kept,
            HistoryOutcome.ENDED to Res.string.history_ended,
            null to Res.string.history_none,
        ).forEach { (outcome, name) ->
            Row(horizontalArrangement = Arrangement.spacedBy(PosatoSpace.Tiny), verticalAlignment = Alignment.CenterVertically) {
                DayCell(outcome)
                PosatoCaption(stringResource(name))
            }
        }
    }
}
