package me.haroldmartin.risocalendar.editor

import me.haroldmartin.risocalendar.data.EventDraft
import me.haroldmartin.risocalendar.data.Frequency
import me.haroldmartin.risocalendar.data.Recurrence
import me.haroldmartin.risocalendar.data.Repeat
import me.haroldmartin.risocalendar.data.RepeatEnd
import java.time.DayOfWeek

private const val DEFAULT_COUNT = 10

/** The ways a series can end. */
internal enum class EndKind { Never, Date, Count }

/** How often, as the choices on the page. Other is a schedule from another app that the page cannot edit. */
internal enum class Pace(val frequency: Frequency?) {
    Never(null),
    Daily(Frequency.Daily),
    Weekly(Frequency.Weekly),
    Monthly(Frequency.Monthly),
    Yearly(Frequency.Yearly),
    Other(null),
}

/** The choice that stands for this repeat. */
internal fun Repeat.pace(): Pace = when (this) {
    Repeat.None -> Pace.Never
    is Repeat.Raw -> Pace.Other
    is Repeat.Rule -> Pace.entries.find { it.frequency == recurrence.frequency } ?: Pace.Other
}

/** The way this series ends. */
internal fun Recurrence.endKind(): EndKind = when (end) {
    RepeatEnd.Never -> EndKind.Never
    is RepeatEnd.Until -> EndKind.Date
    is RepeatEnd.Count -> EndKind.Count
}

/** Ends the series the given way. A new end date starts a month out, which is easy to move either way. */
internal fun EventDraft.endingBy(kind: EndKind): EventDraft = editingRepeat { rule ->
    val end = when (kind) {
        EndKind.Never -> RepeatEnd.Never
        EndKind.Date -> rule.end as? RepeatEnd.Until ?: RepeatEnd.Until(start.toLocalDate().plusMonths(1))
        EndKind.Count -> rule.end as? RepeatEnd.Count ?: RepeatEnd.Count(DEFAULT_COUNT)
    }
    rule.copy(end = end)
}

/** Repeats every [count] days, weeks, months or years. */
internal fun EventDraft.every(count: Int): EventDraft = editingRepeat { it.copy(interval = count) }

/** Ends the series after it has happened this many [times]. */
internal fun EventDraft.happening(times: Int): EventDraft = editingRepeat { it.copy(end = RepeatEnd.Count(times)) }

/** Repeats a weekly event on [days]. */
internal fun EventDraft.onWeekdays(days: Set<DayOfWeek>): EventDraft = editingRepeat { it.copy(days = days) }
