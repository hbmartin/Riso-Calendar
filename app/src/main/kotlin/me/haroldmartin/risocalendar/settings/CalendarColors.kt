package me.haroldmartin.risocalendar.settings

import androidx.compose.ui.graphics.toArgb
import me.haroldmartin.riso.RisoPaletteColor
import me.haroldmartin.risocalendar.data.CalendarInfo

private const val RED_SHIFT = 16
private const val GREEN_SHIFT = 8
private const val CHANNEL = 0xFF

private fun distance(first: Int, second: Int): Int = listOf(RED_SHIFT, GREEN_SHIFT, 0).sumOf { shift ->
    val gap = (first shr shift and CHANNEL) - (second shr shift and CHANNEL)
    gap * gap
}

/** The palette color that looks most like [argb]. White is left out because it vanishes on paper. */
internal fun nearestPaletteColor(argb: Int): RisoPaletteColor = RisoPaletteColor.entries
    .filter { it != RisoPaletteColor.White }
    .minByOrNull { distance(it.color.toArgb(), argb) }
    ?: RisoPaletteColor.Black

/** The color chosen for [calendar], or the palette color closest to the one its account gave it. */
internal fun Settings.colorOf(calendar: CalendarInfo): RisoPaletteColor =
    colors[calendar.id] ?: nearestPaletteColor(calendar.color)
