package me.haroldmartin.risocalendar.calendar

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.haroldmartin.riso.RisoTheme
import me.haroldmartin.risocalendar.data.EventInstance
import me.haroldmartin.risocalendar.data.monthGrid
import me.haroldmartin.risocalendar.data.weekNumber
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle

private val WEEK_NUMBER_WIDTH = 28.dp

/** One day of the month grid: its events and how many event titles its cell has room for. */
internal data class MonthDay(
    val date: LocalDate,
    val events: List<EventInstance>,
    val lines: Int,
    val isInMonth: Boolean,
)

/** A month as whole weeks, each day listing as many event titles as fit. */
@Composable
internal fun MonthView(board: Board, onAction: (CalendarAction) -> Unit, modifier: Modifier = Modifier) {
    val anchor = board.state.anchor
    val month = YearMonth.from(anchor)
    val weeks = remember(month, board.weekStart) { monthGrid(month, board.weekStart) }
    val first = weeks.firstOrNull()?.firstOrNull() ?: anchor
    val last = weeks.lastOrNull()?.lastOrNull() ?: anchor
    val byDay = remember(board.events, first, last, board.state.zone) { board.eventsByDay(first, last) }
    val hasWeekNumbers = board.settings.view.isWeekNumberShown
    Column(modifier) {
        WeekdayNames(weeks.firstOrNull().orEmpty(), board, if (hasWeekNumbers) WEEK_NUMBER_WIDTH else 0.dp)
        BoxWithConstraints(
            Modifier.weight(1f).fillMaxWidth().border(RisoTheme.borders.standard, RisoTheme.colors.outline),
        ) {
            val lineHeight = with(LocalDensity.current) { RisoTheme.typography.supporting.lineHeight.toDp() }
            val room = maxHeight / weeks.size.coerceAtLeast(1) - DAY_NUMBER_SIZE - CELL_INSET * 2
            val lines = (room / lineHeight).toInt().coerceAtLeast(0)
            Column {
                weeks.forEach { week ->
                    Row(Modifier.weight(1f)) {
                        if (hasWeekNumbers) WeekNumber(week, board)
                        week.forEach { date ->
                            val day = MonthDay(
                                date = date,
                                events = byDay[date].orEmpty(),
                                lines = lines,
                                isInMonth = YearMonth.from(date) == month,
                            )
                            MonthCell(
                                day = day,
                                board = board,
                                onAction = onAction,
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WeekdayNames(days: List<LocalDate>, board: Board, inset: Dp) {
    Row(Modifier.fillMaxWidth()) {
        Spacer(Modifier.width(inset))
        days.forEach { day ->
            Text(
                text = day.dayOfWeek.getDisplayName(TextStyle.SHORT, board.formats.locale),
                modifier = Modifier.weight(1f),
                style = RisoTheme.typography.supporting,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Clip,
            )
        }
    }
}

@Composable
private fun WeekNumber(week: List<LocalDate>, board: Board, modifier: Modifier = Modifier) {
    val number = week.firstOrNull()?.let { weekNumber(it, board.weekStart) }
    Text(
        text = number?.toString().orEmpty(),
        modifier = modifier.width(WEEK_NUMBER_WIDTH).fillMaxHeight().wrapContentHeight(Alignment.Top),
        color = RisoTheme.colors.disabled,
        style = RisoTheme.typography.supporting,
        textAlign = TextAlign.Center,
        maxLines = 1,
    )
}
