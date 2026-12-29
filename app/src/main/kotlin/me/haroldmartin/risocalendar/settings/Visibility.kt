package me.haroldmartin.risocalendar.settings

import me.haroldmartin.risocalendar.data.EventInstance
import me.haroldmartin.risocalendar.data.Rsvp

/** The events the user wants to see: none from hidden calendars, and declined ones only when asked for. */
internal fun Settings.visible(events: List<EventInstance>): List<EventInstance> = events.filter { event ->
    event.calendarId !in hidden && (view.isDeclinedShown || event.rsvp != Rsvp.Declined)
}
