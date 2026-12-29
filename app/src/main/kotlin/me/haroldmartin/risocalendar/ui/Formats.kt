package me.haroldmartin.risocalendar.ui

import android.text.format.DateFormat
import androidx.core.text.BidiFormatter
import me.haroldmartin.risocalendar.data.EventInstance
import me.haroldmartin.risocalendar.data.endAt
import me.haroldmartin.risocalendar.data.firstDay
import me.haroldmartin.risocalendar.data.lastDay
import me.haroldmartin.risocalendar.data.startAt
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The date and time formats one screen uses, built once for a locale and a clock. A weekday reads "Tue, Dec 29",
 * a full date adds the year, a date drops the weekday, a short day reads "Dec 29" and a month reads
 * "December 2026".
 */
internal data class Formats(
    val locale: Locale,
    val is24Hour: Boolean,
    val time: DateTimeFormatter,
    val weekday: DateTimeFormatter,
    val full: DateTimeFormatter,
    val date: DateTimeFormatter,
    val shortDay: DateTimeFormatter,
    val month: DateTimeFormatter,
)

// The device orders the fields for the locale. The fixed pattern covers a device that cannot.
private fun localized(skeleton: String, fallback: String, locale: Locale): DateTimeFormatter {
    val pattern = try {
        DateFormat.getBestDateTimePattern(locale, skeleton).orEmpty()
    } catch (_: IllegalArgumentException) {
        ""
    }
    return try {
        DateTimeFormatter.ofPattern(pattern.ifBlank { fallback }, locale)
    } catch (_: IllegalArgumentException) {
        DateTimeFormatter.ofPattern(fallback, locale)
    }
}

/** Builds the formats for [locale]. */
internal fun formats(locale: Locale, is24Hour: Boolean): Formats = Formats(
    locale = locale,
    is24Hour = is24Hour,
    time = timeFormatter(is24Hour),
    weekday = localized("EEEMMMd", "EEE, MMM d", locale),
    full = localized("yMMMEd", "EEE, MMM d, y", locale),
    date = localized("yMMMd", "MMM d, y", locale),
    shortDay = localized("MMMd", "MMM d", locale),
    month = localized("yMMMM", "MMMM y", locale),
)

// Keeps a range in one piece where the text around it runs the other way, as Latin times do in Arabic or Hebrew.
private fun Formats.whole(range: String): String = BidiFormatter.getInstance(locale).unicodeWrap(range)

/** "9:00 AM – 10:00 AM", or null for an all-day event. */
internal fun Formats.hours(event: EventInstance, zone: ZoneId): String? = if (event.isAllDay) {
    null
} else {
    whole("${time.format(event.startAt(zone))} – ${time.format(event.endAt(zone))}")
}

/** The day or days an event falls on: "Tue, Dec 29, 2026" or "Dec 29 – Jan 2, 2027". */
internal fun Formats.days(event: EventInstance, zone: ZoneId): String {
    val first = event.firstDay(zone)
    val last = event.lastDay(zone)
    return if (first == last) full.format(first) else span(first, last)
}

/** The span of a week: "Dec 28 – Jan 3, 2027". */
internal fun Formats.span(first: LocalDate, last: LocalDate): String =
    whole("${shortDay.format(first)} – ${date.format(last)}")
