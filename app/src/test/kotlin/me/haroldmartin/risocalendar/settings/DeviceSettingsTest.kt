package me.haroldmartin.risocalendar.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import me.haroldmartin.riso.RisoPaletteColor
import me.haroldmartin.risocalendar.data.CalendarInfo
import me.haroldmartin.risocalendar.data.EventInstance
import me.haroldmartin.risocalendar.data.Rsvp
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DeviceSettingsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val store = DeviceSettings(context)

    private fun calendar(id: Long, color: Int = 0) = CalendarInfo(
        id = id,
        name = "Calendar $id",
        accountName = "me@example.com",
        accountType = "com.google",
        ownerAccount = "me@example.com",
        color = color,
        isWritable = true,
        isPrimary = false,
    )

    private fun event(calendarId: Long, rsvp: Rsvp = Rsvp.None) = EventInstance(
        eventId = calendarId,
        calendarId = calendarId,
        title = "Event",
        location = "",
        begin = 0,
        end = 1,
        isAllDay = false,
        rsvp = rsvp,
        isRecurring = false,
        organizer = "",
    )

    // The store is one file for the whole process, so this leaves it the way other tests expect to find it.
    @Test
    fun everySettingSurvivesASave() = runBlocking {
        val chosen = Settings(
            theme = ThemeChoice.Paper,
            isHardwarePagingEnabled = false,
            view = ViewOptions(
                weekStart = WeekStart.Monday,
                defaultView = ViewMode.Week,
                timeFormat = TimeFormat.TwentyFour,
                isWeekNumberShown = true,
                dayStartHour = 5,
                isDeclinedShown = false,
            ),
            events = EventDefaults(calendarId = 7, durationMinutes = 30, reminderMinutes = null, isNotifying = true),
            colors = mapOf(3L to RisoPaletteColor.Pink, 7L to RisoPaletteColor.Green),
            hidden = setOf(4L, 9L),
        )
        try {
            store.save(chosen)
            assertEquals(chosen, DeviceSettings(context).read())
            val cleared = chosen.copy(events = EventDefaults(reminderMinutes = 15), colors = emptyMap(), hidden = emptySet())
            store.save(cleared)
            assertEquals(cleared, store.read())
        } finally {
            store.save(Settings())
        }
        assertEquals(Settings(), store.read())
    }

    @Test
    fun whatTheTemplateStoredStillLoads() {
        val stored = preferencesOf(stringPreferencesKey("theme") to "Ink", booleanPreferencesKey("hardware_paging") to false)
        assertEquals(Settings(theme = ThemeChoice.Ink, isHardwarePagingEnabled = false), stored.toSettings())
        assertEquals(Settings(), preferencesOf().toSettings())
    }

    @Test
    fun storedNamesAndValuesKeepTheirMeaning() {
        val stored = preferencesOf(
            stringPreferencesKey("week_start") to "Sunday",
            stringPreferencesKey("default_view") to "Year",
            stringPreferencesKey("time_format") to "Twelve",
            booleanPreferencesKey("week_numbers") to true,
            intPreferencesKey("day_start_hour") to 6,
            booleanPreferencesKey("show_declined") to false,
            longPreferencesKey("default_calendar") to 12L,
            intPreferencesKey("default_duration") to 90,
            intPreferencesKey("default_reminder") to -1,
            booleanPreferencesKey("reminder_notifications") to true,
            stringSetPreferencesKey("calendar_colors") to setOf("3=Pink", "8=BlueGray"),
            stringSetPreferencesKey("hidden_calendars") to setOf("5"),
        )
        val expected = Settings(
            view = ViewOptions(
                weekStart = WeekStart.Sunday,
                defaultView = ViewMode.Year,
                timeFormat = TimeFormat.Twelve,
                isWeekNumberShown = true,
                dayStartHour = 6,
                isDeclinedShown = false,
            ),
            events = EventDefaults(calendarId = 12, durationMinutes = 90, reminderMinutes = null, isNotifying = true),
            colors = mapOf(3L to RisoPaletteColor.Pink, 8L to RisoPaletteColor.BlueGray),
            hidden = setOf(5L),
        )
        assertEquals(expected, stored.toSettings())
    }

    @Test
    fun unreadableValuesFallBackToTheDefaults() {
        val stored = preferencesOf(
            stringPreferencesKey("theme") to "Sepia",
            stringPreferencesKey("default_view") to "Decade",
            intPreferencesKey("day_start_hour") to 99,
            intPreferencesKey("default_duration") to 0,
            stringSetPreferencesKey("calendar_colors") to setOf("3=Pink", "x=Red", "4=Mauve", "nonsense"),
            stringSetPreferencesKey("hidden_calendars") to setOf("5", "five"),
        )
        val read = stored.toSettings()
        assertEquals(ThemeChoice.System, read.theme)
        assertEquals(ViewMode.Month, read.view.defaultView)
        assertEquals(23, read.view.dayStartHour)
        assertEquals(1, read.events.durationMinutes)
        assertEquals(mapOf(3L to RisoPaletteColor.Pink), read.colors)
        assertEquals(setOf(5L), read.hidden)
    }

    @Test
    fun aChosenColorWinsOverTheCalendarsOwn() {
        val settings = Settings(colors = mapOf(1L to RisoPaletteColor.Purple))
        assertEquals(RisoPaletteColor.Purple, settings.colorOf(calendar(1, color = 0xFF00FF00.toInt())))
        val red = settings.colorOf(calendar(2, color = 0xFFD50000.toInt()))
        assertEquals("the nearest Riso color stands in until one is chosen", RisoPaletteColor.Red, red)
    }

    @Test
    fun hiddenCalendarsAndDeclinedEventsAreLeftOut() {
        val events = listOf(event(1), event(2), event(3, Rsvp.Declined), event(3, Rsvp.Accepted))
        val all = Settings()
        assertEquals(events, all.visible(events))
        val some = Settings(view = ViewOptions(isDeclinedShown = false), hidden = setOf(2L))
        assertEquals(listOf(events[0], events[3]), some.visible(events))
    }
}
