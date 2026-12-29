package me.haroldmartin.risocalendar.editor

import me.haroldmartin.risocalendar.data.EditTarget
import me.haroldmartin.risocalendar.data.EventDraft
import me.haroldmartin.risocalendar.data.Repeat
import me.haroldmartin.risocalendar.data.RepeatEnd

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
internal enum class Problem { EndsBeforeStart, RepeatEndsBeforeStart }

/** Whether closing the editor would lose changes. */
internal val EditorState.isDirty: Boolean get() = draft != original

/** What stands in the way of saving [this] draft. */
internal fun EventDraft.problems(): Set<Problem> = buildSet {
    val isBackwards = if (isAllDay) end.toLocalDate() < start.toLocalDate() else end < start
    if (isBackwards) add(Problem.EndsBeforeStart)
    val ending = (repeat as? Repeat.Rule)?.run { recurrence.end as? RepeatEnd.Until }
    if (ending != null && ending.date < start.toLocalDate()) add(Problem.RepeatEndsBeforeStart)
}
