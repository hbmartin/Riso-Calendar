package me.haroldmartin.risocalendar.widget

import android.app.PendingIntent
import android.content.Context
import android.text.format.DateUtils
import android.widget.RemoteViews
import me.haroldmartin.risocalendar.LaunchRequest
import me.haroldmartin.risocalendar.R
import me.haroldmartin.risocalendar.data.EventInstance
import me.haroldmartin.risocalendar.data.endAt
import me.haroldmartin.risocalendar.data.firstDay
import me.haroldmartin.risocalendar.data.lastDay
import me.haroldmartin.risocalendar.data.startAt
import me.haroldmartin.risocalendar.launchIntent
import me.haroldmartin.risocalendar.ui.is24Hour
import me.haroldmartin.risocalendar.ui.timeFormatter
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.util.Formatter
import java.util.Locale

/** A date such as "Tue, Dec 29". */
internal const val SHORT_DATE =
    DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_ALL or
        DateUtils.FORMAT_NO_YEAR

/** A date such as "Tuesday, December 29, 2026", for screen readers. */
internal const val FULL_DATE = DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_SHOW_YEAR

private const val UTC = "UTC"

/** Opens the app on [request] when a widget or a notification is tapped. */
internal fun Context.pendingLaunch(request: LaunchRequest): PendingIntent {
    val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    return PendingIntent.getActivity(this, 0, launchIntent(request), flags)
}

/** Writes the parts of [date] chosen by the DateUtils [flags] the way the device's language does. */
internal fun Context.dateLabel(date: LocalDate, flags: Int): String {
    val noon = date.atTime(LocalTime.NOON).toInstant(ZoneOffset.UTC).toEpochMilli()
    val target = Formatter(StringBuilder(), Locale.getDefault())
    return DateUtils.formatDateRange(this, target, noon, noon, flags, UTC).toString()
}

internal fun Context.titleOf(event: EventInstance): String = event.title.ifBlank { getString(R.string.widget_no_title) }

/** When [event] starts, or how long it still runs today when it started on an earlier day. */
internal fun Context.timeLabel(event: EventInstance, data: WidgetData): String {
    val today = data.today()
    val clock = timeFormatter(data.settings.view.timeFormat.is24Hour(this))
    val isCarriedOver = event.firstDay(data.zone).isBefore(today)
    return when {
        event.isAllDay -> getString(R.string.widget_all_day)
        isCarriedOver && event.lastDay(data.zone).isAfter(today) -> getString(R.string.widget_all_day)
        isCarriedOver -> getString(R.string.widget_until, clock.format(event.endAt(data.zone).toLocalTime()))
        else -> clock.format(event.startAt(data.zone).toLocalTime())
    }
}

/** What every widget shows while the app may not read the calendar: one line that opens the app. */
internal fun noticeViews(context: Context, today: LocalDate): RemoteViews {
    val views = RemoteViews(context.packageName, R.layout.widget_notice)
    views.setOnClickPendingIntent(android.R.id.background, context.pendingLaunch(LaunchRequest.Day(today)))
    return views
}
