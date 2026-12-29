package me.haroldmartin.risocalendar.reminders

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.provider.CalendarContract.CalendarAlerts
import me.haroldmartin.risocalendar.data.EventInstance
import me.haroldmartin.risocalendar.data.Query
import me.haroldmartin.risocalendar.data.flag
import me.haroldmartin.risocalendar.data.int
import me.haroldmartin.risocalendar.data.long
import me.haroldmartin.risocalendar.data.rows
import me.haroldmartin.risocalendar.data.text
import me.haroldmartin.risocalendar.data.toRsvp

/**
 * A reminder the calendar keeps for one occurrence of an event. The state says whether it is still scheduled, has
 * fired or was dismissed.
 */
internal data class Alert(val id: Long, val state: Int, val event: EventInstance)

private val ALERT_COLUMNS = listOf(
    CalendarAlerts._ID,
    CalendarAlerts.STATE,
    CalendarAlerts.EVENT_ID,
    CalendarAlerts.CALENDAR_ID,
    CalendarAlerts.TITLE,
    CalendarAlerts.EVENT_LOCATION,
    CalendarAlerts.BEGIN,
    CalendarAlerts.END,
    CalendarAlerts.ALL_DAY,
    CalendarAlerts.SELF_ATTENDEE_STATUS,
    CalendarAlerts.STATUS,
)

private const val DUE_AND_KEPT =
    "${CalendarAlerts.ALARM_TIME}>=? AND ${CalendarAlerts.ALARM_TIME}<=? AND ${CalendarAlerts.STATE}!=?"

private const val FIRED_FOR_OCCURRENCE =
    "${CalendarAlerts.EVENT_ID}=? AND ${CalendarAlerts.BEGIN}=? AND ${CalendarAlerts.STATE}=?"

/** The reminders due from [from] through [until] that weren't dismissed, leaving out cancelled events. */
internal fun ContentResolver.queryAlerts(from: Long, until: Long): List<Alert> {
    val query = Query(
        uri = CalendarAlerts.CONTENT_URI,
        columns = ALERT_COLUMNS,
        where = DUE_AND_KEPT,
        args = listOf(from.toString(), until.toString(), CalendarAlerts.STATE_DISMISSED.toString()),
        order = CalendarAlerts.BEGIN,
    )
    return rows(query) { row ->
        val event = EventInstance(
            eventId = row.long(CalendarAlerts.EVENT_ID),
            calendarId = row.long(CalendarAlerts.CALENDAR_ID),
            title = row.text(CalendarAlerts.TITLE),
            location = row.text(CalendarAlerts.EVENT_LOCATION),
            begin = row.long(CalendarAlerts.BEGIN),
            end = row.long(CalendarAlerts.END),
            isAllDay = row.flag(CalendarAlerts.ALL_DAY),
            rsvp = row.int(CalendarAlerts.SELF_ATTENDEE_STATUS).toRsvp(),
            isRecurring = false,
            organizer = "",
        )
        Alert(id = row.long(CalendarAlerts._ID), state = row.int(CalendarAlerts.STATE), event = event)
            .takeIf { row.int(CalendarAlerts.STATUS) != CalendarAlerts.STATUS_CANCELED }
    }
}

/**
 * Records that the scheduled [alerts] were shown at [time], the way the stock calendar does, so the calendar
 * storage stops announcing them.
 */
internal fun ContentResolver.markFired(alerts: List<Alert>, time: Long): Int {
    val values = ContentValues().apply {
        put(CalendarAlerts.STATE, CalendarAlerts.STATE_FIRED)
        put(CalendarAlerts.RECEIVED_TIME, time)
        put(CalendarAlerts.NOTIFY_TIME, time)
    }
    return alerts
        .filter { it.state == CalendarAlerts.STATE_SCHEDULED }
        .sumOf { alert -> update(ContentUris.withAppendedId(CalendarAlerts.CONTENT_URI, alert.id), values, null, null) }
}

/** Dismisses the reminders already shown for the occurrence of [eventId] that begins at [begin]. */
internal fun ContentResolver.dismissAlerts(eventId: Long, begin: Long): Int {
    val values = ContentValues().apply { put(CalendarAlerts.STATE, CalendarAlerts.STATE_DISMISSED) }
    val args = arrayOf(eventId.toString(), begin.toString(), CalendarAlerts.STATE_FIRED.toString())
    return update(CalendarAlerts.CONTENT_URI, values, FIRED_FOR_OCCURRENCE, args)
}
