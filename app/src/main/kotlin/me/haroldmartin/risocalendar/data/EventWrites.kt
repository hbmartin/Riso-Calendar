package me.haroldmartin.risocalendar.data

import android.content.ContentProviderOperation
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.net.Uri
import android.provider.CalendarContract.Attendees
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Reminders

private const val BY_EVENT = "event_id=?"

/** Adds [draft] with its reminders and guests as one change, so a failure leaves nothing half-written. */
internal fun ContentResolver.insertEvent(draft: EventDraft): Boolean {
    val owner = ownerOf(draft.calendarId)
    val schedule = draft.schedule()
    val event = draft.eventValues(schedule, seriesStart = schedule.begin).apply {
        put(Events.CALENDAR_ID, draft.calendarId)
        put(Events.STATUS, Events.STATUS_CONFIRMED)
    }
    val guests = draft.guests.map(::guestValues)
    val people = if (guests.isEmpty() || owner.isBlank()) guests else listOf(ownerValues(owner)) + guests
    val operations = buildList {
        add(ContentProviderOperation.newInsert(Events.CONTENT_URI).withValues(event).build())
        draft.reminders.forEach { minutes ->
            val reminder = ContentProviderOperation.newInsert(Reminders.CONTENT_URI)
                .withValues(reminderValues(minutes))
                .withValueBackReference(Reminders.EVENT_ID, 0)
            add(reminder.build())
        }
        people.forEach { person ->
            val attendee = ContentProviderOperation.newInsert(Attendees.CONTENT_URI)
                .withValues(person)
                .withValueBackReference(Attendees.EVENT_ID, 0)
            add(attendee.build())
        }
    }
    return applyAll(operations)
}

/**
 * Changes a single event or a whole series. Editing a later occurrence of a series moves the first occurrence by
 * as many days and to the same time of day, so every occurrence shifts together. A series that lists its dates can't
 * be moved, because the list would stay behind. The save also fails when the event is no longer there.
 */
internal fun ContentResolver.updateEvent(draft: EventDraft, target: EditTarget): Boolean {
    val detail = target.detail
    val eventId = detail.instance.eventId
    val schedule = draft.schedule(target)
    val hasDates = detail.dates.isNotBlank() && draft.repeat == detail.repeat(draft.zone)
    val seriesStart = if (schedule.rule == null) schedule.begin else draft.seriesStart(detail, schedule.begin)
    val values = draft.eventValues(schedule, seriesStart = seriesStart)
    if (!hasDates) values.putNull(Events.RDATE)
    val update = ContentProviderOperation.newUpdate(ContentUris.withAppendedId(Events.CONTENT_URI, eventId))
        .withValues(values)
        .withExpectedCount(1)
        .build()
    val isTorn = hasDates && !draft.isStartKept(detail, schedule.begin)
    return !isTorn && applyAll(listOf(update) + childOperations(Owner.Stored(eventId), draft, detail))
}

/**
 * Changes one occurrence of a series by storing an exception to it. The exception starts with the series'
 * reminders and guests, so only the differences are written, in the same change as the exception itself.
 */
internal fun ContentResolver.insertException(draft: EventDraft, target: EditTarget): Boolean {
    val detail = target.detail
    val values = draft.exceptionValues(draft.schedule(target), originalBegin = detail.instance.begin)
    val series = ContentUris.withAppendedId(Events.CONTENT_EXCEPTION_URI, detail.instance.eventId)
    val exception = ContentProviderOperation.newInsert(series).withValues(values).build()
    return applyAll(listOf(exception) + childOperations(Owner.First, draft, detail))
}

// The event that reminders and guests belong to: one already stored, or the one the first operation of the same
// change creates.
private sealed interface Owner {
    data class Stored(val eventId: Long) : Owner

    data object First : Owner
}

private fun ContentProviderOperation.Builder.owned(by: Owner, column: String): ContentProviderOperation =
    when (by) {
        is Owner.Stored -> withValue(column, by.eventId)
        Owner.First -> withValueBackReference(column, 0)
    }.build()

