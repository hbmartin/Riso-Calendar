package me.haroldmartin.risocalendar.settings

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import me.haroldmartin.riso.RisoPaletteColor
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

private val Context.preferences by preferencesDataStore("settings")

// Stored names. Renaming one loses the saved value on upgrade.
private object Keys {
    val theme = stringPreferencesKey("theme")
    val paging = booleanPreferencesKey("hardware_paging")
    val weekStart = stringPreferencesKey("week_start")
    val defaultView = stringPreferencesKey("default_view")
    val timeFormat = stringPreferencesKey("time_format")
    val weekNumbers = booleanPreferencesKey("week_numbers")
    val dayStart = intPreferencesKey("day_start_hour")
    val declined = booleanPreferencesKey("show_declined")
    val calendar = longPreferencesKey("default_calendar")
    val duration = intPreferencesKey("default_duration")
    val reminder = intPreferencesKey("default_reminder")
    val notifying = booleanPreferencesKey("reminder_notifications")
    val colors = stringSetPreferencesKey("calendar_colors")
    val hidden = stringSetPreferencesKey("hidden_calendars")
}

private const val NO_REMINDER = -1
private const val LAST_HOUR = 23

// Keep preference decoding and DataStore initialization off the main looper.
internal class DeviceSettings(
    private val context: Context,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : SettingsStore {
    override suspend fun read(): Settings = withContext(io) { context.preferences.data.first().toSettings() }

    override suspend fun save(settings: Settings) {
        withContext(io) { context.preferences.edit { values -> values.write(settings) } }
    }
}

private inline fun <reified T : Enum<T>> Preferences.choice(key: Preferences.Key<String>, fallback: T): T =
    enumValues<T>().find { it.name == this[key] } ?: fallback

/** Reads the settings out of what is stored. Anything missing or unreadable falls back to its default. */
internal fun Preferences.toSettings(): Settings {
    val view = ViewOptions()
    val events = EventDefaults()
    val reminder = events.reminderMinutes
    return Settings(
        theme = choice(Keys.theme, ThemeChoice.System),
        isHardwarePagingEnabled = this[Keys.paging] ?: true,
        view = ViewOptions(
            weekStart = choice(Keys.weekStart, view.weekStart),
            defaultView = choice(Keys.defaultView, view.defaultView),
            timeFormat = choice(Keys.timeFormat, view.timeFormat),
            isWeekNumberShown = this[Keys.weekNumbers] ?: view.isWeekNumberShown,
            dayStartHour = (this[Keys.dayStart] ?: view.dayStartHour).coerceIn(0, LAST_HOUR),
            isDeclinedShown = this[Keys.declined] ?: view.isDeclinedShown,
        ),
        events = EventDefaults(
            calendarId = this[Keys.calendar],
            durationMinutes = (this[Keys.duration] ?: events.durationMinutes).coerceAtLeast(1),
            reminderMinutes = if (contains(Keys.reminder)) this[Keys.reminder]?.takeIf { it >= 0 } else reminder,
            isNotifying = this[Keys.notifying] ?: events.isNotifying,
        ),
        colors = this[Keys.colors].orEmpty().mapNotNull(::parseColor).toMap(),
        hidden = this[Keys.hidden].orEmpty().mapNotNull(String::toLongOrNull).toSet(),
    )
}

// A stored color reads "calendar id=palette name".
private fun parseColor(entry: String): Pair<Long, RisoPaletteColor>? {
    val id = entry.substringBefore('=').toLongOrNull()
    val color = RisoPaletteColor.entries.find { it.name == entry.substringAfter('=') }
    return if (id == null || color == null) null else id to color
}

private fun MutablePreferences.write(settings: Settings) {
    this[Keys.theme] = settings.theme.name
    this[Keys.paging] = settings.isHardwarePagingEnabled
    this[Keys.weekStart] = settings.view.weekStart.name
    this[Keys.defaultView] = settings.view.defaultView.name
    this[Keys.timeFormat] = settings.view.timeFormat.name
    this[Keys.weekNumbers] = settings.view.isWeekNumberShown
    this[Keys.dayStart] = settings.view.dayStartHour
    this[Keys.declined] = settings.view.isDeclinedShown
    val calendar = settings.events.calendarId
    if (calendar == null) remove(Keys.calendar) else this[Keys.calendar] = calendar
    this[Keys.duration] = settings.events.durationMinutes
    this[Keys.reminder] = settings.events.reminderMinutes ?: NO_REMINDER
    this[Keys.notifying] = settings.events.isNotifying
    this[Keys.colors] = settings.colors.map { (id, color) -> "$id=${color.name}" }.toSet()
    this[Keys.hidden] = settings.hidden.map(Long::toString).toSet()
}
