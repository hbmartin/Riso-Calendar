package me.haroldmartin.risocalendar.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import me.haroldmartin.riso.RisoButton
import me.haroldmartin.riso.RisoTheme
import me.haroldmartin.risocalendar.R
import me.haroldmartin.risocalendar.data.Attendee
import me.haroldmartin.risocalendar.data.EventDetail
import me.haroldmartin.risocalendar.data.EventInstance
import me.haroldmartin.risocalendar.data.Rsvp
import me.haroldmartin.risocalendar.data.firstDay
import me.haroldmartin.risocalendar.data.parseRepeat
import me.haroldmartin.risocalendar.editor.repeatLabel
import me.haroldmartin.risocalendar.ui.CalendarMark
import me.haroldmartin.risocalendar.ui.PagedColumn
import me.haroldmartin.risocalendar.ui.SegmentedToggle
import me.haroldmartin.risocalendar.ui.days
import me.haroldmartin.risocalendar.ui.hours
import me.haroldmartin.risocalendar.ui.reminderLabel

/** One event in full, in place of the list it was opened from. Back returns to that list. */
@Composable
internal fun DetailPane(event: EventInstance, board: Board, links: ScreenLinks, modifier: Modifier = Modifier) {
    val detail = board.state.detail?.takeIf { it.instance == event }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small)) {
        RisoButton(onClick = { links.onAction(Pick.Close) }) { Text(stringResource(R.string.back)) }
        PagedColumn(
            paging = links.paging,
            modifier = Modifier.weight(1f),
            spacing = Arrangement.spacedBy(RisoTheme.spacing.small),
        ) {
            Summary(event, board)
            if (detail != null) {
                if (detail.isAnswerable) Answer(event.rsvp, links.onAction)
                Particulars(detail, board)
                if (detail.isEditable) Changes(links.onAction)
            }
        }
    }
}

@Composable
private fun ColumnScope.Summary(event: EventInstance, board: Board) {
    val look = board.look(event)
    val zone = board.state.zone
    Text(
        text = event.title.ifBlank { stringResource(R.string.no_title) },
        modifier = Modifier.semantics { heading() },
        style = RisoTheme.typography.title,
    )
    Text(board.formats.days(event, zone))
    Text(board.formats.hours(event, zone) ?: stringResource(R.string.all_day))
    if (event.location.isNotBlank()) Text(event.location)
    Row(
        horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CalendarMark(look)
        Text(look.name, style = RisoTheme.typography.supporting)
    }
}

// The answer goes back to the organizer the next time the calendar syncs.
@Composable
private fun ColumnScope.Answer(rsvp: Rsvp, onAction: (CalendarAction) -> Unit) {
    Text(stringResource(R.string.going), style = RisoTheme.typography.label)
    SegmentedToggle(
        options = listOf(
            stringResource(R.string.yes) to Rsvp.Accepted,
            stringResource(R.string.maybe) to Rsvp.Tentative,
            stringResource(R.string.no) to Rsvp.Declined,
        ),
        selected = rsvp,
        onSelect = { onAction(Pick.Answer(it)) },
        modifier = Modifier.fillMaxWidth(),
        isWide = true,
    )
}

@Composable
private fun ColumnScope.Particulars(detail: EventDetail, board: Board) {
    val zone = board.state.zone
    val repeat = parseRepeat(detail.rule, detail.instance.firstDay(zone), zone)
    if (detail.rule.isNotBlank()) Text(repeatLabel(repeat, board.formats))
    detail.reminders.sorted().forEach { minutes ->
        Text(stringResource(R.string.reminder_line, reminderLabel(minutes)), style = RisoTheme.typography.supporting)
    }
    if (detail.attendees.isNotEmpty()) {
        Text(stringResource(R.string.guests), style = RisoTheme.typography.label)
        detail.attendees.forEach { guest -> Text(guestLine(guest), style = RisoTheme.typography.supporting) }
    }
    if (detail.description.isNotBlank()) Text(detail.description)
}

@Composable
@ReadOnlyComposable
private fun guestLine(guest: Attendee): String {
    val answer = when (guest.rsvp) {
        Rsvp.Accepted -> R.string.yes
        Rsvp.Tentative -> R.string.maybe
        Rsvp.Declined -> R.string.no
        Rsvp.Invited, Rsvp.None -> R.string.no_answer
    }
    val name = guest.name.ifBlank { guest.email }
    val who = if (guest.isOrganizer) stringResource(R.string.organizer, name) else name
    return stringResource(R.string.guest_line, who, stringResource(answer))
}

@Composable
private fun Changes(onAction: (CalendarAction) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small)) {
        RisoButton(onClick = { onAction(Pick.Edit) }) { Text(stringResource(R.string.edit)) }
        RisoButton(onClick = { onAction(Pick.Delete) }) { Text(stringResource(R.string.delete)) }
    }
}
