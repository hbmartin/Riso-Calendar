package me.haroldmartin.risocalendar.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import me.haroldmartin.riso.RisoSwitchRow
import me.haroldmartin.riso.RisoTextField
import me.haroldmartin.riso.RisoTheme
import me.haroldmartin.riso.RisoValueRow
import me.haroldmartin.risocalendar.R
import me.haroldmartin.risocalendar.data.EditScope
import me.haroldmartin.risocalendar.ui.CalendarName
import java.time.LocalDateTime

// The date gets more of the line than the time, because it is the longer text.
private const val DATE_SHARE = 1.6f

/** The first half of the form: what, on which calendar, when and where. */
@Composable
internal fun ColumnScope.EventFields(form: EditorForm) {
    val draft = form.editor.draft
    RisoTextField(
        value = draft.title,
        onValueChange = { text -> form.onChange { it.copy(title = text) } },
        modifier = Modifier.fillMaxWidth(),
        label = stringResource(R.string.title),
        lineLimits = TextFieldLineLimits.SingleLine,
    )
    CalendarRow(form)
    RisoSwitchRow(
        checked = draft.isAllDay,
        onCheckedChange = { isOn -> form.onChange { it.copy(isAllDay = isOn) } },
    ) { Text(stringResource(R.string.all_day)) }
    WhenRows(form)
    // One occurrence split off from a series cannot repeat by itself.
    if (form.editor.target?.scope != EditScope.ThisEvent) {
        RisoValueRow(
            label = stringResource(R.string.repeat),
            value = repeatLabel(draft.repeat, form.board.formats),
            onClick = { form.onPage(EditorPage.Repeat) },
        )
        // Said here too, because this is where Save is and the repeat has a page of its own.
        ProblemText(Problem.RepeatEndsBeforeStart, form)
    }
    RisoTextField(
        value = draft.location,
        onValueChange = { text -> form.onChange { it.copy(location = text) } },
        modifier = Modifier.fillMaxWidth(),
        label = stringResource(R.string.location),
        lineLimits = TextFieldLineLimits.SingleLine,
    )
}

// A new event can go to any calendar that takes events. An existing event stays where it is.
@Composable
private fun CalendarRow(form: EditorForm, modifier: Modifier = Modifier) {
    val look = form.board.looks[form.editor.draft.calendarId]
    if (form.editor.target == null && form.board.state.calendars.count { it.isWritable } > 1) {
        RisoValueRow(
            label = stringResource(R.string.calendar),
            value = look?.name.orEmpty(),
            onClick = { form.onPage(EditorPage.Calendar) },
            modifier = modifier,
        )
    } else if (look != null) {
        CalendarName(look, modifier)
    }
}

@Composable
private fun ColumnScope.WhenRows(form: EditorForm) {
    val draft = form.editor.draft
    WhenRow(
        label = stringResource(R.string.starts),
        moment = draft.start,
        form = form,
        pages = EditorPage.StartDate to EditorPage.StartTime,
    )
    WhenRow(
        label = stringResource(R.string.ends),
        moment = draft.end,
        form = form,
        pages = EditorPage.EndDate to EditorPage.EndTime,
    )
    ProblemText(Problem.EndsBeforeStart, form)
    ProblemText(Problem.StartSkipped, form)
    if (!draft.isAllDay) {
        RisoValueRow(
            label = stringResource(R.string.time_zone),
            value = zoneLabel(draft.zone.id, form.board),
            onClick = { form.onPage(EditorPage.Zone) },
        )
    }
}

// The date and, unless the event lasts all day, the time. Each opens its own page.
@Composable
private fun WhenRow(
    label: String,
    moment: LocalDateTime,
    form: EditorForm,
    pages: Pair<EditorPage, EditorPage>,
    modifier: Modifier = Modifier,
) {
    val formats = form.board.formats
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small)) {
        RisoValueRow(
            label = label,
            value = formats.full.format(moment),
            onClick = { form.onPage(pages.first) },
            modifier = Modifier.weight(DATE_SHARE),
        )
        if (!form.editor.draft.isAllDay) {
            RisoValueRow(
                label = stringResource(R.string.time),
                value = formats.time.format(moment),
                onClick = { form.onPage(pages.second) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** Why the draft cannot be saved, next to the field that causes it. It says nothing without the [problem]. */
@Composable
internal fun ProblemText(problem: Problem, form: EditorForm, modifier: Modifier = Modifier) {
    val message = when (problem) {
        Problem.EndsBeforeStart -> R.string.problem_ends_first
        Problem.StartSkipped -> R.string.problem_start_skipped
        Problem.RepeatEndsBeforeStart -> R.string.problem_repeat_ends_first
    }
    if (problem in form.editor.problems()) Text(stringResource(message), modifier, style = RisoTheme.typography.label)
}
