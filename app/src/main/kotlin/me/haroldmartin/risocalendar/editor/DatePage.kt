package me.haroldmartin.risocalendar.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import me.haroldmartin.riso.RisoPaging
import me.haroldmartin.riso.RisoTheme
import me.haroldmartin.risocalendar.calendar.Board
import me.haroldmartin.risocalendar.data.monthGrid
import me.haroldmartin.risocalendar.ui.PagedColumn
import me.haroldmartin.risocalendar.ui.StepButtons
import me.haroldmartin.risocalendar.ui.tappable
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle

private const val MONTHS_IN_YEAR = 12

// What a day in the picker is drawn from.
private data class DayChoice(val date: LocalDate, val isChosen: Boolean, val isToday: Boolean, val isInMonth: Boolean)

/** A month of days to choose one from. It opens on the month of [selected]; the arrows turn the months. */
@Composable
internal fun DatePage(
    selected: LocalDate,
    board: Board,
    paging: RisoPaging,
    onPick: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    var shown by rememberSaveable { mutableIntStateOf(selected.year * MONTHS_IN_YEAR + selected.monthValue - 1) }
    val month = YearMonth.of(shown / MONTHS_IN_YEAR, shown % MONTHS_IN_YEAR + 1)
    val weeks = remember(month, board.weekStart) { monthGrid(month, board.weekStart) }
    PagedColumn(paging = paging, modifier = modifier) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StepButtons(onStep = { isForward -> shown += if (isForward) 1 else -1 })
            Text(
                text = board.formats.month.format(month.atDay(1)),
                modifier = Modifier.semantics { heading() },
                style = RisoTheme.typography.title,
            )
        }
        Row(Modifier.fillMaxWidth()) {
            weeks.firstOrNull().orEmpty().forEach { day ->
                Text(
                    text = day.dayOfWeek.getDisplayName(TextStyle.SHORT, board.formats.locale),
                    modifier = Modifier.weight(1f),
                    style = RisoTheme.typography.supporting,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }
        }
        weeks.forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                week.forEach { date ->
                    val day = DayChoice(
                        date = date,
                        isChosen = date == selected,
                        isToday = date == board.state.today,
                        isInMonth = YearMonth.from(date) == month,
                    )
                    DayButton(day, board, onPick)
                }
            }
        }
    }
}

// The chosen day is printed in reverse and today is framed, so both read without color.
@Composable
private fun RowScope.DayButton(day: DayChoice, board: Board, onPick: (LocalDate) -> Unit) {
    val colors = RisoTheme.colors
    val description = board.formats.full.format(day.date)
    val ink = when {
        day.isChosen -> colors.background
        day.isInMonth -> colors.content
        else -> colors.disabled
    }
    Box(
        modifier = Modifier
            .weight(1f)
            .heightIn(min = RisoTheme.layout.minimumTouchTarget)
            .background(if (day.isChosen) colors.content else Color.Transparent)
            .border(RisoTheme.borders.strong, if (day.isToday) colors.outline else Color.Transparent)
            .semantics {
                contentDescription = description
                selected = day.isChosen
            }
            .tappable(role = Role.RadioButton) { onPick(day.date) },
        contentAlignment = Alignment.Center,
    ) {
        Text(day.date.dayOfMonth.toString(), color = ink, style = RisoTheme.typography.label)
    }
}
