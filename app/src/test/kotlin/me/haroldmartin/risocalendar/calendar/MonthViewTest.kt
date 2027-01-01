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
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import me.haroldmartin.riso.RisoThemeDefaults
import me.haroldmartin.risocalendar.data.DAYS_IN_WEEK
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

// The densities of common e-ink displays, two of them fractional, and one with week numbers beside the days.
private val SCREENS = listOf(2f to false, 1.5f to false, 1.875f to false, 1.5f to true, 2f to true)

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
    private var density by mutableFloatStateOf(2f)
    private var settings by mutableStateOf(Settings())

    private fun currentBoard(state: CalendarState): Board =
        board(state, settings, formats(Locale.US, is24Hour = false))

    private fun show() {
        model.onAction(Device.Access(isGranted = true))
        ui.setContent {
            val state by model.state.collectAsState()
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale = scale)) {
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

    private fun setScreen(density: Float, isNumbered: Boolean) {
        this.density = density
        settings = Settings().run { copy(view = view.copy(isWeekNumberShown = isNumbered)) }
    }

    private fun marks(tag: String): List<Rect> = ui.onAllNodesWithTag(tag, useUnmergedTree = true)
        .fetchSemanticsNodes().filter { it.layoutInfo.isPlaced }.map { it.boundsInRoot }

    // How many marks each day shows, for the days with any.
    private fun marksPerDay(): List<Int> {
        val marks = marks(TAG_MARK) + marks(TAG_OPEN_MARK)
        return ui.onAllNodes(isSelectable()).fetchSemanticsNodes()
            .map { day -> marks.count { it.center in day.boundsInRoot } }.filter { it > 0 }
    }

    // In dp. Losing up to a pixel is rounding.
    private fun List<Rect>.least(): Float =
        minOfOrNull { (minOf(it.width, it.height) + 1) / density } ?: Float.MAX_VALUE

    // The sizes at which a day shows no mark for its events, or a mark is squeezed or cut off.
    private fun sizesThatDamageMarks(): List<String> = buildList {
        val days = fullDays()
        val open = if (model.state.value.selected == null) 0 else 1
        for ((pixels, isNumbered) in SCREENS) for (text in listOf(1f, 1.5f, 2f)) {
            for (height in 150..350 step 100) for (width in 210..560 step 10) {
                setScreen(pixels, isNumbered)
                scale = text
                room = DpSize(width.dp, height.dp)
                ui.waitForIdle()
                val size = "$width x $height, text x$text, density $pixels, numbers $isNumbered"
                // From about 350dp a day with one event has room for its title instead.
                val marked = days.count { height <= 300 || it.size > 1 }
                if (marksPerDay().size < marked) add("$size: ${marksPerDay().size} of $marked days")
                if (marks(TAG_MARK).least() < 9f) add("$size: ${marks(TAG_MARK).least()}dp")
                // The narrowest days take the frame's 2dp from the open event's mark, which is drawn smaller.
                if (marks(TAG_OPEN_MARK).size != open) add("$size: ${marks(TAG_OPEN_MARK).size} open")
                if (marks(TAG_OPEN_MARK).least() < 7f) add("$size: open ${marks(TAG_OPEN_MARK).least()}dp")
            }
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

    // The week numbers take less width than a day does, and the days get the rest.
    @Test
    fun aDayBesideWeekNumbersShowsEveryMarkItHasRoomFor() {
        show()
        setScreen(density = 2f, isNumbered = true)
        room = DpSize(294.dp, 350.dp)
        ui.waitForIdle()
        assertEquals(3, marksPerDay().max())
    }

    // In a very short window a week can be lower than a mark is.
    @Test
    fun marksStayInTheirOwnWeek() {
        show()
        open(fullDays().maxBy { it.size }.first())
        for (height in 60..140 step 10) {
            room = DpSize(300.dp, height.dp)
            ui.waitForIdle()
            val days = ui.onAllNodes(isSelectable()).fetchSemanticsNodes().map { it.boundsInRoot }
            val spilled = (marks(TAG_MARK) + marks(TAG_OPEN_MARK)).filter { mark ->
                days.none { mark.center.x in it.left..it.right && mark.top >= it.top && mark.bottom <= it.bottom }
            }
            assertEquals("At $height", emptyList<Rect>(), spilled)
        }
    }

    // The least space, in dp, between the marks of one day and those of the next in the same week.
    private fun leastBetweenDays(): Float {
        val marks = marks(TAG_MARK)
        val days = ui.onAllNodes(isSelectable()).fetchSemanticsNodes()
            .map { day -> marks.filter { it.center in day.boundsInRoot } }
        return days.chunked(DAYS_IN_WEEK).flatMap { it.zipWithNext() }
            .filter { (day, next) -> day.isNotEmpty() && next.isNotEmpty() }
            .minOf { (day, next) -> next.minOf { it.left } - day.maxOf { it.right } } / density
    }

    // Along the lower edge of a short month's days. Two marks of one day are 2dp apart.
    @Test
    fun theMarksOfTwoDaysStandApart() {
        show()
        val close = buildList {
            for ((pixels, isNumbered) in SCREENS) for (width in 210..400 step 2) {
                setScreen(pixels, isNumbered)
                room = DpSize(width.dp, 250.dp)
                ui.waitForIdle()
                val least = leastBetweenDays()
                if (least < 4f) add("$width, density $pixels, numbers $isNumbered: ${least}dp")
            }
        }
        assertEquals(emptyList<String>(), close)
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
