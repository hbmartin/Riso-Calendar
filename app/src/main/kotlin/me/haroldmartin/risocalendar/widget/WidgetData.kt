package me.haroldmartin.risocalendar.widget

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.ui.graphics.toArgb
import me.haroldmartin.risocalendar.data.CalendarRepository
import me.haroldmartin.risocalendar.data.DeviceCalendar
import me.haroldmartin.risocalendar.data.EventInstance
import me.haroldmartin.risocalendar.data.dayRange
import me.haroldmartin.risocalendar.data.endAt
import me.haroldmartin.risocalendar.data.firstDay
import me.haroldmartin.risocalendar.data.isOn
import me.haroldmartin.risocalendar.data.monthGrid
import me.haroldmartin.risocalendar.data.startAt
import me.haroldmartin.risocalendar.settings.DeviceSettings
import me.haroldmartin.risocalendar.settings.Settings
import me.haroldmartin.risocalendar.settings.SettingsStore
import me.haroldmartin.risocalendar.settings.colorOf
import me.haroldmartin.risocalendar.settings.toDay
import me.haroldmartin.risocalendar.settings.visible
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** How many days after today the agenda looks ahead. */
internal const val AGENDA_DAYS = 14L

/** The most events the agenda lists, however tall it is. */
internal const val MOST_AGENDA_ROWS = 12

/**
 * What the widgets draw: the events the user wants to see around today, each calendar's color as ARGB, and the
 * moment and time zone they are drawn for. Only the moment and zone are filled in when the calendar can't be read.
 */
internal data class WidgetData(
    val now: Instant,
    val zone: ZoneId,
    val settings: Settings = Settings(),
    val events: List<EventInstance> = emptyList(),
    val tints: Map<Long, Int> = emptyMap(),
    val isReadable: Boolean = true,
)

internal fun WidgetData.today(): LocalDate = now.atZone(zone).toLocalDate()

/** When the event starts for someone in [zone]. All-day events are stored as UTC days and start at local midnight. */
internal fun EventInstance.beginIn(zone: ZoneId): Long =
    if (isAllDay) startAt(zone).atZone(zone).toInstant().toEpochMilli() else begin

/** When the event is over for someone in [zone]. All-day events end at the local midnight after their last day. */
internal fun EventInstance.endIn(zone: ZoneId): Long =
    if (isAllDay) endAt(zone).atZone(zone).toInstant().toEpochMilli() else end

/** The day an event is listed under: the day it starts, or [today] when it began earlier. */
internal fun EventInstance.dayFrom(today: LocalDate, zone: ZoneId): LocalDate = maxOf(firstDay(zone), today)

/**
 * The events that haven't ended, from today through the following [AGENDA_DAYS] days, in the order the agenda
 * lists them: by day, all-day events first, then by start.
 */
internal fun WidgetData.upcoming(): List<EventInstance> {
    val today = today()
    val lastDay = today.plusDays(AGENDA_DAYS)
    val moment = now.toEpochMilli()
    return events
        .asSequence()
        .filter { it.endIn(zone) > moment && !it.firstDay(zone).isAfter(lastDay) }
        .sortedWith(compareBy({ it.dayFrom(today, zone) }, { !it.isAllDay }, { it.beginIn(zone) }, { it.title }))
        .toList()
}

/** The timed event today that is under way or starts next, or failing that an all-day event. */
internal fun WidgetData.nextToday(): EventInstance? {
    val today = today()
    val remaining = upcoming().filter { it.isOn(today, zone) }
    return remaining.firstOrNull { !it.isAllDay } ?: remaining.firstOrNull()
}

/** The next moment a widget would show something else: when a listed event ends, or at midnight. */
internal fun WidgetData.nextChange(): Long {
    val midnight = today().plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    val listed = upcoming().take(MOST_AGENDA_ROWS) + listOfNotNull(nextToday())
    return minOf(midnight, listed.minOfOrNull { it.endIn(zone) } ?: midnight)
}

/** Reads what the widgets show from the device's calendars and the saved settings. */
internal class WidgetSource(
    private val context: Context,
    private val calendar: CalendarRepository = DeviceCalendar(context),
    private val store: SettingsStore = DeviceSettings(context),
) {
    suspend fun load(clock: Clock): WidgetData {
        val permission = context.checkSelfPermission(Manifest.permission.READ_CALENDAR)
        val blank = WidgetData(now = clock.instant(), zone = clock.zone, isReadable = false)
        return if (permission == PackageManager.PERMISSION_GRANTED) read(blank.copy(isReadable = true)) else blank
    }

    // Without the settings nobody knows which calendars are hidden, so no event is shown rather than a hidden one.
    private suspend fun read(blank: WidgetData): WidgetData = try {
        filled(blank, store.read())
    } catch (_: IOException) {
        blank
    }

    private suspend fun filled(blank: WidgetData, settings: Settings): WidgetData {
        val today = blank.today()
        // One read covers the agenda's days and every day the month grid shows.
        val grid = monthGrid(YearMonth.from(today), settings.view.weekStart.toDay()).flatten()
        val first = minOf(today, grid.firstOrNull() ?: today)
        val last = maxOf(today.plusDays(AGENDA_DAYS), grid.lastOrNull() ?: today)
        val events = calendar.instances(dayRange(first, last, blank.zone))
        val tints = calendar.calendars().associate { it.id to settings.colorOf(it).color.toArgb() }
        return blank.copy(settings = settings, events = settings.visible(events), tints = tints)
    }
}
