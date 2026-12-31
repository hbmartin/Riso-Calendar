package me.haroldmartin.risocalendar.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import me.haroldmartin.riso.RisoColors
import me.haroldmartin.riso.RisoLayoutTokens
import me.haroldmartin.riso.RisoTheme

// A calendar fills the window, so it keeps less room at the edges and between the panes than a page of text does.
private val LAYOUT = RisoLayoutTokens(screenPadding = 16.dp, paneGap = 16.dp)

/** The library's theme in [colors], with the app's own spacing around and between its panes. */
@Composable
internal fun AppTheme(colors: RisoColors, content: @Composable () -> Unit) {
    RisoTheme(colors = colors, layout = LAYOUT, content = content)
}
