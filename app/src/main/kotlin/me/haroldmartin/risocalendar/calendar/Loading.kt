package me.haroldmartin.risocalendar.calendar

import me.haroldmartin.risocalendar.data.EventInstance
import me.haroldmartin.risocalendar.data.Rsvp
import me.haroldmartin.risocalendar.data.firstDay
import me.haroldmartin.risocalendar.data.isOn
import me.haroldmartin.risocalendar.data.isSameOccurrence
import me.haroldmartin.risocalendar.data.lastDay
import me.haroldmartin.risocalendar.settings.Settings
import me.haroldmartin.risocalendar.settings.ViewMode
import me.haroldmartin.risocalendar.settings.visible
import java.time.ZoneId

private fun eventOrder(zone: ZoneId): Comparator<EventInstance> =
    compareBy({ it.firstDay(zone) }, { !it.isAllDay }, { it.begin }, { it.title })

/** Sorts by day, all-day events first, then by start time. */
internal fun List<EventInstance>.inOrder(zone: ZoneId): List<EventInstance> = sortedWith(eventOrder(zone))

// Events still to come from the selected day on. Today's finished events drop out.
private fun CalendarState.upcoming(events: List<EventInstance>, now: Long): List<EventInstance> = events
    .asSequence()
    .filter { it.lastDay(zone) >= selectedDay }
    .filter { selectedDay != today || it.isAllDay || it.end > now }
    .sortedWith(eventOrder(zone))
    .take(LIST_LIMIT)
    .toList()

private fun CalendarState.refreshed(old: EventInstance): EventInstance {
    val pool = events + agenda + invites
    val same = pool.find { it.isSameOccurrence(old) }
    val moved = pool.find { it.eventId == old.eventId }.takeIf { !old.isRecurring }
    return same ?: moved ?: old
}

/**
 * Takes in fresh data and keeps the open event pointing at its newest copy. The agenda and the invitations keep
 * only what [settings] show, so a list is never cut short by events the screen then hides.
 */
internal fun CalendarState.with(loaded: Loaded, settings: Settings): CalendarState {
    val candidates = settings.visible(loaded.agenda)
    val next = copy(
        now = loaded.now,
        calendars = loaded.calendars,
        events = loaded.events.inOrder(zone),
        agenda = upcoming(candidates, loaded.now),
        agendaCandidates = candidates,
        invites = loaded.invites
            .asSequence()
            .filter { it.rsvp == Rsvp.Invited && it.calendarId !in settings.hidden }
            .sortedWith(eventOrder(zone))
            .distinctBy { it.eventId }
            .take(LIST_LIMIT)
            .toList(),
        isLoaded = true,
    )
    return next.copy(selected = selected?.let(next::refreshed))
}

/**
 * Moves the clock on to [now]. Events that finished since then leave today's agenda and later ones move up into
 * their place, as they do on a reload.
 */
internal fun CalendarState.asOf(now: Long): CalendarState = copy(now = now, agenda = upcoming(agendaCandidates, now))

/** Opens [instance] in the side pane and, when asked, turns the calendar view to it. */
internal fun CalendarState.opened(instance: EventInstance, mode: ViewMode, isRevealed: Boolean): CalendarState {
    val day = if (instance.isOn(selectedDay, zone)) selectedDay else instance.firstDay(zone)
    val shown = copy(selected = instance, detail = detail?.takeIf { it.instance == instance })
    val readable = if (mode == ViewMode.Year) ViewMode.Month else mode
    return if (isRevealed) shown.copy(anchor = day, mode = readable) else shown
}
