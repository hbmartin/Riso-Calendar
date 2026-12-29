package me.haroldmartin.risocalendar.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import me.haroldmartin.riso.RisoOptionGroup
import me.haroldmartin.riso.RisoTheme
import me.haroldmartin.risocalendar.R
import me.haroldmartin.risocalendar.ui.PagedColumn
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val HOURS_IN_DAY = 24
private const val NOON = 12
private const val MINUTES_IN_HOUR = 60
private const val MINUTE_STEP = 5
private const val TWO_DIGITS = "%02d"

/**
 * A time of day chosen with one tap for the hour and one for the minutes, which suits e-ink better than a dial
 * or a wheel. Minutes come in steps of five, plus the event's own minute when it is an odd one.
 */
@Composable
internal fun TimePage(time: LocalTime, form: EditorForm, onPick: (LocalTime) -> Unit, modifier: Modifier = Modifier) {
    val formats = form.board.formats
    val minutes = (List(MINUTES_IN_HOUR / MINUTE_STEP) { it * MINUTE_STEP } + time.minute).distinct().sorted()
    PagedColumn(
        paging = form.paging,
        modifier = modifier,
        spacing = Arrangement.spacedBy(RisoTheme.spacing.medium),
    ) {
        Text(formats.time.format(time), style = RisoTheme.typography.title)
        if (formats.is24Hour) {
            RisoOptionGroup(
                options = List(HOURS_IN_DAY) { it },
                selected = time.hour,
                onSelectionChange = { onPick(time.withHour(it)) },
                label = stringResource(R.string.hour),
            ) { String.format(formats.locale, TWO_DIGITS, it) }
        } else {
            HalfDayHours(time, formats.locale, onPick)
        }
        RisoOptionGroup(
            options = minutes,
            selected = time.minute,
            onSelectionChange = { onPick(time.withMinute(it)) },
            label = stringResource(R.string.minutes_label),
        ) { String.format(formats.locale, TWO_DIGITS, it) }
    }
}

// Twelve hours in clock order, then morning or afternoon.
@Composable
private fun ColumnScope.HalfDayHours(time: LocalTime, locale: Locale, onPick: (LocalTime) -> Unit) {
    val isAfternoon = time.hour >= NOON
    val half = DateTimeFormatter.ofPattern("a", locale)
    RisoOptionGroup(
        options = List(NOON) { if (it == 0) NOON else it },
        selected = if (time.hour % NOON == 0) NOON else time.hour % NOON,
        onSelectionChange = { onPick(time.withHour(it % NOON + if (isAfternoon) NOON else 0)) },
        label = stringResource(R.string.hour),
    ) { it.toString() }
    RisoOptionGroup(
        options = listOf(
            half.format(LocalTime.MIDNIGHT) to false,
            half.format(LocalTime.NOON) to true,
        ),
        selected = isAfternoon,
        onSelectionChange = { isLater -> onPick(time.withHour(time.hour % NOON + if (isLater) NOON else 0)) },
    )
}
