package me.haroldmartin.risocalendar.editor

import me.haroldmartin.risocalendar.data.EventDraft
import me.haroldmartin.risocalendar.data.Frequency
import me.haroldmartin.risocalendar.data.Recurrence
import me.haroldmartin.risocalendar.data.Repeat
import me.haroldmartin.risocalendar.data.RepeatEnd
import me.haroldmartin.risocalendar.data.WORK_DAYS
import me.haroldmartin.risocalendar.data.schedule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

class DraftEditsTest {
    private val start = LocalDateTime.of(2026, 12, 29, 14, 0)
    private val draft = EventDraft(calendarId = 1, start = start, end = start.plusMinutes(90), zone = ZoneOffset.UTC)

    @Test
    fun movingTheStartKeepsTheLength() {
        val moved = draft.startingOn(LocalDate.of(2027, 1, 4)).startingAtTime(LocalTime.of(9, 15))
        assertEquals(LocalDateTime.of(2027, 1, 4, 9, 15), moved.start)
        assertEquals(LocalDateTime.of(2027, 1, 4, 10, 45), moved.end)
    }

    @Test
    fun movingTheStartOfABackwardsDraftEndsItAtTheStart() {
        val backwards = draft.copy(end = start.minusHours(1))
        assertEquals(setOf(Problem.EndsBeforeStart), backwards.problems())
        val moved = backwards.startingAtTime(LocalTime.of(16, 0))
        assertEquals(moved.start, moved.end)
        assertTrue(moved.problems().isEmpty())
    }

    @Test
    fun movingAnEventOutOfTheRepeatedHourKeepsItsLength() {
        // From the first 01:30 to the second 01:15 on the morning the clocks go back is three quarters of an hour.
        val night = LocalDateTime.of(2026, 11, 1, 1, 30)
        val through = draft.copy(start = night, end = night.minusMinutes(15), zone = ZoneId.of("America/Los_Angeles"))
        assertTrue(through.problems().isEmpty())
        val later = through.startingAtTime(LocalTime.of(3, 0))
        assertEquals(LocalDateTime.of(2026, 11, 1, 3, 45), later.end)
        val nextDay = through.startingOn(LocalDate.of(2026, 11, 2))
        assertEquals(LocalDateTime.of(2026, 11, 2, 2, 15), nextDay.end)
        // Five minutes later it runs from the first 01:35 to the second 01:20, still three quarters of an hour.
        val within = through.startingAtTime(LocalTime.of(1, 35))
        assertEquals(LocalDateTime.of(2026, 11, 1, 1, 20), within.end)
        assertEquals(45 * 60 * 1000L, within.schedule().run { end - begin })
        // An hour earlier it ends at the first 01:15.
        val earlier = through.startingAtTime(LocalTime.of(0, 30))
        assertEquals(LocalDateTime.of(2026, 11, 1, 1, 15), earlier.end)
        assertEquals(45 * 60 * 1000L, earlier.schedule().run { end - begin })
        // In a zone whose clocks stay put the same fields are a mistake, and moving still ends it at its start.
        val mistake = through.copy(zone = ZoneOffset.UTC).startingAtTime(LocalTime.of(3, 0))
        assertEquals(mistake.start, mistake.end)
        // So are they in a series, which is judged by the clock.
        val series = through.repeating(Frequency.Daily)
        assertEquals(setOf(Problem.EndsBeforeStart), series.problems())
        val movedSeries = series.startingAtTime(LocalTime.of(3, 0))
        assertEquals(movedSeries.start, movedSeries.end)
    }

    @Test
    fun movingTheEndLeavesTheStartAlone() {
        val longer = draft.endingOn(LocalDate.of(2026, 12, 30)).endingAtTime(LocalTime.of(8, 0))
        assertEquals(start, longer.start)
        assertEquals(LocalDateTime.of(2026, 12, 30, 8, 0), longer.end)
        assertEquals(setOf(Problem.EndsBeforeStart), draft.endingAtTime(LocalTime.of(13, 0)).problems())
    }

