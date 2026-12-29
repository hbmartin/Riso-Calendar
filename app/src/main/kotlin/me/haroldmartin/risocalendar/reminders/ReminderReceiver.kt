package me.haroldmartin.risocalendar.reminders

import android.content.BroadcastReceiver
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
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == CalendarContract.ACTION_EVENT_REMINDER) {
            finishAfter(postReminders(context, intent.alarmTime()))
        }
    }
}

// Extras another app packed can fail to unpack, and before Android 13 not every such failure has a type of its own.
// Such a broadcast is treated as one without a time.
private fun Intent.alarmTime(): Long? = try {
    getLongExtra(CalendarContract.CalendarAlerts.ALARM_TIME, MISSING).takeIf { it != MISSING }
} catch (_: RuntimeException) {
    null
}
