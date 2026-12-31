package me.haroldmartin.risocalendar.calendar

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import me.haroldmartin.riso.RisoDayCell
import me.haroldmartin.riso.RisoGlyph
import me.haroldmartin.riso.RisoGlyphKind
import me.haroldmartin.riso.RisoIconButton
import me.haroldmartin.riso.RisoPageState
import me.haroldmartin.riso.RisoTheme
import me.haroldmartin.riso.rememberRisoPageState
import me.haroldmartin.riso.risoVerticalScroll
import me.haroldmartin.risocalendar.R
import me.haroldmartin.risocalendar.data.EventInstance
import me.haroldmartin.risocalendar.data.slotOn
import me.haroldmartin.risocalendar.data.weekOf
import java.time.LocalDate
import java.time.format.TextStyle

/** The height of one hour on the week timeline. */
internal val HOUR_HEIGHT = 56.dp

/** The width of the column that holds the hour labels and the page buttons. */
internal val GUTTER_WIDTH = 56.dp

internal const val HOURS_IN_DAY = 24
internal const val MINUTES_IN_HOUR = 60
private const val MAX_ALL_DAY = 2

/** Seven days side by side: all-day events on top, then a timeline that scrolls a page at a time. */
@Composable
internal fun WeekView(board: Board, links: ScreenLinks, modifier: Modifier = Modifier) {
    val days = remember(board.state.anchor, board.weekStart) { weekOf(board.state.anchor, board.weekStart) }
    val first = days.firstOrNull() ?: board.state.anchor
    val last = days.lastOrNull() ?: board.state.anchor
    val byDay = remember(board.events, first, last, board.state.zone) { board.eventsByDay(first, last) }
    val startHour = board.settings.view.dayStartHour
    val scroll = rememberScrollState(initial = with(LocalDensity.current) { (HOUR_HEIGHT * startHour).roundToPx() })
    val pages = rememberRisoPageState()
    RevealOpenEvent(board, days, scroll)
    Column(modifier.fillMaxSize()) {
        // Page up sits above the hour labels and page down at their foot, so neither costs the timeline room.
        Row(verticalAlignment = Alignment.CenterVertically) {
            PageButton(pages, isForward = false)
            DayNames(days = days, board = board, onAction = links.onAction, modifier = Modifier.weight(1f))
        }
        AllDayRow(days = days, byDay = byDay, board = board, onAction = links.onAction)
        HorizontalDivider(thickness = RisoTheme.borders.standard, color = RisoTheme.colors.outline)
        Box(Modifier.weight(1f)) {
            Row(Modifier.risoVerticalScroll(state = scroll, paging = links.paging, pageState = pages)) {
                HourLabels(board)
                days.forEach { day ->
                    DayColumn(
                        day = day,
                        events = byDay[day].orEmpty(),
                        board = board,
                        onAction = links.onAction,
                        modifier = Modifier.weight(1f).height(HOUR_HEIGHT * HOURS_IN_DAY),
                    )
                }
            }
            PageButton(pages, isForward = true, Modifier.align(Alignment.BottomStart))
        }
    }
}

@Composable
private fun PageButton(pages: RisoPageState, isForward: Boolean, modifier: Modifier = Modifier) {
    // Both look ready until the first layout is known. At most start hours they are, which spares e-ink a redraw.
    val isEnabled = pages.page?.let { if (isForward) it.hasNext else it.hasPrevious } ?: true
    Box(modifier.width(GUTTER_WIDTH).background(RisoTheme.colors.background), contentAlignment = Alignment.Center) {
        RisoIconButton(
            onClick = if (isForward) pages::nextPage else pages::previousPage,
            contentDescription = stringResource(if (isForward) R.string.next_page else R.string.previous_page),
            enabled = isEnabled,
        ) { RisoGlyph(if (isForward) RisoGlyphKind.ArrowDown else RisoGlyphKind.ArrowUp) }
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
private fun DayNames(
    days: List<LocalDate>,
    board: Board,
    onAction: (CalendarAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier.selectableGroup()) {
        days.forEach { day ->
            RisoDayCell(
                date = day,
                modifier = Modifier.weight(1f),
                onClick = { onAction(Nav.Day(day)) },
                selected = day == board.state.selectedDay,
                today = day == board.state.today,
            ) {
                // The cell already says its full date, weekday included.
                Text(
                    text = day.dayOfWeek.getDisplayName(TextStyle.SHORT, board.formats.locale),
                    modifier = Modifier.fillMaxWidth().clearAndSetSemantics { },
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    style = RisoTheme.typography.supporting,
                )
            }
        }
    }
}

@Composable
private fun AllDayRow(
    days: List<LocalDate>,
    byDay: Map<LocalDate, List<EventInstance>>,
    board: Board,
    onAction: (CalendarAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier.padding(start = GUTTER_WIDTH)) {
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
