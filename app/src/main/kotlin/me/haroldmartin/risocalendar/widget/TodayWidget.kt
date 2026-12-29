package me.haroldmartin.risocalendar.widget

import android.content.Context
import android.text.format.DateUtils
import android.widget.RemoteViews
import me.haroldmartin.risocalendar.LaunchRequest
import me.haroldmartin.risocalendar.R
import java.util.Locale

// A weekday such as "Tue", and a month such as "Dec".
private const val WEEKDAY = DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_WEEKDAY
private const val MONTH =
    DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_NO_MONTH_DAY or DateUtils.FORMAT_NO_YEAR or
        DateUtils.FORMAT_ABBREV_MONTH

/** The today widget: the weekday, a large day of the month, the month, and the next event today. */
internal fun todayViews(context: Context, data: WidgetData): RemoteViews {
    val today = data.today()
    val weekday = context.dateLabel(today, WEEKDAY)
    val month = context.dateLabel(today, MONTH)
    val next = data.nextToday()?.let { event ->
        context.getString(R.string.widget_next_event, context.timeLabel(event, data), context.titleOf(event))
    }
    val views = RemoteViews(context.packageName, R.layout.widget_today)
    views.setTextViewText(R.id.widget_day_number, String.format(Locale.getDefault(), "%d", today.dayOfMonth))
    views.setTextViewText(R.id.widget_weekday_month, context.getString(R.string.widget_weekday_month, weekday, month))
    views.setTextViewText(R.id.widget_next, next ?: context.getString(R.string.widget_nothing_else))
    views.setOnClickPendingIntent(android.R.id.background, context.pendingLaunch(LaunchRequest.Day(today)))
    return views
}
