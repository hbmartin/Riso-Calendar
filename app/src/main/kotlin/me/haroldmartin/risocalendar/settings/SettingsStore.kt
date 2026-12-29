package me.haroldmartin.risocalendar.settings

import me.haroldmartin.riso.RisoPaletteColor
import java.time.DayOfWeek
import java.time.temporal.WeekFields
import java.util.Locale

internal enum class ThemeChoice { System, Paper, Ink }

internal enum class WeekStart { Locale, Saturday, Sunday, Monday }

internal enum class ViewMode { Week, Month, Year }

internal enum class TimeFormat { Device, Twelve, TwentyFour }

/** How the calendar view is drawn. */
internal data class ViewOptions(
    val weekStart: WeekStart = WeekStart.Locale,
    val defaultView: ViewMode = ViewMode.Month,
    val timeFormat: TimeFormat = TimeFormat.Device,
    val isWeekNumberShown: Boolean = false,
    val dayStartHour: Int = 7,
    val isDeclinedShown: Boolean = true,
)

/** What a new event starts with. A null calendar means the first writable one; a null reminder means none. */
internal data class EventDefaults(
    val calendarId: Long? = null,
    val durationMinutes: Int = 60,
    val reminderMinutes: Int? = 10,
    val isNotifying: Boolean = false,
)

/** Everything the app remembers. Calendar colors and hidden calendars are keyed by the device's calendar id. */
internal data class Settings(
    val theme: ThemeChoice = ThemeChoice.System,
    val isHardwarePagingEnabled: Boolean = true,
    val view: ViewOptions = ViewOptions(),
    val events: EventDefaults = EventDefaults(),
    val colors: Map<Long, RisoPaletteColor> = emptyMap(),
    val hidden: Set<Long> = emptySet(),
)

internal interface SettingsStore {
    suspend fun read(): Settings
    suspend fun save(settings: Settings)
}

/** The first column of a week. */
internal fun WeekStart.toDay(locale: Locale = Locale.getDefault()): DayOfWeek = when (this) {
    WeekStart.Locale -> WeekFields.of(locale).firstDayOfWeek
    WeekStart.Saturday -> DayOfWeek.SATURDAY
    WeekStart.Sunday -> DayOfWeek.SUNDAY
    WeekStart.Monday -> DayOfWeek.MONDAY
}
