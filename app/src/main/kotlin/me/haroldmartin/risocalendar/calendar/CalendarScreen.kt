package me.haroldmartin.risocalendar.calendar

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import me.haroldmartin.riso.RisoButton
import me.haroldmartin.riso.RisoFloatingActionButton
import me.haroldmartin.riso.RisoGlyph
import me.haroldmartin.riso.RisoGlyphKind
import me.haroldmartin.riso.RisoIconButton
import me.haroldmartin.riso.RisoLayoutMode
import me.haroldmartin.riso.RisoScaffold
import me.haroldmartin.riso.RisoSegmentedControl
import me.haroldmartin.riso.RisoTheme
import me.haroldmartin.riso.RisoTopBar
import me.haroldmartin.risocalendar.R
import me.haroldmartin.risocalendar.settings.ViewMode
import me.haroldmartin.risocalendar.settings.label

// The calendar's share of the window beside the side pane and above it. It gives up some of the usual two thirds where
// that keeps the side pane's tabs on one line. In a short window it gives up more, because stacked tabs would leave the
// list below them no room.
private const val WIDE_SHARE = 2f / 3
private const val WIDE_SHARE_MIN = 0.6f
private const val SHORT_SHARE_MIN = 0.4f
private const val TALL_SHARE = 0.55f
private val TABS_WIDTH = 360.dp
private val SHORT_HEIGHT = 480.dp

// The view toggle's width, and the window width below which it takes a line of its own together with Today.
private val TOGGLE_WIDTH = 336.dp
private val ONE_LINE_WIDTH = 840.dp

/**
 * The calendar with its side pane: on the right third of a window that is wider than it is tall, and below the
 * calendar in a taller one. The bars above and below them are the same either way.
 */
@Composable
internal fun CalendarScreen(board: Board, links: ScreenLinks, modifier: Modifier = Modifier) {
    val state = board.state
    // Until access is granted and a calendar exists there is nothing to search and nowhere to put an event.
    val isReady = state.access == Access.Granted && (!state.isLoaded || state.calendars.isNotEmpty())
    val window = LocalWindowInfo.current.containerDpSize
    val isWide = window.width > window.height
    BackHandler(enabled = state.search != null) { links.onAction(Find.Close) }
    BackHandler(enabled = state.selected != null) { links.onAction(Pick.Close) }
    RisoScaffold(
        primaryPane = {
            when {
                isReady -> CalendarPane(board, links)
                state.access == Access.Denied -> AccessPrompt(links.platform)
                state.access == Access.Granted -> NoCalendars(links)
            }
        },
        modifier = modifier,
        layoutMode = if (isWide) RisoLayoutMode.TwoPane else RisoLayoutMode.Stacked,
        scrollPanes = !isReady,
        paging = links.paging,
        topBar = { if (isReady) CalendarBar(board, links.onAction) },
        bottomBar = { BottomBar(links, isReady) },
        primaryPaneFraction = if (isWide) wideShare(window) else TALL_SHARE,
        maxContentWidth = if (isReady) Dp.Infinity else Dp.Unspecified,
        secondaryPane = if (isReady) ({ SidePane(board, links) }) else null,
    )
    state.prompt?.let { PromptDialog(it, links.onAction) }
}

private fun wideShare(window: DpSize): Float {
    val least = if (window.height < SHORT_HEIGHT) SHORT_SHARE_MIN else WIDE_SHARE_MIN
    return (1 - TABS_WIDTH / window.width).coerceIn(least, WIDE_SHARE)
}

@Composable
private fun CalendarPane(board: Board, links: ScreenLinks, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().testTag(TAG_CALENDAR)) {
        when (board.mode) {
            ViewMode.Week -> WeekView(board, links)
            ViewMode.Month -> MonthView(board, links.onAction)
            ViewMode.Year -> YearView(board, links.onAction)
        }
    }
}

// The period's name, previous and next, the view toggle and, at the end of the toggle's line, Today.
@Composable
private fun CalendarBar(board: Board, onAction: (CalendarAction) -> Unit, modifier: Modifier = Modifier) {
    val scale = LocalDensity.current.fontScale
    BoxWithConstraints(modifier.testTag(TAG_BAR)) {
        val hasOneLine = maxWidth >= ONE_LINE_WIDTH * scale
        Column(verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small)) {
            RisoTopBar(title = board.periodTitle()) {
                RisoIconButton(
                    onClick = { onAction(Nav.Step(isForward = false)) },
                    contentDescription = stringResource(R.string.previous),
                ) { RisoGlyph(RisoGlyphKind.ArrowBack) }
                RisoIconButton(
                    onClick = { onAction(Nav.Step(isForward = true)) },
                    contentDescription = stringResource(R.string.next),
                ) { RisoGlyph(RisoGlyphKind.ArrowForward) }
                if (hasOneLine) ModeActions(board.mode, onAction, Modifier.widthIn(max = TOGGLE_WIDTH * scale))
            }
            if (!hasOneLine) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
                    verticalAlignment = Alignment.CenterVertically,
                ) { ModeActions(board.mode, onAction, Modifier.weight(1f)) }
            }
        }
    }
}

// The view toggle, sized by [modifier], and Today.
@Composable
private fun RowScope.ModeActions(
    mode: ViewMode,
    onAction: (CalendarAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    RisoSegmentedControl(
        options = ViewMode.entries,
        selected = mode,
        onSelectionChange = { onAction(Nav.Mode(it)) },
        modifier = modifier,
    ) { stringResource(it.label()) }
    // Padded like the toggle's segments, which leaves them just enough room on the narrowest readers.
    RisoButton(
        onClick = { onAction(Nav.Today) },
        contentPadding = PaddingValues(RisoTheme.spacing.small),
    ) { Text(stringResource(R.string.today)) }
}

// Search and Settings at the start, the new event button at the end or, when large text leaves no room, below them.
@Composable
private fun BottomBar(links: ScreenLinks, isReady: Boolean, modifier: Modifier = Modifier) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small)) {
            if (isReady) RisoButton(onClick = { links.onAction(Find.Open) }) { Text(stringResource(R.string.search)) }
            RisoButton(onClick = links.onSettings) { Text(stringResource(R.string.settings)) }
        }
        if (isReady) {
            RisoFloatingActionButton(onClick = { links.onAction(Write.New()) }) {
                Text(stringResource(R.string.new_event))
            }
        }
    }
}
