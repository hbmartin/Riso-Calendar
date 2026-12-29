package me.haroldmartin.risocalendar.data

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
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

/** The first day from [date] on that this recurrence can fall on, given the weekdays it names. */
internal fun Recurrence.firstDayFrom(date: LocalDate): LocalDate = if (frequency == Frequency.Weekly) {
    generateSequence(date) { it.plusDays(1) }.take(DAYS_IN_WEEK).find { it.dayOfWeek in days } ?: date
} else {
    date
}

/**
 * Follows an event moved from the weekday [from] to the weekday [to]. Every weekday moves along by as much, unless the
 * event already happens on the new one.
 */
internal fun Recurrence.moved(from: DayOfWeek, to: DayOfWeek): Recurrence {
    val shift = (to.value - from.value).toLong()
    return if (days.isEmpty() || to in days) this else copy(days = days.map { it.plus(shift) }.toSet())
}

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
 * Reads a recurrence rule of an event that first happens at [start] in [zone], when viewing or editing [occurrence].
 * All-day events are read in UTC, the way they are stored.
 *
 * @return [Repeat.None] for a blank rule, [Repeat.Rule] for one the editor can change without changing which days
 * it falls on, otherwise [Repeat.Raw].
 */
internal fun parseRepeat(
    rule: String,
    start: LocalDateTime,
    zone: ZoneId,
    occurrence: ZonedDateTime? = null,
): Repeat {
    val parts = rule.removePrefix("RRULE:")
        .split(';')
        .filter { it.contains('=') }
        .associate { part -> part.substringBefore('=').uppercase() to part.substringAfter('=') }
    val recurrence = parts.toRecurrence(start, zone, occurrence)
    return when {
        rule.isBlank() -> Repeat.None
        recurrence == null -> Repeat.Raw(rule)
        else -> Repeat.Rule(recurrence)
    }
}

private fun Map<String, String>.toRecurrence(
    start: LocalDateTime,
    zone: ZoneId,
    occurrence: ZonedDateTime?,
): Recurrence? {
    val frequency = Frequency.entries.find { it.name.equals(this[FREQ], ignoreCase = true) }
    val interval = this[INTERVAL]?.let { it.toIntOrNull() ?: 0 } ?: 1
    val codes = this[BY_DAY].orEmpty().split(',').filter { it.isNotBlank() }
    val days = codes.mapNotNull { code -> DAY_CODES.entries.find { it.value == code.uppercase() }?.key }
    val end = repeatEnd(start, zone, occurrence)
    val hasValidDays = days.size == codes.size && (days.isEmpty() || frequency == Frequency.Weekly)
    val draft = frequency?.let { Recurrence(frequency = it, interval = interval, days = days.toSet()) }
    val isSupported = interval >= 1 && hasValidDays && draft != null && isPlain(draft, start.toLocalDate())
    return if (end != null && isSupported) draft.copy(end = end) else null
}

// The rule says nothing the editor's fields would lose.
private fun Map<String, String>.isPlain(recurrence: Recurrence, start: LocalDate): Boolean {
    val extras = keys - SIMPLE_PARTS
    val isSameDay = this[BY_MONTH_DAY] == start.dayOfMonth.toString()
    val isSameMonth = this[BY_MONTH] == start.monthValue.toString()
    // A day of the month or a month only repeats the first event's date in these cases. Anywhere else it limits
    // the series, as in "daily, but only in December".
    val isDateRepeated = when (recurrence.frequency) {
        Frequency.Monthly -> extras == setOf(BY_MONTH_DAY) && isSameDay
        Frequency.Yearly -> isSameMonth && (extras == setOf(BY_MONTH) || (extras.size == 2 && isSameDay))
        Frequency.Daily, Frequency.Weekly -> false
    }
    val isKnown = extras.all { it == BY_MONTH_DAY || it == BY_MONTH }
    return isKnown && (extras.isEmpty() || isDateRepeated) && isWeekStartIdle(recurrence, start)
}

// The week's first day decides which weeks count once a series skips weeks and has days besides its first one.
private fun Map<String, String>.isWeekStartIdle(recurrence: Recurrence, start: LocalDate): Boolean {
    val weekStart = this[WEEK_START]?.uppercase()
    val isSkippingWeeks = recurrence.frequency == Frequency.Weekly && recurrence.interval > 1
    val hasOtherDays = recurrence.days.any { it != start.dayOfWeek }
    return weekStart == null || weekStart == DAY_CODES[DayOfWeek.MONDAY] || !(isSkippingWeeks && hasOtherDays)
}

private fun Map<String, String>.repeatEnd(
    start: LocalDateTime,
    zone: ZoneId,
    occurrence: ZonedDateTime?,
): RepeatEnd? {
    val until = this[UNTIL]
    val count = this[COUNT]
    val untilDate = until?.let { parseUntil(text = it, start = start, zone = zone, occurrence = occurrence) }
    return when {
        until != null -> untilDate?.let(RepeatEnd::Until)
        count != null -> count.toIntOrNull()?.takeIf { it > 0 }?.let(RepeatEnd::Count)
        else -> RepeatEnd.Never
    }
}

// The last day the series happens on. A cutoff before the event starts that day leaves the day out. The two are
// compared as moments: in the hour a clock change repeats, the later moment can show the earlier clock time.
private fun parseUntil(
    text: String,
    start: LocalDateTime,
    zone: ZoneId,
    occurrence: ZonedDateTime?,
): LocalDate? = try {
    if (text.length == DATE_LENGTH) {
        LocalDate.parse(text, DateTimeFormatter.BASIC_ISO_DATE)
    } else {
        val cutoff = LocalDateTime.parse(text, UNTIL_FORMAT).atOffset(ZoneOffset.UTC).atZoneSameInstant(zone)
        val isSameClock = occurrence != null &&
            cutoff.toLocalDate() == occurrence.toLocalDate() &&
            occurrence.toLocalTime() == start.toLocalTime()
        val lastStart = if (isSameClock) {
            occurrence
        } else {
            cutoff.toLocalDate().atTime(start.toLocalTime()).atZone(zone)
        }
        cutoff.toLocalDate().minusDays(if (lastStart.isAfter(cutoff)) 1 else 0)
    }
} catch (_: DateTimeParseException) {
    null
}

/**
 * How this event repeats, read in the time zone it is stored in, or in [fallback] when it names none that is known
 * here. A series that lists dates is kept as it is, because the editor's fields can't show the list.
 */
internal fun EventDetail.repeat(fallback: ZoneId): Repeat {
    val own = storedZone(fallback)
    val first = Instant.ofEpochMilli(seriesStart).atZone(own).toLocalDateTime()
    val occurrence = Instant.ofEpochMilli(instance.begin).atZone(own)
    return if (dates.isBlank()) {
        parseRepeat(rule = rule, start = first, zone = own, occurrence = occurrence)
    } else {
        Repeat.Raw(rule)
    }
}
