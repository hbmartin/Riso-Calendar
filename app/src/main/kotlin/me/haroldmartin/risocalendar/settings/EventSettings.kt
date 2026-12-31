package me.haroldmartin.risocalendar.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import me.haroldmartin.riso.RisoLink
import me.haroldmartin.riso.RisoOptionGroup
import me.haroldmartin.riso.RisoSectionHeading
import me.haroldmartin.riso.RisoSwitchRow
import me.haroldmartin.riso.RisoTheme
import me.haroldmartin.risocalendar.R
import me.haroldmartin.risocalendar.ui.reminderLabel
import me.haroldmartin.risocalendar.ui.spanLabel

/** Event lengths offered for new events, in minutes. */
internal val DURATION_CHOICES = listOf(15, 30, 45, 60, 90, 120)

/** Reminder lead times offered for events, in minutes. Null is no reminder. */
internal val REMINDER_CHOICES = listOf(null, 0, 5, 10, 15, 30, 60, 120, 1440)

@Composable
internal fun EventSettings(
    defaults: EventDefaults,
    extras: SettingsExtras,
    isEnabled: Boolean,
    onEdit: ((EventDefaults) -> EventDefaults) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.medium)) {
        RisoSectionHeading(stringResource(R.string.events_section))
        val writable = extras.calendars.filter { it.isWritable }
        if (writable.isNotEmpty()) {
            val choices = listOf(stringResource(R.string.automatic) to null) + writable.map { it.name to it.id }
            RisoOptionGroup(
                options = choices,
                selected = defaults.calendarId.takeIf { id -> writable.any { it.id == id } },
                onSelectionChange = { choice -> onEdit { it.copy(calendarId = choice) } },
                enabled = isEnabled,
                label = stringResource(R.string.default_calendar),
            )
        }
        RisoOptionGroup(
            options = DURATION_CHOICES,
            selected = defaults.durationMinutes,
            onSelectionChange = { choice -> onEdit { it.copy(durationMinutes = choice) } },
            enabled = isEnabled,
            label = stringResource(R.string.default_length),
        ) { choice -> spanLabel(choice) }
        RisoOptionGroup(
            options = REMINDER_CHOICES,
            selected = defaults.reminderMinutes,
            onSelectionChange = { choice -> onEdit { it.copy(reminderMinutes = choice) } },
            enabled = isEnabled,
            label = stringResource(R.string.default_reminder),
        ) { choice -> reminderLabel(choice) }
        RisoSectionHeading(stringResource(R.string.reminders_section))
        RisoSwitchRow(
            checked = defaults.isNotifying,
            onCheckedChange = { checked ->
                onEdit { it.copy(isNotifying = checked) }
                if (checked) extras.onNotificationsRequest()
            },
            enabled = isEnabled,
        ) { Text(stringResource(R.string.reminder_popups)) }
        Text(stringResource(R.string.reminder_hint), style = RisoTheme.typography.supporting)
        RisoLink(text = stringResource(R.string.notification_settings), onClick = extras.onNotificationSettings)
    }
}
