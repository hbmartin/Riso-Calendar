package me.haroldmartin.risocalendar.calendar

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import me.haroldmartin.riso.RisoThemeDefaults
import me.haroldmartin.risocalendar.diagnostics.SampleCalendar
import me.haroldmartin.risocalendar.settings.Settings
import me.haroldmartin.risocalendar.ui.AppTheme
import me.haroldmartin.risocalendar.ui.formats
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.Locale

private const val DAY = 24 * 60 * 60 * 1000L

// About what a 7 to 10 inch e-ink display has.
private const val DENSITY = 2f

// Real text metrics: how tall the numbers are decides where the marks go.
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w800dp-h800dp-xhdpi")
class MonthViewTest {
    @get:Rule val ui = createComposeRule()

    private val clock = Clock.fixed(Instant.parse("2026-12-29T10:10:00Z"), ZoneOffset.UTC)
    private val model = CalendarModel(SampleCalendar(clock), { Settings() }, SavedStateHandle(), { clock })
    private var room by mutableStateOf(DpSize(300.dp, 300.dp))
    private var scale by mutableFloatStateOf(1f)

    private fun show() {
        model.onAction(Device.Access(isGranted = true))
        ui.setContent {
            val state by model.state.collectAsState()
            CompositionLocalProvider(LocalDensity provides Density(DENSITY, fontScale = scale)) {
                AppTheme(RisoThemeDefaults.colors) {
                    Box(Modifier.size(room)) {
                        MonthView(board(state, Settings(), formats(Locale.US, is24Hour = false)), onAction = {})
                    }
                }
            }
        }
        ui.waitForIdle()
    }

    // The sizes at which a mark gets less than [enough] of its 9dp. Half of one is rounding.
    private fun sizesThatDamageMarks(enough: Float = 8.5f): List<String> = buildList {
        for (text in listOf(1f, 1.5f, 2f)) for (height in 150..400 step 50) for (width in 210..560 step 10) {
            scale = text
            room = DpSize(width.dp, height.dp)
            ui.waitForIdle()
            val marks = ui.onAllNodesWithTag(TAG_MARK, useUnmergedTree = true).fetchSemanticsNodes()
            val least = marks.minOfOrNull { minOf(it.boundsInRoot.width, it.boundsInRoot.height) / DENSITY }
            if (least != null && least < enough) add("$width x $height, text x$text: $least")
        }
    }

    @Test
    fun everyMarkIsDrawnWhole() {
        show()
        assertEquals(emptyList<String>(), sizesThatDamageMarks())
    }

    @Test
    fun theOpenEventsMarkMakesRoomForItsFrame() {
        show()
        val busiest = model.state.value.events.groupBy { it.begin / DAY }.values.maxBy { it.size }
        model.onAction(Pick.Open(busiest.last(), isRevealed = false))
        ui.waitForIdle()
        assertEquals(busiest.last(), model.state.value.selected)
        // The narrowest cells take the frame's 2dp from the mark itself, which is drawn that much smaller.
        assertEquals(emptyList<String>(), sizesThatDamageMarks(enough = 6.5f))
    }
}
