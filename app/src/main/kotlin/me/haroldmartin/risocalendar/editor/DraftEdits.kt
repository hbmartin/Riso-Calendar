package me.haroldmartin.risocalendar.editor

import me.haroldmartin.risocalendar.data.ChosenDays
import me.haroldmartin.risocalendar.data.EditTarget
import me.haroldmartin.risocalendar.data.EventDraft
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

// From the first minute of a day to its last.
private val LAST_MINUTE = Duration.ofDays(1).minusMinutes(1)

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

/**
 * Moves the event to start on [date], at the same time of day. The weekdays it repeats on move with it. They are always
 * worked out from the ones that were chosen, so moving the event back brings those back. An event that has been on none
 * of them leaves them as they are.
 */
internal fun EventDraft.startingOn(date: LocalDate, target: EditTarget? = null): EventDraft {
    val chosen = chosenDays ?: ChosenDays(start.toLocalDate(), recurrence?.days.orEmpty())
    val anchor = chosen.anchor ?: start.dayOfWeek.takeIf { it in chosen.days }
    val isBack = date == chosen.date
    return startingAt(date.atTime(start.toLocalTime()), target)
        .editingRepeat { rule ->
            val original = rule.copy(days = chosen.days)
            if (isBack || anchor == null) original else original.moved(anchor, date.dayOfWeek)
        }
        .copy(chosenDays = chosen.copy(anchor = anchor).takeIf { it.days.isNotEmpty() && !isBack })
}

/** Starts the event at [time], on the day that [withClock] finds for it. */
internal fun EventDraft.startingAtTime(time: LocalTime, target: EditTarget? = null): EventDraft {
    val moment = start.withClock(time)
    val isSameDay = moment.toLocalDate() == start.toLocalDate()
    return (if (isSameDay) this else startingOn(moment.toLocalDate(), target)).startingAt(moment, target)
}

/** Ends the event on [date]. */
internal fun EventDraft.endingOn(date: LocalDate): EventDraft = copy(end = date.atTime(end.toLocalTime()))

/** Ends the event at [time], on the day that [withClock] finds for it. */
internal fun EventDraft.endingAtTime(time: LocalTime): EventDraft = copy(end = end.withClock(time))

// The same day with the clock at the hour and minute of [time]. The seconds stay, because no one gets to see them.
// Only the time picker's one-minute buttons lead from 23:59 to 00:00 or back. They mean a minute later or earlier,
// which is on another day.
private fun LocalDateTime.withClock(time: LocalTime): LocalDateTime {
    val sameDay = withHour(time.hour).withMinute(time.minute)
    return when (Duration.between(this, sameDay)) {
        LAST_MINUTE.negated() -> sameDay.plusDays(1)
        LAST_MINUTE -> sameDay.minusDays(1)
        else -> sameDay
    }
}

/** The repeat rule being edited, when the event repeats on a schedule this editor understands. */
internal val EventDraft.recurrence: Recurrence? get() = (repeat as? Repeat.Rule)?.recurrence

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
