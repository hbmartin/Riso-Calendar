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

// The first day from [date] on that is one of the weekdays and in a week the series happens in when it does on [to].
// Weeks count from Monday, which is what a rule without a week start means.
private fun Recurrence.firstDayInStep(date: LocalDate, to: LocalDate): LocalDate {
    val monday = to.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val step = interval.toLong()
    return days.minOfOrNull { day ->
        val near = monday.with(TemporalAdjusters.nextOrSame(day))
        near.minusWeeks(step * Math.floorDiv(ChronoUnit.DAYS.between(date, near), step * DAYS_IN_WEEK))
    } ?: date
}

/**
 * The day a series that began on [first] begins on once its occurrence on [from] moves to [to]. Every occurrence moves
 * along by as many days. The series can begin a little later than that when it would otherwise skip [to], because its
 * weeks would be the wrong ones of every other week, or its first month has no such day.
 */
internal fun Recurrence.movedStart(first: LocalDate, from: LocalDate, to: LocalDate): LocalDate {
    val moved = first.plusDays(ChronoUnit.DAYS.between(from, to))
    val months = ChronoUnit.MONTHS.between(YearMonth.from(first), YearMonth.from(from))
    return when (frequency) {
        Frequency.Daily -> moved
        Frequency.Weekly -> firstDayInStep(moved, to)
        Frequency.Monthly -> to.steppedBack(months, step = interval.toLong())
        Frequency.Yearly -> to.steppedBack(months, step = interval * MONTHS_IN_YEAR)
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
    val first = if (detail == null) begin else seriesStart(detail, begin)
    return !isAllDay && !isKept && Instant.ofEpochMilli(first).atZone(zone).toLocalTime() != start.toLocalTime()
}

// Every occurrence moves by as many days as the edited one and takes its time of day. Counting milliseconds instead
// would shift the series by an hour whenever the clocks changed between its first occurrence and the edited one.
private fun EventDraft.movedSeriesStart(detail: EventDetail): Long {
    val own = detail.storedZone(zone)
    val first = Instant.ofEpochMilli(detail.seriesStart).atZone(own).toLocalDate()
    val from = detail.instance.firstDay(own)
    val to = start.toLocalDate()
    val moved = (repeat as? Repeat.Rule)?.run { recurrence.movedStart(first, from, to) }
        ?: first.plusDays(ChronoUnit.DAYS.between(from, to))
    return copy(start = moved.atTime(start.toLocalTime())).beginMillis()
}
