package me.haroldmartin.risocalendar.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import me.haroldmartin.riso.RisoSegmentedControl
import me.haroldmartin.riso.RisoTheme
import me.haroldmartin.risocalendar.R

/**
 * The pane beside or below the calendar view. It lists the agenda, the calendars or the invitations, and gives
 * way to an event's detail or to search while one of those is open.
 */
@Composable
internal fun SidePane(board: Board, links: ScreenLinks, modifier: Modifier = Modifier) {
    val state = board.state
    Column(
        modifier = modifier.fillMaxSize().testTag(TAG_SIDE),
        verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
    ) {
        // The editor covers this pane, so while it is open it shows by itself that saving failed.
        val notice = state.notice?.takeIf { it != Notice.SaveFailed || state.editor == null }
        notice?.let { NoticeBanner(it, links.onAction) }
        when {
            state.selected != null -> DetailPane(event = state.selected, board = board, links = links)
            state.search != null -> SearchPane(search = state.search, board = board, links = links)
            else -> TabPane(board, links)
        }
    }
}

@Composable
private fun ColumnScope.TabPane(board: Board, links: ScreenLinks) {
    RisoSegmentedControl(
        options = PaneTab.entries,
        selected = board.state.tab,
        onSelectionChange = { links.onAction(Nav.Tab(it)) },
        modifier = Modifier.fillMaxWidth(),
    ) { tab ->
        when (tab) {
            PaneTab.Agenda -> stringResource(R.string.agenda)
            PaneTab.Calendars -> stringResource(R.string.calendars)
            PaneTab.Invites -> inviteTitle(board.invites.size)
        }
    }
    when (board.state.tab) {
        PaneTab.Agenda -> AgendaPane(board, links)
        PaneTab.Calendars -> CalendarsPane(board, links)
        PaneTab.Invites -> InvitesPane(board, links)
    }
}
