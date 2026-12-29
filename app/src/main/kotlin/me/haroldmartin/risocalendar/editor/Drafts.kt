package me.haroldmartin.risocalendar.editor

import me.haroldmartin.risocalendar.calendar.CalendarState
import me.haroldmartin.risocalendar.data.CalendarInfo
import me.haroldmartin.risocalendar.data.EditScope
import me.haroldmartin.risocalendar.data.EventDetail
import me.haroldmartin.risocalendar.data.EventDraft
import me.haroldmartin.risocalendar.data.Repeat
import me.haroldmartin.risocalendar.data.endAt
import me.haroldmartin.risocalendar.data.lastDay
import me.haroldmartin.risocalendar.data.repeat
import me.haroldmartin.risocalendar.data.startAt
import me.haroldmartin.risocalendar.data.storedZone
import me.haroldmartin.risocalendar.settings.EventDefaults
import me.haroldmartin.risocalendar.settings.Settings
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit

private const val SLOT_MINUTES = 30L
private const val MORNING_HOUR = 9
private const val LAST_HOUR = 23

/** The calendar a new event goes to: the chosen default, else the account's main calendar, else any writable one. */
internal fun List<CalendarInfo>.forNewEvents(defaults: EventDefaults): CalendarInfo? {
    val writable = filter { it.isWritable }
    return writable.find { it.id == defaults.calendarId } ?: writable.find { it.isPrimary } ?: writable.firstOrNull()
}

// On today the next half hour; on any other day the morning, or the start of the day when that is later.
private fun CalendarState.sensibleStart(settings: Settings): LocalDateTime = if (selectedDay == today) {
    val current = Instant.ofEpochMilli(now).atZone(zone).toLocalDateTime().truncatedTo(ChronoUnit.MINUTES)
    val past = current.minute % SLOT_MINUTES
    current.plusMinutes(SLOT_MINUTES - past)
} else {
    selectedDay.atTime(maxOf(MORNING_HOUR, settings.view.dayStartHour).coerceAtMost(LAST_HOUR), 0)
}

/** A blank event on [calendar] with the user's defaults, starting at [start] or at the next sensible time. */
internal fun CalendarState.newDraft(calendar: CalendarInfo, settings: Settings, start: LocalDateTime?): EventDraft {
    val begin = start ?: sensibleStart(settings)
    return EventDraft(
        calendarId = calendar.id,
        start = begin,
        end = begin.plusMinutes(settings.events.durationMinutes.toLong()),
        zone = zone,
        reminders = listOfNotNull(settings.events.reminderMinutes),
    )
}

/**
 * The draft that edits one occurrence ([EditScope.ThisEvent]) or every occurrence of this event. A change to every
 * event keeps the repeat rule; a change to one occurrence cannot repeat. The times of a series are those on the
 * clock, so its length is the usual one even when the clocks change during this occurrence. Guests leave out the
 * calendar's own [owner], who always stays on the event.
 */
internal fun EventDetail.toDraft(scope: EditScope, state: CalendarState, owner: String): EventDraft {
    val zone = if (instance.isAllDay) state.zone else storedZone(state.zone)
    val start = instance.startAt(zone)
    val isSeries = scope == EditScope.AllEvents && instance.isRecurring
    return EventDraft(
        calendarId = instance.calendarId,
        start = if (instance.isAllDay) start.toLocalDate().atTime(MORNING_HOUR, 0) else start,
        end = when {
            instance.isAllDay -> instance.lastDay(zone).atTime(LocalTime.of(MORNING_HOUR + 1, 0))
            isSeries -> start.plus(Duration.ofMillis(instance.end - instance.begin))
            else -> instance.endAt(zone)
        },
        zone = zone,
        eventId = instance.eventId,
        title = instance.title,
        isAllDay = instance.isAllDay,
        repeat = if (scope == EditScope.AllEvents) repeat(zone) else Repeat.None,
        location = instance.location,
        description = description,
        guests = attendees.map { it.email }.filter { it.isNotBlank() && !it.equals(owner, ignoreCase = true) },
        permissions = permissions,
        reminders = reminders,
        availability = availability,
        visibility = visibility,
    )
}
