package me.haroldmartin.risocalendar.reminders

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import me.haroldmartin.risocalendar.widget.finishAfter

private const val ACTION_DISMISS = "me.haroldmartin.risocalendar.reminders.DISMISS"
private const val EXTRA_EVENT = "event"
private const val EXTRA_BEGIN = "begin"

/** Handles the Dismiss button of a reminder. Only this app can reach it. */
internal class DismissReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.hasExtra(EXTRA_EVENT) && intent.hasExtra(EXTRA_BEGIN)) {
            val eventId = intent.getLongExtra(EXTRA_EVENT, 0)
            finishAfter(dismissReminder(context, eventId, intent.getLongExtra(EXTRA_BEGIN, 0)))
        }
    }
}

/** What the Dismiss button of the reminder for the occurrence of [eventId] at [begin] sends. */
internal fun Context.dismissIntent(eventId: Long, begin: Long): PendingIntent {
    // PendingIntent ignores extras when it compares intents, so the identifier tells two reminders apart.
    val intent = Intent(this, DismissReceiver::class.java)
        .setAction(ACTION_DISMISS)
        .setIdentifier("$eventId/$begin")
        .putExtra(EXTRA_EVENT, eventId)
        .putExtra(EXTRA_BEGIN, begin)
    val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    return PendingIntent.getBroadcast(this, 0, intent, flags)
}
