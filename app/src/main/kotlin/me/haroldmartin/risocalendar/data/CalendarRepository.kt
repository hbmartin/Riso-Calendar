package me.haroldmartin.risocalendar.data

import kotlinx.coroutines.flow.Flow

/** Reads and changes the calendars stored on the device. */
internal interface CalendarRepository {
    /** Emits whenever calendars or events change, including through sync. */
    val changes: Flow<Unit>

    suspend fun calendars(): List<CalendarInfo>

    /** Returns occurrences that overlap [range], limited to those matching [query] when it isn't blank. */
    suspend fun instances(range: TimeRange, query: String = ""): List<EventInstance>

    suspend fun detail(instance: EventInstance): EventDetail?

    /** Returns email addresses of people from existing events, most common first. */
    suspend fun knownGuests(): List<String>

    /** Stores [draft] as a new event, or in place of [target]. Returns whether it was stored. */
    suspend fun save(draft: EventDraft, target: EditTarget?): Boolean

    suspend fun delete(instance: EventInstance, scope: EditScope): Boolean

    suspend fun respond(instance: EventInstance, rsvp: Rsvp): Boolean

    /** Asks every account to sync its calendars now. */
    suspend fun sync()
}
