package me.haroldmartin.risocalendar.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.haroldmartin.riso.RisoTheme
import me.haroldmartin.risocalendar.R
import me.haroldmartin.risocalendar.data.EventInstance
import me.haroldmartin.risocalendar.data.Rsvp
import me.haroldmartin.risocalendar.ui.CalendarMark
import me.haroldmartin.risocalendar.ui.tappable

/** The height of the line that holds a day's number. */
internal val DAY_NUMBER_SIZE = 22.dp

/** The smallest gap used inside the calendar views. */
internal val CELL_PADDING = 2.dp

/** The space between a month cell's edge and its content. It leaves room for the frame of the selected day. */
internal val CELL_INSET = 3.dp

private val MARK_SIZE = 9.dp
private const val MAX_MARKS = 5

/** One day in the month grid. Tapping it selects the day; tapping one of its events opens that event. */
@Composable
internal fun MonthCell(day: MonthDay, board: Board, onAction: (CalendarAction) -> Unit, modifier: Modifier = Modifier) {
    val outline = RisoTheme.colors.outline
    val hairline = RisoTheme.borders.standard
    val frame = RisoTheme.borders.strong
    val isSelected = day.date == board.state.selectedDay
    val titles = board.named(day)
    Column(
        modifier = modifier
            .drawBehind {
                listOf(Offset(size.width, 0f), Offset(0f, size.height)).forEach { end ->
                    drawLine(color = outline, start = Offset.Zero, end = end, strokeWidth = hairline.toPx())
                }
                if (isSelected) drawRect(color = outline, style = Stroke(frame.toPx() * 2))
            }
            .tappable(role = null) { onAction(Nav.Day(day.date)) }
            .clipToBounds()
            .padding(CELL_INSET),
    ) {
        // The shortest cells have no line to spare under the number, so the marks go beside it.
        Row(verticalAlignment = Alignment.CenterVertically) {
            DayNumber(day, board)
            if (day.lines == 0) MarkRow(day.events, board, Modifier.padding(start = CELL_PADDING))
        }
        if (day.lines > 0 && titles.isEmpty() && day.events.isNotEmpty()) MarkRow(day.events, board)
        titles.forEach { event -> EventLine(event, board, onAction) }
        val hidden = day.events.size - titles.size
        if (titles.isNotEmpty() && hidden > 0) {
            Text(stringResource(R.string.more, hidden), style = RisoTheme.typography.supporting, maxLines = 1)
        }
    }
}

// The events a cell has room to name. The open event always makes the cut, so the reader can see where it is.
private fun Board.named(day: MonthDay): List<EventInstance> {
    val count = if (day.events.size <= day.lines) day.lines else day.lines - 1
    val head = day.events.take(count.coerceAtLeast(0))
    val open = day.events.find { isOpen(it) }
    return if (open == null || open in head || head.isEmpty()) head else head.dropLast(1) + open
}

// Today is printed in reverse. Days of the neighbouring months are greyed.
@Composable
private fun DayNumber(day: MonthDay, board: Board, modifier: Modifier = Modifier) {
    val colors = RisoTheme.colors
    val isToday = day.date == board.state.today
    val description = board.formats.full.format(day.date)
    Box(
        modifier = modifier
            .sizeIn(minWidth = DAY_NUMBER_SIZE, minHeight = DAY_NUMBER_SIZE)
            .background(if (isToday) colors.content else Color.Transparent)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = day.date.dayOfMonth.toString(),
            color = when {
                isToday -> colors.background
                day.isInMonth -> colors.content
                else -> colors.disabled
            },
            style = RisoTheme.typography.label,
            maxLines = 1,
        )
    }
}

// A cell too short for titles still shows which calendars have something on the day. The open event is framed.
@Composable
private fun MarkRow(events: List<EventInstance>, board: Board, modifier: Modifier = Modifier) {
    val frame = Modifier.border(RisoTheme.borders.strong, RisoTheme.colors.outline).padding(CELL_INSET)
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(CELL_PADDING),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The open event keeps its mark on a day with more events than there is room for.
        val first = events.take(MAX_MARKS)
        val open = events.find(board::isOpen)?.takeIf { it !in first }
        val marks = if (open == null) first else first.dropLast(1) + open
        marks.forEach { event ->
            CalendarMark(board.look(event), if (board.isOpen(event)) frame else Modifier, size = MARK_SIZE)
        }
    }
}

@Composable
private fun EventLine(
    event: EventInstance,
    board: Board,
    onAction: (CalendarAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = RisoTheme.colors
    val isOpen = board.isOpen(event)
    val ink = if (isOpen) colors.background else colors.content
    val struck = if (event.rsvp == Rsvp.Declined) TextDecoration.LineThrough else TextDecoration.None
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(if (isOpen) colors.content else Color.Transparent)
            .tappable { onAction(Pick.Open(event, isRevealed = false)) },
        horizontalArrangement = Arrangement.spacedBy(CELL_PADDING * 2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CalendarMark(board.look(event), size = MARK_SIZE, outline = ink)
        Text(
            text = event.title.ifBlank { stringResource(R.string.no_title) },
            color = ink,
            style = RisoTheme.typography.supporting.copy(textDecoration = struck),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
        )
    }
}
