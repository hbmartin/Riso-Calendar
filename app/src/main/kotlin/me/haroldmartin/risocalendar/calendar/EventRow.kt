package me.haroldmartin.risocalendar.calendar

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import me.haroldmartin.riso.RisoListItem
import me.haroldmartin.risocalendar.R
import me.haroldmartin.risocalendar.data.EventInstance
import me.haroldmartin.risocalendar.data.Rsvp
import me.haroldmartin.risocalendar.data.firstDay
import me.haroldmartin.risocalendar.ui.CalendarMark
import me.haroldmartin.risocalendar.ui.hours

private const val SEPARATOR = " · "

/**
 * The title of [event] wherever it is listed: never blank, and struck through once the event is declined. A flagged
 * title starts with a question mark while the event waits for an answer.
 */
@Composable
@ReadOnlyComposable
internal fun titleOf(event: EventInstance, isFlagged: Boolean = false): AnnotatedString {
    val title = event.title.ifBlank { stringResource(R.string.no_title) }
    val isWaiting = event.rsvp == Rsvp.Invited || event.rsvp == Rsvp.Tentative
    return AnnotatedString(
        text = if (isFlagged && isWaiting) stringResource(R.string.unanswered, title) else title,
        spanStyle = SpanStyle(textDecoration = TextDecoration.LineThrough.takeIf { event.rsvp == Rsvp.Declined }),
    )
}

/** When an event happens, and where, on one line. A dated line starts with the day. */
@Composable
@ReadOnlyComposable
internal fun Board.whenLine(event: EventInstance, isDated: Boolean): String = listOfNotNull(
    formats.weekday.format(event.firstDay(state.zone)).takeIf { isDated },
    formats.hours(event, state.zone) ?: stringResource(R.string.all_day),
    event.location.takeIf { it.isNotBlank() },
).joinToString(SEPARATOR)

/** One event in a list. Tapping it opens it and turns the calendar to it. */
@Composable
internal fun EventRow(
    event: EventInstance,
    board: Board,
    onAction: (CalendarAction) -> Unit,
    modifier: Modifier = Modifier,
    isDated: Boolean = false,
) {
    RisoListItem(
        title = { Text(text = titleOf(event), maxLines = 2, overflow = TextOverflow.Ellipsis) },
        modifier = modifier,
        onClick = { onAction(Pick.Open(event)) },
        supporting = { Text(text = board.whenLine(event, isDated), maxLines = 2, overflow = TextOverflow.Ellipsis) },
        leading = { CalendarMark(board.look(event)) },
    )
}
