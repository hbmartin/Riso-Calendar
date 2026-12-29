package me.haroldmartin.risocalendar.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import me.haroldmartin.riso.RisoButton
import me.haroldmartin.riso.RisoGlyph
import me.haroldmartin.riso.RisoGlyphs
import me.haroldmartin.riso.RisoIconButton
import me.haroldmartin.riso.RisoTheme
import me.haroldmartin.risocalendar.R
import me.haroldmartin.risocalendar.settings.ViewMode
import me.haroldmartin.risocalendar.settings.label
import me.haroldmartin.risocalendar.ui.SegmentedToggle

// Below this width the title takes a line of its own so the toggle and Today stay full size.
private val ONE_LINE_WIDTH = 640.dp
private const val QUARTER_TURN = 90f

/** Previous and next, the period's name, the view toggle and, at the end of the same line, Today. */
@Composable
internal fun CalendarHeader(board: Board, onAction: (CalendarAction) -> Unit, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val gap = Arrangement.spacedBy(RisoTheme.spacing.small)
        // Large text needs the second line sooner.
        if (maxWidth < ONE_LINE_WIDTH * LocalDensity.current.fontScale) {
            Column(verticalArrangement = gap) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = gap) {
                    Steps(onAction)
                    PeriodTitle(board.periodTitle(), Modifier.weight(1f))
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = gap) {
                    ModeToggle(board.mode, onAction)
                    Spacer(Modifier.weight(1f))
                    TodayButton(onAction)
                }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = gap) {
                Steps(onAction)
                PeriodTitle(board.periodTitle(), Modifier.weight(1f))
                ModeToggle(board.mode, onAction)
                TodayButton(onAction)
            }
        }
    }
}

// The library has up and down arrows only, so they are turned to point along the reading direction.
@Composable
private fun Steps(onAction: (CalendarAction) -> Unit, modifier: Modifier = Modifier) {
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Row(modifier) {
        RisoIconButton(
            onClick = { onAction(Nav.Step(isForward = false)) },
            contentDescription = stringResource(R.string.previous),
        ) { RisoGlyph(RisoGlyphs.ArrowUp, Modifier.rotate(if (isRtl) QUARTER_TURN else -QUARTER_TURN)) }
        RisoIconButton(
            onClick = { onAction(Nav.Step(isForward = true)) },
            contentDescription = stringResource(R.string.next),
        ) { RisoGlyph(RisoGlyphs.ArrowUp, Modifier.rotate(if (isRtl) -QUARTER_TURN else QUARTER_TURN)) }
    }
}

@Composable
private fun PeriodTitle(title: String, modifier: Modifier = Modifier) {
    Text(
        text = title,
        modifier = modifier.semantics { heading() },
        style = RisoTheme.typography.title,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun ModeToggle(mode: ViewMode, onAction: (CalendarAction) -> Unit, modifier: Modifier = Modifier) {
    SegmentedToggle(
        options = ViewMode.entries.map { stringResource(it.label()) to it },
        selected = mode,
        onSelect = { onAction(Nav.Mode(it)) },
        modifier = modifier,
    )
}

@Composable
private fun TodayButton(onAction: (CalendarAction) -> Unit, modifier: Modifier = Modifier) {
    RisoButton(onClick = { onAction(Nav.Today) }, modifier = modifier) { Text(stringResource(R.string.today)) }
}
