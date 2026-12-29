package me.haroldmartin.risocalendar.editor

import me.haroldmartin.risocalendar.data.EditTarget
import me.haroldmartin.risocalendar.data.EventDraft
import me.haroldmartin.risocalendar.data.Frequency
import me.haroldmartin.risocalendar.data.Recurrence
import me.haroldmartin.risocalendar.data.Repeat
import me.haroldmartin.risocalendar.data.moved
import me.haroldmartin.risocalendar.data.schedule
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

private const val MAX_INTERVAL = 99
private const val MAX_COUNT = 365

/** How many days, weeks, months or years may lie between two occurrences. */
internal val INTERVALS = 1..MAX_INTERVAL

/** How many times a series may be set to happen. */
internal val COUNTS = 1..MAX_COUNT

private val EMAIL = Regex("""[^@\s]+@[^@\s]+\.[^@\s]+""")

/**
 * Moves the start and keeps the event's length, the way calendars usually behave. The length is read off the
 * clock. The one exception is a single event that ends earlier on the clock than it starts and still has a
 * length, through the hour a clock change repeats: it keeps the time that really passes, as it would be stored
 * for [target]. A series is read off the clock like everything else, the way its problems are judged.
 */
internal fun EventDraft.startingAt(moment: LocalDateTime, target: EditTarget? = null): EventDraft {
    val onClock = Duration.between(start, end)
    val times = schedule(target)
    val newEnd = if (onClock.isNegative && !isAllDay && times.rule == null) {
        // Time that passes is added to the moment itself. Added to the clock time, it would count the repeated
        // hour twice or not at all.
        val passing = Duration.ofMillis(maxOf(times.end - times.begin, 0))
        moment.atZone(zone).plus(passing).toLocalDateTime()
    } else {
        moment.plus(if (onClock.isNegative) Duration.ZERO else onClock)
    }
    return copy(start = moment, end = newEnd)
}

/** Moves the event to start on [date], at the same time of day. The weekdays it repeats on move with it. */
internal fun EventDraft.startingOn(date: LocalDate, target: EditTarget? = null): EventDraft =
    startingAt(date.atTime(start.toLocalTime()), target)
        .editingRepeat { it.moved(start.dayOfWeek, date.dayOfWeek) }

/** Starts the event at [time] on the same day. */
internal fun EventDraft.startingAtTime(time: LocalTime, target: EditTarget? = null): EventDraft =
    startingAt(start.toLocalDate().atTime(time), target)

/** Ends the event on [date]. */
internal fun EventDraft.endingOn(date: LocalDate): EventDraft = copy(end = date.atTime(end.toLocalTime()))

/** Ends the event at [time]. */
internal fun EventDraft.endingAtTime(time: LocalTime): EventDraft = copy(end = end.toLocalDate().atTime(time))

/** The repeat rule being edited, when the event repeats on a schedule this editor understands. */
internal val EventDraft.recurrence: Recurrence? get() = (repeat as? Repeat.Rule)?.recurrence

/** Repeats every [frequency], keeping the interval and the end already chosen. Null stops the repeat. */
internal fun EventDraft.repeating(frequency: Frequency?): EventDraft {
    val current = recurrence ?: Recurrence(Frequency.Weekly)
    val days = if (frequency == Frequency.Weekly) current.days else emptySet()
    val rule = frequency?.let { Repeat.Rule(current.copy(frequency = it, days = days)) }
    return copy(repeat = rule ?: Repeat.None)
}

/** Applies [edit] to the repeat rule, when there is one. */
internal fun EventDraft.editingRepeat(edit: (Recurrence) -> Recurrence): EventDraft =
    recurrence?.let { copy(repeat = Repeat.Rule(edit(it))) } ?: this

/** Whether this looks like an address an invitation could be sent to. */
internal fun String.isEmail(): Boolean = EMAIL.matches(trim())

/** Adds a guest, unless the address is malformed or already invited. */
internal fun EventDraft.inviting(email: String): EventDraft {
    val address = email.trim()
    val isNew = guests.none { it.equals(address, ignoreCase = true) }
    return if (address.isEmail() && isNew) copy(guests = guests + address) else this
}

/** Takes a guest off the event. */
internal fun EventDraft.uninviting(email: String): EventDraft = copy(guests = guests - email)

/** Turns the reminder [minutes] before the event on or off. */
internal fun EventDraft.reminding(minutes: Int, isOn: Boolean): EventDraft {
    val kept = reminders.filter { it != minutes }
    return copy(reminders = if (isOn) (kept + minutes).sorted() else kept)
}
