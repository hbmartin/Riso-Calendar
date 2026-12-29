package me.haroldmartin.risocalendar.data

import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoField
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.time.temporal.WeekFields

internal const val DAYS_IN_WEEK = 7
internal const val MINUTES_IN_DAY = 1440

// Short events still need room for a line of text and a touch.
private const val SHORTEST_SLOT_MINUTES = 30

/** The seven days of the week containing [day], starting on [weekStart]. */
internal fun weekOf(day: LocalDate, weekStart: DayOfWeek): List<LocalDate> {
    val first = day.with(TemporalAdjusters.previousOrSame(weekStart))
    return List(DAYS_IN_WEEK) { offset -> first.plusDays(offset.toLong()) }
}

/** The weeks that show all of [month], padded with days of the months around it. */
internal fun monthGrid(month: YearMonth, weekStart: DayOfWeek): List<List<LocalDate>> {
    val first = month.atDay(1).with(TemporalAdjusters.previousOrSame(weekStart))
    val last = month.atEndOfMonth().with(TemporalAdjusters.nextOrSame(weekStart.minus(1)))
    val count = ChronoUnit.DAYS.between(first, last).toInt() + 1
    return List(count) { offset -> first.plusDays(offset.toLong()) }.chunked(DAYS_IN_WEEK)
}

/** The week number of [day]: ISO numbering for Monday weeks, otherwise the week containing 1 January is week 1. */
internal fun weekNumber(day: LocalDate, weekStart: DayOfWeek): Int {
    val fields = if (weekStart == DayOfWeek.MONDAY) WeekFields.ISO else WeekFields.of(weekStart, 1)
    return day.get(fields.weekOfWeekBasedYear())
}

/** A span of minutes after midnight within one day. The end is exclusive and at most [MINUTES_IN_DAY]. */
internal data class TimeSlot(val start: Int, val end: Int)

/** An item in a zero-based column beside the items it overlaps, out of the columns their group needs. */
internal data class Placed<T>(val item: T, val slot: TimeSlot, val column: Int, val columns: Int)

private data class Seat<T>(val item: T, val slot: TimeSlot, val column: Int)

private data class Cluster<T>(val seats: List<Seat<T>>, val columnEnds: List<Int>)

/**
 * The part of a timed event that falls on [day], or `null` when it doesn't touch that day. Minutes are read off the
 * clock in [zone], the way the timeline is drawn, so an event at 10:00 sits at 10:00 on a day the clocks change too.
 * The one exception keeps an event visible at its length when the clock shows its end before its start.
 */
internal fun EventInstance.slotOn(day: LocalDate, zone: ZoneId): TimeSlot? {
    val dayBegin = day.atStartOfDay(zone).toInstant().toEpochMilli()
    val dayEnd = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    val isTouching = begin < dayEnd && (end > dayBegin || begin == dayBegin)
    return if (isTouching && !isAllDay) {
        val shown = maxOf(begin, dayBegin)
        val start = if (begin <= dayBegin) 0 else minuteOfDay(begin, zone)
        val clockEnd = if (end >= dayEnd) MINUTES_IN_DAY else minuteOfDay(end, zone)
        // Through the hour a clock change repeats, an event can end no later on the clock than it starts. Its
        // length then says how far down it reaches.
        val finish = if (clockEnd <= start && end > shown) {
            minOf(start + Duration.ofMillis(end - shown).toMinutes().toInt(), MINUTES_IN_DAY)
        } else {
            clockEnd
        }
        val clampedStart = start.coerceIn(0, MINUTES_IN_DAY - SHORTEST_SLOT_MINUTES)
        TimeSlot(start = clampedStart, end = maxOf(finish, clampedStart + SHORTEST_SLOT_MINUTES))
    } else {
        null
    }
}

private fun minuteOfDay(millis: Long, zone: ZoneId): Int =
    Instant.ofEpochMilli(millis).atZone(zone).get(ChronoField.MINUTE_OF_DAY)

/** Assigns overlapping items to side-by-side columns, the way a day timeline draws them. */
internal fun <T> placeInColumns(items: List<Pair<T, TimeSlot>>): List<Placed<T>> = items
    .sortedWith(compareBy({ it.second.start }, { -it.second.end }))
    .fold(emptyList<Cluster<T>>()) { clusters, (item, slot) -> clusters.seat(item, slot) }
    .flatMap { cluster ->
        cluster.seats.map { seat ->
            Placed(item = seat.item, slot = seat.slot, column = seat.column, columns = cluster.columnEnds.size)
        }
    }

private fun <T> List<Cluster<T>>.seat(item: T, slot: TimeSlot): List<Cluster<T>> {
    val current = lastOrNull()
    val currentEnd = current?.run { columnEnds.maxOrNull() } ?: 0
    return if (current == null || slot.start >= currentEnd) {
        this + Cluster(seats = listOf(Seat(item, slot, column = 0)), columnEnds = listOf(slot.end))
    } else {
        val free = current.columnEnds.indexOfFirst { it <= slot.start }
        val column = if (free >= 0) free else current.columnEnds.size
        val ends = if (free >= 0) {
            current.columnEnds.mapIndexed { index, end -> if (index == free) slot.end else end }
        } else {
            current.columnEnds + slot.end
        }
        dropLast(1) + Cluster(seats = current.seats + Seat(item, slot, column), columnEnds = ends)
    }
}
