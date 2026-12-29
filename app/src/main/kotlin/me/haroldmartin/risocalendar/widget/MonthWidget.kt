package me.haroldmartin.risocalendar.widget

import android.content.Context
import android.text.format.DateUtils
import android.widget.RemoteViews
import me.haroldmartin.risocalendar.LaunchRequest
import me.haroldmartin.risocalendar.R
import me.haroldmartin.risocalendar.data.firstDay
import me.haroldmartin.risocalendar.data.lastDay
import me.haroldmartin.risocalendar.data.monthGrid
import me.haroldmartin.risocalendar.settings.toDay
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

// A month and year such as "December 2026".
private const val MONTH_YEAR = DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_NO_MONTH_DAY or DateUtils.FORMAT_SHOW_YEAR

private data class DayCell(val date: LocalDate, val events: Int, val isToday: Boolean, val isInMonth: Boolean)

/**
 * The month widget: this month's weeks starting on the chosen weekday, with today inverted, the days of other
 * months smaller and lighter, and a bar under each day that has events.
 */
internal fun monthViews(context: Context, data: WidgetData): RemoteViews {
    val today = data.today()
    val locale = Locale.getDefault()
    val weeks = monthGrid(YearMonth.from(today), data.settings.view.weekStart.toDay(locale))
    val spans = data.events.map { it.firstDay(data.zone) to it.lastDay(data.zone) }
    val views = RemoteViews(context.packageName, R.layout.widget_month)
    views.setTextViewText(R.id.widget_month_title, context.dateLabel(today, MONTH_YEAR))
    views.setOnClickPendingIntent(R.id.widget_month_title, context.pendingLaunch(LaunchRequest.Day(today)))
    views.removeAllViews(R.id.widget_weekdays)
    weeks.firstOrNull().orEmpty().forEach { day ->
        views.addView(R.id.widget_weekdays, weekdayCell(context, day.dayOfWeek, locale))
    }
    views.removeAllViews(R.id.widget_weeks)
    weeks.forEach { week ->
        val row = RemoteViews(context.packageName, R.layout.widget_month_week)
        week.forEach { date ->
            val cell = DayCell(
                date = date,
                events = spans.count { (first, last) -> !date.isBefore(first) && !date.isAfter(last) },
                isToday = date == today,
                isInMonth = date.month == today.month,
            )
            row.addView(R.id.widget_week, dayCell(context, cell, locale))
        }
        views.addView(R.id.widget_weeks, row)
    }
    return views
}

private fun weekdayCell(context: Context, day: DayOfWeek, locale: Locale): RemoteViews {
    val views = RemoteViews(context.packageName, R.layout.widget_month_weekday)
    views.setTextViewText(R.id.widget_weekday, day.getDisplayName(TextStyle.NARROW_STANDALONE, locale))
    views.setContentDescription(R.id.widget_weekday, day.getDisplayName(TextStyle.FULL_STANDALONE, locale))
    return views
}

private fun dayCell(context: Context, cell: DayCell, locale: Locale): RemoteViews {
    val layout = when {
        cell.isToday -> R.layout.widget_month_today
        cell.isInMonth -> R.layout.widget_month_day
        else -> R.layout.widget_month_outside
    }
    val views = RemoteViews(context.packageName, layout)
    views.setTextViewText(R.id.widget_day, String.format(locale, "%d", cell.date.dayOfMonth))
    views.setContentDescription(R.id.widget_day, context.describe(cell))
    if (cell.events > 0) {
        // The launcher loads the drawable, so the bar follows its light or dark theme.
        val mark = if (cell.isToday) R.drawable.widget_today_marked else R.drawable.widget_mark
        views.setInt(R.id.widget_day, "setBackgroundResource", mark)
    }
    views.setOnClickPendingIntent(R.id.widget_day, context.pendingLaunch(LaunchRequest.Day(cell.date)))
    return views
}

// Screen readers hear the whole date, that it is today, and how many events it has.
private fun Context.describe(cell: DayCell): String {
    val date = dateLabel(cell.date, FULL_DATE)
    val day = if (cell.isToday) getString(R.string.widget_today_date, date) else date
    return if (cell.events > 0) {
        resources.getQuantityString(R.plurals.widget_day_events, cell.events, day, cell.events)
    } else {
        day
    }
}
