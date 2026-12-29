package me.haroldmartin.risocalendar.data

import android.content.ContentResolver
import android.content.ContentUris
import android.database.Cursor
import android.provider.CalendarContract.Attendees
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Instances
import android.provider.CalendarContract.Reminders

private const val MOST_GUESTS = 200
private const val GROUP_SUFFIX = "calendar.google.com"
private const val BY_EVENT = "event_id=?"

private val CALENDAR_COLUMNS = listOf(
    Calendars._ID,
    Calendars.CALENDAR_DISPLAY_NAME,
    Calendars.ACCOUNT_NAME,
    Calendars.ACCOUNT_TYPE,
    Calendars.OWNER_ACCOUNT,
    Calendars.CALENDAR_COLOR,
    Calendars.CALENDAR_ACCESS_LEVEL,
    Calendars.IS_PRIMARY,
)

private val INSTANCE_COLUMNS = listOf(
    Instances.EVENT_ID,
    Instances.CALENDAR_ID,
    Instances.TITLE,
    Instances.EVENT_LOCATION,
    Instances.BEGIN,
    Instances.END,
    Instances.ALL_DAY,
    Instances.SELF_ATTENDEE_STATUS,
    Instances.RRULE,
    Instances.RDATE,
    Instances.ORGANIZER,
    Instances.STATUS,
)

private val DETAIL_COLUMNS = listOf(
    Events.DESCRIPTION,
    Events.EVENT_TIMEZONE,
    Events.RRULE,
    Events.RDATE,
    Events.DTSTART,
    Events.AVAILABILITY,
    Events.ACCESS_LEVEL,
    Events.GUESTS_CAN_MODIFY,
    Events.GUESTS_CAN_INVITE_OTHERS,
    Events.GUESTS_CAN_SEE_GUESTS,
    Events.ORGANIZER,
    Events.OWNER_ACCOUNT,
    Events.CALENDAR_ACCESS_LEVEL,
)

private val ATTENDEE_COLUMNS = listOf(
    Attendees.ATTENDEE_NAME,
    Attendees.ATTENDEE_EMAIL,
    Attendees.ATTENDEE_STATUS,
    Attendees.ATTENDEE_RELATIONSHIP,
)

internal fun Int.toRsvp(): Rsvp = when (this) {
    Attendees.ATTENDEE_STATUS_ACCEPTED -> Rsvp.Accepted
    Attendees.ATTENDEE_STATUS_DECLINED -> Rsvp.Declined
    Attendees.ATTENDEE_STATUS_INVITED -> Rsvp.Invited
    Attendees.ATTENDEE_STATUS_TENTATIVE -> Rsvp.Tentative
    else -> Rsvp.None
}

internal fun Rsvp.toStatus(): Int = when (this) {
    Rsvp.Accepted -> Attendees.ATTENDEE_STATUS_ACCEPTED
    Rsvp.Declined -> Attendees.ATTENDEE_STATUS_DECLINED
    Rsvp.Invited -> Attendees.ATTENDEE_STATUS_INVITED
    Rsvp.Tentative -> Attendees.ATTENDEE_STATUS_TENTATIVE
    Rsvp.None -> Attendees.ATTENDEE_STATUS_NONE
}

internal fun ContentResolver.queryCalendars(): List<CalendarInfo> {
    val order = "${Calendars.ACCOUNT_NAME}, ${Calendars.IS_PRIMARY} DESC, ${Calendars.CALENDAR_DISPLAY_NAME}"
    return rows(Query(uri = Calendars.CONTENT_URI, columns = CALENDAR_COLUMNS, order = order)) { row ->
        CalendarInfo(
            id = row.long(Calendars._ID),
            name = row.text(Calendars.CALENDAR_DISPLAY_NAME),
            accountName = row.text(Calendars.ACCOUNT_NAME),
            accountType = row.text(Calendars.ACCOUNT_TYPE),
            ownerAccount = row.text(Calendars.OWNER_ACCOUNT),
            color = row.int(Calendars.CALENDAR_COLOR),
            isWritable = row.int(Calendars.CALENDAR_ACCESS_LEVEL) >= Calendars.CAL_ACCESS_CONTRIBUTOR,
            isPrimary = row.flag(Calendars.IS_PRIMARY),
        )
    }
}

/** Occurrences overlapping [range], limited to those matching [search] when it isn't blank. */
internal fun ContentResolver.queryInstances(range: TimeRange, search: String): List<EventInstance> {
    val base = if (search.isBlank()) Instances.CONTENT_URI else Instances.CONTENT_SEARCH_URI
    val span = base.buildUpon().appendPath(range.begin.toString()).appendPath(range.end.toString())
    val uri = if (search.isBlank()) span.build() else span.appendPath(search.trim()).build()
    val order = "${Instances.BEGIN}, ${Instances.TITLE}"
    // The storage also returns what merely borders the span: an event that ends as it begins, or begins as it ends.
    return rows(Query(uri = uri, columns = INSTANCE_COLUMNS, order = order)) { row ->
        row.toInstance()?.takeIf { it.begin < range.end && (it.end > range.begin || it.begin == range.begin) }
    }
}

