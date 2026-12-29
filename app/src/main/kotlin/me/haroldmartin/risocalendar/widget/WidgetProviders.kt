package me.haroldmartin.risocalendar.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle
import android.widget.RemoteViews

/** The widgets the app offers, each with the receiver the launcher talks to. */
internal enum class WidgetKind(val provider: Class<out AppWidgetProvider>) {
    Agenda(AgendaWidgetProvider::class.java),
    Month(MonthWidgetProvider::class.java),
    Today(TodayWidgetProvider::class.java),
}

/** Draws one widget of this kind. The [options] are the sizes the launcher reports for it. */
internal fun WidgetKind.views(context: Context, data: WidgetData, options: Bundle?): RemoteViews =
    if (data.isReadable) {
        when (this) {
            WidgetKind.Agenda -> agendaViews(context, data, agendaHeight(context, options))
            WidgetKind.Month -> monthViews(context, data)
            WidgetKind.Today -> todayViews(context, data)
        }
    } else {
        noticeViews(context, data.today())
    }

/**
 * Redraws the widgets when the launcher asks: when one is added, resized or removed, and after a restart. Nothing
 * here runs on a timer.
 */
internal open class WidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        finishAfter(refreshWidgets(context))
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        finishAfter(refreshWidgets(context))
    }

    // Removing the last widget leaves nothing to draw, which is when the refresh alarm is cancelled.
    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        finishAfter(refreshWidgets(context))
    }
}

internal class AgendaWidgetProvider : WidgetProvider()

internal class MonthWidgetProvider : WidgetProvider()

internal class TodayWidgetProvider : WidgetProvider()