// A delete of the owner's rows that also match [where], whose first argument is the owner.
private fun Owner.delete(uri: Uri, where: String, args: List<String>): ContentProviderOperation {
    val delete = ContentProviderOperation.newDelete(uri)
    return when (this) {
        is Owner.Stored -> delete.withSelection(where, (listOf(eventId.toString()) + args).toTypedArray())
        Owner.First -> delete.withSelection(where, (listOf("") + args).toTypedArray()).withSelectionBackReference(0, 0)
    }.build()
}

private fun ContentResolver.childOperations(
    owner: Owner,
    draft: EventDraft,
    detail: EventDetail,
): List<ContentProviderOperation> {
    val self = ownerOf(detail.instance.calendarId).lowercase()
    val existing = detail.attendees.map { it.email.lowercase() }.toSet()
    val wanted = draft.guests.map { it.lowercase() }.toSet()
    val removed = existing - wanted - self
    val added = (wanted - existing).map(::guestValues)
    val isSelfMissing = wanted.isNotEmpty() && self.isNotBlank() && self !in existing
    val people = if (isSelfMissing) added + ownerValues(self) else added
    val hasNewReminders = draft.reminders.sorted() != detail.reminders.sorted()
    val reminders = if (hasNewReminders) draft.reminders.map(::reminderValues) else emptyList()
    val byGuest = "$BY_EVENT AND ${Attendees.ATTENDEE_EMAIL}=? COLLATE NOCASE"
    return buildList {
        if (hasNewReminders) add(owner.delete(Reminders.CONTENT_URI, BY_EVENT, emptyList()))
        reminders.forEach { values ->
            val insert = ContentProviderOperation.newInsert(Reminders.CONTENT_URI).withValues(values)
            add(insert.owned(owner, Reminders.EVENT_ID))
        }
        removed.forEach { email -> add(owner.delete(Attendees.CONTENT_URI, byGuest, listOf(email))) }
        people.forEach { values ->
            val insert = ContentProviderOperation.newInsert(Attendees.CONTENT_URI).withValues(values)
            add(insert.owned(owner, Attendees.EVENT_ID))
        }
    }
}

/** Removes a single event, a whole series, or one occurrence of a series by cancelling it. */
internal fun ContentResolver.deleteEvent(instance: EventInstance, scope: EditScope): Boolean =
    if (instance.isRecurring && scope == EditScope.ThisEvent) {
        val cancelled = ContentValues().apply {
            put(Events.ORIGINAL_INSTANCE_TIME, instance.begin)
            put(Events.STATUS, Events.STATUS_CANCELED)
        }
        insert(ContentUris.withAppendedId(Events.CONTENT_EXCEPTION_URI, instance.eventId), cancelled) != null
    } else {
        delete(ContentUris.withAppendedId(Events.CONTENT_URI, instance.eventId), null, null) > 0
    }

/** Stores the calendar owner's answer on their guest entry; sync then sends it to the organizer. */
internal fun ContentResolver.respondTo(instance: EventInstance, rsvp: Rsvp): Boolean {
    val owner = ownerOf(instance.calendarId)
    val query = Query(
        uri = Attendees.CONTENT_URI,
        columns = listOf(Attendees._ID, Attendees.ATTENDEE_EMAIL),
        where = BY_EVENT,
        args = listOf(instance.eventId.toString()),
    )
    val entries = rows(query) { row -> row.long(Attendees._ID) to row.text(Attendees.ATTENDEE_EMAIL) }
    val entryId = entries.find { (_, email) -> email.equals(owner, ignoreCase = true) }?.first
    val answer = ContentValues().apply { put(Attendees.ATTENDEE_STATUS, rsvp.toStatus()) }
    return entryId != null && update(ContentUris.withAppendedId(Attendees.CONTENT_URI, entryId), answer, null, null) > 0
}
