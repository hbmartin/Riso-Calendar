package me.haroldmartin.risocalendar.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import me.haroldmartin.riso.RisoDayCell
import me.haroldmartin.riso.RisoMonthGrid
import me.haroldmartin.riso.RisoTheme
import me.haroldmartin.riso.risoClickable
import me.haroldmartin.risocalendar.R
import me.haroldmartin.risocalendar.data.DAYS_IN_WEEK
import me.haroldmartin.risocalendar.data.EventInstance
import me.haroldmartin.risocalendar.ui.CalendarMark
import java.time.LocalDate
import java.time.YearMonth

/** The smallest gap used inside the calendar views. */
internal val CELL_PADDING = 2.dp

/** The weeks every month of the library's grid is drawn with. */
internal const val WEEKS_SHOWN = 6

private val MARK_SIZE = 9.dp
private val OPEN_FRAME = 1.dp
private const val MAX_MARKS = 5

// What a day cell keeps above and below its number and its content.
private val CELL_FRAME = 14.dp

// How much taller than its number a cell has to be for marks along its lower edge to leave the digits clear.
private val EDGE_ROOM = 10.dp

private enum class MarkPlace { BelowNumber, LowerEdge, BesideNumber }

// What fits in a cell with its number, which is [numberWidth] pixels wide: titles by their lines, or else marks.
private data class CellRoom(val lines: Int, val place: MarkPlace, val numberWidth: Int)

/** A month as whole weeks, each day naming as many of its events as fit. */
@Composable
internal fun MonthView(board: Board, onAction: (CalendarAction) -> Unit, modifier: Modifier = Modifier) {
    val state = board.state
    val month = YearMonth.from(state.anchor)
    val byDay = remember(board.events, month, state.zone) {
        board.eventsByDay(
            first = month.atDay(1).minusDays(DAYS_IN_WEEK.toLong()),
            last = month.atEndOfMonth().plusDays(DAYS_IN_WEEK * 2L),
        )
    }
    BoxWithConstraints(modifier.fillMaxSize()) {
        val type = RisoTheme.typography
        val number = rememberTextMeasurer().measure("00", type.label.copy(fontWeight = FontWeight.Bold))
        val (numberHeight, lineHeight) = with(LocalDensity.current) {
            type.label.lineHeight.toDp() to type.supporting.lineHeight.toDp()
        }
        // The weeks share what the weekday names leave of the height.
        val height = (maxHeight - lineHeight) / WEEKS_SHOWN - numberHeight - CELL_FRAME
        val room = CellRoom(
            lines = (height / lineHeight).toInt(),
            place = when {
                height >= MARK_SIZE -> MarkPlace.BelowNumber
                height + CELL_FRAME >= EDGE_ROOM -> MarkPlace.LowerEdge
                else -> MarkPlace.BesideNumber
            },
            numberWidth = number.size.width,
        )
        RisoMonthGrid(
            month = month,
            modifier = Modifier.fillMaxSize().selectableGroup(),
            firstDayOfWeek = board.weekStart,
            showWeekNumbers = board.settings.view.isWeekNumberShown,
            showAdjacentDays = true,
        ) { date ->
            MonthDay(
                date = date,
                events = byDay[date].orEmpty(),
                room = room,
                board = board,
                onAction = onAction,
            )
        }
    }
}

@Composable
private fun MonthDay(
    date: LocalDate,
    events: List<EventInstance>,
    room: CellRoom,
    board: Board,
    onAction: (CalendarAction) -> Unit,
) {
    val state = board.state
    val content: @Composable ColumnScope.() -> Unit = {
        DayEvents(events = events, room = room, board = board, onAction = onAction)
    }
    Box(propagateMinConstraints = true) {
        RisoDayCell(
            date = date,
            onClick = { onAction(Nav.Day(date)) },
            selected = date == state.selectedDay,
            today = date == state.today,
            adjacent = YearMonth.from(date) != YearMonth.from(state.anchor),
            content = content.takeIf { room.place == MarkPlace.BelowNumber },
        )
        if (room.place != MarkPlace.BelowNumber) {
            Marks(events = events, room = room, board = board, isFilled = date == state.selectedDay)
        }
    }
}

// The events there is room for. The open event always makes the cut, so the reader can see where it is.
private fun Board.fitting(events: List<EventInstance>, limit: Int): List<EventInstance> {
    val head = events.take(limit.coerceAtLeast(0))
    val open = events.find(::isOpen)
    return if (open == null || open in head || head.isEmpty()) head else head.dropLast(1) + open
}

