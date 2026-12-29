package me.haroldmartin.risocalendar.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import me.haroldmartin.risocalendar.LaunchRequest
import me.haroldmartin.risocalendar.R
import me.haroldmartin.risocalendar.data.EventInstance
import java.time.LocalDate

// Heights in dp, matching the agenda layouts: the frame's padding, header and rule, then the padding and text of
// a heading, and the text and least height of an event.
private const val CHROME_HEIGHT = 62
private const val HEADING_PADDING = 4f
private const val HEADING_TEXT = 16f
private const val EVENT_TEXT = 20f
private const val EVENT_HEIGHT = 28f
private const val DEFAULT_HEIGHT = 180

// One heading and one event are listed even when the launcher reports less room than they need.
private const val FEWEST_LINES = 2

private sealed interface AgendaLine {
    data class Day(val date: LocalDate) : AgendaLine

    data class Event(val event: EventInstance) : AgendaLine
}

/** The height in dp the launcher gives the widget with these [options], which differs by orientation. */
internal fun agendaHeight(context: Context, options: Bundle?): Int {
    val isLandscape = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val key = if (isLandscape) {
        AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT
    } else {
        AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT
    }
    val reported = options?.getInt(key) ?: 0
    return if (reported > 0) reported else DEFAULT_HEIGHT
}

/**
 * The agenda widget drawn [height] dp tall: today's date, a button for a new event, and as many of the next
 * events as fit, each under a heading for its day.
 */
internal fun agendaViews(context: Context, data: WidgetData, height: Int): RemoteViews {
    val today = data.today()
    val lines = agendaLines(data).fitting(height, context.resources.configuration.fontScale)
    val views = RemoteViews(context.packageName, R.layout.widget_agenda)
    views.setTextViewText(R.id.widget_date, context.dateLabel(today, SHORT_DATE))
    views.setOnClickPendingIntent(R.id.widget_date, context.pendingLaunch(LaunchRequest.Day(today)))
    views.setOnClickPendingIntent(R.id.widget_add, context.pendingLaunch(LaunchRequest.NewEvent))
    views.setViewVisibility(R.id.widget_empty, if (lines.isEmpty()) View.VISIBLE else View.GONE)
    views.removeAllViews(R.id.widget_rows)
    lines.forEach { line -> views.addView(R.id.widget_rows, line.toViews(context, data)) }
    return views
}

private fun agendaLines(data: WidgetData): List<AgendaLine> {
    val today = data.today()
    val events = data.upcoming().take(MOST_AGENDA_ROWS)
    return events.flatMapIndexed { index, event ->
        val day = event.dayFrom(today, data.zone)
        val previous = events.getOrNull(index - 1)?.dayFrom(today, data.zone)
        if (day == previous) listOf(AgendaLine.Event(event)) else listOf(AgendaLine.Day(day), AgendaLine.Event(event))
    }
}

// Text grows with the device's font size, so fewer lines fit when it is enlarged.
private fun List<AgendaLine>.fitting(height: Int, fontScale: Float): List<AgendaLine> {
    val scale = maxOf(fontScale, 1f)
    val heading = HEADING_PADDING + HEADING_TEXT * scale
    val event = maxOf(EVENT_HEIGHT, EVENT_TEXT * scale)
    val used = runningFold(0f) { sum, line -> sum + if (line is AgendaLine.Day) heading else event }
    val fitting = used.drop(1).count { it <= height - CHROME_HEIGHT }
    return take(maxOf(fitting, FEWEST_LINES)).dropLastWhile { it is AgendaLine.Day }
}

private fun AgendaLine.toViews(context: Context, data: WidgetData): RemoteViews = when (this) {
    is AgendaLine.Day -> dayHeading(context, date, data.today())
    is AgendaLine.Event -> eventRow(context, event, data)
}

private fun dayHeading(context: Context, date: LocalDate, today: LocalDate): RemoteViews {
    val label = when (date) {
        today -> context.getString(R.string.widget_today)
        today.plusDays(1) -> context.getString(R.string.widget_tomorrow)
        else -> context.dateLabel(date, SHORT_DATE)
    }
    val views = RemoteViews(context.packageName, R.layout.widget_agenda_day)
    views.setTextViewText(R.id.widget_heading, label)
    return views
}

private fun eventRow(context: Context, event: EventInstance, data: WidgetData): RemoteViews {
    val views = RemoteViews(context.packageName, R.layout.widget_agenda_event)
    views.setTextViewText(R.id.widget_time, context.timeLabel(event, data))
    views.setTextViewText(R.id.widget_title, context.titleOf(event))
    // The square keeps its ink outline, so it is visible whatever the calendar's color.
    data.tints[event.calendarId]?.let { tint -> views.setInt(R.id.widget_swatch, "setColorFilter", tint) }
    val request = LaunchRequest.Event(eventId = event.eventId, begin = event.begin, end = event.end)
    views.setOnClickPendingIntent(R.id.widget_event, context.pendingLaunch(request))
    return views
}
