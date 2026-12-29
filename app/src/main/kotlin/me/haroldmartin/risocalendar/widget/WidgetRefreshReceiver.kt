package me.haroldmartin.risocalendar.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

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
 * Redraws the widgets when the calendar storage reports a change, when the date, clock, time zone or language
 * changes, and when the refresh alarm goes off.
 */
internal class WidgetRefreshReceiver : BroadcastReceiver() {
    // Any app can send a broadcast here, so only these actions are answered and nothing else in the intent is
    // read. Each one only redraws from storage.
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action in REFRESH_ACTIONS) finishAfter(refreshWidgets(context))
    }
}
