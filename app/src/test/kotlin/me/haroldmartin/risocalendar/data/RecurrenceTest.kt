package me.haroldmartin.risocalendar.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class RecurrenceTest {
    private val zone = ZoneId.of("America/Los_Angeles")
    private val start = LocalDate.of(2026, 12, 29)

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
}
