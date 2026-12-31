package me.haroldmartin.risocalendar.editor

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import me.haroldmartin.riso.RisoCheckboxRow
import me.haroldmartin.riso.RisoPagedScroll
import me.haroldmartin.riso.RisoRadioGroup
import me.haroldmartin.risocalendar.settings.REMINDER_CHOICES
import me.haroldmartin.risocalendar.ui.CalendarName
import me.haroldmartin.risocalendar.ui.reminderLabel

/** The calendars that take new events. Choosing one turns back to the form. */
@Composable
internal fun CalendarPage(form: EditorForm, modifier: Modifier = Modifier) {
    val calendars = form.board.state.calendars
    FormScroll(form, modifier) {
        RisoRadioGroup(
            options = calendars.filter { it.isWritable }.map { it.id },
            selected = form.editor.draft.calendarId,
            onSelectionChange = { id ->
                form.onChange { it.copy(calendarId = id) }
                form.onPage(EditorPage.Form)
            },
        ) { id -> form.board.looks[id]?.let { CalendarName(it) } }
    }
}

/**
 * The lead times to offer: the usual ones, those the event had when the editor [opened] and those [chosen] since.
 * A lead time set elsewhere stays listed after it is switched off, so it can be switched back on.
 */
internal fun reminderChoices(opened: List<Int>, chosen: List<Int>): List<Int> =
    (REMINDER_CHOICES.filterNotNull() + opened + chosen).distinct().sorted()

/** The usual lead times, each on or off. A reminder set elsewhere with another lead time is listed too. */
@Composable
internal fun RemindersPage(form: EditorForm, modifier: Modifier = Modifier) {
    val set = form.editor.draft.reminders
    val choices = reminderChoices(opened = form.editor.original.reminders, chosen = set)
    RisoPagedScroll(modifier = modifier, paging = form.paging) {
        choices.forEach { minutes ->
            RisoCheckboxRow(
                checked = minutes in set,
                onCheckedChange = { isOn -> form.onChange { it.reminding(minutes, isOn) } },
            ) { Text(reminderLabel(minutes)) }
        }
    }
}
