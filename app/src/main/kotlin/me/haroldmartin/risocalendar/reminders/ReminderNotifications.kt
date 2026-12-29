package me.haroldmartin.risocalendar.reminders

import android.app.Notification
import android.content.Context
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import me.haroldmartin.risocalendar.LaunchRequest
import me.haroldmartin.risocalendar.R
import me.haroldmartin.risocalendar.data.EventInstance
import me.haroldmartin.risocalendar.data.endAt
import me.haroldmartin.risocalendar.data.firstDay
import me.haroldmartin.risocalendar.data.startAt
import me.haroldmartin.risocalendar.settings.Settings
import me.haroldmartin.risocalendar.ui.is24Hour
import me.haroldmartin.risocalendar.ui.timeFormatter
import me.haroldmartin.risocalendar.widget.SHORT_DATE
import me.haroldmartin.risocalendar.widget.beginIn
import me.haroldmartin.risocalendar.widget.dateLabel
import me.haroldmartin.risocalendar.widget.pendingLaunch
import me.haroldmartin.risocalendar.widget.titleOf
import java.time.Clock
import java.time.LocalDate
import java.util.Objects

private const val CHANNEL = "event_reminders"

/** The notification id for an occurrence. It stays the same so a repeated reminder replaces the first. */
internal fun reminderId(eventId: Long, begin: Long): Int = Objects.hash(eventId, begin)

/** Creates the channel reminders are posted on. Its high importance lets a reminder pop up over other apps. */
internal fun Context.createReminderChannel() {
    val channel = NotificationChannelCompat.Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_HIGH)
        .setName(getString(R.string.reminder_channel))
        .setDescription(getString(R.string.reminder_channel_description))
        .build()
    NotificationManagerCompat.from(this).createNotificationChannel(channel)
}

/** How a reminder is drawn and whether it makes itself heard. */
internal data class ReminderStyle(val settings: Settings, val clock: Clock, val isAlerting: Boolean = true)

/**
 * The reminder for [event]: its title, when and where it is, and a way to dismiss it. A later reminder for the same
 * occurrence replaces the earlier one and alerts again. Showing the same reminder a second time stays quiet.
 */
internal fun Context.reminderNotification(event: EventInstance, style: ReminderStyle): Notification {
    val settings = style.settings
    val clock = style.clock
    val open = pendingLaunch(LaunchRequest.Event(eventId = event.eventId, begin = event.begin, end = event.end))
    return NotificationCompat.Builder(this, CHANNEL)
        .setSmallIcon(R.drawable.ic_reminder)
        .setContentTitle(titleOf(event))
        .setContentText(detailsOf(event, settings, clock))
        .setWhen(event.beginIn(clock.zone))
        .setCategory(NotificationCompat.CATEGORY_EVENT)
        .setOnlyAlertOnce(!style.isAlerting)
        .setAutoCancel(true)
        .setContentIntent(open)
        // Swiping the reminder away dismisses it in the calendar too, as the Dismiss button does.
        .setDeleteIntent(dismissIntent(event.eventId, event.begin))
        .addAction(0, getString(R.string.reminder_dismiss), dismissIntent(event.eventId, event.begin))
        .build()
}

// "10:00 – 11:00 · Room 4", led by the date when the event isn't today.
private fun Context.detailsOf(event: EventInstance, settings: Settings, clock: Clock): String {
    val day = event.firstDay(clock.zone)
    val time = timeOf(event, settings, clock)
    val dated = if (day == LocalDate.now(clock)) time else joined(dateLabel(day, SHORT_DATE), time)
    return if (event.location.isBlank()) dated else joined(dated, event.location)
}

private fun Context.joined(first: String, second: String): String = getString(R.string.reminder_details, first, second)

private fun Context.timeOf(event: EventInstance, settings: Settings, clock: Clock): String {
    val formatter = timeFormatter(settings.view.timeFormat.is24Hour(this))
    val start = formatter.format(event.startAt(clock.zone).toLocalTime())
    val end = formatter.format(event.endAt(clock.zone).toLocalTime())
    return when {
        event.isAllDay -> getString(R.string.widget_all_day)
        event.begin == event.end -> start
        else -> getString(R.string.reminder_time_range, start, end)
    }
}
