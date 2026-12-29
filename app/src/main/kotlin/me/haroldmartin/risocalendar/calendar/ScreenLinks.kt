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

/** Names the calendar view and its header for tests. */
internal const val TAG_CALENDAR = "calendar-pane"

/** Names the invitations inbox of the tall layout for tests. */
internal const val TAG_INVITES = "invites-pane"
