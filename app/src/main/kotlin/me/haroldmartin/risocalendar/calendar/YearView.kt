package me.haroldmartin.risocalendar.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.haroldmartin.riso.RisoMonthGrid
import me.haroldmartin.riso.RisoTheme
import me.haroldmartin.riso.risoClickable
import me.haroldmartin.risocalendar.R
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.time.format.TextStyle as NameStyle

private const val WIDE_COLUMNS = 4
private const val TALL_COLUMNS = 3
private const val TEXT_SHARE = 0.72f
private const val MAX_DIGIT_SIZE = 14f

// Narrower months abbreviate their names.
private val FULL_NAME_WIDTH = 92.dp

// How the small months print: the days' text and whether there is room for full names.
private data class SmallPrint(val digits: TextStyle, val names: NameStyle)

/** Twelve small months. Days with events are bold and underlined; tapping a month opens it. */
@Composable
internal fun YearView(board: Board, onAction: (CalendarAction) -> Unit, modifier: Modifier = Modifier) {
    val year = board.state.anchor.year
    val busy = remember(board.events, year, board.state.zone) {
        board.eventsByDay(
            first = YearMonth.of(year, Month.JANUARY).atDay(1),
            last = YearMonth.of(year, Month.DECEMBER).atEndOfMonth(),
        ).keys
    }
    BoxWithConstraints(modifier.fillMaxSize()) {
        val columns = if (maxWidth > maxHeight) WIDE_COLUMNS else TALL_COLUMNS
        val rows = Month.entries.chunked(columns)
        val gap = RisoTheme.spacing.small
        val gutter = RisoTheme.spacing.medium
        val monthWidth = (maxWidth + gutter) / columns - gutter
        val hasFullNames = monthWidth >= FULL_NAME_WIDTH * LocalDensity.current.fontScale
        val names = if (hasFullNames) NameStyle.FULL_STANDALONE else NameStyle.SHORT_STANDALONE
        // The digits are as large as a week's share of the height allows.
        val print = with(LocalDensity.current) {
            val name = RisoTheme.typography.label.lineHeight.toDp()
            // A window too short for the names leaves the days nothing, and text can't have less height than that.
            val week = (((maxHeight + gap) / rows.size - gap - name) / WEEKS_SHOWN).coerceAtLeast(0.dp)
            val digits = TextStyle(
                fontSize = (week * TEXT_SHARE).toSp().value.coerceIn(1f, MAX_DIGIT_SIZE).sp,
                lineHeight = week.toSp(),
                lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
                textAlign = TextAlign.Center,
            )
            SmallPrint(digits, names)
        }
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            rows.forEach { months ->
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(gutter)) {
                    months.forEach { month ->
                        SmallMonth(
                            month = YearMonth.of(year, month),
                            busy = busy,
                            print = print,
                            board = board,
                            modifier = Modifier.weight(1f).fillMaxHeight().risoClickable(role = Role.Button) {
                                onAction(Nav.Month(YearMonth.of(year, month)))
                            },
                        )
                    }
                }
            }
        }
    }
}

// Today is printed in reverse. A day with events is bold and underlined, which shows without color.
@Composable
private fun SmallMonth(
    month: YearMonth,
    busy: Set<LocalDate>,
    print: SmallPrint,
    board: Board,
    modifier: Modifier = Modifier,
) {
    val colors = RisoTheme.colors
    val today = board.state.today
    val locale = board.formats.locale
    val name = month.month.getDisplayName(NameStyle.FULL_STANDALONE, locale)
    val busyDays = busy.count { YearMonth.from(it) == month }
    val summary = pluralStringResource(R.plurals.busy_days, busyDays, name, busyDays)
    Column(modifier.clearAndSetSemantics { contentDescription = summary }) {
        Text(
            text = month.month.getDisplayName(print.names, locale),
            textDecoration = TextDecoration.Underline.takeIf { YearMonth.from(today) == month },
            style = RisoTheme.typography.label,
            maxLines = 1,
        )
        RisoMonthGrid(
            month = month,
            modifier = Modifier.weight(1f),
            firstDayOfWeek = board.weekStart,
            showWeekdayNames = false,
        ) { day ->
            val isBusy = day in busy
            Text(
                text = day.dayOfMonth.toString(),
                modifier = Modifier.background(if (day == today) colors.content else Color.Transparent),
                color = if (day == today) colors.surface else colors.content,
                fontWeight = FontWeight.Bold.takeIf { isBusy },
                textDecoration = TextDecoration.Underline.takeIf { isBusy },
                softWrap = false,
                maxLines = 1,
                style = print.digits,
            )
        }
    }
}
