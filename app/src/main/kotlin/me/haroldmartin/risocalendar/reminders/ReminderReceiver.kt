package me.haroldmartin.risocalendar.reminders

import android.content.BroadcastReceiver
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import me.haroldmartin.risocalendar.widget.finishAfter

private const val MISSING = -1L

/**
 * Hears the calendar storage announce that event reminders are due. Any app can send the same broadcast, so its
 * time is only used to look the reminders up in the calendar, and only when it is plausible.
 */
internal class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == CalendarContract.ACTION_EVENT_REMINDER) {
            finishAfter(postReminders(context, intent.alarmTime()))
        }
    }
}

// The calendar storage puts the alarm time in the data URI as well as in the extras. Reading the URI first avoids
// unpacking untrusted extras on real broadcasts.
private fun Intent.alarmTimeFromData(): Long? = data?.run {
    val isCalendar = scheme == ContentResolver.SCHEME_CONTENT && authority == CalendarContract.AUTHORITY
    if (isCalendar) pathSegments.singleOrNull()?.toLongOrNull() else null
}

// Extras another app packed can fail to unpack, and before Android 13 not every such failure has a type of its own.
// Such a broadcast is treated as one without a time.
private fun Intent.alarmTime(): Long? = alarmTimeFromData() ?: try {
    getLongExtra(CalendarContract.CalendarAlerts.ALARM_TIME, MISSING).takeIf { it != MISSING }
} catch (_: RuntimeException) {
    null
}
