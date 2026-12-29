package me.haroldmartin.risocalendar.data

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

private fun EventInstance.zoneFor(zone: ZoneId): ZoneId = if (isAllDay) ZoneOffset.UTC else zone

/** The local start. All-day events ignore [zone] because they are stored as UTC days. */
internal fun EventInstance.startAt(zone: ZoneId): LocalDateTime =
    LocalDateTime.ofInstant(Instant.ofEpochMilli(begin), zoneFor(zone))

/** The local, exclusive end. */
internal fun EventInstance.endAt(zone: ZoneId): LocalDateTime =
    LocalDateTime.ofInstant(Instant.ofEpochMilli(end), zoneFor(zone))

internal fun EventInstance.firstDay(zone: ZoneId): LocalDate = startAt(zone).toLocalDate()

/** The last day the event touches. An event ending at midnight doesn't touch the following day. */
internal fun EventInstance.lastDay(zone: ZoneId): LocalDate {
    val lastMoment = Instant.ofEpochMilli(maxOf(begin, end - 1))
    return LocalDateTime.ofInstant(lastMoment, zoneFor(zone)).toLocalDate()
}

/** Whether [other] is this occurrence of this event, however much else about it has changed. */
internal fun EventInstance.isSameOccurrence(other: EventInstance): Boolean =
    eventId == other.eventId && begin == other.begin

internal fun EventInstance.isOn(day: LocalDate, zone: ZoneId): Boolean =
    !day.isBefore(firstDay(zone)) && !day.isAfter(lastDay(zone))

private fun LocalDate.utcMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

/** The range covering every moment of the days from [first] through [last] in [zone], and those days in UTC. */
internal fun dayRange(first: LocalDate, last: LocalDate, zone: ZoneId): TimeRange {
    val localBegin = first.atStartOfDay(zone).toInstant().toEpochMilli()
    val localEnd = last.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    return TimeRange(
        begin = minOf(localBegin, first.utcMillis()),
        end = maxOf(localEnd, last.plusDays(1).utcMillis()),
    )
}

/** The start of the draft in epoch milliseconds, as the calendar stores it. */
internal fun EventDraft.beginMillis(): Long = if (isAllDay) {
    start.toLocalDate().utcMillis()
} else {
    start.atZone(zone).toInstant().toEpochMilli()
}

/** The exclusive end of the draft in epoch milliseconds, as the calendar stores it. */
internal fun EventDraft.endMillis(): Long = if (isAllDay) {
    end.toLocalDate().plusDays(1).utcMillis()
} else {
    end.atZone(zone).toInstant().toEpochMilli()
}
