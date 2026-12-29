package me.haroldmartin.risocalendar.settings

import me.haroldmartin.risocalendar.data.CalendarInfo

/** What the settings screen needs from outside the stored settings. */
internal data class SettingsExtras(
    val calendars: List<CalendarInfo> = emptyList(),
    val onCalendars: () -> Unit = {},
    val onNotificationsRequest: () -> Unit = {},
    val onNotificationSettings: () -> Unit = {},
)
