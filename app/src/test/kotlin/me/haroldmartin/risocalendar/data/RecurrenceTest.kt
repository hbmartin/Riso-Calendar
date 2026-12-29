package me.haroldmartin.risocalendar.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test

class RecurrenceTest {
    private val zone = ZoneId.of("America/Los_Angeles")
    private val start = LocalDate.of(2026, 12, 29).atTime(10, 0)

    private fun roundTrip(recurrence: Recurrence) {
        assertEquals(Repeat.Rule(recurrence), parseRepeat(recurrence.toRule(zone), start, zone))
    }

    @Test
    fun blankRuleIsASingleEvent() {
        assertEquals(Repeat.None, parseRepeat("", start, zone))
    }

    @Test
    fun presetsSurviveARoundTrip() {
        Frequency.entries.forEach { roundTrip(Recurrence(it)) }
        roundTrip(Recurrence(Frequency.Weekly, days = WORK_DAYS))
        roundTrip(Recurrence(Frequency.Daily, interval = 3, end = RepeatEnd.Count(10)))
        roundTrip(Recurrence(Frequency.Monthly, end = RepeatEnd.Until(LocalDate.of(2027, 6, 30))))
    }

    @Test
    fun writesTheRuleGoogleExpects() {
        val rule = Recurrence(
            frequency = Frequency.Weekly,
            interval = 2,
            days = setOf(DayOfWeek.WEDNESDAY, DayOfWeek.MONDAY),
            end = RepeatEnd.Count(5),
        ).toRule(zone)
        assertEquals("FREQ=WEEKLY;INTERVAL=2;BYDAY=MO,WE;COUNT=5", rule)
    }

    @Test
    fun untilCoversTheWholeLastDayInTheEventZone() {
        val rule = Recurrence(Frequency.Daily, end = RepeatEnd.Until(LocalDate.of(2027, 1, 1))).toRule(zone)
        assertEquals("FREQ=DAILY;UNTIL=20270102T075959Z", rule)
    }

    @Test
    fun readsRulesWrittenElsewhere() {
        val weekly = parseRepeat("RRULE:FREQ=WEEKLY;WKST=SU;BYDAY=TU", start, zone)
        assertEquals(Repeat.Rule(Recurrence(Frequency.Weekly, days = setOf(DayOfWeek.TUESDAY))), weekly)
        val dated = parseRepeat("FREQ=YEARLY;UNTIL=20300101", start, zone)
        assertEquals(Repeat.Rule(Recurrence(Frequency.Yearly, end = RepeatEnd.Until(LocalDate.of(2030, 1, 1)))), dated)
        val monthly = parseRepeat("FREQ=MONTHLY;BYMONTHDAY=29", start, zone)
        assertEquals(Repeat.Rule(Recurrence(Frequency.Monthly)), monthly)
    }

    @Test
    fun keepsRulesItCannotEdit() {
        listOf(
            "FREQ=MONTHLY;BYDAY=2TU",
            "FREQ=MONTHLY;BYMONTHDAY=15",
            "FREQ=WEEKLY;BYSETPOS=1",
            "FREQ=HOURLY",
            "FREQ=DAILY;COUNT=0",
            "FREQ=DAILY;UNTIL=soon",
            "FREQ=DAILY;INTERVAL=x",
        ).forEach { rule -> assertEquals(Repeat.Raw(rule), parseRepeat(rule, start, zone)) }
    }

    @Test
    fun keepsRulesWhoseExtraPartsLimitTheSeries() {
        listOf(
            // Daily, but only on the 29th or only in December.
            "FREQ=DAILY;BYMONTHDAY=29",
            "FREQ=DAILY;BYMONTH=12",
            "FREQ=WEEKLY;BYMONTH=12",
            "FREQ=MONTHLY;BYMONTH=12",
            // The 29th of every month of the year.
            "FREQ=YEARLY;BYMONTHDAY=29",
            // The week's first day decides which Sundays fall in the weeks that count.
            "FREQ=WEEKLY;INTERVAL=2;BYDAY=TU,SU;WKST=SU",
        ).forEach { rule -> assertEquals(rule, Repeat.Raw(rule), parseRepeat(rule, start, zone)) }
    }

    @Test
    fun readsDatesTheRuleOnlyRepeats() {
        val yearly = Repeat.Rule(Recurrence(Frequency.Yearly))
        assertEquals(yearly, parseRepeat("FREQ=YEARLY;BYMONTH=12", start, zone))
        assertEquals(yearly, parseRepeat("FREQ=YEARLY;BYMONTH=12;BYMONTHDAY=29", start, zone))
        val everyOtherTuesday = Recurrence(Frequency.Weekly, interval = 2, days = setOf(DayOfWeek.TUESDAY))
        assertEquals(
            Repeat.Rule(everyOtherTuesday),
            parseRepeat("FREQ=WEEKLY;INTERVAL=2;BYDAY=TU;WKST=SU", start, zone),
        )
    }

    @Test
    fun aCutoffBeforeTheStartTimeLeavesThatDayOut() {
        // 17:00 UTC is 09:00 in Los Angeles, an hour before the event starts.
        val early = parseRepeat("FREQ=DAILY;UNTIL=20270105T170000Z", start, zone)
        assertEquals(Repeat.Rule(Recurrence(Frequency.Daily, end = RepeatEnd.Until(LocalDate.of(2027, 1, 4)))), early)
        val atStart = parseRepeat("FREQ=DAILY;UNTIL=20270105T180000Z", start, zone)
        assertEquals(Repeat.Rule(Recurrence(Frequency.Daily, end = RepeatEnd.Until(LocalDate.of(2027, 1, 5)))), atStart)
    }

