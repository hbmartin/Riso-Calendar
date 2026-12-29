package me.haroldmartin.risocalendar.calendar

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import me.haroldmartin.riso.RisoTheme
import me.haroldmartin.risocalendar.R
import me.haroldmartin.risocalendar.data.DAYS_IN_WEEK
import me.haroldmartin.risocalendar.data.monthGrid
import me.haroldmartin.risocalendar.ui.tappable
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.time.format.TextStyle

private const val WIDE_COLUMNS = 4
private const val TALL_COLUMNS = 3
private const val MAX_WEEKS = 6
private const val MEASURED_LABELS = 96
private const val TEXT_SHARE = 0.72f
private val MAX_DIGIT_SIZE = 14.sp

/** What every small month draws with: the text measurer, the two inks and the days that have events. */
internal data class YearPaint(
    val measurer: TextMeasurer,
    val ink: Color,
    val paper: Color,
    val busy: Set<LocalDate>,
    val today: LocalDate,
)

/** Twelve small months. Days with events are bold and underlined; tapping a month opens it. */
@Composable
internal fun YearView(board: Board, onAction: (CalendarAction) -> Unit, modifier: Modifier = Modifier) {
    val year = board.state.anchor.year
    val busy = remember(board.events, year, board.state.zone) {
        val first = LocalDate.of(year, Month.JANUARY, 1)
        board.eventsByDay(first, first.withDayOfYear(first.lengthOfYear())).keys
    }
    val paint = YearPaint(
        measurer = rememberTextMeasurer(cacheSize = MEASURED_LABELS),
        ink = RisoTheme.colors.content,
        paper = RisoTheme.colors.background,
        busy = busy,
        today = board.state.today,
    )
    BoxWithConstraints(modifier) {
        val columns = if (maxWidth > maxHeight) WIDE_COLUMNS else TALL_COLUMNS
        Column(verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small)) {
            Month.entries.chunked(columns).forEach { months ->
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.medium)) {
                    months.forEach { month ->
                        SmallMonth(
                            month = YearMonth.of(year, month),
                            paint = paint,
                            board = board,
                            onAction = onAction,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SmallMonth(
    month: YearMonth,
    paint: YearPaint,
    board: Board,
    onAction: (CalendarAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val weeks = remember(month, board.weekStart) { monthGrid(month, board.weekStart) }
    val name = month.month.getDisplayName(TextStyle.FULL_STANDALONE, board.formats.locale)
    val busyDays = paint.busy.count { YearMonth.from(it) == month }
    val summary = pluralStringResource(R.plurals.busy_days, busyDays, name, busyDays)
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val isCurrent = YearMonth.from(paint.today) == month
    Column(
        modifier = modifier
            // The tap comes first: what follows replaces the content's descriptions and would take the tap with them.
            .tappable { onAction(Nav.Month(month)) }
            .clearAndSetSemantics { contentDescription = summary },
    ) {
        Text(
            text = name,
            style = RisoTheme.typography.label.copy(
                textDecoration = if (isCurrent) TextDecoration.Underline else TextDecoration.None,
            ),
            maxLines = 1,
        )
        Canvas(Modifier.weight(1f).fillMaxWidth()) {
            drawMonth(weeks = weeks, month = month, paint = paint, isRtl = isRtl)
        }
    }
}

private fun DrawScope.drawMonth(weeks: List<List<LocalDate>>, month: YearMonth, paint: YearPaint, isRtl: Boolean) {
    val cell = Size(size.width / DAYS_IN_WEEK, size.height / MAX_WEEKS)
    weeks.forEachIndexed { row, week ->
        week.forEachIndexed { column, day ->
            val x = (if (isRtl) DAYS_IN_WEEK - 1 - column else column) * cell.width
            if (YearMonth.from(day) == month) drawDay(day, Rect(Offset(x, row * cell.height), cell), paint)
        }
    }
}

// Today is printed in reverse. A day with events is bold and underlined, which shows without color.
private fun DrawScope.drawDay(day: LocalDate, cell: Rect, paint: YearPaint) {
    val fitted = (cell.height * TEXT_SHARE).toSp()
    val isToday = day == paint.today
    val isBusy = day in paint.busy
    val label = paint.measurer.measure(
        text = day.dayOfMonth.toString(),
        style = androidx.compose.ui.text.TextStyle(
            color = if (isToday) paint.paper else paint.ink,
            fontSize = if (fitted < MAX_DIGIT_SIZE) fitted else MAX_DIGIT_SIZE,
            fontWeight = if (isBusy) FontWeight.Bold else FontWeight.Normal,
            textDecoration = if (isBusy) TextDecoration.Underline else TextDecoration.None,
        ),
    )
    if (isToday) drawRect(color = paint.ink, topLeft = cell.topLeft, size = cell.size)
    val inset = Offset((cell.width - label.size.width) / 2, (cell.height - label.size.height) / 2)
    drawText(label, topLeft = cell.topLeft + inset)
}
