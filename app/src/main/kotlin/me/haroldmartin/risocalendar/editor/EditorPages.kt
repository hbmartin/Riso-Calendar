package me.haroldmartin.risocalendar.editor

import androidx.compose.runtime.Composable
import me.haroldmartin.riso.RisoDatePicker
import me.haroldmartin.riso.RisoTimePicker
import me.haroldmartin.risocalendar.data.EventDraft
import me.haroldmartin.risocalendar.data.RepeatEnd
import java.time.LocalDate
import java.time.LocalTime

/** The page of the editor that makes one choice. The form itself is drawn by the dialog. */
@Composable
internal fun EditorPageContent(page: EditorPage, form: EditorForm) {
    val draft = form.editor.draft
    val until = (draft.recurrence?.end as? RepeatEnd.Until)?.date ?: draft.start.toLocalDate()
    val target = form.editor.target
    val onStart = { time: LocalTime -> form.onChange { it.startingAtTime(time, target) } }
    val onEnd = { time: LocalTime -> form.onChange { it.endingAtTime(time) } }
    when (page) {
        EditorPage.Form -> Unit
        EditorPage.Calendar -> CalendarPage(form)
        EditorPage.StartDate -> DateStep(draft.start.toLocalDate(), page, form) { old, day ->
            old.startingOn(day, target)
        }
        EditorPage.EndDate -> DateStep(draft.end.toLocalDate(), page, form) { old, day -> old.endingOn(day) }
        EditorPage.StartTime -> TimeStep(draft.start.toLocalTime(), form, onStart)
        EditorPage.EndTime -> TimeStep(draft.end.toLocalTime(), form, onEnd)
        EditorPage.Zone -> ZonePage(form)
        EditorPage.Repeat -> RepeatPage(form)
        EditorPage.RepeatUntil -> DateStep(until, page, form) { old, day -> old.endingRepeatOn(day) }
        EditorPage.Reminders -> RemindersPage(form)
    }
}

private fun EventDraft.endingRepeatOn(day: LocalDate): EventDraft =
    editingRepeat { it.copy(end = RepeatEnd.Until(day)) }

// Picking a day is the whole choice, so it also turns back to the page the date belongs to.
@Composable
private fun DateStep(day: LocalDate, page: EditorPage, form: EditorForm, edit: (EventDraft, LocalDate) -> EventDraft) {
    RisoDatePicker(
        date = day,
        onDateChange = { picked ->
            form.onChange { edit(it, picked) }
            form.onPage(page.parent())
        },
        today = form.board.state.today,
        firstDayOfWeek = form.board.weekStart,
        paging = form.paging,
    )
}

@Composable
private fun TimeStep(time: LocalTime, form: EditorForm, onPick: (LocalTime) -> Unit) {
    RisoTimePicker(
        time = time,
        onTimeChange = onPick,
        is24Hour = form.board.formats.is24Hour,
        paging = form.paging,
    )
}
