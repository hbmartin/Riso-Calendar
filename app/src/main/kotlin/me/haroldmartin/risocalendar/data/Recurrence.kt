package me.haroldmartin.risocalendar.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

private const val FREQ = "FREQ"
private const val INTERVAL = "INTERVAL"
private const val BY_DAY = "BYDAY"
private const val BY_MONTH_DAY = "BYMONTHDAY"
private const val BY_MONTH = "BYMONTH"
private const val UNTIL = "UNTIL"
private const val COUNT = "COUNT"
private const val WEEK_START = "WKST"
private const val DATE_LENGTH = 8
private val SIMPLE_PARTS = setOf(FREQ, INTERVAL, BY_DAY, UNTIL, COUNT, WEEK_START)
private val UNTIL_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")
private val DAY_CODES = mapOf(
    DayOfWeek.MONDAY to "MO",
    DayOfWeek.TUESDAY to "TU",
    DayOfWeek.WEDNESDAY to "WE",
    DayOfWeek.THURSDAY to "TH",
    DayOfWeek.FRIDAY to "FR",
    DayOfWeek.SATURDAY to "SA",
    DayOfWeek.SUNDAY to "SU",
)

/** Monday through Friday. */
internal val WORK_DAYS: Set<DayOfWeek> = setOf(
    DayOfWeek.MONDAY,
    DayOfWeek.TUESDAY,
    DayOfWeek.WEDNESDAY,
    DayOfWeek.THURSDAY,
    DayOfWeek.FRIDAY,
)

/** Formats this recurrence as an RFC 5545 rule for an event whose times are in [zone]. */
internal fun Recurrence.toRule(zone: ZoneId): String = buildList {
    add("$FREQ=${frequency.name.uppercase()}")
    if (interval > 1) add("$INTERVAL=$interval")
    if (frequency == Frequency.Weekly && days.isNotEmpty()) {
        add("$BY_DAY=" + days.sorted().mapNotNull { day -> DAY_CODES[day] }.joinToString(","))
    }
    when (val stop = end) {
        RepeatEnd.Never -> Unit
        is RepeatEnd.Count -> add("$COUNT=${stop.times}")
        is RepeatEnd.Until -> add("$UNTIL=" + UNTIL_FORMAT.format(stop.date.lastMomentUtc(zone)))
    }
}.joinToString(";")

private fun LocalDate.lastMomentUtc(zone: ZoneId) =
    atTime(LocalTime.MAX).atZone(zone).withZoneSameInstant(ZoneOffset.UTC)

/**
 * Reads a recurrence rule of an event that first happens on [start].
 *
 * @return [Repeat.None] for a blank rule, [Repeat.Rule] for one the editor can change, otherwise [Repeat.Raw].
 */
internal fun parseRepeat(rule: String, start: LocalDate, zone: ZoneId): Repeat {
    val parts = rule.removePrefix("RRULE:")
        .split(';')
        .filter { it.contains('=') }
        .associate { part -> part.substringBefore('=').uppercase() to part.substringAfter('=') }
    val recurrence = parts.toRecurrence(start, zone)
    return when {
        rule.isBlank() -> Repeat.None
        recurrence == null -> Repeat.Raw(rule)
        else -> Repeat.Rule(recurrence)
    }
}

private fun Map<String, String>.toRecurrence(start: LocalDate, zone: ZoneId): Recurrence? {
    val frequency = Frequency.entries.find { it.name.equals(this[FREQ], ignoreCase = true) }
    val interval = this[INTERVAL]?.let { it.toIntOrNull() ?: 0 } ?: 1
    val codes = this[BY_DAY].orEmpty().split(',').filter { it.isNotBlank() }
    val days = codes.mapNotNull { code -> DAY_CODES.entries.find { it.value == code.uppercase() }?.key }
    val end = repeatEnd(zone)
    val hasValidDays = days.size == codes.size && (days.isEmpty() || frequency == Frequency.Weekly)
    val isSupported = interval >= 1 && hasValidDays && matchesStart(start)
    return if (frequency != null && end != null && isSupported) {
        Recurrence(frequency = frequency, interval = interval, days = days.toSet(), end = end)
    } else {
        null
    }
}

// Day-of-month and month parts are redundant when they repeat what the first event already says.
private fun Map<String, String>.matchesStart(start: LocalDate): Boolean {
    val extras = keys - SIMPLE_PARTS
    val isSameDay = this[BY_MONTH_DAY]?.let { it == start.dayOfMonth.toString() } ?: true
    val isSameMonth = this[BY_MONTH]?.let { it == start.monthValue.toString() } ?: true
    return extras.all { it == BY_MONTH_DAY || it == BY_MONTH } && isSameDay && isSameMonth
}

private fun Map<String, String>.repeatEnd(zone: ZoneId): RepeatEnd? {
    val until = this[UNTIL]
    val count = this[COUNT]
    return when {
        until != null -> parseUntil(until, zone)?.let(RepeatEnd::Until)
        count != null -> count.toIntOrNull()?.takeIf { it > 0 }?.let(RepeatEnd::Count)
        else -> RepeatEnd.Never
    }
}

private fun parseUntil(text: String, zone: ZoneId): LocalDate? = try {
    if (text.length == DATE_LENGTH) {
        LocalDate.parse(text, DateTimeFormatter.BASIC_ISO_DATE)
    } else {
        val moment = LocalDateTime.parse(text, UNTIL_FORMAT).atOffset(ZoneOffset.UTC)
        moment.atZoneSameInstant(zone).toLocalDate()
    }
} catch (_: DateTimeParseException) {
    null
}
