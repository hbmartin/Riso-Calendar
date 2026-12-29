package me.haroldmartin.risocalendar.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import me.haroldmartin.riso.RisoTheme
import me.haroldmartin.risocalendar.R
import me.haroldmartin.risocalendar.ui.SegmentedToggle

/**
 * The pane beside or below the calendar view. It lists the agenda, the calendars or the invitations, and gives
 * way to an event's detail or to search while one of those is open. Without an invites tab, invitations are
 * expected to have a place of their own on screen.
 */
@Composable
internal fun SidePane(board: Board, links: ScreenLinks, hasInvitesTab: Boolean, modifier: Modifier = Modifier) {
    val state = board.state
    val open = state.selected
    val search = state.search
    Column(modifier, verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small)) {
        // The editor covers this pane, so while it is open it shows by itself that saving failed.
        val notice = state.notice?.takeIf { it != Notice.SaveFailed || state.editor == null }
        notice?.let { NoticeLine(it, links.onAction) }
        when {
            open != null -> DetailPane(event = open, board = board, links = links, modifier = Modifier.weight(1f))
            search != null -> SearchPane(board = board, search = search, links = links, modifier = Modifier.weight(1f))
            else -> Lists(board = board, links = links, hasInvitesTab = hasInvitesTab, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun Lists(board: Board, links: ScreenLinks, hasInvitesTab: Boolean, modifier: Modifier = Modifier) {
    val tab = board.state.tab.takeIf { hasInvitesTab || it != PaneTab.Invites } ?: PaneTab.Agenda
    val tabs = PaneTab.entries.filter { hasInvitesTab || it != PaneTab.Invites }
    val labels = tabs.map { choice ->
        when (choice) {
            PaneTab.Agenda -> stringResource(R.string.agenda)
            PaneTab.Calendars -> stringResource(R.string.calendars)
            PaneTab.Invites -> inviteTitle(board.invites.size)
        } to choice
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small)) {
        SegmentedToggle(
            options = labels,
            selected = tab,
            onSelect = { links.onAction(Nav.Tab(it)) },
            modifier = Modifier.fillMaxWidth(),
            isWide = true,
        )
        val fill = Modifier.weight(1f)
        when (tab) {
            PaneTab.Agenda -> {
                AgendaPane(board = board, paging = links.paging, onAction = links.onAction, modifier = fill)
            }
            PaneTab.Calendars -> {
                CalendarsPane(board, links, fill)
            }
            PaneTab.Invites -> {
                InvitesPane(board = board, paging = links.paging, onAction = links.onAction, modifier = fill)
            }
        }
    }
}
