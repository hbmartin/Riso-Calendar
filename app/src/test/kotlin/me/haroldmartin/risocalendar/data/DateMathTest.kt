package me.haroldmartin.risocalendar.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DateMathTest {
    private val zone = ZoneId.of("Europe/Berlin")

    private fun event(
        start: LocalDateTime,
        end: LocalDateTime,
        allDay: Boolean = false,
        at: ZoneId = if (allDay) ZoneOffset.UTC else zone,
    ): EventInstance {
        return EventInstance(
            eventId = 1,
            calendarId = 1,
            title = "",
            location = "",
            begin = start.atZone(at).toInstant().toEpochMilli(),
            end = end.atZone(at).toInstant().toEpochMilli(),
            isAllDay = allDay,
            rsvp = Rsvp.None,
            isRecurring = false,
            organizer = "",
        )
    }

    @Test
    fun weekStartsOnTheChosenDay() {
        val tuesday = LocalDate.of(2026, 12, 29)
        assertEquals(LocalDate.of(2026, 12, 28), weekOf(tuesday, DayOfWeek.MONDAY).first())
        assertEquals(LocalDate.of(2026, 12, 27), weekOf(tuesday, DayOfWeek.SUNDAY).first())
        assertEquals(LocalDate.of(2026, 12, 26), weekOf(tuesday, DayOfWeek.SATURDAY).first())
        assertEquals(7, weekOf(tuesday, DayOfWeek.MONDAY).size)
    }

    @Test
    fun monthGridHoldsWholeWeeksAroundTheMonth() {
        val december = monthGrid(YearMonth.of(2026, 12), DayOfWeek.MONDAY)
        assertEquals(5, december.size)
        assertEquals(LocalDate.of(2026, 11, 30), december.first().first())
        assertEquals(LocalDate.of(2027, 1, 3), december.last().last())
        val february = monthGrid(YearMonth.of(2026, 2), DayOfWeek.SUNDAY)
        assertEquals(4, february.size)
        assertEquals(LocalDate.of(2026, 2, 1), february.first().first())
        val august = monthGrid(YearMonth.of(2026, 8), DayOfWeek.MONDAY)
        assertEquals(6, august.size)
        assertTrue(august.all { it.size == 7 })
    }

    @Test
    fun weekNumbersFollowTheWeekStart() {
        assertEquals(53, weekNumber(LocalDate.of(2026, 12, 29), DayOfWeek.MONDAY))
        assertEquals(1, weekNumber(LocalDate.of(2026, 12, 29), DayOfWeek.SUNDAY))
        assertEquals(1, weekNumber(LocalDate.of(2027, 1, 4), DayOfWeek.MONDAY))
    }

    @Test
    fun allDayEventsStayOnTheirOwnDays() {
        val day = LocalDate.of(2026, 12, 29)
        val allDay = event(day.atStartOfDay(), day.plusDays(1).atStartOfDay(), allDay = true)
        assertEquals(day, allDay.firstDay(zone))
        assertEquals(day, allDay.lastDay(ZoneId.of("Pacific/Auckland")))
        assertTrue(allDay.isOn(day, ZoneId.of("America/Los_Angeles")))
        assertFalse(allDay.isOn(day.plusDays(1), zone))
        assertNull(allDay.slotOn(day, zone))
    }

    @Test
    fun eventsEndingAtMidnightDoNotTouchTheNextDay() {
        val day = LocalDate.of(2026, 12, 29)
        val late = event(day.atTime(22, 0), day.plusDays(1).atStartOfDay())
        assertEquals(day, late.lastDay(zone))
        assertEquals(TimeSlot(start = 22 * 60, end = 24 * 60), late.slotOn(day, zone))
        assertNull(late.slotOn(day.plusDays(1), zone))
    }

    @Test
    fun slotsAreClippedToTheDayAndKeepAMinimumHeight() {
        val day = LocalDate.of(2026, 12, 29)
        val overnight = event(day.atTime(23, 0), day.plusDays(1).atTime(2, 0))
        assertEquals(TimeSlot(start = 23 * 60, end = 24 * 60), overnight.slotOn(day, zone))
        assertEquals(TimeSlot(start = 0, end = 120), overnight.slotOn(day.plusDays(1), zone))
        val brief = event(day.atTime(9, 0), day.atTime(9, 5))
        assertEquals(TimeSlot(start = 540, end = 570), brief.slotOn(day, zone))
        val instant = event(day.atTime(23, 55), day.atTime(23, 55))
        assertEquals(TimeSlot(start = 1410, end = 1440), instant.slotOn(day, zone))
    }

    @Test
    fun slotsFollowTheClockOnDaysTheClocksChange() {
        val newYork = ZoneId.of("America/New_York")
        val berlin = ZoneId.of("Europe/Berlin")
        // The day is 23 hours long in spring and 25 in autumn, and ten o'clock stays at ten o'clock.
        listOf(
            LocalDate.of(2026, 3, 8) to newYork,
            LocalDate.of(2026, 11, 1) to newYork,
            LocalDate.of(2026, 3, 29) to berlin,
            LocalDate.of(2026, 10, 25) to berlin,
        ).forEach { (day, at) ->
            val morning = event(day.atTime(10, 0), day.atTime(11, 30), at = at)
            assertEquals("$day", TimeSlot(start = 600, end = 690), morning.slotOn(day, at))
            val evening = event(day.atTime(22, 0), day.plusDays(1).atTime(1, 0), at = at)
            assertEquals("$day", TimeSlot(start = 1320, end = 1440), evening.slotOn(day, at))
            assertEquals("$day", TimeSlot(start = 0, end = 60), evening.slotOn(day.plusDays(1), at))
        }
    }

    @Test
    fun anEventThroughTheRepeatedHourKeepsItsLength() {
        val newYork = ZoneId.of("America/New_York")
        val day = LocalDate.of(2026, 11, 1)
        fun first(time: LocalDateTime) = time.atZone(newYork).withEarlierOffsetAtOverlap().toInstant().toEpochMilli()
        fun second(time: LocalDateTime) = time.atZone(newYork).withLaterOffsetAtOverlap().toInstant().toEpochMilli()
        val blank = event(day.atTime(1, 30), day.atTime(1, 30), at = newYork)
        // From the first 01:30 to the second 01:15 is three quarters of an hour, though the clock runs backwards.
        val through = blank.copy(begin = first(day.atTime(1, 30)), end = second(day.atTime(1, 15)))
        assertEquals(TimeSlot(start = 90, end = 135), through.slotOn(day, newYork))
        // From the first 01:30 to the second 01:30 is a whole hour.
        val around = blank.copy(begin = first(day.atTime(1, 30)), end = second(day.atTime(1, 30)))
        assertEquals(TimeSlot(start = 90, end = 150), around.slotOn(day, newYork))
        // An event that ends later on the clock is drawn by the clock, like every other.
        val later = blank.copy(begin = first(day.atTime(1, 10)), end = second(day.atTime(1, 50)))
        assertEquals(TimeSlot(start = 70, end = 110), later.slotOn(day, newYork))
        assertEquals(TimeSlot(start = 90, end = 120), blank.slotOn(day, newYork))
    }

    @Test
    fun midnightSpringForwardStartsAtTheFirstLocalHour() {
        val havana = ZoneId.of("America/Havana")
        val day = LocalDate.of(2026, 3, 8)
        // Midnight springs forward to 01:00 in Havana, so an event at 01:00 starts at minute 60, not 0.
        val firstHour = event(day.atTime(1, 0), day.atTime(2, 0), at = havana)
        assertEquals(TimeSlot(start = 60, end = 120), firstHour.slotOn(day, havana))
        val overnight = event(day.minusDays(1).atTime(23, 0), day.atTime(2, 0), at = havana)
        assertEquals(TimeSlot(start = 0, end = 120), overnight.slotOn(day, havana))
    }

    @Test
    fun overlappingEventsShareTheWidth() {
        val placed = placeInColumns(
            listOf(
                "a" to TimeSlot(540, 660),
                "b" to TimeSlot(600, 720),
                "c" to TimeSlot(660, 700),
                "d" to TimeSlot(900, 960),
            ),
        ).associateBy { it.item }
        assertEquals(0 to 2, placed.getValue("a").run { column to columns })
        assertEquals(1 to 2, placed.getValue("b").run { column to columns })
        assertEquals(0 to 2, placed.getValue("c").run { column to columns })
        assertEquals(0 to 1, placed.getValue("d").run { column to columns })
    }

    @Test
    fun dayRangeCoversLocalAndAllDayEvents() {
        val day = LocalDate.of(2026, 12, 29)
        val west = dayRange(day, day, ZoneId.of("America/Los_Angeles"))
        val utcBegin = day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        assertEquals(utcBegin, west.begin)
        assertEquals(utcBegin + 32 * 3_600_000L, west.end)
    }

    @Test
    fun draftsStoreAllDayEventsAsUtcDays() {
        val day = LocalDate.of(2026, 12, 29)
        val draft = EventDraft(
            calendarId = 1,
            start = day.atTime(9, 0),
            end = day.plusDays(1).atTime(10, 0),
            zone = zone,
            isAllDay = true,
        )
        assertEquals(day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(), draft.beginMillis())
        assertEquals(day.plusDays(2).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(), draft.endMillis())
        val timed = draft.copy(isAllDay = false)
        assertEquals(day.atTime(9, 0).atZone(zone).toInstant().toEpochMilli(), timed.beginMillis())
    }
}
