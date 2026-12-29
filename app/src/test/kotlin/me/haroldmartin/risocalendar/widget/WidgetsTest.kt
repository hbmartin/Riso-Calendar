package me.haroldmartin.risocalendar.widget

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.provider.CalendarContract
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.RemoteViews
import android.widget.TextView
import androidx.core.view.children
import androidx.test.ext.junit.runners.AndroidJUnit4
import me.haroldmartin.risocalendar.LaunchRequest
import me.haroldmartin.risocalendar.R
import me.haroldmartin.risocalendar.data.DeviceCalendar
import me.haroldmartin.risocalendar.settings.DeviceSettings
import me.haroldmartin.risocalendar.settings.Settings
import me.haroldmartin.risocalendar.settings.SettingsStore
import me.haroldmartin.risocalendar.settings.TimeFormat
import me.haroldmartin.risocalendar.settings.ViewOptions
import me.haroldmartin.risocalendar.settings.WeekStart
import me.haroldmartin.risocalendar.testing.FakeCalendar
import me.haroldmartin.risocalendar.testing.MemorySettings
import me.haroldmartin.risocalendar.testing.awaitUntil
import me.haroldmartin.risocalendar.toLaunchRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.util.ReflectionHelpers
import java.io.IOException
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest

@RunWith(AndroidJUnit4::class)
class WidgetsTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val zone = ZoneId.of("America/New_York")

    // A Tuesday morning, five hours behind UTC.
    private val now = ZonedDateTime.of(2026, 12, 29, 9, 0, 0, 0, zone)
    private val clock = Clock.fixed(now.toInstant(), zone)
    private val today: LocalDate = now.toLocalDate()
    private val twentyFourHour = Settings(view = ViewOptions(timeFormat = TimeFormat.TwentyFour))
    private lateinit var calendar: FakeCalendar

    @Before
    fun setUp() {
        calendar = FakeCalendar.install()
        calendar.calendar(id = 1, name = "Home")
        calendar.calendar(id = 2, name = "Work", color = 0xFFEF5350.toInt())
        shadowOf(app).grantPermissions(Manifest.permission.READ_CALENDAR)
    }

    private fun at(daysAhead: Long, hour: Int, minute: Int = 0): Long =
        today.plusDays(daysAhead).atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()

    private fun allDay(daysAhead: Long): Long =
        today.plusDays(daysAhead).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    private fun addWeek() {
        calendar.event(id = 1, title = "Standup", begin = at(0, 10), end = at(0, 10, 30))
        calendar.event(id = 2, title = "Lunch", begin = at(1, 12), end = at(1, 13))
        calendar.event(id = 3, title = "Early run", begin = at(0, 7), end = at(0, 8))
        calendar.event(id = 4, title = "Secret", begin = at(0, 11), end = at(0, 12), calendar = 2)
        calendar.event(id = 5, title = "", begin = allDay(2), end = allDay(3), allDay = true)
    }

    private suspend fun TestScope.load(settings: Settings = twentyFourHour): WidgetData {
        val device = DeviceCalendar(app, StandardTestDispatcher(testScheduler))
        return WidgetSource(app, device, MemorySettings(settings)).load(clock)
    }

    private fun RemoteViews.inflate(): View = apply(app, FrameLayout(app))

    private fun View.textViews(): List<TextView> = when (this) {
        is TextView -> listOf(this)
        is ViewGroup -> children.flatMap { it.textViews() }.toList()
        else -> emptyList()
    }

    private fun View.texts(): List<String> = textViews().map { it.text.toString() }

    private fun View.rows(): List<List<String>> =
        findViewById<ViewGroup>(R.id.widget_rows).children.map { it.texts() }.toList()

    private fun View.day(description: String): TextView =
        findViewById<ViewGroup>(R.id.widget_weeks).textViews().single { it.contentDescription == description }

    @Test
    fun agendaListsWhatIsLeftOfTheNextDaysUnderDayHeadings() = runTest {
        addWeek()
        val agenda = agendaViews(app, load(), height = 400).inflate()
        assertEquals("Tue, Dec 29", agenda.findViewById<TextView>(R.id.widget_date).text.toString())
        assertEquals(
            listOf(
                listOf("Today"),
                listOf("10:00", "Standup"),
                listOf("11:00", "Secret"),
                listOf("Tomorrow"),
                listOf("12:00", "Lunch"),
                listOf("Thu, Dec 31"),
                listOf("All day", "(No title)"),
            ),
            agenda.rows(),
        )
        assertEquals(View.GONE, agenda.findViewById<View>(R.id.widget_empty).visibility)
    }

    @Test
    fun agendaUsesTheChosenClockAndTintsEachCalendar() = runTest {
        addWeek()
        val data = load(Settings(view = ViewOptions(timeFormat = TimeFormat.Twelve)))
        assertEquals(listOf("10:00 AM", "Standup"), agendaViews(app, data, height = 400).inflate().rows()[1])
        assertEquals(setOf(1L, 2L), data.tints.keys)
        assertTrue(data.tints.values.toSet().size == 2)
    }

    @Test
    fun agendaLeavesOutHiddenCalendars() = runTest {
        addWeek()
        val texts = agendaViews(app, load(twentyFourHour.copy(hidden = setOf(2L))), height = 400).inflate().texts()
        assertTrue("Standup" in texts)
        assertFalse("Secret" in texts)
    }

    @Test
    fun agendaSaysWhenNothingIsComingUp() = runTest {
        calendar.event(id = 3, title = "Early run", begin = at(0, 7), end = at(0, 8))
        val agenda = agendaViews(app, load(), height = 400).inflate()
        val empty = agenda.findViewById<TextView>(R.id.widget_empty)
        assertEquals(View.VISIBLE, empty.visibility)
        assertEquals("No upcoming events", empty.text.toString())
        assertEquals(emptyList<List<String>>(), agenda.rows())
    }

    @Test
    fun agendaListsOnlyWhatFitsItsHeight() = runTest {
        repeat(20) { index ->
            calendar.event(id = index + 1L, title = "Event $index", begin = at(0, 10, index), end = at(0, 11, index))
        }
        val data = load()
        // 180dp leaves room for the heading and three events; no height lists more than twelve.
        assertEquals(4, agendaViews(app, data, height = 180).inflate().rows().size)
        assertEquals(13, agendaViews(app, data, height = 2000).inflate().rows().size)
        assertEquals(2, agendaViews(app, data, height = 10).inflate().rows().size)
    }

    @Test
    fun agendaOpensTheTappedEventAndTheNewEventDialog() = runTest {
        addWeek()
        val agenda = agendaViews(app, load(), height = 400).inflate()
        val row = agenda.findViewById<ViewGroup>(R.id.widget_rows).getChildAt(1)
        row.performClick()
        val opened = shadowOf(app).nextStartedActivity.toLaunchRequest()
        assertEquals(LaunchRequest.Event(eventId = 1, begin = at(0, 10), end = at(0, 10, 30)), opened)
        agenda.findViewById<View>(R.id.widget_add).performClick()
        assertEquals(LaunchRequest.NewEvent, shadowOf(app).nextStartedActivity.toLaunchRequest())
        agenda.findViewById<View>(R.id.widget_date).performClick()
        assertEquals(LaunchRequest.Day(today), shadowOf(app).nextStartedActivity.toLaunchRequest())
        assertEquals("New event", agenda.findViewById<View>(R.id.widget_add).contentDescription)
    }

    @Test
    fun everyWidgetAsksForAccessWhenTheCalendarCannotBeRead() = runTest {
        addWeek()
        shadowOf(app).denyPermissions(Manifest.permission.READ_CALENDAR)
        val data = load()
        assertFalse(data.isReadable)
        WidgetKind.entries.forEach { kind ->
            val widget = kind.views(app, data, options = null).inflate()
            assertEquals(listOf("Tap to allow calendar access"), widget.texts())
            widget.performClick()
            assertEquals(LaunchRequest.Day(today), shadowOf(app).nextStartedActivity.toLaunchRequest())
        }
    }

    @Test
    fun monthInvertsTodayAndMarksDaysWithEvents() = runTest {
        addWeek()
        val month = monthViews(app, load()).inflate()
        assertEquals("December 2026", month.findViewById<TextView>(R.id.widget_month_title).text.toString())
        val weekdays = month.findViewById<ViewGroup>(R.id.widget_weekdays)
        assertEquals(listOf("S", "M", "T", "W", "T", "F", "S"), weekdays.texts())
        // Five weeks, from Sunday 29 November through Saturday 2 January.
        assertEquals(35, month.findViewById<ViewGroup>(R.id.widget_weeks).textViews().size)

        val current = month.day("Today, Tuesday, December 29, 2026, 3 events")
        assertEquals("29", current.text.toString())
        assertEquals(app.getColor(R.color.widget_paper), current.currentTextColor)
        assertEquals(R.drawable.widget_today_marked, shadowOf(current.background).createdFromResId)

        val busy = month.day("Thursday, December 31, 2026, 1 event")
        assertEquals(app.getColor(R.color.widget_ink), busy.currentTextColor)
        assertEquals(R.drawable.widget_mark, shadowOf(busy.background).createdFromResId)

        val free = month.day("Monday, December 28, 2026")
        assertNull(free.background)
        val outside = month.day("Sunday, November 29, 2026")
        assertEquals(app.getColor(R.color.widget_muted), outside.currentTextColor)
        assertTrue(outside.textSize < free.textSize)

        busy.performClick()
        assertEquals(LaunchRequest.Day(today.plusDays(2)), shadowOf(app).nextStartedActivity.toLaunchRequest())
    }

    @Test
    fun monthWithoutEventsTodayStillInvertsItAndFollowsTheWeekStart() = runTest {
        val monday = twentyFourHour.copy(view = ViewOptions(weekStart = WeekStart.Monday))
        val month = monthViews(app, load(monday)).inflate()
        assertEquals("M", month.findViewById<ViewGroup>(R.id.widget_weekdays).texts().first())
        val current = month.day("Today, Tuesday, December 29, 2026")
        assertEquals(R.drawable.widget_today, shadowOf(current.background).createdFromResId)
        assertEquals(app.getColor(R.color.widget_paper), current.currentTextColor)
    }

    @Test
    fun todayShowsTheDateAndTheNextEvent() = runTest {
        addWeek()
        val widget = todayViews(app, load()).inflate()
        assertEquals(listOf("29", "Tue · Dec", "10:00 Standup"), widget.texts())
        widget.performClick()
        assertEquals(LaunchRequest.Day(today), shadowOf(app).nextStartedActivity.toLaunchRequest())
    }

    @Test
    fun todayPrefersATimedEventAndFallsBackToAnAllDayOne() = runTest {
        calendar.event(id = 1, title = "Birthday", begin = allDay(0), end = allDay(1), allDay = true)
        calendar.event(id = 2, title = "Early run", begin = at(0, 7), end = at(0, 8))
        assertEquals("All day Birthday", todayViews(app, load()).inflate().texts().last())
        calendar.event(id = 3, title = "Dinner", begin = at(0, 19), end = at(0, 21))
        assertEquals("19:00 Dinner", todayViews(app, load()).inflate().texts().last())
    }

    @Test
    fun todaySaysWhenNothingElseIsOn() = runTest {
        calendar.event(id = 2, title = "Lunch", begin = at(1, 12), end = at(1, 13))
        assertEquals("Nothing else today", todayViews(app, load()).inflate().texts().last())
    }

    @Test
    fun anEventThatBeganEarlierIsListedUnderTodayUntilItEnds() = runTest {
        calendar.event(id = 1, title = "Night shift", begin = at(-1, 22), end = at(0, 11))
        calendar.event(id = 2, title = "Conference", begin = at(-1, 9), end = at(1, 17))
        val rows = agendaViews(app, load(), height = 400).inflate().rows()
        assertEquals(listOf(listOf("Today"), listOf("All day", "Conference"), listOf("Until 11:00", "Night shift")), rows)
    }

    @Test
    fun widgetsNextChangeWhenAListedEventEndsOrAtMidnight() = runTest {
        assertEquals(at(1, 0), load().nextChange())
        calendar.event(id = 2, title = "Lunch", begin = at(1, 12), end = at(1, 13))
        assertEquals(at(1, 0), load().nextChange())
        calendar.event(id = 1, title = "Standup", begin = at(0, 10), end = at(0, 10, 30))
        calendar.event(id = 3, title = "Early run", begin = at(0, 7), end = at(0, 8))
        assertEquals(at(0, 10, 30), load().nextChange())
    }

    @Test
    fun anAllDayEventLastsUntilLocalMidnight() = runTest {
        calendar.event(id = 1, title = "Birthday", begin = allDay(0), end = allDay(1), allDay = true)
        // 20:00 in New York is already the next day in UTC, where the all-day event is stored.
        val evening = Clock.fixed(now.withHour(20).toInstant(), zone)
        val device = DeviceCalendar(app, StandardTestDispatcher(testScheduler))
        val data = WidgetSource(app, device, MemorySettings(twentyFourHour)).load(evening)
        assertEquals(listOf("Birthday"), data.upcoming().map { it.title })
        assertEquals(at(1, 0), data.nextChange())
    }

    @Test
    fun aCalendarChangeRedrawsPlacedWidgetsAndKeepsOneAlarm() = runTest {
        DeviceSettings(app).save(Settings())
        val soon = System.currentTimeMillis() + 60 * 60 * 1000
        calendar.event(id = 1, title = "Review", begin = soon, end = soon + 60 * 60 * 1000)
        val manager = AppWidgetManager.getInstance(app)
        val alarms = shadowOf(app.getSystemService(AlarmManager::class.java))
        WidgetKind.entries.forEachIndexed { index, kind ->
            shadowOf(manager).bindAppWidgetId(index + 1, ComponentName(app, kind.provider))
        }

        // Robolectric doesn't deliver broadcasts that carry data to manifest receivers, so this one is handed over.
        WidgetRefreshReceiver().onReceive(app, Intent(Intent.ACTION_PROVIDER_CHANGED, CalendarContract.CONTENT_URI))
        awaitUntil { shadowOf(manager).getViewFor(1)?.texts().orEmpty().contains("Review") }
        refreshWidgets(app).join()
        assertTrue("Review" in shadowOf(manager).getViewFor(1).texts())
        assertEquals(R.id.widget_weeks, shadowOf(manager).getViewFor(2).findViewById<View>(R.id.widget_weeks).id)
        assertEquals(3, shadowOf(manager).getViewFor(3).texts().size)
        assertEquals(listOf(AlarmManager.RTC), alarms.scheduledAlarms.map { it.getType() })

        // The shadow has no way to remove a widget, so its record of the placed ones is emptied.
        ReflectionHelpers.getField<MutableMap<Int, Any>>(shadowOf(manager), "widgetInfos").clear()
        refreshWidgets(app).join()
        assertEquals(0, alarms.scheduledAlarms.size)
    }

    @Test
    fun aBroadcastWithAnotherActionRedrawsNothing() = runTest {
        DeviceSettings(app).save(Settings())
        val manager = AppWidgetManager.getInstance(app)
        val alarms = shadowOf(app.getSystemService(AlarmManager::class.java))
        shadowOf(manager).bindAppWidgetId(1, ComponentName(app, WidgetKind.Agenda.provider))
        // No redraw is started, so there is none to wait for.
        assertNull(redrawFor(app, Intent("com.example.SOMETHING_ELSE")))
        assertNull(redrawFor(app, Intent(Intent.ACTION_BOOT_COMPLETED)))
        assertNull(redrawFor(app, Intent(ACTION_REFRESH)))
        assertNull(redrawFor(app, Intent(Intent.ACTION_PROVIDER_CHANGED)))
        assertNull(redrawFor(app, Intent(Intent.ACTION_PROVIDER_CHANGED, Uri.parse("content://com.example.other"))))
        assertNull(redrawFor(app, Intent(Intent.ACTION_PROVIDER_CHANGED, Uri.parse("https://com.android.calendar"))))
        assertNull(redrawFor(app, Intent()))
        assertNull(redrawFor(app, null))
        assertNull(alarmRedrawFor(app, Intent("com.example.SOMETHING_ELSE")))
        assertNull(alarmRedrawFor(app, null))
        assertEquals(0, alarms.scheduledAlarms.size)
        // The non-exported alarm receiver handles the internal refresh action, and redraws set the refresh alarm.
        requireNotNull(alarmRedrawFor(app, Intent(ACTION_REFRESH))).join()
        assertEquals(1, alarms.scheduledAlarms.size)
        requireNotNull(redrawFor(app, Intent(Intent.ACTION_PROVIDER_CHANGED, CalendarContract.CONTENT_URI))).join()
        assertEquals(1, alarms.scheduledAlarms.size)
        requireNotNull(redrawFor(app, Intent(Intent.ACTION_TIMEZONE_CHANGED))).join()
        assertEquals(1, alarms.scheduledAlarms.size)
    }

    @Test
    fun withoutReadableSettingsNoEventIsShown() = runTest {
        addWeek()
        val unreadable = object : SettingsStore {
            override suspend fun read(): Settings = throw IOException()

            override suspend fun save(settings: Settings) = Unit
        }
        val device = DeviceCalendar(app, StandardTestDispatcher(testScheduler))
        val data = WidgetSource(app, device, unreadable).load(clock)
        // Nobody knows which calendars are hidden, so none of their events may appear.
        assertTrue(data.isReadable)
        assertTrue(data.events.isEmpty())
    }

    @Test
    fun onlyTheRefreshReceiverIsOpenToOtherApps() {
        val packages = app.packageManager
        val changed = Intent(Intent.ACTION_PROVIDER_CHANGED, CalendarContract.CONTENT_URI)
        val listening = packages.queryBroadcastReceivers(changed, 0).map { it.activityInfo.name }
        assertEquals(listOf(WidgetRefreshReceiver::class.java.name), listening)
        listOf(Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_LOCALE_CHANGED).forEach {
            val heard = packages.queryBroadcastReceivers(Intent(it), 0).map { info -> info.activityInfo.name }
            assertEquals(listOf(WidgetRefreshReceiver::class.java.name), heard)
        }
        assertFalse(packages.getReceiverInfo(ComponentName(app, WidgetAlarmReceiver::class.java), 0).exported)
        WidgetKind.entries.forEach { kind ->
            assertFalse(packages.getReceiverInfo(ComponentName(app, kind.provider), 0).exported)
        }
    }
}
