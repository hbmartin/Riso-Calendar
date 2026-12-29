package me.haroldmartin.risocalendar.calendar

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.haroldmartin.riso.RisoButton
import me.haroldmartin.riso.RisoFloatingActionButton
import me.haroldmartin.riso.RisoScaffold
import me.haroldmartin.riso.RisoTheme
import me.haroldmartin.risocalendar.R
import me.haroldmartin.risocalendar.settings.ViewMode
import me.haroldmartin.risocalendar.ui.WithLayout

private val COMPACT_WIDTH = 600.dp
private val COMPACT_PADDING = 12.dp
private val ROOMY_PADDING = 20.dp

/**
 * The calendar with its side pane. A window wider than it is tall puts the side pane on the left third and the
 * calendar on the right two thirds. A taller window puts the calendar on the top half, with the side pane and
 * the invitations sharing the bottom half. The bar at the bottom is the same either way.
 */
@Composable
internal fun CalendarScreen(board: Board, links: ScreenLinks, modifier: Modifier = Modifier) {
    val state = board.state
    BackHandler(enabled = state.search != null) { links.onAction(Find.Close) }
    BackHandler(enabled = state.selected != null) { links.onAction(Pick.Close) }
    BoxWithConstraints(modifier.fillMaxSize()) {
        FullWidthTheme(padding = if (maxWidth < COMPACT_WIDTH) COMPACT_PADDING else ROOMY_PADDING) {
            RisoScaffold(
                scrollPanes = false,
                paging = links.paging,
                floatingActionButton = { BottomBar(links, isReady = state.isUsable()) },
                primaryPane = { Panes(board, links) },
            )
        }
    }
    state.prompt?.let { PromptDialog(it, links.onAction) }
}

// The scaffold caps a single pane at reading width. A calendar wants the whole window.
@Composable
private fun FullWidthTheme(padding: Dp, content: @Composable () -> Unit) {
    val layout = RisoTheme.layout.copy(
        singlePaneMaxWidth = Dp.Infinity,
        dialogMaxWidth = Dp.Infinity,
        screenPadding = padding,
    )
    WithLayout(layout, content)
}

@Composable
private fun Panes(board: Board, links: ScreenLinks, modifier: Modifier = Modifier) {
    val state = board.state
    val gap = RisoTheme.spacing.medium
    BoxWithConstraints(modifier.fillMaxSize()) {
        val isWide = maxWidth > maxHeight
        when {
            state.access == Access.Unknown -> Unit
            state.access == Access.Denied -> AccessPrompt(links)
            !state.isUsable() -> NoCalendars(links)
            isWide -> Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                SidePane(
                    board = board,
                    links = links,
                    hasInvitesTab = true,
                    modifier = Modifier.weight(1f).testTag(TAG_SIDE),
                )
                Rule(Modifier.fillMaxHeight().width(RisoTheme.borders.strong))
                CalendarPane(board, links, Modifier.weight(2f).testTag(TAG_CALENDAR))
            }
            else -> Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                CalendarPane(board, links, Modifier.weight(1f).testTag(TAG_CALENDAR))
                Rule(Modifier.fillMaxWidth().height(RisoTheme.borders.strong))
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    SidePane(
                        board = board,
                        links = links,
                        hasInvitesTab = false,
                        modifier = Modifier.weight(1f).testTag(TAG_SIDE),
                    )
                    Rule(Modifier.fillMaxHeight().width(RisoTheme.borders.strong))
                    InvitesPane(
                        board = board,
                        paging = links.paging,
                        onAction = links.onAction,
                        modifier = Modifier.weight(1f).testTag(TAG_INVITES),
                        hasHeading = true,
                    )
                }
            }
        }
    }
}

@Composable
private fun Rule(modifier: Modifier = Modifier) {
    Box(modifier.background(RisoTheme.colors.outline))
}

@Composable
private fun CalendarPane(board: Board, links: ScreenLinks, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small)) {
        CalendarHeader(board, links.onAction)
        val fill = Modifier.weight(1f).fillMaxWidth()
        when (board.mode) {
            ViewMode.Week -> WeekView(board = board, paging = links.paging, onAction = links.onAction, modifier = fill)
            ViewMode.Month -> MonthView(board, links.onAction, fill)
            ViewMode.Year -> YearView(board, links.onAction, fill)
        }
    }
}

// Until access is granted and a calendar exists there is nothing to search and nowhere to put an event.
private fun CalendarState.isUsable(): Boolean = access == Access.Granted && (!isLoaded || calendars.isNotEmpty())

// Search and Settings on the left, the new event button on the right, in both orientations.
@Composable
private fun BottomBar(links: ScreenLinks, isReady: Boolean, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isReady) RisoButton(onClick = { links.onAction(Find.Open) }) { Text(stringResource(R.string.search)) }
        RisoButton(onClick = links.onSettings) { Text(stringResource(R.string.settings)) }
        Spacer(Modifier.weight(1f))
        if (isReady) {
            RisoFloatingActionButton(onClick = { links.onAction(Write.New()) }) {
                Text(stringResource(R.string.new_event))
            }
        }
    }
}
