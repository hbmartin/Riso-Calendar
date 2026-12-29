package me.haroldmartin.risocalendar.data

import android.content.ContentProviderOperation
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.provider.CalendarContract.Attendees
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Reminders

private const val BY_EVENT = "event_id=?"

/** Adds [draft] with its reminders and guests as one change, so a failure leaves nothing half-written. */
internal fun ContentResolver.insertEvent(draft: EventDraft): Boolean {
    val owner = ownerOf(draft.calendarId)
    val event = draft.eventValues(seriesStart = draft.beginMillis()).apply {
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
 * the same amount, so every occurrence shifts together.
 */
internal fun ContentResolver.updateEvent(draft: EventDraft, target: EditTarget): Boolean {
    val detail = target.detail
    val eventId = detail.instance.eventId
    val shift = draft.beginMillis() - detail.instance.begin
    val update = ContentProviderOperation.newUpdate(ContentUris.withAppendedId(Events.CONTENT_URI, eventId))
        .withValues(draft.eventValues(seriesStart = detail.seriesStart + shift))
        .build()
    return applyAll(listOf(update) + childOperations(eventId, draft, detail))
}

/** Changes one occurrence of a series by storing an exception to it. */
internal fun ContentResolver.insertException(draft: EventDraft, target: EditTarget): Boolean {
    val detail = target.detail
    val values = draft.exceptionValues(originalBegin = detail.instance.begin)
    val series = ContentUris.withAppendedId(Events.CONTENT_EXCEPTION_URI, detail.instance.eventId)
    val exceptionId = insert(series, values)?.lastPathSegment?.toLongOrNull()
    // The exception starts with the series' reminders and guests, so only the differences are written.
    val children = exceptionId?.let { id -> childOperations(id, draft, detail) }
    return children != null && (children.isEmpty() || applyAll(children))
}

private fun ContentResolver.childOperations(
    eventId: Long,
    draft: EventDraft,
    detail: EventDetail,
): List<ContentProviderOperation> {
    val owner = ownerOf(detail.instance.calendarId).lowercase()
    val existing = detail.attendees.map { it.email.lowercase() }.toSet()
    val wanted = draft.guests.map { it.lowercase() }.toSet()
    val removed = existing - wanted - owner
    val added = (wanted - existing).map(::guestValues)
    val isOwnerMissing = wanted.isNotEmpty() && owner.isNotBlank() && owner !in existing
    val people = if (isOwnerMissing) added + ownerValues(owner) else added
    val hasNewReminders = draft.reminders.sorted() != detail.reminders.sorted()
    val reminders = if (hasNewReminders) draft.reminders.map(::reminderValues) else emptyList()
    val event = eventId.toString()
    val byGuest = "$BY_EVENT AND ${Attendees.ATTENDEE_EMAIL}=? COLLATE NOCASE"
    return buildList {
        if (hasNewReminders) {
            val clear = ContentProviderOperation.newDelete(Reminders.CONTENT_URI)
            add(clear.withSelection(BY_EVENT, arrayOf(event)).build())
        }
        reminders.forEach { values ->
            values.put(Reminders.EVENT_ID, eventId)
            add(ContentProviderOperation.newInsert(Reminders.CONTENT_URI).withValues(values).build())
        }
        removed.forEach { email ->
            val remove = ContentProviderOperation.newDelete(Attendees.CONTENT_URI)
            add(remove.withSelection(byGuest, arrayOf(event, email)).build())
        }
        people.forEach { values ->
            values.put(Attendees.EVENT_ID, eventId)
            add(ContentProviderOperation.newInsert(Attendees.CONTENT_URI).withValues(values).build())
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
