package me.haroldmartin.risocalendar.data

import android.app.Application
import android.provider.CalendarContract.Events
import androidx.test.ext.junit.runners.AndroidJUnit4
import me.haroldmartin.risocalendar.testing.FakeCalendar
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import java.time.ZoneOffset

private const val HOUR = 3_600_000L

@RunWith(AndroidJUnit4::class)
class InstanceQueryTest {
    private val app: Application = RuntimeEnvironment.getApplication()

    @Test
    fun eventsThatOnlyBorderTheRangeAreLeftOut() {
        val calendar = FakeCalendar.install()
        val range = TimeRange(begin = 100 * HOUR, end = 124 * HOUR)
        calendar.event(id = 1, title = "Ends as the range begins", begin = range.begin - HOUR, end = range.begin)
        calendar.event(id = 2, title = "A moment at the start", begin = range.begin, end = range.begin)
        calendar.event(id = 3, title = "Across the start", begin = range.begin - HOUR, end = range.begin + HOUR)
        calendar.event(id = 4, title = "Inside", begin = range.begin + HOUR, end = range.begin + 2 * HOUR)
        calendar.event(id = 5, title = "Across the end", begin = range.end - HOUR, end = range.end + HOUR)
        calendar.event(id = 6, title = "Begins as the range ends", begin = range.end, end = range.end + HOUR)
        val found = app.contentResolver.queryInstances(range, "")
        assertEquals(listOf(3L, 2L, 4L, 5L), found.map { it.eventId })
    }

    @Test
    fun queryDetailReadsExplicitDatesAlongsideARule() {
        val calendar = FakeCalendar.install()
        val range = TimeRange(begin = 100 * HOUR, end = 124 * HOUR)
        val dates = "20261101T093000Z,20261108T093000Z"
        calendar.datedEvent(id = 7, title = "Mixed", begin = range.begin + HOUR, end = range.begin + 2 * HOUR, dates = dates)
        calendar.events += mapOf(
            Events._ID to 7L,
            Events.RRULE to "FREQ=WEEKLY",
            Events.RDATE to dates,
            Events.DTSTART to range.begin + HOUR,
            Events.EVENT_TIMEZONE to "UTC",
        )
        val instance = app.contentResolver.queryInstances(range, "").single()
        val detail = requireNotNull(app.contentResolver.queryDetail(instance))
        assertEquals(dates, detail.dates)
        assertEquals(Repeat.Raw("FREQ=WEEKLY"), detail.repeat(ZoneOffset.UTC))
    }
}
