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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import me.haroldmartin.riso.RisoThemeDefaults
import me.haroldmartin.risocalendar.data.EventInstance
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
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale
import kotlin.math.roundToInt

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

    private fun currentBoard(state: CalendarState): Board =
        board(state, Settings(), formats(Locale.US, is24Hour = false))

    private fun show() {
        model.onAction(Device.Access(isGranted = true))
        ui.setContent {
            val state by model.state.collectAsState()
            CompositionLocalProvider(LocalDensity provides Density(DENSITY, fontScale = scale)) {
                AppTheme(RisoThemeDefaults.colors) {
                    Box(Modifier.size(room)) { MonthView(currentBoard(state), onAction = {}) }
                }
            }
        }
        ui.waitForIdle()
    }

    // The days on the page that have events, with them in the order the month shows them.
    private fun fullDays(): List<List<EventInstance>> {
        val first = LocalDate.of(2026, 11, 29)
        return currentBoard(model.state.value).eventsByDay(first, first.plusDays(41)).values.filter { it.isNotEmpty() }
    }

    private fun marks(tag: String): List<Rect> =
        ui.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }

    // How many marks each day shows, for the days with any. The marks of a day stand in its column, on one line.
    private fun marksPerDay(): Collection<Int> = (marks(TAG_MARK) + marks(TAG_OPEN_MARK))
        .groupingBy { (it.center.x * 7 / (room.width.value * DENSITY)).toInt() to it.center.y.roundToInt() }
        .eachCount().values

    private fun List<Rect>.least(): Float = minOfOrNull { minOf(it.width, it.height) / DENSITY } ?: Float.MAX_VALUE

    // The sizes at which a day shows no mark for its events, or a mark is squeezed or cut off. Half of one is rounding.
    private fun sizesThatDamageMarks(): List<String> = buildList {
        val days = fullDays()
        val open = if (model.state.value.selected == null) 0 else 1
        for (text in listOf(1f, 1.5f, 2f)) for (height in 150..400 step 50) for (width in 210..560 step 10) {
            scale = text
            room = DpSize(width.dp, height.dp)
            ui.waitForIdle()
            val size = "$width x $height, text x$text"
            // From about 350dp a day with one event has room for its title instead.
            val marked = days.count { height <= 300 || it.size > 1 }
            if (marksPerDay().size < marked) add("$size: ${marksPerDay().size} of $marked days")
            if (marks(TAG_MARK).least() < 8.5f) add("$size: ${marks(TAG_MARK).least()}dp")
            // The narrowest days take the 2dp of the frame from the open event's mark, which is drawn smaller.
            if (marks(TAG_OPEN_MARK).size != open) add("$size: ${marks(TAG_OPEN_MARK).size} open")
            if (marks(TAG_OPEN_MARK).least() < 6.5f) add("$size: open ${marks(TAG_OPEN_MARK).least()}dp")
        }
    }

    private fun open(event: EventInstance) {
        model.onAction(Pick.Open(event, isRevealed = false))
        ui.waitForIdle()
        assertEquals(event, model.state.value.selected)
    }

    // Three marks and the two gaps between them take 31dp, and a 38dp day leaves 32dp.
    @Test
    fun aDayShowsEveryMarkItHasRoomFor() {
        show()
        room = DpSize(266.dp, 350.dp)
        ui.waitForIdle()
        assertEquals(3, marksPerDay().max())
    }

    @Test
    fun everyMarkIsDrawnWhole() {
        show()
        assertEquals(emptyList<String>(), sizesThatDamageMarks())
    }

    @Test
    fun anOpenEventThatComesFirstLeavesTheOtherMarksWhole() {
        show()
        open(fullDays().maxBy { it.size }.first())
        assertEquals(emptyList<String>(), sizesThatDamageMarks())
    }

    @Test
    fun anOpenEventThatComesLastLeavesTheOtherMarksWhole() {
        show()
        open(fullDays().maxBy { it.size }.last())
        assertEquals(emptyList<String>(), sizesThatDamageMarks())
    }
}
