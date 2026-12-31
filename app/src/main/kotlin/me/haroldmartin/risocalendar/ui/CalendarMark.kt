package me.haroldmartin.risocalendar.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.haroldmartin.riso.RisoPaletteColor
import me.haroldmartin.riso.RisoTheme

/** The outline that stands for a calendar where its color cannot be told apart. */
internal enum class MarkShape { Circle, Diamond, Square, TriangleUp, TriangleDown, Hexagon, Bar, Cross, Ring }

/** How one calendar is drawn: its fill, a readable text color on that fill, and its shape. */
internal data class CalendarLook(val color: Color, val onColor: Color, val shape: MarkShape, val name: String)

private const val HALF = 0.5f
private const val QUARTER = 0.25f
private const val THIRD = 1f / 3

/** Every palette color has its own shape, so a calendar keeps one mark however the screen renders its color. */
internal fun RisoPaletteColor.markShape(): MarkShape = when (this) {
    RisoPaletteColor.Red -> MarkShape.Circle
    RisoPaletteColor.Pink -> MarkShape.Diamond
    RisoPaletteColor.Purple -> MarkShape.Square
    RisoPaletteColor.Cyan -> MarkShape.TriangleUp
    RisoPaletteColor.Green -> MarkShape.TriangleDown
    RisoPaletteColor.Yellow -> MarkShape.Hexagon
    RisoPaletteColor.BlueGray -> MarkShape.Bar
    RisoPaletteColor.Black -> MarkShape.Cross
    RisoPaletteColor.White -> MarkShape.Ring
}

/** The look of a calendar named [name] that uses this palette color. */
internal fun RisoPaletteColor.look(name: String): CalendarLook = CalendarLook(
    color = color,
    onColor = contentColor,
    shape = markShape(),
    name = name,
)

private fun polygon(size: Size, points: List<Pair<Float, Float>>): Path = Path().apply {
    points.forEachIndexed { index, (x, y) ->
        if (index == 0) moveTo(x * size.width, y * size.height) else lineTo(x * size.width, y * size.height)
    }
    close()
}

private fun MarkShape.path(size: Size): Path = when (this) {
    MarkShape.Circle, MarkShape.Ring -> Path().apply { addOval(Rect(Offset.Zero, size)) }
    MarkShape.Square -> Path().apply { addRect(Rect(Offset.Zero, size)) }
    MarkShape.Diamond -> polygon(size, listOf(HALF to 0f, 1f to HALF, HALF to 1f, 0f to HALF))
    MarkShape.TriangleUp -> polygon(size, listOf(HALF to 0f, 1f to 1f, 0f to 1f))
    MarkShape.TriangleDown -> polygon(size, listOf(0f to 0f, 1f to 0f, HALF to 1f))
    MarkShape.Hexagon -> polygon(
        size = size,
        points = listOf(QUARTER to 0f, 1 - QUARTER to 0f, 1f to HALF, 1 - QUARTER to 1f, QUARTER to 1f, 0f to HALF),
    )
    MarkShape.Bar -> polygon(size, listOf(0f to QUARTER, 1f to QUARTER, 1f to 1 - QUARTER, 0f to 1 - QUARTER))
    MarkShape.Cross -> polygon(
        size = size,
        points = listOf(
            THIRD to 0f, 1 - THIRD to 0f, 1 - THIRD to THIRD, 1f to THIRD, 1f to 1 - THIRD, 1 - THIRD to 1 - THIRD,
            1 - THIRD to 1f, THIRD to 1f, THIRD to 1 - THIRD, 0f to 1 - THIRD, 0f to THIRD, THIRD to THIRD,
        ),
    )
}

/** A calendar's mark: its shape filled with its color and outlined so pale colors still show. */
@Composable
internal fun CalendarMark(
    look: CalendarLook,
    modifier: Modifier = Modifier,
    size: Dp = 12.dp,
    outline: Color = LocalContentColor.current,
) {
    Canvas(modifier.size(size)) {
        val path = look.shape.path(this.size)
        drawPath(path = path, color = look.color)
        drawPath(path = path, color = outline, style = Stroke(1.dp.toPx()))
    }
}

/** A calendar's mark and its name. */
@Composable
internal fun CalendarName(look: CalendarLook, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CalendarMark(look)
        Text(look.name)
    }
}
