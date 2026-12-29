package me.haroldmartin.risocalendar.data

import android.content.ContentValues
import android.provider.CalendarContract.Attendees
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Reminders
import java.time.Duration
import java.time.temporal.ChronoUnit

private const val MILLIS_IN_SECOND = 1000L
private const val MILLIS_IN_DAY = 86_400_000L

internal fun Boolean.toFlag(): Int = if (this) 1 else 0

private fun EventDraft.duration(schedule: Schedule): String {
    val length = schedule.end - schedule.begin
    return if (isAllDay) "P${length / MILLIS_IN_DAY}D" else "P${length / MILLIS_IN_SECOND}S"
}

internal fun Availability.toColumn(): Int =
    if (this == Availability.Free) Events.AVAILABILITY_FREE else Events.AVAILABILITY_BUSY

internal fun Visibility.toColumn(): Int = when (this) {
    Visibility.Default -> Events.ACCESS_DEFAULT
    Visibility.Public -> Events.ACCESS_PUBLIC
    Visibility.Private -> Events.ACCESS_PRIVATE
}

private fun ContentValues.putGuestRights(permissions: GuestPermissions) {
    put(Events.GUESTS_CAN_MODIFY, permissions.isModifyAllowed.toFlag())
    put(Events.GUESTS_CAN_INVITE_OTHERS, permissions.isInviteAllowed.toFlag())
    put(Events.GUESTS_CAN_SEE_GUESTS, permissions.isGuestListVisible.toFlag())
}

// The length every occurrence of a series has by the clock. The one being edited can really last an hour more or less
// when the clocks change during it, which says nothing about the others.
private fun EventDraft.seriesDuration(): String = if (isAllDay) {
    "P${ChronoUnit.DAYS.between(start.toLocalDate(), end.toLocalDate()) + 1}D"
} else {
    "P${Duration.between(start, end).seconds}S"
}

/**
 * The stored fields of this draft. A repeating event stores its length and rule and no end, and starts at
 * [seriesStart]. A single event stores its end and no dates of a series.
 */
internal fun EventDraft.eventValues(schedule: Schedule, seriesStart: Long): ContentValues = ContentValues().apply {
    put(Events.TITLE, title.trim())
    put(Events.EVENT_LOCATION, location.trim())
    put(Events.DESCRIPTION, description.trim())
    put(Events.ALL_DAY, isAllDay.toFlag())
    put(Events.EVENT_TIMEZONE, storedZone().id)
    put(Events.AVAILABILITY, availability.toColumn())
    put(Events.ACCESS_LEVEL, visibility.toColumn())
    put(Events.HAS_ALARM, reminders.isNotEmpty().toFlag())
    put(Events.HAS_ATTENDEE_DATA, 1)
    putGuestRights(permissions)
    if (schedule.rule == null) {
        put(Events.DTSTART, schedule.begin)
        put(Events.DTEND, schedule.end)
        putNull(Events.DURATION)
        putNull(Events.RRULE)
        putNull(Events.RDATE)
    } else {
        put(Events.DTSTART, seriesStart)
        put(Events.DURATION, seriesDuration())
        put(Events.RRULE, schedule.rule.ifBlank { null })
        putNull(Events.DTEND)
    }
}

internal fun reminderValues(minutes: Int): ContentValues = ContentValues().apply {
    put(Reminders.MINUTES, minutes)
    put(Reminders.METHOD, Reminders.METHOD_ALERT)
}

internal fun guestValues(email: String): ContentValues = ContentValues().apply {
    put(Attendees.ATTENDEE_EMAIL, email)
    put(Attendees.ATTENDEE_RELATIONSHIP, Attendees.RELATIONSHIP_ATTENDEE)
    put(Attendees.ATTENDEE_TYPE, Attendees.TYPE_REQUIRED)
    put(Attendees.ATTENDEE_STATUS, Attendees.ATTENDEE_STATUS_NONE)
}

internal fun ownerValues(email: String): ContentValues = ContentValues().apply {
    put(Attendees.ATTENDEE_EMAIL, email)
    put(Attendees.ATTENDEE_RELATIONSHIP, Attendees.RELATIONSHIP_ORGANIZER)
    put(Attendees.ATTENDEE_TYPE, Attendees.TYPE_REQUIRED)
    put(Attendees.ATTENDEE_STATUS, Attendees.ATTENDEE_STATUS_ACCEPTED)
}

/** The fields an exception to a series may replace for the occurrence that began at [originalBegin]. */
internal fun EventDraft.exceptionValues(schedule: Schedule, originalBegin: Long): ContentValues =
    ContentValues().apply {
        put(Events.ORIGINAL_INSTANCE_TIME, originalBegin)
        put(Events.TITLE, title.trim())
        put(Events.EVENT_LOCATION, location.trim())
        put(Events.DESCRIPTION, description.trim())
        put(Events.DTSTART, schedule.begin)
        put(Events.DURATION, duration(schedule))
        put(Events.ALL_DAY, isAllDay.toFlag())
        put(Events.EVENT_TIMEZONE, storedZone().id)
        put(Events.AVAILABILITY, availability.toColumn())
        put(Events.ACCESS_LEVEL, visibility.toColumn())
        putGuestRights(permissions)
    }