private fun Cursor.toInstance(): EventInstance? = EventInstance(
    eventId = long(Instances.EVENT_ID),
    calendarId = long(Instances.CALENDAR_ID),
    title = text(Instances.TITLE),
    location = text(Instances.EVENT_LOCATION),
    begin = long(Instances.BEGIN),
    end = long(Instances.END),
    isAllDay = flag(Instances.ALL_DAY),
    rsvp = int(Instances.SELF_ATTENDEE_STATUS).toRsvp(),
    // A series may list its dates instead of following a rule.
    isRecurring = text(Instances.RRULE).isNotBlank() || text(Instances.RDATE).isNotBlank(),
    organizer = text(Instances.ORGANIZER),
).takeIf { int(Instances.STATUS) != Instances.STATUS_CANCELED }

internal fun ContentResolver.queryDetail(instance: EventInstance): EventDetail? {
    val event = instance.eventId.toString()
    val guestQuery = Query(
        uri = Attendees.CONTENT_URI,
        columns = ATTENDEE_COLUMNS,
        where = BY_EVENT,
        args = listOf(event),
    )
    val attendees = rows(guestQuery) { row ->
        Attendee(
            name = row.text(Attendees.ATTENDEE_NAME),
            email = row.text(Attendees.ATTENDEE_EMAIL),
            rsvp = row.int(Attendees.ATTENDEE_STATUS).toRsvp(),
            isOrganizer = row.int(Attendees.ATTENDEE_RELATIONSHIP) == Attendees.RELATIONSHIP_ORGANIZER,
        )
    }
    val reminders = rows(guestQuery.copy(uri = Reminders.CONTENT_URI, columns = listOf(Reminders.MINUTES))) { row ->
        row.int(Reminders.MINUTES)
    }
    val uri = ContentUris.withAppendedId(Events.CONTENT_URI, instance.eventId)
    return rows(Query(uri = uri, columns = DETAIL_COLUMNS)) { row ->
        row.toDetail(EventDetail(instance = instance, attendees = attendees, reminders = reminders.sorted()))
    }.firstOrNull()
}

private fun Cursor.toDetail(base: EventDetail): EventDetail {
    val owner = text(Events.OWNER_ACCOUNT)
    val organizer = text(Events.ORGANIZER)
    val isOrganizer = organizer.isBlank() || organizer.equals(owner, ignoreCase = true)
    val access = int(Events.CALENDAR_ACCESS_LEVEL)
    val isWritable = access >= Calendars.CAL_ACCESS_CONTRIBUTOR
    val isInvited = base.attendees.size > 1 && base.attendees.any { it.email.equals(owner, ignoreCase = true) }
    val permissions = GuestPermissions(
        isModifyAllowed = flag(Events.GUESTS_CAN_MODIFY),
        isInviteAllowed = flag(Events.GUESTS_CAN_INVITE_OTHERS),
        isGuestListVisible = flag(Events.GUESTS_CAN_SEE_GUESTS),
    )
    return base.copy(
        description = text(Events.DESCRIPTION),
        zone = text(Events.EVENT_TIMEZONE),
        rule = text(Events.RRULE),
        dates = text(Events.RDATE),
        seriesStart = long(Events.DTSTART),
        availability = availabilityOf(int(Events.AVAILABILITY)),
        visibility = visibilityOf(int(Events.ACCESS_LEVEL)),
        permissions = permissions,
        isEditable = isWritable && (isOrganizer || permissions.isModifyAllowed),
        // Some calendars let their owner answer invitations without letting them change events.
        isAnswerable = access >= Calendars.CAL_ACCESS_RESPOND && isInvited,
    )
}

private fun availabilityOf(value: Int): Availability =
    if (value == Events.AVAILABILITY_FREE) Availability.Free else Availability.Busy

private fun visibilityOf(level: Int): Visibility = when (level) {
    Events.ACCESS_PUBLIC -> Visibility.Public
    Events.ACCESS_PRIVATE, Events.ACCESS_CONFIDENTIAL -> Visibility.Private
    else -> Visibility.Default
}

/** Email addresses of people on existing events, most common first, without shared-calendar addresses. */
internal fun ContentResolver.queryGuests(): List<String> =
    rows(Query(uri = Attendees.CONTENT_URI, columns = listOf(Attendees.ATTENDEE_EMAIL))) { row ->
        row.text(Attendees.ATTENDEE_EMAIL).lowercase().takeIf { it.contains('@') && !it.endsWith(GROUP_SUFFIX) }
    }
        .groupingBy { it }
        .eachCount()
        .entries
        .asSequence()
        .sortedByDescending { it.value }
        .take(MOST_GUESTS)
        .map { it.key }
        .toList()

internal fun ContentResolver.ownerOf(calendarId: Long): String {
    val uri = ContentUris.withAppendedId(Calendars.CONTENT_URI, calendarId)
    return rows(Query(uri = uri, columns = listOf(Calendars.OWNER_ACCOUNT))) { row ->
        row.text(Calendars.OWNER_ACCOUNT)
    }.firstOrNull().orEmpty()
}
