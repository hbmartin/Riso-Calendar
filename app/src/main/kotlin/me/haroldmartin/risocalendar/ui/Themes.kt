package me.haroldmartin.risocalendar.ui

import androidx.compose.runtime.Composable
import me.haroldmartin.riso.RisoLayoutTokens
import me.haroldmartin.riso.RisoTheme

/**
 * Shows [content] in the current theme with another [layout]. The library caps a single pane at reading width,
 * which suits text. A calendar or a two-column form wants more of the window.
 */
@Composable
internal fun WithLayout(layout: RisoLayoutTokens, content: @Composable () -> Unit) {
    RisoTheme(
        colors = RisoTheme.colors,
        typography = RisoTheme.typography,
        spacing = RisoTheme.spacing,
        borders = RisoTheme.borders,
        shapes = RisoTheme.shapes,
        layout = layout,
        fields = RisoTheme.fields,
        content = content,
    )
}
