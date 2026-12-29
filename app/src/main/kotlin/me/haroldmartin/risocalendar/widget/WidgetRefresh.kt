package me.haroldmartin.risocalendar.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import java.time.Clock
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal const val ACTION_REFRESH = "me.haroldmartin.risocalendar.widget.REFRESH"

// Widgets outlive every screen, so their work belongs to the process rather than to an activity.
private val work = processScope()

// One refresh draws at a time. A request made before a refresh started reading is covered by that refresh.
private val gate = Mutex()
private val requested = AtomicLong()
private val drawn = AtomicLong()

/**
 * Redraws every placed widget from the calendar and the settings, off the main thread. Call it whenever what they
 * show may have changed. It does nothing but cancel the refresh alarm when no widget is placed. The returned job
 * ends when the widgets are up to date.
 */
internal fun refreshWidgets(context: Context): Job {
    val app = context.applicationContext
    val request = requested.incrementAndGet()
    return work.launch {
        gate.withLock {
            if (drawn.get() < request) {
                val covered = requested.get()
                draw(app, Clock.systemDefaultZone())
                drawn.set(covered)
            }
        }
    }
}

/** A scope for work that broadcasts start. It lasts as long as the process and keeps going when one job fails. */
internal fun processScope(dispatcher: CoroutineDispatcher = Dispatchers.Default): CoroutineScope =
    CoroutineScope(SupervisorJob() + dispatcher)

/** Keeps the receiver's process alive until [job] ends, which may be after the receiver has returned. */
internal fun BroadcastReceiver.finishAfter(job: Job) {
    val pending: BroadcastReceiver.PendingResult? = goAsync()
    job.invokeOnCompletion { pending?.finish() }
}

private suspend fun draw(context: Context, clock: Clock) {
    val manager = context.getSystemService(AppWidgetManager::class.java)
    val placed = WidgetKind.entries.flatMap { kind ->
        manager?.getAppWidgetIds(ComponentName(context, kind.provider))?.map { id -> kind to id }.orEmpty()
    }
    if (manager == null || placed.isEmpty()) {
        context.setRefreshAlarm(null)
    } else {
        val data = WidgetSource(context).load(clock)
        placed.forEach { (kind, id) ->
            manager.updateAppWidget(id, kind.views(context, data, manager.getAppWidgetOptions(id)))
        }
        context.setRefreshAlarm(data.nextChange())
    }
}

// The one alarm is inexact and doesn't wake the device: a sleeping screen is redrawn when it next wakes.
private fun Context.setRefreshAlarm(time: Long?) {
    val alarms = getSystemService(AlarmManager::class.java)
    val intent = Intent(this, WidgetRefreshReceiver::class.java).setAction(ACTION_REFRESH)
    val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    val alarm = PendingIntent.getBroadcast(this, 0, intent, flags)
    if (time == null) alarms?.cancel(alarm) else alarms?.set(AlarmManager.RTC, time, alarm)
}
