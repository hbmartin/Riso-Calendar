package me.haroldmartin.risocalendar

import android.app.Application
import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import java.time.LocalDate
import java.time.ZoneOffset

@RunWith(AndroidJUnit4::class)
class LaunchRequestTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val today = LocalDate.of(2026, 12, 29)

    private fun LocalDate.millis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    private fun roundTrip(request: LaunchRequest) = assertEquals(request, app.launchIntent(request).toLaunchRequest())

    @Test
    fun everyRequestSurvivesTheIntent() {
        roundTrip(LaunchRequest.NewEvent)
        roundTrip(LaunchRequest.Day(today))
        roundTrip(LaunchRequest.Event(eventId = 7, begin = today.millis(), end = today.millis() + 1))
        roundTrip(LaunchRequest.Event(eventId = 7, begin = today.millis(), end = today.millis()))
    }

    @Test
    fun datesBeforeNineteenSeventyWork() {
        val longAgo = LocalDate.of(1965, 3, 1)
        roundTrip(LaunchRequest.Day(longAgo))
        roundTrip(LaunchRequest.Event(eventId = 7, begin = longAgo.millis(), end = longAgo.millis() + 1))
    }

    @Test
    fun datesNoCalendarShowsAreIgnored() {
        val day = app.launchIntent(LaunchRequest.Day(today))
        listOf(Long.MAX_VALUE, Long.MIN_VALUE, LocalDate.of(9000, 1, 1).toEpochDay(), LocalDate.of(1700, 1, 1).toEpochDay())
            .forEach { assertNull("$it", Intent(day).putExtra("day", it).toLaunchRequest()) }
        val event = app.launchIntent(LaunchRequest.Event(eventId = 7, begin = today.millis(), end = today.millis() + 1))
        assertNull(Intent(event).putExtra("end", Long.MAX_VALUE).toLaunchRequest())
        assertNull(Intent(event).putExtra("begin", Long.MIN_VALUE).toLaunchRequest())
        assertNull(Intent(event).putExtra("end", today.millis() - 1).toLaunchRequest())
        assertNull(Intent(event).putExtra("event", -5L).toLaunchRequest())
    }

    @Test
    fun anEventBeginsBeforeTheLastYearIsOver() {
        val after = LocalDate.of(2201, 1, 1).millis()
        val last = LaunchRequest.Event(eventId = 7, begin = after - 1, end = after)
        roundTrip(last)
        assertNull(Intent(app.launchIntent(last)).putExtra("begin", after).toLaunchRequest())
        assertNull(Intent(app.launchIntent(last)).putExtra("end", after + 1).toLaunchRequest())
        val first = LocalDate.of(1900, 1, 1).millis()
        roundTrip(LaunchRequest.Event(eventId = 7, begin = first, end = first))
        assertNull(Intent(app.launchIntent(last)).putExtra("begin", first - 1).toLaunchRequest())
    }

    @Test
    fun aRequestWithPartsMissingIsIgnored() {
        val day = app.launchIntent(LaunchRequest.Day(today)).apply { removeExtra("day") }
        assertNull(day.toLaunchRequest())
        val event = app.launchIntent(LaunchRequest.Event(eventId = 7, begin = today.millis(), end = today.millis() + 1))
        assertNull(Intent(event).apply { removeExtra("begin") }.toLaunchRequest())
        assertNull(Intent(event).apply { removeExtra("end") }.toLaunchRequest())
        assertNull(Intent(event).apply { removeExtra("event") }.toLaunchRequest())
        assertNull(Intent(Intent.ACTION_VIEW).toLaunchRequest())
    }

    @Test
    fun wrongTypedExtrasAreIgnoredAndEpochZeroStillWorks() {
        roundTrip(LaunchRequest.Day(LocalDate.of(1970, 1, 1)))
        roundTrip(LaunchRequest.Event(eventId = 7, begin = 0L, end = 0L))
        val day = app.launchIntent(LaunchRequest.Day(today))
        assertNull(Intent(day).putExtra("day", "not-a-long").toLaunchRequest())
        assertNull(Intent(day).putExtra("day", 123).toLaunchRequest())
        val event = app.launchIntent(LaunchRequest.Event(eventId = 7, begin = today.millis(), end = today.millis() + 1))
        assertNull(Intent(event).putExtra("begin", "bad").toLaunchRequest())
        assertNull(Intent(event).putExtra("end", "bad").toLaunchRequest())
        assertNull(Intent(event).putExtra("event", "bad").toLaunchRequest())
    }

    @Test
    fun extrasThatCannotBeUnpackedAreIgnored() {
        // Android 10 to 12 report an unknown serializable class this way.
        val unreadable = object : Intent() {
            override fun getStringExtra(name: String?): String? = throw RuntimeException("ClassNotFoundException")
        }
        assertNull(unreadable.toLaunchRequest())
    }
}
