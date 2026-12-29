package me.haroldmartin.risocalendar.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import me.haroldmartin.riso.RisoCheckboxRow
import me.haroldmartin.riso.RisoRadioRow
import me.haroldmartin.riso.RisoTheme
import me.haroldmartin.risocalendar.settings.REMINDER_CHOICES
import me.haroldmartin.risocalendar.ui.CalendarMark
import me.haroldmartin.risocalendar.ui.PagedColumn
import me.haroldmartin.risocalendar.ui.reminderLabel

/** The calendars that take new events. Choosing one turns back to the form. */
@Composable
internal fun CalendarPage(form: EditorForm, modifier: Modifier = Modifier) {
    val writable = form.board.state.calendars.filter { it.isWritable }
    PagedColumn(paging = form.paging, modifier = modifier) {
        writable.forEach { calendar ->
            val look = form.board.looks[calendar.id]
            RisoRadioRow(
                selected = calendar.id == form.editor.draft.calendarId,
                onClick = {
                    form.onChange { it.copy(calendarId = calendar.id) }
                    form.onPage(EditorPage.Form)
                },
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (look != null) CalendarMark(look)
                    Text(calendar.name)
                }
            }
        }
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
    PagedColumn(paging = form.paging, modifier = modifier) {
        choices.forEach { minutes ->
            RisoCheckboxRow(
                checked = minutes in set,
                onCheckedChange = { isOn -> form.onChange { it.reminding(minutes, isOn) } },
            ) { Text(reminderLabel(minutes)) }
        }
    }
}
