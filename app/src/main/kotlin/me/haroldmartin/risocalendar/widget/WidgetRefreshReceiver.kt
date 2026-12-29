package me.haroldmartin.risocalendar.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.Job

// What the manifest asks for, and the app's own refresh alarm.
private val REFRESH_ACTIONS = setOf(
    Intent.ACTION_PROVIDER_CHANGED,
    Intent.ACTION_TIME_CHANGED,
    Intent.ACTION_TIMEZONE_CHANGED,
    Intent.ACTION_LOCALE_CHANGED,
    Intent.ACTION_DATE_CHANGED,
    ACTION_REFRESH,
)

/**
 * Starts the redraw [intent] asks for and returns it, or returns `null` without starting anything. Any app can
 * send a broadcast to the receiver, so only the listed actions are answered and nothing else in the intent is
 * read. Each one only redraws from storage.
 */
internal fun redrawFor(context: Context, intent: Intent?): Job? =
    if (intent?.action in REFRESH_ACTIONS) refreshWidgets(context) else null

/**
 * Redraws the widgets when the calendar storage reports a change, when the date, clock, time zone or language
 * changes, and when the refresh alarm goes off.
 */
internal class WidgetRefreshReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        redrawFor(context, intent)?.let { finishAfter(it) }
    }
}
