package me.haroldmartin.risocalendar

import me.haroldmartin.risocalendar.calendar.CalendarAction
import me.haroldmartin.risocalendar.settings.SettingsEdit

/** Where the app's screens send what happens on them. */
internal data class AppHost(
    val onUpdate: (SettingsEdit) -> Unit,
    val onRetry: () -> Unit,
    val onAction: (CalendarAction) -> Unit,
    val platform: Platform,
)
