package me.haroldmartin.risocalendar.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import me.haroldmartin.riso.RisoTheme

/**
 * A row of joined choices with the chosen one printed in reverse, so the choice reads on a screen without color.
 * A wide toggle shares its width evenly; otherwise each choice is as wide as its label.
 */
@Composable
internal fun <T> SegmentedToggle(
    options: List<Pair<String, T>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    isWide: Boolean = false,
) {
    val shape = RisoTheme.shapes.control
    Row(
        modifier = modifier
            .selectableGroup()
            .clip(shape)
            .border(RisoTheme.borders.strong, RisoTheme.colors.outline, shape),
    ) {
        options.forEach { (label, value) ->
            Segment(label = label, isSelected = value == selected, isWide = isWide) { onSelect(value) }
        }
    }
}

@Composable
private fun RowScope.Segment(label: String, isSelected: Boolean, isWide: Boolean, onClick: () -> Unit) {
    val colors = RisoTheme.colors
    val width = if (isWide) Modifier.weight(1f) else Modifier
    Box(
        modifier = width
            .heightIn(min = RisoTheme.layout.minimumTouchTarget)
            .background(if (isSelected) colors.content else colors.background)
            .semantics { selected = isSelected }
            .tappable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = RisoTheme.spacing.medium, vertical = RisoTheme.spacing.small),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (isSelected) colors.background else colors.content,
            style = RisoTheme.typography.label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
