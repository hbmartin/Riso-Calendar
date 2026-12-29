package me.haroldmartin.risocalendar.editor

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import me.haroldmartin.risocalendar.R
import me.haroldmartin.risocalendar.data.Frequency
import me.haroldmartin.risocalendar.data.Recurrence
import me.haroldmartin.risocalendar.data.Repeat
import me.haroldmartin.risocalendar.data.RepeatEnd
import me.haroldmartin.risocalendar.data.WORK_DAYS
import me.haroldmartin.risocalendar.ui.Formats
import java.time.format.TextStyle

@Composable
@ReadOnlyComposable
private fun Recurrence.rhythm(formats: Formats): String {
    val unit = when (frequency) {
        Frequency.Daily -> R.plurals.every_days
        Frequency.Weekly -> R.plurals.every_weeks
        Frequency.Monthly -> R.plurals.every_months
        Frequency.Yearly -> R.plurals.every_years
    }
    val names = days.sorted().joinToString { it.getDisplayName(TextStyle.SHORT, formats.locale) }
    return when {
        frequency == Frequency.Weekly && interval == 1 && days == WORK_DAYS -> stringResource(R.string.every_weekday)
        days.isEmpty() -> pluralStringResource(unit, interval, interval)
        else -> stringResource(R.string.on_days, pluralStringResource(unit, interval, interval), names)
    }
}

/** How an event repeats, in words: "Every 2 weeks on Mon, Wed, 10 times". */
@Composable
@ReadOnlyComposable
internal fun repeatLabel(repeat: Repeat, formats: Formats): String = when (repeat) {
    Repeat.None -> {
        stringResource(R.string.no_repeat)
    }
    is Repeat.Raw -> {
        stringResource(R.string.custom_repeat)
    }
    is Repeat.Rule -> {
        val rhythm = repeat.recurrence.rhythm(formats)
        when (val end = repeat.recurrence.end) {
            RepeatEnd.Never -> rhythm
            is RepeatEnd.Until -> stringResource(R.string.repeat_until, rhythm, formats.date.format(end.date))
            is RepeatEnd.Count -> pluralStringResource(R.plurals.repeat_times, end.times, rhythm, end.times)
        }
    }
}
