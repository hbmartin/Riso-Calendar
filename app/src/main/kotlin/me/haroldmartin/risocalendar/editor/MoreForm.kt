package me.haroldmartin.risocalendar.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import me.haroldmartin.riso.RisoOptionGroup
import me.haroldmartin.riso.RisoTheme
import me.haroldmartin.risocalendar.R
import me.haroldmartin.risocalendar.data.Availability
import me.haroldmartin.risocalendar.data.Visibility
import me.haroldmartin.risocalendar.ui.PagedColumn
import me.haroldmartin.risocalendar.ui.reminderLabel

private const val NOTE_LINES = 3
private const val NOTE_LINES_MAX = 8

/** The second half of the form: who is invited, reminders, how the time shows to others, and notes. */
@Composable
internal fun MorePane(form: EditorForm, modifier: Modifier = Modifier) {
    PagedColumn(
        paging = form.paging,
        modifier = modifier,
        spacing = Arrangement.spacedBy(RisoTheme.spacing.medium),
    ) { MoreFields(form) }
}

/** The fields of the second half, for a pane of their own or the end of a single long page. */
@Composable
internal fun ColumnScope.MoreFields(form: EditorForm) {
    val draft = form.editor.draft
    val reminders = draft.reminders.map { reminderLabel(it) }
    GuestsField(form)
    FieldRow(
        label = stringResource(R.string.reminders),
        value = reminders.joinToString().ifBlank { stringResource(R.string.none) },
        onClick = { form.onPage(EditorPage.Reminders) },
    )
    RisoOptionGroup(
        options = listOf(
            stringResource(R.string.busy) to Availability.Busy,
            stringResource(R.string.free) to Availability.Free,
        ),
        selected = draft.availability,
        onSelectionChange = { choice -> form.onChange { it.copy(availability = choice) } },
        label = stringResource(R.string.show_as),
    )
    RisoOptionGroup(
        options = listOf(
            stringResource(R.string.calendar_default) to Visibility.Default,
            stringResource(R.string.visibility_public) to Visibility.Public,
            stringResource(R.string.visibility_private) to Visibility.Private,
        ),
        selected = draft.visibility,
        onSelectionChange = { choice -> form.onChange { it.copy(visibility = choice) } },
        label = stringResource(R.string.visibility),
    )
    DraftField(
        initial = draft.description,
        label = stringResource(R.string.description),
        onText = form.typing { draft, text -> draft.copy(description = text) },
        lines = TextFieldLineLimits.MultiLine(minHeightInLines = NOTE_LINES, maxHeightInLines = NOTE_LINES_MAX),
    )
}
