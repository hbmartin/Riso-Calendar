package me.haroldmartin.risocalendar.testing

import android.content.ContentProvider
import android.content.ContentUris
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Looper
import android.provider.CalendarContract
import android.provider.CalendarContract.Attendees
import android.provider.CalendarContract.CalendarAlerts
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Instances
import me.haroldmartin.risocalendar.settings.Settings
import me.haroldmartin.risocalendar.settings.SettingsStore
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf

/** Calendar storage held in memory. It answers the reads and writes the widgets and reminders make. */
class FakeCalendar : ContentProvider() {
    val calendars = mutableListOf<Map<String, Any?>>()
    val events = mutableListOf<Map<String, Any?>>()
    val instances = mutableListOf<Map<String, Any?>>()
    val alerts = mutableListOf<MutableMap<String, Any?>>()

    /** The ids of the events an update may change. An update of any other event changes nothing. */
    val stored = mutableSetOf<Long>()

    /** Every insert, update and delete outside the reminder rows, in the order it arrived. */
    val writes = mutableListOf<Write>()

    fun calendar(id: Long, name: String, color: Int = 0xFF4CAF50.toInt()) {
        calendars += mapOf(
            Calendars._ID to id,
            Calendars.CALENDAR_DISPLAY_NAME to name,
            Calendars.ACCOUNT_NAME to "me@example.com",
            Calendars.ACCOUNT_TYPE to "com.example",
            Calendars.OWNER_ACCOUNT to "me@example.com",
            Calendars.CALENDAR_COLOR to color,
            Calendars.CALENDAR_ACCESS_LEVEL to Calendars.CAL_ACCESS_OWNER,
            Calendars.IS_PRIMARY to 1,
        )
    }

    fun event(id: Long, title: String, begin: Long, end: Long, calendar: Long = 1, allDay: Boolean = false) {
        val flag = if (allDay) 1 else 0
        instances += row(id, title, begin, end) + mapOf(Instances.CALENDAR_ID to calendar, Instances.ALL_DAY to flag)
    }

    /** Adds one occurrence of a series that lists its [dates] instead of following a rule. */
    fun datedEvent(id: Long, title: String, begin: Long, end: Long, dates: String) {
        instances += row(id, title, begin, end) + mapOf(Instances.RDATE to dates)
    }

    private fun row(id: Long, title: String, begin: Long, end: Long): Map<String, Any?> =
        mapOf(
            Instances.EVENT_ID to id,
            Instances.CALENDAR_ID to 1L,
            Instances.TITLE to title,
            Instances.EVENT_LOCATION to "",
            Instances.BEGIN to begin,
            Instances.END to end,
            Instances.ALL_DAY to 0,
            Instances.SELF_ATTENDEE_STATUS to Attendees.ATTENDEE_STATUS_NONE,
            Instances.RRULE to null,
            Instances.ORGANIZER to "",
            Instances.STATUS to Instances.STATUS_CONFIRMED,
        )

    /** Adds a reminder row and returns it so a test can change single columns. */
    fun alert(id: Long, title: String, alarmTime: Long, begin: Long, end: Long): MutableMap<String, Any?> {
        val row = mutableMapOf<String, Any?>(
            CalendarAlerts._ID to id,
            CalendarAlerts.STATE to CalendarAlerts.STATE_SCHEDULED,
            CalendarAlerts.ALARM_TIME to alarmTime,
            CalendarAlerts.EVENT_ID to id + 100,
            CalendarAlerts.CALENDAR_ID to 1L,
            CalendarAlerts.TITLE to title,
            CalendarAlerts.EVENT_LOCATION to "",
            CalendarAlerts.BEGIN to begin,
            CalendarAlerts.END to end,
            CalendarAlerts.ALL_DAY to 0,
            CalendarAlerts.SELF_ATTENDEE_STATUS to Attendees.ATTENDEE_STATUS_NONE,
            CalendarAlerts.STATUS to CalendarAlerts.STATUS_CONFIRMED,
        )
        alerts += row
        return row
    }

    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri,
        projection: Array<String>?,
        selection: String?,
        selectionArgs: Array<String>?,
        sortOrder: String?,
    ): Cursor {
        val path = uri.pathSegments
        val rows = when (path.firstOrNull()) {
            "calendars" -> calendars
            "events" -> {
                val id = path.getOrNull(1)?.toLongOrNull()
                if (id == null) events else events.filter { it[Events._ID] == id }
            }
            "instances" -> {
                // The storage returns every occurrence that touches the span in the address.
                val from = path[2].toLong()
                val until = path[3].toLong()
                instances
                    .filter { (it[Instances.BEGIN] as Long) <= until && (it[Instances.END] as Long) >= from }
                    .sortedBy { it[Instances.BEGIN] as Long }
            }
            "calendar_alerts" -> {
                val (from, until, excluded) = requireNotNull(selectionArgs)
                alerts.filter { row ->
                    (row[CalendarAlerts.ALARM_TIME] as Long) in from.toLong()..until.toLong() &&
                        row[CalendarAlerts.STATE] != excluded.toInt()
                }
            }
            else -> emptyList()
        }
        val columns = requireNotNull(projection)
        return MatrixCursor(columns).apply { rows.forEach { row -> addRow(columns.map { row[it] }) } }
    }

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<String>?): Int {
        val path = uri.pathSegments
        val id = path.getOrNull(1)?.toLongOrNull()
        if (path.firstOrNull() == "events") {
            writes += Write("update", uri, values, selectionArgs.orEmpty().toList())
            return if (id in stored) 1 else 0
        }
        val targets = when {
            path.firstOrNull() != "calendar_alerts" -> emptyList()
            id != null -> alerts.filter { it[CalendarAlerts._ID] == id }
            else -> {
                val (event, begin, state) = requireNotNull(selectionArgs)
                alerts.filter { row ->
                    row[CalendarAlerts.EVENT_ID] == event.toLong() &&
                        row[CalendarAlerts.BEGIN] == begin.toLong() &&
                        row[CalendarAlerts.STATE] == state.toInt()
                }
            }
        }
        val changes = requireNotNull(values)
        targets.forEach { row -> changes.keySet().forEach { key -> row[key] = changes.get(key) } }
        return targets.size
    }

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri {
        writes += Write("insert", uri, values, emptyList())
        return ContentUris.withAppendedId(uri, NEW_ID + writes.size)
    }

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?): Int {
        writes += Write("delete", uri, null, selectionArgs.orEmpty().toList())
        return 1
    }

    /** One change the app asked for. */
    data class Write(val kind: String, val uri: Uri, val values: ContentValues?, val args: List<String>)

    companion object {
        /** New rows get ids above this, so a test can tell them from the ones it stored. */
        const val NEW_ID = 1000L

        /** Puts a fresh, empty calendar storage in place of the device's. */
        fun install(): FakeCalendar = Robolectric.setupContentProvider(FakeCalendar::class.java, CalendarContract.AUTHORITY)
    }
}

/** Settings kept in memory, so a test chooses exactly what the code under test reads. */
internal class MemorySettings(private val settings: Settings = Settings()) : SettingsStore {
    override suspend fun read(): Settings = settings

    override suspend fun save(settings: Settings) = Unit
}

/** Waits for work on another thread to make [condition] true, running the main thread's queue meanwhile. */
fun awaitUntil(condition: () -> Boolean) {
    val deadline = System.nanoTime() + 10_000_000_000L
    while (!condition()) {
        check(System.nanoTime() < deadline) { "Timed out waiting for background work" }
        shadowOf(Looper.getMainLooper()).idle()
        Thread.sleep(10)
    }
}
