package me.haroldmartin.risocalendar.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import me.haroldmartin.riso.RisoGlyph
import me.haroldmartin.riso.RisoGlyphs
import me.haroldmartin.riso.RisoIconButton
import me.haroldmartin.riso.RisoPaging
import me.haroldmartin.riso.RisoTheme
import me.haroldmartin.riso.risoVerticalScroll
import me.haroldmartin.risocalendar.R
import kotlinx.coroutines.launch

// Pages keep a sliver of the previous page in view, so the reader keeps their place.
private const val PAGE_SHARE = 0.9f

/** Jumps one page without animating, as e-ink wants. */
internal suspend fun ScrollState.page(isForward: Boolean) {
    val step = (viewportSize * PAGE_SHARE).toInt()
    scrollTo((value + if (isForward) step else -step).coerceIn(0, maxValue))
}

/**
 * A column that scrolls by pages, by touch, by the hardware page keys and by the two buttons that appear under
 * it once its content no longer fits. Whether it fits is settled during layout, so the buttons never pop in a
 * frame late and cost an e-ink screen a second redraw.
 */
@Composable
internal fun PagedColumn(
    paging: RisoPaging,
    modifier: Modifier = Modifier,
    state: ScrollState = rememberScrollState(),
    spacing: Arrangement.Vertical = Arrangement.Top,
    content: @Composable ColumnScope.() -> Unit,
) {
    Layout(
        content = {
            Column(
                modifier = Modifier.fillMaxWidth().risoVerticalScroll(state, paging = paging),
                verticalArrangement = spacing,
                content = content,
            )
            PageButtons(state)
        },
        modifier = modifier,
    ) { measurables, constraints ->
        val list = measurables.firstOrNull()
        val buttons = measurables.lastOrNull().takeIf { measurables.size > 1 }
        val wanted = list?.maxIntrinsicHeight(constraints.maxWidth) ?: 0
        val isOverflowing = constraints.hasBoundedHeight && wanted > constraints.maxHeight
        val bar = buttons.takeIf { isOverflowing }?.measure(constraints.copy(minWidth = 0, minHeight = 0))
        val barHeight = bar?.height ?: 0
        val room = if (constraints.hasBoundedHeight) constraints.maxHeight - barHeight else Constraints.Infinity
        val body = list?.measure(constraints.copy(minHeight = 0, maxHeight = room.coerceAtLeast(0)))
        val width = constraints.constrainWidth(body?.width ?: 0)
        val height = constraints.constrainHeight((body?.height ?: 0) + barHeight)
        layout(width, height) {
            body?.place(0, 0)
            bar?.place(0, height - barHeight)
        }
    }
}

/** The previous-page and next-page buttons for [state]. */
@Composable
internal fun PageButtons(state: ScrollState, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(
            RisoTheme.spacing.small,
            alignment = Alignment.End,
        ),
    ) {
        RisoIconButton(
            onClick = { scope.launch { state.page(isForward = false) } },
            contentDescription = stringResource(R.string.previous_page),
        ) { RisoGlyph(RisoGlyphs.ArrowUp) }
        RisoIconButton(
            onClick = { scope.launch { state.page(isForward = true) } },
            contentDescription = stringResource(R.string.next_page),
        ) { RisoGlyph(RisoGlyphs.ArrowDown) }
    }
}
