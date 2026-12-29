package me.haroldmartin.risocalendar.ui

import android.content.Context
import android.provider.CalendarContract.Reminders
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import me.haroldmartin.risocalendar.R
import me.haroldmartin.risocalendar.data.MINUTES_IN_DAY
import me.haroldmartin.risocalendar.settings.TimeFormat
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val MINUTES_IN_HOUR = 60

/** Whether times read 13:00 rather than 1:00 PM. */
internal fun TimeFormat.is24Hour(context: Context): Boolean = when (this) {
    TimeFormat.Device -> DateFormat.is24HourFormat(context)
    TimeFormat.Twelve -> false
    TimeFormat.TwentyFour -> true
}

/** Formats a time of day for the chosen clock. */
internal fun timeFormatter(is24Hour: Boolean): DateTimeFormatter =
    DateTimeFormatter.ofPattern(if (is24Hour) "H:mm" else "h:mm a", Locale.getDefault())

/** A whole hour such as "7 AM" or "07:00", for timeline gutters and steppers. */
internal fun hourLabel(hour: Int, is24Hour: Boolean): String {
    val pattern = if (is24Hour) "HH:mm" else "h a"
    return LocalTime.of(hour, 0).format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))
}

/** A length of time in its largest whole unit: "45 minutes", "2 hours", "1 day". */
@Composable
@ReadOnlyComposable
internal fun spanLabel(minutes: Int): String = when {
    minutes > 0 && minutes % MINUTES_IN_DAY == 0 -> {
        val days = minutes / MINUTES_IN_DAY
        pluralStringResource(R.plurals.days, days, days)
    }
    minutes > 0 && minutes % MINUTES_IN_HOUR == 0 -> {
        val hours = minutes / MINUTES_IN_HOUR
        pluralStringResource(R.plurals.hours, hours, hours)
    }
    else -> {
        pluralStringResource(R.plurals.minutes, minutes, minutes)
    }
}

/**
 * When a reminder fires relative to the event's start. A null [minutes] means no reminder. A calendar can also ask
 * for its own default time, which the app cannot read, or for a time after the start, such as at nine in the morning
 * of an all-day event.
 */
@Composable
@ReadOnlyComposable
internal fun reminderLabel(minutes: Int?): String = when {
    minutes == null -> stringResource(R.string.none)
    minutes == 0 -> stringResource(R.string.at_start)
    minutes == Reminders.MINUTES_DEFAULT -> stringResource(R.string.reminder_calendar_default)
    minutes < 0 -> stringResource(R.string.after, spanLabel(-minutes))
    else -> stringResource(R.string.before, spanLabel(minutes))
}
