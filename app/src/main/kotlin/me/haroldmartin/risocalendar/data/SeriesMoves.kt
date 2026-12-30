package me.haroldmartin.risocalendar.data

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

private const val MONTHS_IN_YEAR = 12L

// The earliest day at most [months] before this one that is whole steps of [step] months away and on the same day of
// its month, or this day when there is none.
private fun LocalDate.steppedBack(months: Long, step: Long): LocalDate {
    val most = months.coerceAtLeast(0)
    val days = generateSequence(most - most % step) { it - step }.takeWhile { it > 0 }.map { minusMonths(it) }
    return days.firstOrNull { it.dayOfMonth == dayOfMonth } ?: this
}

// The first day in [date, to] that is one of the weekdays and in a week the series happens in when it does on [to],
// or [to] when none falls in that span. Weeks count from Monday, which is what a rule without a week start means.
private fun Recurrence.firstDayInStep(date: LocalDate, to: LocalDate): LocalDate {
    val monday = to.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val step = interval.toLong()
    val weekdays = days.ifEmpty { setOf(to.dayOfWeek) }
    return weekdays
        .mapNotNull { day ->
            val near = monday.with(TemporalAdjusters.nextOrSame(day))
            val span = ChronoUnit.DAYS.between(date, near)
            val candidate = if (span >= 0) near.minusWeeks(step * (span / (step * DAYS_IN_WEEK))) else null
            candidate?.takeIf { !it.isAfter(to) }
        }
        .minOrNull()
        ?: to
}

// Whole months between [first] and [from]. Uses calendar-month distance only when [from] sits on a shorter month's
// last day than [first] did (as when Jan 31 clamped to Feb 28), so a one-day Daily-to-Monthly span stays zero months.
private fun monthsBetween(first: LocalDate, from: LocalDate): Long =
    if (from.dayOfMonth == from.lengthOfMonth() && first.dayOfMonth > from.dayOfMonth) {
        ChronoUnit.MONTHS.between(YearMonth.from(first), YearMonth.from(from))
    } else {
        ChronoUnit.MONTHS.between(first, from)
    }

/**
 * The day a series that began on [first] begins on once its occurrence on [from] moves to [to]. Every occurrence moves
 * along by as many days, adjusted to stay at or before [to] and keep [to] on the series' step — for example when the
 * interval, weekday or month length would otherwise skip [to].
 */
internal fun Recurrence.movedStart(first: LocalDate, from: LocalDate, to: LocalDate): LocalDate {
    val moved = minOf(first.plusDays(ChronoUnit.DAYS.between(from, to)), to)
    val months = monthsBetween(first, from)
    val step = interval.toLong()
    return when (frequency) {
        Frequency.Daily -> {
            val span = ChronoUnit.DAYS.between(moved, to).coerceAtLeast(0)
            to.minusDays(step * (span / step))
        }
        Frequency.Weekly -> {
            firstDayInStep(moved, to)
        }
        Frequency.Monthly -> {
            to.steppedBack(months, step = step)
        }
        Frequency.Yearly -> {
            to.steppedBack(months, step = step * MONTHS_IN_YEAR)
        }
    }
}

/**
 * Follows an event moved from the weekday [from] to the weekday [to]. Every weekday moves along by as much, unless the
 * event already happens on the new one.
 */
internal fun Recurrence.moved(from: DayOfWeek, to: DayOfWeek): Recurrence {
    val shift = (to.value - from.value).toLong()
    return if (days.isEmpty() || to in days) this else copy(days = days.map { it.plus(shift) }.toSet())
}

/** Where the series in [detail] starts once this draft, stored to begin at [begin], replaces one of its occurrences. */
internal fun EventDraft.seriesStart(detail: EventDetail, begin: Long): Long =
    if (isStartKept(detail, begin)) detail.seriesStart else movedSeriesStart(detail)

/**
 * Whether the series this draft describes, whose edited occurrence is stored to begin at [begin], would begin at a
 * time the clocks skip on its first day. The calendar takes the time of day of every occurrence from that one, so
 * all of them would be late. A start that is kept is what the calendar already holds.
 */
internal fun EventDraft.isSeriesStartSkipped(target: EditTarget?, begin: Long): Boolean {
    val detail = target?.detail
    val isKept = detail != null && isStartKept(detail, begin)
    if (isAllDay || isKept) return false
    val firstDay = if (detail == null) start.toLocalDate() else movedStartDate(detail)
    return zone.rules.getValidOffsets(firstDay.atTime(start.toLocalTime())).isEmpty()
}

private fun EventDraft.movedStartDate(detail: EventDetail): LocalDate {
    val own = detail.storedZone(zone)
    val first = Instant.ofEpochMilli(detail.seriesStart).atZone(own).toLocalDate()
    val from = detail.instance.firstDay(own)
    val to = start.toLocalDate()
    return (repeat as? Repeat.Rule)?.run { recurrence.movedStart(first, from, to) }
        ?: minOf(first.plusDays(ChronoUnit.DAYS.between(from, to)), to)
}

// Every occurrence moves by as many days as the edited one and takes its time of day. Counting milliseconds instead
// would shift the series by an hour whenever the clocks changed between its first occurrence and the edited one.
private fun EventDraft.movedSeriesStart(detail: EventDetail): Long =
    copy(start = movedStartDate(detail).atTime(start.toLocalTime())).beginMillis()
