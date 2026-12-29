package me.haroldmartin.risocalendar.diagnostics

import android.content.Context
import me.haroldmartin.risocalendar.data.CalendarRepository
import me.haroldmartin.risocalendar.data.DeviceCalendar
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** The calendars the app works with. A release build only ever uses the device's own. */
internal fun calendarRepository(context: Context): CalendarRepository = DeviceCalendar(context)

/** Whether a built-in sample stands in for the device's calendars. Never, in a release build. */
internal val sampleMode: StateFlow<Boolean> = MutableStateFlow(false)
