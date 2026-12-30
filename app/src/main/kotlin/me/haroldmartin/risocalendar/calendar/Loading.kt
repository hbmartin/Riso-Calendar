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
import me.haroldmartin.risocalendar.widget.endIn
import java.time.ZoneId

private fun eventOrder(zone: ZoneId): Comparator<EventInstance> =
    compareBy({ it.firstDay(zone) }, { !it.isAllDay }, { it.begin }, { it.title })

/** Sorts by day, all-day events first, then by start time. */
internal fun List<EventInstance>.inOrder(zone: ZoneId): List<EventInstance> = sortedWith(eventOrder(zone))

// Events still to come from pre-sorted [candidates]. Today's finished timed events drop out.
private fun CalendarState.upcoming(candidates: List<EventInstance>, now: Long): List<EventInstance> =
    if (selectedDay == today) {
        candidates.asSequence().filter { it.isAllDay || it.end > now }.take(LIST_LIMIT).toList()
    } else {
        candidates.take(LIST_LIMIT)
    }

// Unanswered invitations whose occurrence has not ended yet, one per event. All-day ones last until local midnight.
private fun CalendarState.openInvites(candidates: List<EventInstance>, now: Long): List<EventInstance> = candidates
    .asSequence()
    .filter { it.endIn(zone) > now }
    .distinctBy { it.eventId }
    .take(LIST_LIMIT)
    .toList()

private fun CalendarState.refreshed(old: EventInstance): EventInstance {
    val pool = events + agenda + invites
    val same = pool.find { it.isSameOccurrence(old) }
    val moved = pool.find { it.eventId == old.eventId }.takeIf { !old.isRecurring }
    return same ?: moved ?: old
}

/** Visibility-filtered, ordered pools the agenda and unanswered invitations are picked from before [LIST_LIMIT]. */
internal data class LoadedLists(
    val agenda: List<EventInstance> = emptyList(),
    val invites: List<EventInstance> = emptyList(),
)

/** Filters and orders [this] for [state] under [settings] once, so clock checks need not re-sort on the main thread. */
internal fun Loaded.lists(state: CalendarState, settings: Settings): LoadedLists = LoadedLists(
    agenda = settings.visible(agenda).filter { it.lastDay(state.zone) >= state.selectedDay }.inOrder(state.zone),
    invites = invites
        .filter { it.rsvp == Rsvp.Invited && it.calendarId !in settings.hidden }
        .inOrder(state.zone),
)

/**
 * Takes in fresh data and keeps the open event pointing at its newest copy. The agenda and the invitations come from
 * [lists], which already leave out what the settings hide so a list is never cut short by hidden events.
 */
internal fun CalendarState.with(loaded: Loaded, lists: LoadedLists): CalendarState {
    val next = copy(
        now = loaded.now,
        calendars = loaded.calendars,
        events = loaded.events.inOrder(zone),
        agenda = upcoming(lists.agenda, loaded.now),
        invites = openInvites(lists.invites, loaded.now),
        isLoaded = true,
    )
    return next.copy(selected = selected?.let(next::refreshed))
}

/**
 * Moves the clock on to [now]. Events and invitations that finished by then leave today's agenda and the invitations
 * list, and later ones move up into their place, as they do on a reload. Leaves the state unchanged when nothing drops
 * out so the screen does not redraw.
 */
internal fun CalendarState.asOf(now: Long, lists: LoadedLists): CalendarState {
    val nextAgenda = if (selectedDay == today) upcoming(lists.agenda, now) else agenda
    val nextInvites = openInvites(lists.invites, now)
    return if (nextAgenda == agenda && nextInvites == invites) {
        this
    } else {
        copy(now = now, agenda = nextAgenda, invites = nextInvites)
    }
}

/** Opens [instance] in the side pane and, when asked, turns the calendar view to it. */
internal fun CalendarState.opened(instance: EventInstance, mode: ViewMode, isRevealed: Boolean): CalendarState {
    val day = if (instance.isOn(selectedDay, zone)) selectedDay else instance.firstDay(zone)
    val shown = copy(selected = instance, detail = detail?.takeIf { it.instance == instance })
    val readable = if (mode == ViewMode.Year) ViewMode.Month else mode
    return if (isRevealed) shown.copy(anchor = day, mode = readable) else shown
}
