package me.haroldmartin.risocalendar.reminders

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.ComponentName
import android.content.ContentUris
import android.content.Intent
import android.os.Parcel
import android.os.Parcelable
import android.provider.CalendarContract
import android.provider.CalendarContract.Attendees
import android.provider.CalendarContract.CalendarAlerts
import androidx.test.ext.junit.runners.AndroidJUnit4
import me.haroldmartin.risocalendar.LaunchRequest
import me.haroldmartin.risocalendar.settings.DeviceSettings
import me.haroldmartin.risocalendar.settings.EventDefaults
import me.haroldmartin.risocalendar.settings.Settings
import me.haroldmartin.risocalendar.settings.TimeFormat
import me.haroldmartin.risocalendar.settings.ViewOptions
import me.haroldmartin.risocalendar.toLaunchRequest
import me.haroldmartin.risocalendar.testing.FakeCalendar
import me.haroldmartin.risocalendar.testing.MemorySettings
import me.haroldmartin.risocalendar.testing.awaitUntil
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest

private const val MINUTE = 60_000L
private const val HOUR = 60 * MINUTE

@RunWith(AndroidJUnit4::class)
class RemindersTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val zone = ZoneId.of("America/New_York")

    // A Tuesday morning, five hours behind UTC.
    private val start = ZonedDateTime.of(2026, 12, 29, 9, 0, 0, 0, zone)
    private val clock = Clock.fixed(start.toInstant(), zone)
    private val now = start.toInstant().toEpochMilli()
    private val on = Settings(
        view = ViewOptions(timeFormat = TimeFormat.TwentyFour),
        events = EventDefaults(isNotifying = true),
    )
    private val manager = app.getSystemService(NotificationManager::class.java)
    private lateinit var calendar: FakeCalendar

    @Before
    fun setUp() {
        calendar = FakeCalendar.install()
        shadowOf(app).grantPermissions(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
    }

    private fun posted(): List<Notification> = shadowOf(manager).allNotifications

    private fun Notification.title(): String = extras.getCharSequence(Notification.EXTRA_TITLE).toString()

    private fun Notification.text(): String = extras.getCharSequence(Notification.EXTRA_TEXT).toString()

    private suspend fun TestScope.post(alarmTime: Long?, settings: Settings = on): Int =
        EventReminders(app, MemorySettings(settings), StandardTestDispatcher(testScheduler)).post(alarmTime, clock)

    // A reminder ten minutes before an hour-long event that starts ten minutes from now.
    private fun dentist(id: Long = 1): MutableMap<String, Any?> =
        calendar.alert(id = id, title = "Dentist", alarmTime = now, begin = now + 10 * MINUTE, end = now + 70 * MINUTE)

    @Test
    fun aDueReminderBecomesOneNotification() = runTest {
        val alert = dentist().apply { put(CalendarAlerts.EVENT_LOCATION, "Room 4") }
        assertEquals(1, post(now))

        val notification = posted().single()
        assertEquals("Dentist", notification.title())
        assertEquals("9:10 – 10:10 · Room 4", notification.text())
        assertEquals(Notification.CATEGORY_EVENT, notification.category)
        assertTrue(notification.flags and Notification.FLAG_AUTO_CANCEL != 0)
        assertEquals(0, notification.flags and Notification.FLAG_ONLY_ALERT_ONCE)
        val channel = manager.getNotificationChannel(notification.channelId)
        assertEquals("Event reminders", channel.name.toString())
        assertEquals(NotificationManager.IMPORTANCE_HIGH, channel.importance)
        assertEquals(listOf("Dismiss"), notification.actions.map { it.title.toString() })
        val opened = shadowOf(notification.contentIntent).savedIntent.toLaunchRequest()
        assertEquals(LaunchRequest.Event(eventId = 101, begin = now + 10 * MINUTE, end = now + 70 * MINUTE), opened)
        assertEquals(CalendarAlerts.STATE_FIRED, alert[CalendarAlerts.STATE])
        assertEquals(now, alert[CalendarAlerts.RECEIVED_TIME])

        // The same announcement again replaces the notification instead of adding one, and stays quiet.
        assertEquals(1, post(now))
        assertTrue(posted().single().flags and Notification.FLAG_ONLY_ALERT_ONCE != 0)
    }

    @Test
    fun aLaterReminderForTheSameEventAlertsAgain() = runTest {
        val begin = now + 30 * MINUTE
        calendar.alert(id = 1, title = "Dentist", alarmTime = now, begin = begin, end = begin + HOUR)
        assertEquals(1, post(now))
        // Twenty minutes on, the ten-minute reminder for the same occurrence is due.
        val later = now + 20 * MINUTE
        val second = calendar.alert(id = 2, title = "Dentist", alarmTime = later, begin = begin, end = begin + HOUR)
        second[CalendarAlerts.EVENT_ID] = 101L
        val reminders = EventReminders(app, MemorySettings(on), StandardTestDispatcher(testScheduler))
        assertEquals(1, reminders.post(later, Clock.fixed(Instant.ofEpochMilli(later), zone)))
        assertEquals(0, posted().single().flags and Notification.FLAG_ONLY_ALERT_ONCE)
        assertEquals(CalendarAlerts.STATE_FIRED, second[CalendarAlerts.STATE])
    }

    @Test
    fun aReminderAtTheStartOfAnEventWithNoLengthArrives() = runTest {
        calendar.alert(id = 1, title = "Call the plumber", alarmTime = now, begin = now, end = now)
        assertEquals(1, post(now))
        assertEquals("Call the plumber", posted().single().title())
    }

    @Test
    fun anEventWithNoLengthIsOverAFewMinutesAfterItsStart() = runTest {
        val begin = now - 10 * MINUTE
        calendar.alert(id = 1, title = "Call the plumber", alarmTime = begin, begin = begin, end = begin)
        assertEquals(0, post(begin))
        assertTrue(posted().isEmpty())
    }

    @Test
    fun nothingIsPostedWhileReminderPopUpsAreOff() = runTest {
        val alert = dentist()
        assertEquals(0, post(now, settings = Settings()))
        assertEquals(emptyList<Notification>(), posted())
        assertEquals(CalendarAlerts.STATE_SCHEDULED, alert[CalendarAlerts.STATE])
    }

    @Test
    fun staleAndFutureAlarmTimesAreIgnored() = runTest {
        val stale = now - 25 * HOUR
        val future = now + 2 * MINUTE
        calendar.alert(id = 1, title = "Old", alarmTime = stale, begin = now + HOUR, end = now + 2 * HOUR)
        calendar.alert(id = 2, title = "Not yet", alarmTime = future, begin = now + HOUR, end = now + 2 * HOUR)
        assertEquals(0, post(stale))
        assertEquals(0, post(future))
        assertEquals(emptyList<Notification>(), posted())

        // Yesterday's reminder for an event that is still to come, and a clock a few seconds apart, are fine.
        calendar.alert(id = 3, title = "Trip", alarmTime = now - 23 * HOUR, begin = now + HOUR, end = now + 2 * HOUR)
        calendar.alert(id = 4, title = "Call", alarmTime = now + MINUTE / 2, begin = now + HOUR, end = now + 2 * HOUR)
        assertEquals(1, post(now - 23 * HOUR))
        assertEquals(1, post(now + MINUTE / 2))
        assertEquals(setOf("Trip", "Call"), posted().map { it.title() }.toSet())
    }

    @Test
    fun remindersTheUserWouldNotSeeInTheAppAreSkipped() = runTest {
        dentist(id = 1).put(CalendarAlerts.CALENDAR_ID, 2L)
        dentist(id = 2).put(CalendarAlerts.SELF_ATTENDEE_STATUS, Attendees.ATTENDEE_STATUS_DECLINED)
        dentist(id = 3).put(CalendarAlerts.STATE, CalendarAlerts.STATE_DISMISSED)
        dentist(id = 4).put(CalendarAlerts.STATUS, CalendarAlerts.STATUS_CANCELED)
        calendar.alert(id = 5, title = "Over", alarmTime = now, begin = now - 2 * HOUR, end = now - HOUR)
        val picky = on.copy(view = on.view.copy(isDeclinedShown = false), hidden = setOf(2L))
        assertEquals(0, post(now, settings = picky))
        assertEquals(emptyList<Notification>(), posted())

        // Declined events are shown in the app unless the user turns them off, and so are their reminders.
        assertEquals(1, post(now, settings = on.copy(hidden = setOf(2L))))
        assertEquals(1, posted().size)
    }

    @Test
    fun remindersNeedCalendarAccessAndNotificationPermission() = runTest {
        dentist()
        shadowOf(app).denyPermissions(Manifest.permission.READ_CALENDAR)
        assertEquals(0, post(now))
        shadowOf(app).grantPermissions(Manifest.permission.READ_CALENDAR)
        shadowOf(manager).setNotificationsEnabled(false)
        assertEquals(0, post(now))
        assertEquals(emptyList<Notification>(), posted())
        shadowOf(manager).setNotificationsEnabled(true)
        assertEquals(1, post(now))
    }

    @Test
    fun withoutATimeTheLastFiveMinutesAreUsed() = runTest {
        calendar.alert(id = 1, title = "Just now", alarmTime = now - 2 * MINUTE, begin = now + HOUR, end = now + 2 * HOUR)
        calendar.alert(id = 2, title = "Earlier", alarmTime = now - 10 * MINUTE, begin = now + HOUR, end = now + 2 * HOUR)
        assertEquals(1, post(alarmTime = null))
        assertEquals(listOf("Just now"), posted().map { it.title() })
    }

    @Test
    fun twoRemindersForOneOccurrenceShareANotification() = runTest {
        val first = dentist(id = 1)
        val second = dentist(id = 2).apply { put(CalendarAlerts.EVENT_ID, first[CalendarAlerts.EVENT_ID]) }
        assertEquals(1, post(now))
        assertEquals(1, posted().size)
        assertEquals(CalendarAlerts.STATE_FIRED, first[CalendarAlerts.STATE])
        assertEquals(CalendarAlerts.STATE_FIRED, second[CalendarAlerts.STATE])
    }

    @Test
    fun theTextSaysWhichDayAndCoversAllDayAndUntitledEvents() = runTest {
        val tomorrow = start.toLocalDate().plusDays(1)
        val begin = tomorrow.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        calendar.alert(id = 1, title = "", alarmTime = now, begin = begin, end = begin + 24 * HOUR)
            .put(CalendarAlerts.ALL_DAY, 1)
        val nine = tomorrow.atTime(9, 0).atZone(zone).toInstant().toEpochMilli()
        calendar.alert(id = 2, title = "Breakfast", alarmTime = now, begin = nine, end = nine + HOUR)
        val twelveHour = on.copy(view = ViewOptions(timeFormat = TimeFormat.Twelve))
        assertEquals(2, post(now, settings = twelveHour))
        val texts = posted().associate { it.title() to it.text() }
        assertEquals("Wed, Dec 30 · All day", texts["(No title)"])
        assertEquals("Wed, Dec 30 · 9:00 AM – 10:00 AM", texts["Breakfast"])
    }

    @Test
    fun dismissRemovesTheNotificationAndDismissesTheReminder() = runTest {
        val alert = dentist()
        val later = dentist(id = 2).apply { put(CalendarAlerts.BEGIN, now + 3 * HOUR) }
        assertEquals(2, post(now))
        val dismiss = posted().first { it.`when` == now + 10 * MINUTE }.actions.single().actionIntent
        assertTrue(shadowOf(dismiss).isImmutable)

        DismissReceiver().onReceive(app, shadowOf(dismiss).savedIntent)
        assertEquals(listOf(now + 3 * HOUR), posted().map { it.`when` })
        awaitUntil { alert[CalendarAlerts.STATE] == CalendarAlerts.STATE_DISMISSED }
        assertEquals(CalendarAlerts.STATE_FIRED, later[CalendarAlerts.STATE])
    }

    // It has no CREATOR, so reading it back fails the way a class from another app does.
    private class Unreadable : Parcelable {
        override fun describeContents() = 0

        override fun writeToParcel(dest: Parcel, flags: Int) = Unit
    }

    private fun Intent.delivered(): Intent {
        val parcel = Parcel.obtain()
        return try {
            writeToParcel(parcel, 0)
            parcel.setDataPosition(0)
            Intent.CREATOR.createFromParcel(parcel)
        } finally {
            parcel.recycle()
        }
    }

    @Test
    fun theCalendarsBroadcastIsHeardAndPostsTheReminder() = runTest {
        val due = System.currentTimeMillis() - 1000
        val alert = calendar.alert(
            id = 1,
            title = "Standup",
            alarmTime = due,
            begin = due + 10 * MINUTE,
            end = due + HOUR,
        )
        val announced = Intent(
            CalendarContract.ACTION_EVENT_REMINDER,
            ContentUris.withAppendedId(CalendarContract.CONTENT_URI, due),
        ).putExtra(CalendarAlerts.ALARM_TIME, due)
        val listening = app.packageManager.queryBroadcastReceivers(announced, 0).map { it.activityInfo.name }
        assertEquals(listOf(ReminderReceiver::class.java.name), listening)
        val dismisser = app.packageManager.getReceiverInfo(ComponentName(app, DismissReceiver::class.java), 0)
        assertFalse(dismisser.exported)

        try {
            // Robolectric doesn't deliver broadcasts that carry data to manifest receivers, so this one is handed over.
            DeviceSettings(app).save(Settings())
            postReminders(app, due).join()
            assertEquals(emptyList<Notification>(), posted())

            DeviceSettings(app).save(on)
            ReminderReceiver().onReceive(app, null)
            ReminderReceiver().onReceive(app, Intent(Intent.ACTION_VIEW).putExtra(CalendarAlerts.ALARM_TIME, due))
            ReminderReceiver().onReceive(app, announced)
            awaitUntil { alert[CalendarAlerts.STATE] == CalendarAlerts.STATE_FIRED }
            assertEquals(listOf("Standup"), posted().map { it.title() })
        } finally {
            DeviceSettings(app).save(Settings())
        }
    }

    @Test
    fun aBroadcastReadsItsTimeFromTheCalendarUriWithoutUnpackingExtras() = runTest {
        // Ten minutes ago is outside the five-minute fallback, so only reading the URI finds it.
        val due = System.currentTimeMillis() - 10 * MINUTE
        val alert = calendar.alert(
            id = 1,
            title = "Standup",
            alarmTime = due,
            begin = due + 20 * MINUTE,
            end = due + HOUR,
        )
        val uri = ContentUris.withAppendedId(CalendarContract.CONTENT_URI, due)
        val broadcast = object : Intent(CalendarContract.ACTION_EVENT_REMINDER, uri) {
            override fun getLongExtra(name: String?, defaultValue: Long): Long =
                throw AssertionError("extras should not be read when the calendar URI carries the time")
        }
        try {
            DeviceSettings(app).save(on)
            ReminderReceiver().onReceive(app, broadcast)
            awaitUntil { alert[CalendarAlerts.STATE] == CalendarAlerts.STATE_FIRED }
            assertEquals(listOf("Standup"), posted().map { it.title() })
        } finally {
            DeviceSettings(app).save(Settings())
        }
    }

    @Test
    fun aBroadcastWhoseExtrasCannotBeUnpackedIsOneWithoutATime() = runTest {
        val due = System.currentTimeMillis() - MINUTE
        val alert = calendar.alert(
            id = 1,
            title = "Standup",
            alarmTime = due,
            begin = due + 10 * MINUTE,
            end = due + HOUR,
        )
        calendar.alert(
            id = 2,
            title = "Earlier",
            alarmTime = due - 10 * MINUTE,
            begin = due + 10 * MINUTE,
            end = due + HOUR,
        )
        // Android 10 to 12 report an unknown serializable class this way.
        val unreadable = object : Intent(CalendarContract.ACTION_EVENT_REMINDER) {
            override fun getLongExtra(name: String?, defaultValue: Long): Long =
                throw RuntimeException("ClassNotFoundException")
        }
        try {
            DeviceSettings(app).save(on)
            ReminderReceiver().onReceive(app, unreadable)
            awaitUntil { alert[CalendarAlerts.STATE] == CalendarAlerts.STATE_FIRED }
            assertEquals(listOf("Standup"), posted().map { it.title() })
        } finally {
            DeviceSettings(app).save(Settings())
        }
    }

    @Test
    fun aParceledUnreadableExtraFallsBackToFiveMinutes() = runTest {
        val due = System.currentTimeMillis() - MINUTE
        val alert = calendar.alert(
            id = 1,
            title = "Standup",
            alarmTime = due,
            begin = due + 10 * MINUTE,
            end = due + HOUR,
        )
        calendar.alert(
            id = 2,
            title = "Earlier",
            alarmTime = due - 10 * MINUTE,
            begin = due + 10 * MINUTE,
            end = due + HOUR,
        )
        val unreadable = Intent(CalendarContract.ACTION_EVENT_REMINDER)
            .putExtra(CalendarAlerts.ALARM_TIME, Unreadable())
            .delivered()
        try {
            DeviceSettings(app).save(on)
            ReminderReceiver().onReceive(app, unreadable)
            awaitUntil { alert[CalendarAlerts.STATE] == CalendarAlerts.STATE_FIRED }
            assertEquals(listOf("Standup"), posted().map { it.title() })
        } finally {
            DeviceSettings(app).save(Settings())
        }
    }
}
