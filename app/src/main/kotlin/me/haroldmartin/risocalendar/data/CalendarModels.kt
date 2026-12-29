package me.haroldmartin.risocalendar.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * A calendar stored on the device, usually synced from an account. Its color is the ARGB value the account
 * assigned, and it is writable when events can be added to it.
 */
internal data class CalendarInfo(
    val id: Long,
    val name: String,
    val accountName: String,
    val accountType: String,
    val ownerAccount: String,
    val color: Int,
    val isWritable: Boolean,
    val isPrimary: Boolean,
)

/** The calendar owner's answer to an invitation. */
internal enum class Rsvp { None, Invited, Accepted, Tentative, Declined }

/**
 * One occurrence of an event. It begins and ends at epoch milliseconds, the end being exclusive. All-day events
 * begin and end at midnight UTC.
 */
internal data class EventInstance(
    val eventId: Long,
    val calendarId: Long,
    val title: String,
    val location: String,
    val begin: Long,
    val end: Long,
    val isAllDay: Boolean,
    val rsvp: Rsvp,
    val isRecurring: Boolean,
    val organizer: String,
)

/** A guest or the organizer of an event. */
internal data class Attendee(val name: String, val email: String, val rsvp: Rsvp, val isOrganizer: Boolean)

/** Whether an event blocks time. */
internal enum class Availability { Busy, Free }

/** Who can see an event's details. */
internal enum class Visibility { Default, Public, Private }

/** What guests may do with an event. */
internal data class GuestPermissions(
    val isModifyAllowed: Boolean = false,
    val isInviteAllowed: Boolean = true,
    val isGuestListVisible: Boolean = true,
)

/**
 * Everything shown for one event. The rule is the raw recurrence rule, blank for a single event and for a series
 * that only lists its dates. The dates are that raw list, which a series can also have besides a rule. The series
 * starts at the first occurrence in epoch milliseconds. Reminders are minutes before the start. The event is
 * editable when the owner may change or delete it, and answerable when the owner was invited and may answer.
 */
internal data class EventDetail(
    val instance: EventInstance,
    val description: String = "",
    val zone: String = "",
    val rule: String = "",
    val dates: String = "",
    val seriesStart: Long = instance.begin,
    val attendees: List<Attendee> = emptyList(),
    val reminders: List<Int> = emptyList(),
    val availability: Availability = Availability.Busy,
    val visibility: Visibility = Visibility.Default,
    val permissions: GuestPermissions = GuestPermissions(),
    val isEditable: Boolean = false,
    val isAnswerable: Boolean = false,
)

/** How often a repeating event recurs. */
internal enum class Frequency { Daily, Weekly, Monthly, Yearly }

/** When a repeating event stops. */
internal sealed interface RepeatEnd {
    /** The series has no end. */
    data object Never : RepeatEnd

    /** The series ends after [date]. */
    data class Until(val date: LocalDate) : RepeatEnd

    /** The series ends after it has happened [times] times. */
    data class Count(val times: Int) : RepeatEnd
}

/**
 * A recurrence the editor can show and change. The days are the weekdays of a weekly recurrence, where none means
 * the weekday of the first event.
 */
internal data class Recurrence(
    val frequency: Frequency,
    val interval: Int = 1,
    val days: Set<DayOfWeek> = emptySet(),
    val end: RepeatEnd = RepeatEnd.Never,
)

/** Whether and how an event repeats. */
internal sealed interface Repeat {
    /** A single event. */
    data object None : Repeat

    /** A recurrence the editor understands. */
    data class Rule(val recurrence: Recurrence) : Repeat

    /** A recurrence created elsewhere that is kept as it is. */
    data class Raw(val rule: String) : Repeat
}

/**
 * The weekdays a series was given while its event was on [date]. A move works the new weekdays out from them, counting
 * from [anchor], which is the first of them the event was on. It is `null` while the event has been on none of them.
 */
internal data class ChosenDays(val date: LocalDate, val days: Set<DayOfWeek>, val anchor: DayOfWeek? = null)

/**
 * The editable fields of an event. The event ID is `null` for a new event. For an all-day event the date of the end
 * is the last day and the times are ignored. The chosen days are `null` until the event leaves the date they were
 * chosen on.
 */
internal data class EventDraft(
    val calendarId: Long,
    val start: LocalDateTime,
    val end: LocalDateTime,
    val zone: ZoneId,
    val eventId: Long? = null,
    val title: String = "",
    val isAllDay: Boolean = false,
    val repeat: Repeat = Repeat.None,
    val location: String = "",
    val description: String = "",
    val guests: List<String> = emptyList(),
    val permissions: GuestPermissions = GuestPermissions(),
    val reminders: List<Int> = emptyList(),
    val availability: Availability = Availability.Busy,
    val visibility: Visibility = Visibility.Default,
    val chosenDays: ChosenDays? = null,
)

/** Which occurrences of a repeating event a change applies to. */
internal enum class EditScope { ThisEvent, AllEvents }

/**
 * The existing event a draft replaces. The opened draft is what the editor first showed, so a save can leave alone
 * what the user did not change.
 */
internal data class EditTarget(val detail: EventDetail, val scope: EditScope, val opened: EventDraft? = null)

/** A half-open span of epoch milliseconds. */
internal data class TimeRange(val begin: Long, val end: Long)
