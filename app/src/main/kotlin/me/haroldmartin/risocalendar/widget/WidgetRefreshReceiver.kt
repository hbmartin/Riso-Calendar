package me.haroldmartin.risocalendar.widget

import android.content.BroadcastReceiver
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import kotlinx.coroutines.Job

// Protected system actions matched by the manifest filter.
private val SYSTEM_ACTIONS = setOf(
    Intent.ACTION_TIME_CHANGED,
    Intent.ACTION_TIMEZONE_CHANGED,
    Intent.ACTION_LOCALE_CHANGED,
    Intent.ACTION_DATE_CHANGED,
)

private fun Intent.isCalendarProviderChange(): Boolean = action == Intent.ACTION_PROVIDER_CHANGED &&
    data?.scheme == ContentResolver.SCHEME_CONTENT &&
    data?.authority == CalendarContract.AUTHORITY

/**
 * Starts the redraw [intent] asks for and returns it, or returns `null` without starting anything. Any app can
 * send a broadcast to the receiver, so only the manifest actions are answered (checking the calendar provider URI
 * on provider changes) and nothing else in the intent is read. Each one only redraws from storage.
 */
internal fun redrawFor(context: Context, intent: Intent?): Job? {
    val isRecognized = intent != null && (intent.action in SYSTEM_ACTIONS || intent.isCalendarProviderChange())
    return if (isRecognized) refreshWidgets(context) else null
}

/**
 * Redraws the widgets when the calendar storage reports a change or when the date, clock, time zone or language
 * changes.
 */
internal class WidgetRefreshReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        redrawFor(context, intent)?.let { finishAfter(it) }
    }
}
