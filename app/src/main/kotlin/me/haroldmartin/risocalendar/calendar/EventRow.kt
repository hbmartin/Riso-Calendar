package me.haroldmartin.risocalendar.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.haroldmartin.riso.RisoTheme
import me.haroldmartin.risocalendar.R
import me.haroldmartin.risocalendar.data.EventInstance
import me.haroldmartin.risocalendar.data.Rsvp
import me.haroldmartin.risocalendar.data.firstDay
import me.haroldmartin.risocalendar.ui.CalendarMark
import me.haroldmartin.risocalendar.ui.hours
import me.haroldmartin.risocalendar.ui.tappable
import java.time.LocalDate

private val ROW_MARK = 14.dp
private const val SEPARATOR = " · "

/** When an event happens, and where, on one line. A dated line starts with the day. */
@Composable
@ReadOnlyComposable
internal fun Board.whenLine(event: EventInstance, isDated: Boolean): String = listOfNotNull(
    formats.weekday.format(event.firstDay(state.zone)).takeIf { isDated },
    formats.hours(event, state.zone) ?: stringResource(R.string.all_day),
    event.location.takeIf { it.isNotBlank() },
).joinToString(SEPARATOR)

/** One event in a list. The open event is printed in reverse. Tapping it opens it and turns the calendar to it. */
@Composable
internal fun EventRow(
    event: EventInstance,
    board: Board,
    onAction: (CalendarAction) -> Unit,
    modifier: Modifier = Modifier,
    isDated: Boolean = false,
) {
    val colors = RisoTheme.colors
    val isOpen = board.isOpen(event)
    val ink = if (isOpen) colors.background else colors.content
    val struck = if (event.rsvp == Rsvp.Declined) TextDecoration.LineThrough else TextDecoration.None
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = RisoTheme.layout.minimumTouchTarget)
            .background(if (isOpen) colors.content else Color.Transparent)
            .tappable { onAction(Pick.Open(event)) }
            .padding(horizontal = RisoTheme.spacing.small, vertical = RisoTheme.spacing.extraSmall),
        horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CalendarMark(board.look(event), size = ROW_MARK, outline = ink)
        Column(Modifier.weight(1f)) {
            Text(
                text = event.title.ifBlank { stringResource(R.string.no_title) },
                color = ink,
                style = RisoTheme.typography.label.copy(textDecoration = struck),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = board.whenLine(event, isDated),
                color = ink,
                style = RisoTheme.typography.supporting,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** The name of a day above its events, with today and tomorrow called by name. */
@Composable
internal fun DayHeading(day: LocalDate, board: Board, modifier: Modifier = Modifier) {
    val date = board.formats.weekday.format(day)
    val text = when (day) {
        board.state.today -> stringResource(R.string.today_date, date)
        board.state.today.plusDays(1) -> stringResource(R.string.tomorrow_date, date)
        else -> date
    }
    PaneHeading(text, modifier)
}

/** A ruled heading inside the side pane. */
@Composable
internal fun PaneHeading(text: String, modifier: Modifier = Modifier) {
    val outline = RisoTheme.colors.outline
    val rule = RisoTheme.borders.strong
    Text(
        text = text,
        modifier = modifier
            .fillMaxWidth()
            .semantics { heading() }
            .drawBehind {
                val y = size.height - rule.toPx() / 2
                drawLine(color = outline, start = Offset(0f, y), end = Offset(size.width, y), strokeWidth = rule.toPx())
            }
            .padding(top = RisoTheme.spacing.small, bottom = RisoTheme.spacing.extraSmall),
        style = RisoTheme.typography.label,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** A quiet line for a list with nothing in it. */
@Composable
internal fun EmptyNote(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier.padding(vertical = RisoTheme.spacing.medium),
        color = RisoTheme.colors.disabled,
        style = RisoTheme.typography.body,
    )
}
