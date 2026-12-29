package me.haroldmartin.risocalendar.ui

import androidx.compose.foundation.clickable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import me.haroldmartin.riso.RisoTheme

// Two bands, so the ring shows on paper, on ink and on a calendar color alike.
private fun ContentDrawScope.ring(outer: Color, inner: Color, band: Float) {
    listOf(outer to band / 2, inner to band + band / 2).forEach { (color, inset) ->
        drawRect(
            color = color,
            topLeft = Offset(inset, inset),
            size = Size(size.width - inset * 2, size.height - inset * 2),
            style = Stroke(band),
        )
    }
}

/**
 * Makes a cell tappable without a ripple, which would smear on e-ink, and draws a still ring while it holds
 * keyboard focus.
 */
@Composable
internal fun Modifier.tappable(enabled: Boolean = true, role: Role? = Role.Button, onClick: () -> Unit): Modifier {
    var isFocused by remember { mutableStateOf(false) }
    val outer = RisoTheme.colors.content
    val inner = RisoTheme.colors.background
    val band = RisoTheme.borders.strong
    return onFocusChanged { isFocused = it.isFocused }
        .drawWithContent {
            drawContent()
            if (isFocused) ring(outer = outer, inner = inner, band = band.toPx())
        }
        .clickable(interactionSource = null, indication = null, enabled = enabled, role = role, onClick = onClick)
}
