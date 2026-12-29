package me.haroldmartin.risocalendar.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.Job

/** Starts the widget redraw scheduled by the app's own refresh alarm, or returns `null` for any other intent. */
internal fun alarmRedrawFor(context: Context, intent: Intent?): Job? =
    if (intent?.action == ACTION_REFRESH) refreshWidgets(context) else null

/** Redraws the widgets when the app's own refresh alarm fires. */
internal class WidgetAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        alarmRedrawFor(context, intent)?.let { finishAfter(it) }
    }
}
