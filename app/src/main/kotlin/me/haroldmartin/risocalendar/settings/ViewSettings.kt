package me.haroldmartin.risocalendar.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import me.haroldmartin.riso.RisoOptionGroup
import me.haroldmartin.riso.RisoSectionHeading
import me.haroldmartin.riso.RisoStepper
import me.haroldmartin.riso.RisoSwitchRow
import me.haroldmartin.riso.RisoTheme
import me.haroldmartin.risocalendar.R
import me.haroldmartin.risocalendar.ui.hourLabel
import me.haroldmartin.risocalendar.ui.is24Hour

private const val LAST_HOUR = 23

@Composable
internal fun ViewSettings(options: ViewOptions, isEnabled: Boolean, onEdit: ((ViewOptions) -> ViewOptions) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.medium)) {
        RisoSectionHeading(stringResource(R.string.view_section))
        RisoOptionGroup(
            options = WeekStart.entries,
            selected = options.weekStart,
            onSelectionChange = { choice -> onEdit { it.copy(weekStart = choice) } },
            enabled = isEnabled,
            label = stringResource(R.string.week_start),
        ) { choice ->
            when (choice) {
                WeekStart.Locale -> stringResource(R.string.locale_default)
                WeekStart.Saturday -> stringResource(R.string.saturday)
                WeekStart.Sunday -> stringResource(R.string.sunday)
                WeekStart.Monday -> stringResource(R.string.monday)
            }
        }
        RisoOptionGroup(
            options = ViewMode.entries,
            selected = options.defaultView,
            onSelectionChange = { choice -> onEdit { it.copy(defaultView = choice) } },
            enabled = isEnabled,
            label = stringResource(R.string.default_view),
        ) { choice -> stringResource(choice.label()) }
        RisoOptionGroup(
            options = TimeFormat.entries,
            selected = options.timeFormat,
            onSelectionChange = { choice -> onEdit { it.copy(timeFormat = choice) } },
            enabled = isEnabled,
            label = stringResource(R.string.time_format),
        ) { choice ->
            when (choice) {
                TimeFormat.Device -> stringResource(R.string.device_setting)
                TimeFormat.Twelve -> stringResource(R.string.twelve_hour)
                TimeFormat.TwentyFour -> stringResource(R.string.twenty_four_hour)
            }
        }
        val is24Hour = options.timeFormat.is24Hour(LocalContext.current)
        RisoStepper(
            value = options.dayStartHour,
            onValueChange = { hour -> if (isEnabled) onEdit { it.copy(dayStartHour = hour) } },
            valueRange = 0..LAST_HOUR,
            label = stringResource(R.string.day_start),
            valueFormatter = { hour -> hourLabel(hour, is24Hour) },
        )
        RisoSwitchRow(
            checked = options.isWeekNumberShown,
            onCheckedChange = { checked -> onEdit { it.copy(isWeekNumberShown = checked) } },
            enabled = isEnabled,
        ) { Text(stringResource(R.string.week_numbers)) }
        RisoSwitchRow(
            checked = options.isDeclinedShown,
            onCheckedChange = { checked -> onEdit { it.copy(isDeclinedShown = checked) } },
            enabled = isEnabled,
        ) { Text(stringResource(R.string.declined_events)) }
    }
}

/** The name of a calendar view, shared by the settings and the view toggle. */
internal fun ViewMode.label(): Int = when (this) {
    ViewMode.Week -> R.string.week
    ViewMode.Month -> R.string.month
    ViewMode.Year -> R.string.year
}
