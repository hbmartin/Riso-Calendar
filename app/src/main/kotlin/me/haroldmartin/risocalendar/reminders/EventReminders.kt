package me.haroldmartin.risocalendar.reminders

import android.Manifest
import android.app.Notification
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.app.NotificationManagerCompat
import me.haroldmartin.risocalendar.data.EventInstance
import me.haroldmartin.risocalendar.data.guarded
import me.haroldmartin.risocalendar.settings.DeviceSettings
import me.haroldmartin.risocalendar.settings.Settings
import me.haroldmartin.risocalendar.settings.SettingsStore
import me.haroldmartin.risocalendar.settings.visible
import me.haroldmartin.risocalendar.widget.endIn
import me.haroldmartin.risocalendar.widget.processScope
import java.io.IOException
import java.time.Clock
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// A reminder is trusted only when it was due recently: no more than a day ago and not in the future.
private const val OLDEST_ALARM = 24 * 60 * 60 * 1000L
private const val CLOCK_SLACK = 60 * 1000L

// Without a time in the broadcast, whatever became due in the last few minutes is shown.
private const val RECENT = 5 * 60 * 1000L

// Reminders arrive while no screen is open, so their work belongs to the process.
private val work = processScope()

/**
 * Posts the reminders the calendar announced for [alarmTime], off the main thread. A missing time means the
 * broadcast didn't carry one. The returned job ends when the notifications are posted.
 */
internal fun postReminders(context: Context, alarmTime: Long?): Job {
    val app = context.applicationContext
    return work.launch { EventReminders(app).post(alarmTime, Clock.systemDefaultZone()) }
}

/** Removes the reminder for the occurrence of [eventId] at [begin] and dismisses it in the calendar. */
internal fun dismissReminder(context: Context, eventId: Long, begin: Long): Job {
    val app = context.applicationContext
    NotificationManagerCompat.from(app).cancel(reminderId(eventId, begin))
    return work.launch { EventReminders(app).dismiss(eventId, begin) }
}

/** Turns the reminders the calendar keeps for events into notifications. */
internal class EventReminders(
    private val context: Context,
    private val store: SettingsStore = DeviceSettings(context),
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    /**
     * Posts one notification for each occurrence with a reminder due at [alarmTime], and returns how many. Nothing
     * is posted unless reminder pop-ups are switched on, the calendar can be read, notifications are allowed and
     * the time is plausible.
     */
    suspend fun post(alarmTime: Long?, clock: Clock): Int {
        val now = clock.millis()
        val due = when {
            alarmTime == null -> now - RECENT..now
            alarmTime in now - OLDEST_ALARM..now + CLOCK_SLACK -> alarmTime..alarmTime
            else -> null
        }
        val settings = if (due != null && isAllowed()) readSettings() else null
        return if (due == null || settings == null || !settings.events.isNotifying) {
            0
        } else {
            withContext(io) { show(dueAlerts(due, settings, clock), settings, clock) }
        }
    }

    suspend fun dismiss(eventId: Long, begin: Long): Int = withContext(io) {
        context.contentResolver.guarded(0) { dismissAlerts(eventId, begin) }
    }

    private fun isAllowed(): Boolean {
        val permission = context.checkSelfPermission(Manifest.permission.READ_CALENDAR)
        val isReadable = permission == PackageManager.PERMISSION_GRANTED
        return isReadable && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    private suspend fun readSettings(): Settings? = try {
        store.read()
    } catch (_: IOException) {
        null
    }

    // Leaves out events that are over and those the user hides in the app, by the same rule as the calendar view.
    private fun dueAlerts(due: LongRange, settings: Settings, clock: Clock): List<Alert> {
        val alerts = context.contentResolver.guarded(emptyList()) { queryAlerts(due.start, due.endInclusive) }
        val shown = settings.visible(alerts.map { it.event }).toSet()
        return alerts.filter { it.event in shown && it.event.endIn(clock.zone) > clock.millis() }
    }

    private fun show(alerts: List<Alert>, settings: Settings, clock: Clock): Int {
        val notifications = NotificationManagerCompat.from(context)
        if (alerts.isNotEmpty()) context.createReminderChannel()
        val posted = alerts.distinctBy { it.event.eventId to it.event.begin }.filter { alert ->
            notifications.post(alert.event, context.reminderNotification(alert.event, settings, clock))
        }
        val shown = posted.map { it.event.eventId to it.event.begin }.toSet()
        val fired = alerts.filter { (it.event.eventId to it.event.begin) in shown }
        context.contentResolver.guarded(0) { markFired(fired, clock.millis()) }
        return posted.size
    }
}

// The user can withdraw the permission between the check and the call.
private fun NotificationManagerCompat.post(event: EventInstance, notification: Notification): Boolean = try {
    notify(reminderId(event.eventId, event.begin), notification)
    true
} catch (_: SecurityException) {
    false
}
