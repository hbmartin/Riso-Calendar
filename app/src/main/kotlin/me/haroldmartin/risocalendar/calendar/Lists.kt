package me.haroldmartin.risocalendar.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import me.haroldmartin.riso.RisoEmptyState
import me.haroldmartin.riso.RisoGlyph
import me.haroldmartin.riso.RisoGlyphKind
import me.haroldmartin.riso.RisoIconButton
import me.haroldmartin.riso.RisoPagedScroll
import me.haroldmartin.riso.RisoSectionHeading
import me.haroldmartin.riso.RisoTextField
import me.haroldmartin.riso.RisoTheme
import me.haroldmartin.risocalendar.R
import me.haroldmartin.risocalendar.data.EventInstance
import me.haroldmartin.risocalendar.data.firstDay
import java.time.LocalDate

/** The next events from the selected day on, grouped by day. */
@Composable
internal fun ColumnScope.AgendaPane(board: Board, links: ScreenLinks) {
    val zone = board.state.zone
    val from = board.state.selectedDay
    val days = remember(board.agenda, from, zone) { board.agenda.groupBy { maxOf(it.firstDay(zone), from) } }
    if (days.isEmpty()) {
        if (board.state.isLoaded) RisoEmptyState(stringResource(R.string.no_events), Modifier.weight(1f))
    } else {
        RisoPagedScroll(modifier = Modifier.weight(1f), paging = links.paging) {
            days.forEach { (day, events) ->
                RisoSectionHeading(dayName(day, board))
                events.forEach { event -> EventRow(event, board, links.onAction) }
            }
        }
    }
}

/** Invitations that still need an answer. */
@Composable
internal fun ColumnScope.InvitesPane(board: Board, links: ScreenLinks) {
    val message = stringResource(R.string.no_invites).takeIf { board.state.isLoaded }
    DatedList(events = board.invites, emptyMessage = message, board = board, links = links)
}

/** A search box and what it finds. Back, on screen or on the device, returns to the list that was showing. */
@Composable
internal fun ColumnScope.SearchPane(search: SearchState, board: Board, links: ScreenLinks) {
    val message = stringResource(R.string.no_results).takeIf { search.query.isNotBlank() }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
        verticalAlignment = Alignment.Bottom,
    ) {
        BackButton(onClick = { links.onAction(Find.Close) })
        RisoTextField(
            value = search.query,
            onValueChange = { links.onAction(Find.Query(it)) },
            modifier = Modifier.weight(1f),
            label = stringResource(R.string.search),
            lineLimits = TextFieldLineLimits.SingleLine,
        )
    }
    DatedList(events = search.results, emptyMessage = message, board = board, links = links)
}

// Events in one run, each with its own day. An empty list says so once there is something to say.
@Composable
private fun ColumnScope.DatedList(
    events: List<EventInstance>,
    emptyMessage: String?,
    board: Board,
    links: ScreenLinks,
) {
    if (events.isEmpty()) {
        if (emptyMessage != null) RisoEmptyState(emptyMessage, Modifier.weight(1f))
    } else {
        RisoPagedScroll(modifier = Modifier.weight(1f), paging = links.paging) {
            events.forEach { event ->
                EventRow(event = event, board = board, onAction = links.onAction, isDated = true)
            }
        }
    }
}

/** Leaves the detail or the search for the list behind it. */
@Composable
internal fun BackButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    RisoIconButton(onClick = onClick, contentDescription = stringResource(R.string.back), modifier = modifier) {
        RisoGlyph(RisoGlyphKind.ArrowBack)
    }
}

/** "Invites", with how many are waiting when there are any. */
@Composable
@ReadOnlyComposable
internal fun inviteTitle(count: Int): String {
    val name = stringResource(R.string.invites)
    return if (count > 0) stringResource(R.string.counted, name, count) else name
}

// Today and tomorrow are called by name.
@Composable
@ReadOnlyComposable
private fun dayName(day: LocalDate, board: Board): String {
    val date = board.formats.weekday.format(day)
    return when (day) {
        board.state.today -> stringResource(R.string.today_date, date)
        board.state.today.plusDays(1) -> stringResource(R.string.tomorrow_date, date)
        else -> date
    }
}
