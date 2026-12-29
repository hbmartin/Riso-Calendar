package me.haroldmartin.risocalendar.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Redraws the widgets when the calendar storage reports a change, when the date, clock, time zone or language
 * changes, and when the refresh alarm goes off.
 */
internal class WidgetRefreshReceiver : BroadcastReceiver() {
    // Any app can send these broadcasts, so nothing in the intent is read. Each one only redraws from storage.
    override fun onReceive(context: Context, intent: Intent?) {
        finishAfter(refreshWidgets(context))
    }
}