    @Test
    fun aCutoffInTheRepeatedHourKeepsThatDay() {
        val newYork = ZoneId.of("America/New_York")
        val nightly = LocalDate.of(2026, 10, 20).atTime(1, 30)
        // On 1 November the clocks go back and 01:00 to 02:00 happens twice. 06:15 UTC is the second 01:15, and
        // that day's event was at the first 01:30, three quarters of an hour before it.
        val late = parseRepeat("FREQ=DAILY;UNTIL=20261101T061500Z", nightly, newYork)
        assertEquals(Repeat.Rule(Recurrence(Frequency.Daily, end = RepeatEnd.Until(LocalDate.of(2026, 11, 1)))), late)
        // 05:15 UTC is the first 01:15, before the event.
        val early = parseRepeat("FREQ=DAILY;UNTIL=20261101T051500Z", nightly, newYork)
        assertEquals(Repeat.Rule(Recurrence(Frequency.Daily, end = RepeatEnd.Until(LocalDate.of(2026, 10, 31)))), early)
    }

    @Test
    fun anAllDaySeriesEndsOnItsStoredDay() {
        val tokyo = ZoneId.of("Asia/Tokyo")
        val day = LocalDate.of(2026, 12, 29)
        val begin = day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val instance = EventInstance(
            eventId = 1,
            calendarId = 1,
            title = "Trip",
            location = "",
            begin = begin,
            end = begin + 86_400_000L,
            isAllDay = true,
            rsvp = Rsvp.None,
            isRecurring = true,
            organizer = "",
        )
        val stored = EventDetail(instance, rule = "FREQ=DAILY;UNTIL=20270101T235959Z")
        val expected = Repeat.Rule(Recurrence(Frequency.Daily, end = RepeatEnd.Until(LocalDate.of(2027, 1, 1))))
        assertEquals(expected, stored.repeat(tokyo))
        assertEquals(expected, stored.repeat(zone))
        // A series that lists its dates has no rule to read and is kept as it is.
        assertEquals(Repeat.Raw(""), stored.copy(rule = "", dates = "20261229,20270104").repeat(tokyo))
    }

    @Test
    fun laterOccurrenceUsesSeriesStartForConstraints() {
        fun detailAt(first: LocalDateTime, occurrence: LocalDateTime, rule: String): EventDetail {
            val begin = occurrence.atZone(zone).toInstant().toEpochMilli()
            val instance = EventInstance(
                eventId = 1,
                calendarId = 1,
                title = "Standup",
                location = "",
                begin = begin,
                end = begin + 3_600_000L,
                isAllDay = false,
                rsvp = Rsvp.None,
                isRecurring = true,
                organizer = "",
            )
            return EventDetail(
                instance = instance,
                zone = zone.id,
                rule = rule,
                seriesStart = first.atZone(zone).toInstant().toEpochMilli(),
            )
        }
        val biweekly = "FREQ=WEEKLY;INTERVAL=2;BYDAY=SU;WKST=SU"
        assertEquals(
            Repeat.Raw(biweekly),
            detailAt(LocalDate.of(2026, 12, 29).atTime(10, 0), LocalDate.of(2027, 1, 3).atTime(10, 0), biweekly)
                .repeat(zone),
        )
        val yearly = "FREQ=YEARLY;BYMONTH=12"
        assertEquals(
            Repeat.Raw(yearly),
            detailAt(LocalDate.of(2026, 1, 15).atTime(10, 0), LocalDate.of(2026, 12, 15).atTime(10, 0), yearly)
                .repeat(zone),
        )
    }

    @Test
    fun fallBackCutoffUsesExactOccurrenceOffset() {
        val local = LocalDateTime.of(2026, 11, 1, 1, 45)
        val firstOneFortyFive = local.atZone(zone).withEarlierOffsetAtOverlap().toInstant().toEpochMilli()
        val secondOneFortyFive = local.atZone(zone).withLaterOffsetAtOverlap().toInstant().toEpochMilli()
        // 09:15 UTC is the second 01:15 PST: after the first 01:45 PDT (08:45Z), before the second 01:45 PST (09:45Z).
        val rule = "FREQ=DAILY;UNTIL=20261101T091500Z"
        fun storedAt(begin: Long) = EventDetail(
            instance = EventInstance(
                eventId = 1,
                calendarId = 1,
                title = "Nightly",
                location = "",
                begin = begin,
                end = begin + 3_600_000L,
                isAllDay = false,
                rsvp = Rsvp.None,
                isRecurring = true,
                organizer = "",
            ),
            zone = zone.id,
            rule = rule,
            seriesStart = begin,
        )
        assertEquals(
            Repeat.Rule(Recurrence(Frequency.Daily, end = RepeatEnd.Until(LocalDate.of(2026, 11, 1)))),
            storedAt(firstOneFortyFive).repeat(zone),
        )
        assertEquals(
            Repeat.Rule(Recurrence(Frequency.Daily, end = RepeatEnd.Until(LocalDate.of(2026, 10, 31)))),
            storedAt(secondOneFortyFive).repeat(zone),
        )
    }
}