    @Test
    fun aMinuteAcrossMidnightMovesToTheDayItFallsOn() {
        val late = LocalDateTime.of(2026, 12, 29, 23, 59)
        val lastMinute = draft.copy(start = late, end = late).repeating(Frequency.Weekly)
            .onWeekdays(setOf(DayOfWeek.TUESDAY))
        val next = lastMinute.startingAtTime(LocalTime.MIDNIGHT)
        assertEquals(LocalDateTime.of(2026, 12, 30, 0, 0), next.start)
        assertEquals(next.start, next.end)
        assertEquals(setOf(DayOfWeek.WEDNESDAY), next.recurrence?.days)
        assertEquals(lastMinute, next.startingAtTime(LocalTime.of(23, 59)))
        val longer = lastMinute.endingAtTime(LocalTime.MIDNIGHT)
        assertEquals(LocalDateTime.of(2026, 12, 30, 0, 0), longer.end)
        assertEquals(lastMinute, longer.endingAtTime(LocalTime.of(23, 59)))
        // Any other time is one on the same day.
        assertEquals(LocalDateTime.of(2026, 12, 29, 0, 55), lastMinute.startingAtTime(LocalTime.of(0, 55)).start)
    }

    @Test
    fun choosingTheTimeAnEventAlreadyHasKeepsItsSeconds() {
        val exact = draft.copy(start = start.withSecond(45), end = start.plusMinutes(90).withSecond(30))
        assertEquals(exact, exact.startingAtTime(LocalTime.of(start.hour, start.minute)))
        assertEquals(exact, exact.endingAtTime(LocalTime.of(exact.end.hour, exact.end.minute)))
    }

    @Test
    fun movingTheDateMovesTheChosenWeekdays() {
        val tuesdays = draft.repeating(Frequency.Weekly).onWeekdays(setOf(DayOfWeek.TUESDAY))
        val moved = tuesdays.startingOn(LocalDate.of(2026, 12, 30))
        assertEquals(setOf(DayOfWeek.WEDNESDAY), moved.recurrence?.days)
        assertEquals(tuesdays, moved.startingOn(LocalDate.of(2026, 12, 29)))
        val pair = draft.repeating(Frequency.Weekly).onWeekdays(setOf(DayOfWeek.TUESDAY, DayOfWeek.SUNDAY))
        val next = pair.startingOn(LocalDate.of(2026, 12, 30))
        assertEquals(setOf(DayOfWeek.WEDNESDAY, DayOfWeek.MONDAY), next.recurrence?.days)
        // A day the event already repeats on leaves the others alone.
        val work = draft.repeating(Frequency.Weekly).onWeekdays(WORK_DAYS)
        assertEquals(WORK_DAYS, work.startingOn(LocalDate.of(2027, 1, 4)).recurrence?.days)
    }

