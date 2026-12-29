package me.haroldmartin.risocalendar.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import me.haroldmartin.riso.RisoTheme
import me.haroldmartin.risocalendar.R
import me.haroldmartin.risocalendar.data.EventInstance
import me.haroldmartin.risocalendar.data.MINUTES_IN_DAY
import me.haroldmartin.risocalendar.data.Rsvp
import me.haroldmartin.risocalendar.data.TimeSlot
import me.haroldmartin.risocalendar.data.placeInColumns
import me.haroldmartin.risocalendar.data.slotOn
import me.haroldmartin.risocalendar.data.startAt
import me.haroldmartin.risocalendar.ui.CalendarMark
import me.haroldmartin.risocalendar.ui.hourLabel
import me.haroldmartin.risocalendar.ui.tappable
import java.time.LocalDate

private val BLOCK_MARK = 9.dp
private const val LEGIBLE_MINUTES = 30

// Blocks shorter than this have room for a title only.
private const val TIMED_MINUTES = 50

/** The hour names down the side of the week timeline. */
@Composable
internal fun HourLabels(board: Board, modifier: Modifier = Modifier) {
    Column(modifier.width(GUTTER_WIDTH)) {
        repeat(HOURS_IN_DAY) { hour ->
            Text(
                text = hourLabel(hour, board.formats.is24Hour),
                modifier = Modifier.height(HOUR_HEIGHT).fillMaxWidth().padding(end = CELL_PADDING * 2),
                color = RisoTheme.colors.disabled,
                style = RisoTheme.typography.supporting,
                textAlign = TextAlign.End,
                maxLines = 1,
            )
        }
    }
}

// A block is never shorter than one line of text, so even a five-minute event can be read and tapped.
private fun TimeSlot.legible(): TimeSlot {
    val start = minOf(start, MINUTES_IN_DAY - LEGIBLE_MINUTES)
    return TimeSlot(start = start, end = maxOf(end, start + LEGIBLE_MINUTES))
}

/** One day of the timeline, with overlapping events sharing its width. Tapping free space selects the day. */
@Composable
internal fun DayColumn(
    day: LocalDate,
    events: List<EventInstance>,
    board: Board,
    onAction: (CalendarAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val zone = board.state.zone
    val placed = remember(events, day, zone) {
        placeInColumns(events.mapNotNull { event -> event.slotOn(day, zone)?.let { event to it.legible() } })
    }
    val outline = RisoTheme.colors.outline
    val hairline = RisoTheme.borders.standard
    BoxWithConstraints(
        modifier = modifier
            .drawBehind {
                val width = hairline.toPx()
                drawLine(color = outline, start = Offset.Zero, end = Offset(0f, size.height), strokeWidth = width)
                repeat(HOURS_IN_DAY) { hour ->
                    val y = hour * HOUR_HEIGHT.toPx()
                    drawLine(color = outline, start = Offset(0f, y), end = Offset(size.width, y), strokeWidth = width)
                }
            }
            .tappable(role = null) { onAction(Nav.Day(day)) },
    ) {
        placed.forEach { item ->
            val width = maxWidth / item.columns
            val height = HOUR_HEIGHT * (item.slot.end - item.slot.start) / MINUTES_IN_HOUR
            EventBlock(
                event = item.item,
                board = board,
                onAction = onAction,
                modifier = Modifier
                    .offset(x = width * item.column, y = HOUR_HEIGHT * item.slot.start / MINUTES_IN_HOUR)
                    .size(width = width, height = height),
                isBrief = item.slot.end - item.slot.start < TIMED_MINUTES,
            )
        }
    }
}

/**
 * An event drawn as a block. Accepted events are filled with their calendar's color; invitations still waiting
 * for an answer stay outlined with a question mark, and declined ones are struck through.
 */
@Composable
internal fun EventBlock(
    event: EventInstance,
    board: Board,
    onAction: (CalendarAction) -> Unit,
    modifier: Modifier = Modifier,
    isBrief: Boolean = false,
) {
    val colors = RisoTheme.colors
    val look = board.look(event)
    val isSolid = event.rsvp == Rsvp.Accepted || event.rsvp == Rsvp.None
    val ink = if (isSolid) look.onColor else colors.content
    val frame = if (board.isOpen(event)) RisoTheme.borders.strong * 2 else RisoTheme.borders.standard
    Column(
        modifier = modifier
            .padding(1.dp)
            .background(if (isSolid) look.color else colors.background)
            .border(frame, colors.outline)
            .tappable { onAction(Pick.Open(event, isRevealed = false)) }
            .clipToBounds()
            .padding(horizontal = CELL_PADDING * 2, vertical = CELL_PADDING),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(CELL_PADDING * 2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(BLOCK_MARK)) { CalendarMark(look, size = BLOCK_MARK, outline = ink) }
            Text(text = blockTitle(event), color = ink, style = blockStyle(event), maxLines = 1, softWrap = false)
        }
        if (!event.isAllDay && !isBrief) {
            Text(
                text = board.formats.time.format(event.startAt(board.state.zone)),
                color = ink,
                style = RisoTheme.typography.supporting,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
@ReadOnlyComposable
private fun blockTitle(event: EventInstance): String {
    val title = event.title.ifBlank { stringResource(R.string.no_title) }
    val isWaiting = event.rsvp == Rsvp.Invited || event.rsvp == Rsvp.Tentative
    return if (isWaiting) stringResource(R.string.unanswered, title) else title
}

@Composable
@ReadOnlyComposable
private fun blockStyle(event: EventInstance): TextStyle = RisoTheme.typography.supporting.copy(
    fontWeight = FontWeight.Medium,
    textDecoration = if (event.rsvp == Rsvp.Declined) TextDecoration.LineThrough else TextDecoration.None,
)
