package me.haroldmartin.risocalendar.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import me.haroldmartin.riso.RisoButton
import me.haroldmartin.riso.RisoButtonEmphasis
import me.haroldmartin.riso.RisoOptionGroup
import me.haroldmartin.riso.RisoStepper
import me.haroldmartin.riso.RisoTheme
import me.haroldmartin.risocalendar.R
import me.haroldmartin.risocalendar.data.DAYS_IN_WEEK
import me.haroldmartin.risocalendar.data.Frequency
import me.haroldmartin.risocalendar.data.Recurrence
import me.haroldmartin.risocalendar.data.Repeat
import me.haroldmartin.risocalendar.data.RepeatEnd
import me.haroldmartin.risocalendar.data.WORK_DAYS
import me.haroldmartin.risocalendar.ui.PagedColumn
import java.time.format.TextStyle

@Composable
@ReadOnlyComposable
private fun paces(isOther: Boolean): List<Pair<String, Pace>> {
    val usual = listOf(
        stringResource(R.string.repeat_never) to Pace.Never,
        stringResource(R.string.repeat_daily) to Pace.Daily,
        stringResource(R.string.repeat_weekly) to Pace.Weekly,
        stringResource(R.string.repeat_monthly) to Pace.Monthly,
        stringResource(R.string.repeat_yearly) to Pace.Yearly,
    )
    return if (isOther) usual + (stringResource(R.string.custom_repeat) to Pace.Other) else usual
}

private fun Frequency.unit(): Int = when (this) {
    Frequency.Daily -> R.plurals.every_days
    Frequency.Weekly -> R.plurals.every_weeks
    Frequency.Monthly -> R.plurals.every_months
    Frequency.Yearly -> R.plurals.every_years
}

/** How often the event repeats, on which weekdays, and when the series ends. */
@Composable
internal fun RepeatPage(form: EditorForm, modifier: Modifier = Modifier) {
    val draft = form.editor.draft
    val rule = draft.recurrence
    PagedColumn(
        paging = form.paging,
        modifier = modifier,
        spacing = Arrangement.spacedBy(RisoTheme.spacing.medium),
    ) {
        Text(repeatLabel(draft.repeat, form.board.formats), style = RisoTheme.typography.label)
        if (draft.repeat is Repeat.Raw) {
            Text(stringResource(R.string.repeat_kept), style = RisoTheme.typography.supporting)
        }
        RisoOptionGroup(
            options = paces(isOther = draft.repeat is Repeat.Raw),
            selected = draft.repeat.pace(),
            onSelectionChange = { pace -> if (pace != Pace.Other) form.onChange { it.repeating(pace.frequency) } },
            label = stringResource(R.string.repeats),
        )
        if (rule != null) RuleFields(rule, form)
    }
}

@Composable
private fun ColumnScope.RuleFields(rule: Recurrence, form: EditorForm) {
    val resources = LocalResources.current
    RisoStepper(
        value = rule.interval,
        onValueChange = { count -> form.onChange { it.every(count) } },
        valueRange = INTERVALS,
        label = stringResource(R.string.how_often),
        valueFormatter = { resources.getQuantityString(rule.frequency.unit(), it, it) },
    )
    if (rule.frequency == Frequency.Weekly) Weekdays(rule, form)
    RisoOptionGroup(
        options = listOf(
            stringResource(R.string.ends_never) to EndKind.Never,
            stringResource(R.string.ends_on_date) to EndKind.Date,
            stringResource(R.string.ends_after) to EndKind.Count,
        ),
        selected = rule.endKind(),
        onSelectionChange = { kind -> form.onChange { it.endingBy(kind) } },
        label = stringResource(R.string.series_ends),
    )
    val end = rule.end
    if (end is RepeatEnd.Until) {
        FieldRow(
            label = stringResource(R.string.repeat_end_date),
            value = form.board.formats.full.format(end.date),
            onClick = { form.onPage(EditorPage.RepeatUntil) },
        )
    }
    if (end is RepeatEnd.Count) {
        RisoStepper(
            value = end.times,
            onValueChange = { count -> form.onChange { it.happening(count) } },
            valueRange = COUNTS,
            label = stringResource(R.string.how_many_times),
            valueFormatter = { resources.getQuantityString(R.plurals.times, it, it) },
        )
    }
    if (Problem.RepeatEndsBeforeStart in form.editor.draft.problems()) ProblemText(R.string.problem_repeat_ends_first)
}

// With no day chosen a weekly event repeats on the weekday it starts on, so that day shows as chosen.
@Composable
private fun Weekdays(rule: Recurrence, form: EditorForm, modifier: Modifier = Modifier) {
    val locale = form.board.formats.locale
    val startDay = form.editor.draft.start.dayOfWeek
    val chosen = rule.days.ifEmpty { setOf(startDay) }
    val ordered = List(DAYS_IN_WEEK) { form.board.weekStart.plus(it.toLong()) }
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.extraSmall),
        verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.extraSmall),
    ) {
        ordered.forEach { day ->
            val isOn = day in chosen
            DayToggle(
                label = day.getDisplayName(TextStyle.SHORT, locale),
                isOn = isOn,
                onClick = { form.onChange { it.onWeekdays(if (isOn) chosen - day else chosen + day) } },
            )
        }
        RisoButton(onClick = { form.onChange { it.onWeekdays(WORK_DAYS) } }) {
            Text(stringResource(R.string.weekdays))
        }
    }
}

@Composable
private fun DayToggle(label: String, isOn: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    RisoButton(
        onClick = onClick,
        modifier = modifier.semantics { selected = isOn },
        role = Role.Checkbox,
        emphasis = if (isOn) RisoButtonEmphasis.Strong else RisoButtonEmphasis.Standard,
    ) { Text(label) }
}
