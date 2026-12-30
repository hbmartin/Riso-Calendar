package me.haroldmartin.risocalendar.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import me.haroldmartin.riso.RisoSwitchRow
import me.haroldmartin.riso.RisoTheme
import me.haroldmartin.risocalendar.R
import me.haroldmartin.risocalendar.data.EditScope
import me.haroldmartin.risocalendar.ui.CalendarMark
import me.haroldmartin.risocalendar.ui.PagedColumn
import java.time.LocalDateTime

// The date gets more of the line than the time, because it is the longer text.
private const val DATE_SHARE = 1.6f

/** The first half of the form: what, on which calendar, when and where. A narrow dialog appends the rest. */
@Composable
internal fun EventPane(form: EditorForm, hasMore: Boolean, modifier: Modifier = Modifier) {
    val draft = form.editor.draft
    val problems = form.editor.problems()
    val isOneOfSeries = form.editor.target?.scope == EditScope.ThisEvent
    PagedColumn(
        paging = form.paging,
        modifier = modifier,
        spacing = Arrangement.spacedBy(RisoTheme.spacing.medium),
    ) {
        DraftField(
            initial = draft.title,
            label = stringResource(R.string.title),
            onText = form.typing { draft, text -> draft.copy(title = text) },
        )
        CalendarRow(form)
        RisoSwitchRow(
            checked = draft.isAllDay,
            onCheckedChange = { isOn -> form.onChange { it.copy(isAllDay = isOn) } },
        ) { Text(stringResource(R.string.all_day)) }
        WhenRows(form, problems)
        // One occurrence split off from a series cannot repeat by itself.
        if (!isOneOfSeries) {
            FieldRow(
                label = stringResource(R.string.repeat),
                value = repeatLabel(draft.repeat, form.board.formats),
                onClick = { form.onPage(EditorPage.Repeat) },
            )
            // Said here too, because this is where Save is and the repeat has a page of its own.
            if (Problem.RepeatEndsBeforeStart in problems) {
                ProblemText(R.string.problem_repeat_ends_first)
            }
        }
        DraftField(
            initial = draft.location,
            label = stringResource(R.string.location),
            onText = form.typing { draft, text -> draft.copy(location = text) },
        )
        if (hasMore) MoreFields(form)
    }
}

// A new event can go to any calendar that takes events. An existing event stays where it is.
@Composable
private fun CalendarRow(form: EditorForm, modifier: Modifier = Modifier) {
    val draft = form.editor.draft
    val writable = form.board.state.calendars.filter { it.isWritable }
    val look = form.board.looks[draft.calendarId]
    val isChoosable = form.editor.target == null && writable.size > 1
    if (isChoosable) {
        FieldRow(
            label = stringResource(R.string.calendar),
            value = look?.name.orEmpty(),
            onClick = { form.onPage(EditorPage.Calendar) },
            modifier = modifier,
        )
    } else {
        Row(
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (look != null) CalendarMark(look)
            Text(look?.name.orEmpty())
        }
    }
}

@Composable
private fun ColumnScope.WhenRows(form: EditorForm, problems: Set<Problem>) {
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
    if (Problem.EndsBeforeStart in problems) ProblemText(R.string.problem_ends_first)
    if (Problem.StartSkipped in problems) ProblemText(R.string.problem_start_skipped)
    if (!draft.isAllDay) {
        FieldRow(
            label = stringResource(R.string.time_zone),
            value = zoneLabel(draft.zone.id, form),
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
        FieldRow(
            label = label,
            value = formats.full.format(moment),
            onClick = { form.onPage(pages.first) },
            modifier = Modifier.weight(DATE_SHARE),
        )
        if (!form.editor.draft.isAllDay) {
            FieldRow(
                label = stringResource(R.string.time),
                value = formats.time.format(moment),
                onClick = { form.onPage(pages.second) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}