    @Test
    fun movingTheDateBackBringsTheChosenWeekdaysBack() {
        val monday = draft.startingOn(LocalDate.of(2026, 12, 28)).repeating(Frequency.Weekly)
            .onWeekdays(setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY))
        val thursday = monday.startingOn(LocalDate.of(2026, 12, 31))
        assertEquals(setOf(DayOfWeek.THURSDAY, DayOfWeek.MONDAY), thursday.recurrence?.days)
        assertEquals(monday, thursday.startingOn(LocalDate.of(2026, 12, 28)))
        // Going through another day first ends the same way.
        val wednesday = monday.startingOn(LocalDate.of(2026, 12, 30))
        assertEquals(thursday, wednesday.startingOn(LocalDate.of(2026, 12, 31)))
        // Days chosen since then are the ones that count, and a daily event has none.
        val chosen = thursday.onWeekdays(setOf(DayOfWeek.THURSDAY, DayOfWeek.FRIDAY))
        val back = chosen.startingOn(LocalDate.of(2026, 12, 28))
        assertEquals(setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY), back.recurrence?.days)
        val daily = thursday.repeating(Frequency.Daily).startingOn(LocalDate.of(2026, 12, 28))
        assertEquals(Repeat.Rule(Recurrence(Frequency.Daily)), daily.repeat)
    }

    @Test
    fun aStartOutsideTheChosenWeekdaysLeavesThemAloneUntilItIsOnOne() {
        val saturday = draft.startingOn(LocalDate.of(2027, 1, 2)).repeating(Frequency.Weekly).onWeekdays(WORK_DAYS)
        assertEquals(WORK_DAYS, saturday.startingOn(LocalDate.of(2027, 1, 3)).recurrence?.days)
        val monday = saturday.startingOn(LocalDate.of(2027, 1, 4))
        assertEquals(WORK_DAYS, monday.recurrence?.days)
        // From here on the event is one of the series, so the day it moves to has to be one too.
        val sunday = monday.startingOn(LocalDate.of(2027, 1, 3))
        val sundayToThursday = WORK_DAYS - DayOfWeek.FRIDAY + DayOfWeek.SUNDAY
        assertEquals(sundayToThursday, sunday.recurrence?.days)
        assertEquals(WORK_DAYS, sunday.startingOn(LocalDate.of(2027, 1, 4)).recurrence?.days)
        assertEquals(saturday, sunday.startingOn(LocalDate.of(2027, 1, 2)))
    }

    @Test
    fun returningToTheOriginalFieldsIsNotDirtyAfterWeekdaysBookkeeping() {
        val original = draft.startingOn(LocalDate.of(2027, 1, 4)).repeating(Frequency.Weekly).onWeekdays(WORK_DAYS)
        val back = original
            .startingOn(LocalDate.of(2027, 1, 2))
            .onWeekdays(WORK_DAYS)
            .startingOn(LocalDate.of(2027, 1, 4))
        assertFalse(EditorState(draft = back, original = original).isDirty)
        assertTrue(EditorState(draft = back.startingOn(LocalDate.of(2027, 1, 5)), original = original).isDirty)
    }

    @Test
    fun aSeriesIsJudgedByItsTimesOnTheClock() {
        // 01:15 comes after 01:30 on this one day, when the hour happens twice, and on no other day of the series.
        val first = LocalDateTime.of(2026, 11, 1, 1, 30)
        val through = draft.copy(start = first, end = first.minusMinutes(15), zone = ZoneId.of("America/New_York"))
        assertTrue(through.problems().isEmpty())
        assertEquals(setOf(Problem.EndsBeforeStart), through.repeating(Frequency.Daily).problems())
    }

    @Test
    fun anAllDayEventOnlyNeedsItsDaysInOrder() {
        val sameDay = draft.copy(isAllDay = true, end = start.minusHours(3))
        assertTrue(sameDay.problems().isEmpty())
        assertEquals(setOf(Problem.EndsBeforeStart), sameDay.endingOn(LocalDate.of(2026, 12, 28)).problems())
    }

    @Test
    fun choosingAFrequencyKeepsTheRestOfTheRule() {
        val weekly = draft.repeating(Frequency.Weekly).every(2).onWeekdays(WORK_DAYS).happening(6)
        assertEquals(
            Repeat.Rule(Recurrence(Frequency.Weekly, interval = 2, days = WORK_DAYS, end = RepeatEnd.Count(6))),
            weekly.repeat,
        )
        val monthly = weekly.repeating(Frequency.Monthly)
        assertEquals(
            Repeat.Rule(Recurrence(Frequency.Monthly, interval = 2, end = RepeatEnd.Count(6))),
            monthly.repeat,
        )
        assertEquals(Repeat.None, monthly.repeating(null).repeat)
    }

    @Test
    fun repeatEditsDoNothingWithoutARule() {
        assertEquals(draft, draft.every(3).happening(4).onWeekdays(setOf(DayOfWeek.MONDAY)))
        assertNull(draft.recurrence)
    }

    @Test
    fun aScheduleFromAnotherAppIsKeptUntilAFrequencyIsChosen() {
        val raw = draft.copy(repeat = Repeat.Raw("FREQ=MONTHLY;BYSETPOS=-1;BYDAY=FR"))
        assertEquals(Pace.Other, raw.repeat.pace())
        assertEquals(raw, raw.every(2))
        assertEquals(Repeat.Rule(Recurrence(Frequency.Daily)), raw.repeating(Frequency.Daily).repeat)
    }

    @Test
    fun theSeriesEndSwitchesBetweenItsThreeForms() {
        val weekly = draft.repeating(Frequency.Weekly)
        val dated = weekly.endingBy(EndKind.Date)
        assertEquals(RepeatEnd.Until(LocalDate.of(2027, 1, 29)), dated.recurrence?.end)
        assertEquals(EndKind.Date, dated.recurrence?.endKind())
        val counted = dated.endingBy(EndKind.Count)
        assertEquals(EndKind.Count, counted.recurrence?.endKind())
        assertEquals(RepeatEnd.Never, counted.endingBy(EndKind.Never).recurrence?.end)
    }

    @Test
    fun aSeriesThatEndsBeforeItStartsIsAProblem() {
        val weekly = draft.repeating(Frequency.Weekly)
        val early = weekly.editingRepeat { it.copy(end = RepeatEnd.Until(LocalDate.of(2026, 12, 1))) }
        assertEquals(setOf(Problem.RepeatEndsBeforeStart), early.problems())
        val late = weekly.editingRepeat { it.copy(end = RepeatEnd.Until(LocalDate.of(2026, 12, 29))) }
        assertTrue(late.problems().isEmpty())
    }

    @Test
    fun guestsNeedAnAddressAndAreListedOnce() {
        assertTrue("  mira@example.com ".isEmail())
        listOf("mira", "mira@", "@example.com", "mira@example", "mi ra@example.com", "").forEach {
            assertFalse(it, it.isEmail())
        }
        val invited = draft.inviting(" mira@example.com ").inviting("MIRA@example.com").inviting("nobody")
        assertEquals(listOf("mira@example.com"), invited.guests)
        assertTrue(invited.uninviting("mira@example.com").guests.isEmpty())
    }

    @Test
    fun remindersStayInOrderAndUnique() {
        val reminded = draft.reminding(60, isOn = true).reminding(10, isOn = true).reminding(60, isOn = true)
        assertEquals(listOf(10, 60), reminded.reminders)
        assertEquals(listOf(60), reminded.reminding(10, isOn = false).reminders)
    }

    @Test
    fun pagesLeadBackToWhereTheyWereOpened() {
        assertEquals(EditorPage.Repeat, EditorPage.RepeatUntil.parent())
        (EditorPage.entries - EditorPage.RepeatUntil).forEach { assertEquals(EditorPage.Form, it.parent()) }
    }

    @Test
    fun aReminderSetElsewhereStaysOnOfferAfterItIsSwitchedOff() {
        val opened = listOf(45)
        assertTrue(45 in reminderChoices(opened, chosen = opened))
        val switchedOff = reminderChoices(opened, chosen = emptyList())
        assertTrue(45 in switchedOff)
        assertEquals(switchedOff.sorted().distinct(), switchedOff)
        assertFalse(45 in reminderChoices(opened = emptyList(), chosen = emptyList()))
    }

    @Test
    fun guestsAlreadyInvitedAreNotSuggestedWhateverTheirCapitals() {
        val known = listOf("Ada@Example.com", "adam@example.com", "grace@example.com")
        assertEquals(listOf("adam@example.com"), suggestGuests("ada", known, invited = listOf("ada@example.com")))
        assertEquals(listOf("Ada@Example.com", "adam@example.com"), suggestGuests("ADA", known, invited = emptyList()))
        assertTrue(suggestGuests("", known, invited = emptyList()).isEmpty())
    }
}