@Composable
private fun DayEvents(
    events: List<EventInstance>,
    room: CellRoom,
    board: Board,
    onAction: (CalendarAction) -> Unit,
) {
    val named = board.fitting(events, if (events.size <= room.lines) room.lines else room.lines - 1)
    if (named.isEmpty()) {
        Marks(events = events, room = room, board = board, modifier = Modifier.fillMaxWidth())
    } else {
        named.forEach { event ->
            val isOpen = board.isOpen(event)
            EventLabel(
                event = event,
                board = board,
                ink = if (isOpen) RisoTheme.colors.surface else RisoTheme.colors.content,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(if (isOpen) RisoTheme.colors.content else Color.Transparent)
                    .risoClickable(role = Role.Button) { onAction(Pick.Open(event, isRevealed = false)) },
            )
        }
        val hidden = events.size - named.size
        if (hidden > 0) {
            Text(stringResource(R.string.more, hidden), style = RisoTheme.typography.supporting, maxLines = 1)
        }
    }
}

// A cell too short for titles still shows which calendars have something on the day. The open event is reversed, and
// so is everything on a filled day.
@Composable
private fun Marks(
    events: List<EventInstance>,
    room: CellRoom,
    board: Board,
    modifier: Modifier = Modifier,
    isFilled: Boolean = false,
) {
    if (events.isEmpty()) return
    val (ink, paper) = with(RisoTheme.colors) { if (isFilled) surface to content else content to surface }
    val shown = board.fitting(events, MAX_MARKS)
    Layout(
        content = {
            shown.forEach { event ->
                val isOpen = board.isOpen(event)
                CalendarMark(
                    look = board.look(event),
                    modifier = if (isOpen) {
                        Modifier.background(ink).padding(OPEN_FRAME).testTag(TAG_OPEN_MARK)
                    } else {
                        Modifier.testTag(TAG_MARK)
                    },
                    size = MARK_SIZE,
                    outline = if (isOpen) paper else ink,
                )
            }
        },
        modifier = modifier,
        measurePolicy = MarksMeasurePolicy(room = room, open = shown.indexOfFirst(board::isOpen)),
    )
}

// As many marks in a row as the day has pixels for, always with the one at [open]. Only here is the day's width known:
// the week numbers take what their text needs, and every mark and gap is rounded by itself.
private data class MarksMeasurePolicy(val room: CellRoom, val open: Int) : MeasurePolicy {
    override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {
        // The number stands in the middle, so half of what it leaves is beside it.
        val beside = (constraints.maxWidth - room.numberWidth) / 2
        val isBeside = room.place == MarkPlace.BesideNumber && beside >= MARK_SIZE.roundToPx()
        val width = if (isBeside) beside else constraints.maxWidth
        val gap = CELL_PADDING.roundToPx()
        // Along the lower edge only this keeps two days' marks apart. It is wider than the gap between a day's own.
        val margin = if (isBeside || room.place == MarkPlace.BelowNumber) 0 else gap * 2
        val marks = measurables.map { it.measure(Constraints(maxWidth = width, maxHeight = constraints.maxHeight)) }
        val row = (marks.size downTo 1)
            .map { count -> if (open < count) marks.take(count) else marks.take(count - 1) + marks[open] }
            .find { it.rowWidth(gap) <= width - margin }
            ?: listOf(marks[open.coerceAtLeast(0)])
        val free = width - row.rowWidth(gap)
        val rowHeight = row.maxOf { it.height }
        val height = constraints.constrainHeight(rowHeight)
        val top = if (isBeside) (height - rowHeight) / 2 else height - rowHeight
        return layout(constraints.maxWidth, height) {
            row.fold(if (isBeside) constraints.maxWidth - width + minOf(free, gap) else free / 2) { start, mark ->
                mark.placeRelative(x = start, y = top)
                start + mark.width + gap
            }
        }
    }
}

private fun List<Placeable>.rowWidth(gap: Int): Int = sumOf { it.width } + gap * (size - 1)

/** An event's calendar mark and title in [ink], on one line that is cut off where it ends. */
@Composable
internal fun EventLabel(
    event: EventInstance,
    board: Board,
    ink: Color,
    modifier: Modifier = Modifier,
    title: AnnotatedString = titleOf(event),
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(CELL_PADDING * 2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CalendarMark(board.look(event), size = MARK_SIZE, outline = ink)
        Text(text = title, color = ink, style = RisoTheme.typography.supporting, maxLines = 1, softWrap = false)
    }
}
