package me.haroldmartin.risocalendar.calendar

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import me.haroldmartin.riso.RisoButton
import me.haroldmartin.riso.RisoPaging
import me.haroldmartin.riso.RisoTextField
import me.haroldmartin.risocalendar.R
import me.haroldmartin.risocalendar.data.firstDay
import me.haroldmartin.risocalendar.ui.PagedColumn

/** The next events from the selected day on, grouped by day. */
@Composable
internal fun AgendaPane(
    board: Board,
    paging: RisoPaging,
    onAction: (CalendarAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val zone = board.state.zone
    val from = board.state.selectedDay
    val days = remember(board.agenda, from, zone) { board.agenda.groupBy { maxOf(it.firstDay(zone), from) } }
    PagedColumn(paging = paging, modifier = modifier) {
        if (days.isEmpty() && board.state.isLoaded) EmptyNote(stringResource(R.string.no_events))
        days.forEach { (day, events) ->
            DayHeading(day, board)
            events.forEach { event -> EventRow(event, board, onAction) }
        }
    }
}

/** Invitations that still need an answer. The heading is for where no tab already names the list. */
@Composable
internal fun InvitesPane(
    board: Board,
    paging: RisoPaging,
    onAction: (CalendarAction) -> Unit,
    modifier: Modifier = Modifier,
    hasHeading: Boolean = false,
) {
    Column(modifier) {
        if (hasHeading) PaneHeading(inviteTitle(board.invites.size))
        PagedColumn(paging = paging, modifier = Modifier.weight(1f)) {
            if (board.invites.isEmpty() && board.state.isLoaded) EmptyNote(stringResource(R.string.no_invites))
            board.invites.forEach { event ->
                EventRow(event = event, board = board, onAction = onAction, isDated = true)
            }
        }
    }
}

/** "Invites", with how many are waiting when there are any. */
@Composable
@ReadOnlyComposable
internal fun inviteTitle(count: Int): String {
    val name = stringResource(R.string.invites)
    return if (count > 0) stringResource(R.string.counted, name, count) else name
}

/** A search box and what it finds. Back, on screen or on the device, returns to the list that was showing. */
@Composable
internal fun SearchPane(
    board: Board,
    search: SearchState,
    links: ScreenLinks,
    modifier: Modifier = Modifier,
) {
    val field = rememberTextFieldState(search.query)
    val onAction by rememberUpdatedState(links.onAction)
    LaunchedEffect(field) {
        snapshotFlow { field.text.toString() }.collect { onAction(Find.Query(it)) }
    }
    Column(modifier) {
        RisoButton(onClick = { links.onAction(Find.Close) }) { Text(stringResource(R.string.back)) }
        RisoTextField(state = field, modifier = Modifier.fillMaxWidth(), label = stringResource(R.string.search))
        PagedColumn(paging = links.paging, modifier = Modifier.weight(1f)) {
            if (search.query.isNotBlank() && search.results.isEmpty()) EmptyNote(stringResource(R.string.no_results))
            search.results.forEach { event ->
                EventRow(event = event, board = board, onAction = links.onAction, isDated = true)
            }
        }
    }
}
