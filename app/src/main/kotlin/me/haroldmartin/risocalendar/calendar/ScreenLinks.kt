package me.haroldmartin.risocalendar.calendar

import me.haroldmartin.riso.RisoPaging
import me.haroldmartin.risocalendar.Platform
import me.haroldmartin.risocalendar.settings.SettingsEdit

/** Where the calendar screen sends what happens on it. */
internal data class ScreenLinks(
    val paging: RisoPaging,
    val onAction: (CalendarAction) -> Unit,
    val onUpdate: (SettingsEdit) -> Unit,
    val onSettings: () -> Unit,
    val platform: Platform,
)

/** Names the side pane for tests. */
internal const val TAG_SIDE = "side-pane"

/** Names the calendar view for tests. */
internal const val TAG_CALENDAR = "calendar-pane"

/** Names the bar above the calendar for tests. */
internal const val TAG_BAR = "calendar-bar"

/** Names an event's mark in a month without room for titles for tests. */
internal const val TAG_MARK = "event-mark"

/** Names the open event's mark, which has a frame, for tests. */
internal const val TAG_OPEN_MARK = "open-event-mark"
