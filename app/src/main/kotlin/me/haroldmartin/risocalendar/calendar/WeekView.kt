package me.haroldmartin.risocalendar.calendar

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import me.haroldmartin.riso.RisoGlyph
import me.haroldmartin.riso.RisoGlyphs
import me.haroldmartin.riso.RisoIconButton
import me.haroldmartin.riso.RisoPaging
import me.haroldmartin.riso.RisoTheme
import me.haroldmartin.riso.risoVerticalScroll
import me.haroldmartin.risocalendar.R
import me.haroldmartin.risocalendar.data.EventInstance
import me.haroldmartin.risocalendar.data.slotOn
import me.haroldmartin.risocalendar.data.weekOf
import me.haroldmartin.risocalendar.ui.page
import me.haroldmartin.risocalendar.ui.tappable
import java.time.LocalDate
import java.time.format.TextStyle
import kotlinx.coroutines.launch

/** The height of one hour on the week timeline. */
internal val HOUR_HEIGHT = 56.dp

/** The width of the column that holds the hour labels and the page buttons. */
internal val GUTTER_WIDTH = 56.dp

internal const val HOURS_IN_DAY = 24
internal const val MINUTES_IN_HOUR = 60
private const val MAX_ALL_DAY = 2

/** Seven days side by side: all-day events on top, then a timeline that scrolls a page at a time. */
@Composable
internal fun WeekView(
    board: Board,
    paging: RisoPaging,
    onAction: (CalendarAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val days = remember(board.state.anchor, board.weekStart) { weekOf(board.state.anchor, board.weekStart) }
    val first = days.firstOrNull() ?: board.state.anchor
    val last = days.lastOrNull() ?: board.state.anchor
    val byDay = remember(board.events, first, last, board.state.zone) { board.eventsByDay(first, last) }
    val startHour = board.settings.view.dayStartHour
    val scroll = rememberScrollState(initial = with(LocalDensity.current) { (HOUR_HEIGHT * startHour).roundToPx() })
    RevealOpenEvent(board, days, scroll)
    Column(modifier) {
        DayNames(days = days, board = board, scroll = scroll, onAction = onAction)
        AllDayRow(days = days, byDay = byDay, board = board, onAction = onAction)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().risoVerticalScroll(scroll, paging = paging)) {
                HourLabels(board)
                days.forEach { day ->
                    DayColumn(
                        day = day,
                        events = byDay[day].orEmpty(),
                        board = board,
                        onAction = onAction,
                        modifier = Modifier.weight(1f).height(HOUR_HEIGHT * HOURS_IN_DAY),
                    )
                }
            }
            PageDown(scroll, Modifier.align(Alignment.BottomStart))
        }
    }
}

// Page up sits at the top of the hour labels and page down at their foot, so neither costs the timeline room.
@Composable
private fun PageDown(scroll: ScrollState, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    Box(modifier.width(GUTTER_WIDTH).background(RisoTheme.colors.background), contentAlignment = Alignment.Center) {
        RisoIconButton(
            onClick = { scope.launch { scroll.page(isForward = true) } },
            contentDescription = stringResource(R.string.next_page),
        ) { RisoGlyph(RisoGlyphs.ArrowDown) }
    }
}

// Scrolls the timeline, without animation, until the event that was just opened is in view.
@Composable
private fun RevealOpenEvent(board: Board, days: List<LocalDate>, scroll: ScrollState) {
    val open = board.state.selected
    val hour = with(LocalDensity.current) { HOUR_HEIGHT.toPx() }
    LaunchedEffect(open?.eventId, open?.begin) {
        val slot = days.firstNotNullOfOrNull { day -> open?.slotOn(day, board.state.zone) }
        if (slot != null) {
            val top = slot.start * hour / MINUTES_IN_HOUR
            val isInView = top >= scroll.value && top + hour <= scroll.value + scroll.viewportSize
            if (!isInView) scroll.scrollTo((top - hour).toInt().coerceAtLeast(0))
        }
    }
}

@Composable
private fun DayNames(days: List<LocalDate>, board: Board, scroll: ScrollState, onAction: (CalendarAction) -> Unit) {
    val scope = rememberCoroutineScope()
    val colors = RisoTheme.colors
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(GUTTER_WIDTH), contentAlignment = Alignment.Center) {
            RisoIconButton(
                onClick = { scope.launch { scroll.page(isForward = false) } },
                contentDescription = stringResource(R.string.previous_page),
            ) { RisoGlyph(RisoGlyphs.ArrowUp) }
        }
        days.forEach { day ->
            val isToday = day == board.state.today
            val isSelected = day == board.state.selectedDay
            val description = board.formats.full.format(day)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = RisoTheme.layout.minimumTouchTarget)
                    .drawBehind {
                        val y = size.height - UNDERLINE.toPx() / 2
                        val end = Offset(size.width, y)
                        val width = UNDERLINE.toPx()
                        if (isSelected) {
                            drawLine(
                                color = colors.content,
                                start = Offset(0f, y),
                                end = end,
                                strokeWidth = width,
                            )
                        }
                    }
                    .semantics { contentDescription = description }
                    .tappable { onAction(Nav.Day(day)) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = day.dayOfWeek.getDisplayName(TextStyle.SHORT, board.formats.locale),
                    style = RisoTheme.typography.supporting,
                    maxLines = 1,
                )
                Text(
                    text = day.dayOfMonth.toString(),
                    modifier = Modifier
                        .background(if (isToday) colors.content else Color.Transparent)
                        .sizeIn(minWidth = DAY_NUMBER_SIZE)
                        .padding(horizontal = CELL_PADDING * 2),
                    color = if (isToday) colors.background else colors.content,
                    style = RisoTheme.typography.label,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }
        }
    }
}

private val UNDERLINE = 4.dp

@Composable
private fun AllDayRow(
    days: List<LocalDate>,
    byDay: Map<LocalDate, List<EventInstance>>,
    board: Board,
    onAction: (CalendarAction) -> Unit,
) {
    val outline = RisoTheme.colors.outline
    val hairline = RisoTheme.borders.standard
    Row(
        modifier = Modifier.fillMaxWidth().drawBehind {
            val y = size.height - hairline.toPx() / 2
            drawLine(color = outline, start = Offset(0f, y), end = Offset(size.width, y), strokeWidth = hairline.toPx())
        },
    ) {
        Spacer(Modifier.width(GUTTER_WIDTH))
        days.forEach { day ->
            val events = byDay[day].orEmpty().filter { it.isAllDay }
            Column(Modifier.weight(1f).padding(CELL_PADDING)) {
                events.take(MAX_ALL_DAY).forEach { event ->
                    EventBlock(event = event, board = board, onAction = onAction, modifier = Modifier.fillMaxWidth())
                }
                val hidden = events.size - MAX_ALL_DAY
                if (hidden > 0) Text(stringResource(R.string.more, hidden), style = RisoTheme.typography.supporting)
            }
        }
    }
}
