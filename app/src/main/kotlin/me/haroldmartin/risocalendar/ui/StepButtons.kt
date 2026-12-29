package me.haroldmartin.risocalendar.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import me.haroldmartin.riso.RisoGlyph
import me.haroldmartin.riso.RisoGlyphs
import me.haroldmartin.riso.RisoIconButton
import me.haroldmartin.risocalendar.R

private const val QUARTER_TURN = 90f

/**
 * Previous and next. The library has up and down arrows only, so they are turned to point along the reading
 * direction. [onStep] is told whether the step goes forward.
 */
@Composable
internal fun StepButtons(onStep: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Row(modifier) {
        RisoIconButton(onClick = { onStep(false) }, contentDescription = stringResource(R.string.previous)) {
            RisoGlyph(RisoGlyphs.ArrowUp, Modifier.rotate(if (isRtl) QUARTER_TURN else -QUARTER_TURN))
        }
        RisoIconButton(onClick = { onStep(true) }, contentDescription = stringResource(R.string.next)) {
            RisoGlyph(RisoGlyphs.ArrowUp, Modifier.rotate(if (isRtl) -QUARTER_TURN else QUARTER_TURN))
        }
    }
}
