package me.haroldmartin.risocalendar.diagnostics

import me.haroldmartin.risocalendar.data.Attendee
import me.haroldmartin.risocalendar.data.CalendarInfo
import me.haroldmartin.risocalendar.data.CalendarRepository
import me.haroldmartin.risocalendar.data.EditScope
import me.haroldmartin.risocalendar.data.EditTarget
import me.haroldmartin.risocalendar.data.EventDetail
import me.haroldmartin.risocalendar.data.EventDraft
import me.haroldmartin.risocalendar.data.EventInstance
import me.haroldmartin.risocalendar.data.Repeat
import me.haroldmartin.risocalendar.data.Rsvp
import me.haroldmartin.risocalendar.data.TimeRange
import me.haroldmartin.risocalendar.data.beginMillis
import me.haroldmartin.risocalendar.data.endMillis
import me.haroldmartin.risocalendar.data.toRule
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

private fun EventInstance.isSame(other: EventInstance): Boolean = eventId == other.eventId && begin == other.begin

private fun EventDraft.toDetail(id: Long): EventDetail {
    val rule = (repeat as? Repeat.Rule)?.run { recurrence.toRule(zone) } ?: (repeat as? Repeat.Raw)?.rule.orEmpty()
    val instance = EventInstance(
        eventId = id,
        calendarId = calendarId,
        title = title,
        location = location,
        begin = beginMillis(),
        end = endMillis(),
        isAllDay = isAllDay,
        rsvp = Rsvp.None,
        isRecurring = rule.isNotBlank(),
        organizer = SAMPLE_OWNER,
    )
    return EventDetail(
        instance = instance,
        description = description,
        zone = zone.id,
        rule = rule,
        attendees = guests.map { Attendee(name = "", email = it, rsvp = Rsvp.Invited, isOrganizer = false) },
        reminders = reminders,
        availability = availability,
        visibility = visibility,
        permissions = permissions,
        isEditable = true,
    )
}

/**
 * Calendars held in memory, for trying the app on an emulator or a device with no account, and for tests.
 * It behaves like the device's storage as far as the screens can tell, and forgets everything when the app stops.
 */
internal class SampleCalendar(clock: Clock = Clock.systemDefaultZone()) : CalendarRepository {
    private val data = MutableStateFlow(sampleData(LocalDate.now(clock), clock.zone))

    override val changes: Flow<Unit> = data.drop(1).map { }

    override suspend fun calendars(): List<CalendarInfo> = data.value.calendars

    override suspend fun instances(range: TimeRange, query: String): List<EventInstance> = data.value.events
        .asSequence()
        .map { it.instance }
        .filter { it.begin < range.end && it.end > range.begin }
        .filter { it.title.contains(query, ignoreCase = true) || it.location.contains(query, ignoreCase = true) }
        .toList()

    override suspend fun detail(instance: EventInstance): EventDetail? =
        data.value.events.find { it.instance.isSame(instance) }

    override suspend fun knownGuests(): List<String> =
        data.value.events.flatMap { event -> event.attendees.map { it.email } }.distinct()

    // Changing one occurrence splits it off as an event of its own, as the device's storage does.
    override suspend fun save(draft: EventDraft, target: EditTarget?): Boolean {
        data.update { before ->
            val nextId = (before.events.maxOfOrNull { it.instance.eventId } ?: 0) + 1
            val old = target?.run { detail.instance }
            val kept = before.events.filterNot { event ->
                old != null && if (target.scope == EditScope.ThisEvent) {
                    event.instance.isSame(old)
                } else {
                    event.instance.eventId == old.eventId
                }
            }
            val id = if (old != null && target.scope == EditScope.AllEvents) old.eventId else nextId
            before.copy(events = kept + draft.toDetail(id))
        }
        return true
    }

    override suspend fun delete(instance: EventInstance, scope: EditScope): Boolean {
        data.update { before ->
            before.copy(
                events = before.events.filterNot { event ->
                    if (scope == EditScope.ThisEvent) {
                        event.instance.isSame(instance)
                    } else {
                        event.instance.eventId == instance.eventId
                    }
                },
            )
        }
        return true
    }

    // Answering a repeating invitation answers the whole series.
    override suspend fun respond(instance: EventInstance, rsvp: Rsvp): Boolean {
        data.update { before ->
            before.copy(
                events = before.events.map { event ->
                    if (event.instance.eventId == instance.eventId) {
                        event.copy(instance = event.instance.copy(rsvp = rsvp))
                    } else {
                        event
                    }
                },
            )
        }
        return true
    }

    override suspend fun sync() = Unit
}
