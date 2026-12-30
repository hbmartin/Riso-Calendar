package me.haroldmartin.risocalendar.editor

import me.haroldmartin.risocalendar.data.EditTarget
import me.haroldmartin.risocalendar.data.EventDraft
import me.haroldmartin.risocalendar.data.Repeat
import me.haroldmartin.risocalendar.data.RepeatEnd
import me.haroldmartin.risocalendar.data.isSeriesStartSkipped
import me.haroldmartin.risocalendar.data.schedule

/**
 * An event being written. The original is the draft as the editor opened, so closing can tell whether anything
 * would be lost. A null target is a new event. Suggestions are guests seen on other events.
 */
internal data class EditorState(
    val draft: EventDraft,
    val original: EventDraft = draft,
    val target: EditTarget? = null,
    val suggestions: List<String> = emptyList(),
    val isSaving: Boolean = false,
)

/** A reason a draft cannot be saved yet. */
internal enum class Problem { EndsBeforeStart, StartSkipped, RepeatEndsBeforeStart }

/** Whether closing the editor would lose changes. */
internal val EditorState.isDirty: Boolean get() = draft.copy(chosenDays = null) != original.copy(chosenDays = null)

/**
 * What stands in the way of saving this draft in place of [target]. Single timed events are compared as they would be
 * stored: a start in the hour a clock change skips moves later, and unchanged times stay what the calendar holds. A
 * series is compared by the clock, because the change affects only one of its days. It can't begin on a day that skips
 * its time.
 */
internal fun EventDraft.problems(target: EditTarget? = null): Set<Problem> = buildSet {
    val times = schedule(target)
    val isBackwards = when {
        isAllDay -> end.toLocalDate() < start.toLocalDate()
        times.rule == null -> times.end < times.begin
        else -> end < start
    }
    if (isBackwards) add(Problem.EndsBeforeStart)
    if (times.rule != null && isSeriesStartSkipped(target, times.begin)) add(Problem.StartSkipped)
    val ending = (repeat as? Repeat.Rule)?.run { recurrence.end as? RepeatEnd.Until }
    if (ending != null && ending.date < start.toLocalDate()) add(Problem.RepeatEndsBeforeStart)
}

/** What stands in the way of saving the draft being edited. */
internal fun EditorState.problems(): Set<Problem> = draft.problems(target)
