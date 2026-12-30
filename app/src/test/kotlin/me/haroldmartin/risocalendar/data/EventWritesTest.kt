package me.haroldmartin.risocalendar.data

import android.app.Application
import android.content.ContentResolver
import android.provider.CalendarContract.Attendees
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Reminders
import androidx.test.ext.junit.runners.AndroidJUnit4
import me.haroldmartin.risocalendar.calendar.CalendarState
import me.haroldmartin.risocalendar.editor.Problem
import me.haroldmartin.risocalendar.editor.endingAtTime
import me.haroldmartin.risocalendar.editor.problems
import me.haroldmartin.risocalendar.editor.repeating
import me.haroldmartin.risocalendar.editor.startingAtTime
import me.haroldmartin.risocalendar.editor.startingOn
import me.haroldmartin.risocalendar.editor.toDraft
import me.haroldmartin.risocalendar.testing.FakeCalendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

private const val OWNER = "me@example.com"
private const val HOUR = 3_600_000L

@RunWith(AndroidJUnit4::class)
class EventWritesTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val resolver: ContentResolver = app.contentResolver
    private val zone = ZoneId.of("America/Los_Angeles")
    private val state = CalendarState(today = LocalDate.of(2026, 12, 29), zone = zone, now = 0)
    private lateinit var calendar: FakeCalendar

    // 01:30 on the morning the clocks go back happens twice. This is the second one, in standard time.
    private val secondHalfPastOne =
        LocalDateTime.of(2026, 11, 1, 1, 30).atZone(zone).withLaterOffsetAtOverlap().toInstant().toEpochMilli()

    @Before
    fun setUp() {
        calendar = FakeCalendar.install()
        calendar.calendar(id = 1, name = "Home")
        calendar.stored += EVENT
    }

    private fun detail(
        begin: Long = secondHalfPastOne,
        rule: String = "",
        dates: String = "",
    ): EventDetail {
        val instance = EventInstance(
            eventId = EVENT,
            calendarId = 1,
            title = "Review",
            location = "",
            begin = begin,
            end = begin + HOUR,
            isAllDay = false,
            rsvp = Rsvp.None,
            isRecurring = rule.isNotBlank() || dates.isNotBlank(),
            organizer = OWNER,
        )
        return EventDetail(
            instance = instance,
            zone = zone.id,
            rule = rule,
            dates = dates,
            // A week earlier at the same time on the clock, which is what repeating means.
            seriesStart = Instant.ofEpochMilli(begin).atZone(zone).minusWeeks(1).toInstant().toEpochMilli(),
            attendees = listOf(
                Attendee(name = "", email = OWNER, rsvp = Rsvp.Accepted, isOrganizer = true),
                Attendee(name = "", email = "ada@example.com", rsvp = Rsvp.Invited, isOrganizer = false),
            ),
            reminders = listOf(10),
        )
    }

    private fun EventDetail.opened(scope: EditScope): Pair<EventDraft, EditTarget> {
        val draft = toDraft(scope, state, OWNER)
        return draft to EditTarget(detail = this, scope = scope, opened = draft)
    }

    @Test
    fun aTitleOnlySaveKeepsTheStoredTimes() {
        val (draft, target) = detail().opened(EditScope.AllEvents)
        assertTrue(resolver.updateEvent(draft.copy(title = "Retro"), target))
        val values = requireNotNull(calendar.writes.single().values)
        assertEquals("Retro", values.getAsString(Events.TITLE))
        // Reading 01:30 back from the fields alone would pick the first one, an hour earlier.
        assertEquals(secondHalfPastOne, values.getAsLong(Events.DTSTART))
        assertEquals(secondHalfPastOne + HOUR, values.getAsLong(Events.DTEND))
        assertNull(values.getAsString(Events.RRULE))
    }

    @Test
    fun aTitleOnlySaveKeepsTheStoredRule() {
        val rule = "FREQ=WEEKLY;WKST=SU;BYDAY=SU;UNTIL=20270105T170000Z"
        val stored = detail(rule = rule)
        val (draft, target) = stored.opened(EditScope.AllEvents)
        assertTrue(draft.repeat is Repeat.Rule)
        assertTrue(resolver.updateEvent(draft.copy(title = "Retro"), target))
        val values = requireNotNull(calendar.writes.single().values)
        assertEquals(rule, values.getAsString(Events.RRULE))
        assertEquals(stored.seriesStart, values.getAsLong(Events.DTSTART))
        assertEquals("P3600S", values.getAsString(Events.DURATION))
        assertNull(values.getAsLong(Events.DTEND))
    }

    @Test
    fun aChangedRepeatIsWrittenFromTheFields() {
        val (draft, target) = detail(rule = "FREQ=WEEKLY;WKST=SU;BYDAY=SU").opened(EditScope.AllEvents)
        val daily = draft.copy(repeat = Repeat.Rule(Recurrence(Frequency.Daily, end = RepeatEnd.Count(3))))
        assertTrue(resolver.updateEvent(daily, target))
        assertEquals("FREQ=DAILY;COUNT=3", calendar.writes.single().values?.getAsString(Events.RRULE))
    }

    private fun at(text: String): Long = LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()

    private fun written() = requireNotNull(calendar.writes.last().values)

    @Test
    fun aMovedStartShiftsTheWholeSeries() {
        val (draft, target) = detail(rule = "FREQ=DAILY").opened(EditScope.AllEvents)
        val later = draft.copy(start = draft.start.plusHours(2), end = draft.end.plusHours(2))
        assertTrue(resolver.updateEvent(later, target))
        // The first occurrence is a week earlier, before the clocks go back, and moves to the same time of day.
        assertEquals(at("2026-10-25T03:30:00"), written().getAsLong(Events.DTSTART))
        assertEquals("P3600S", written().getAsString(Events.DURATION))
    }

    @Test
    fun aSeriesMovedAcrossAClockChangeKeepsItsTimeOfDay() {
        val stored = detail(begin = at("2026-10-31T10:00:00"), rule = "FREQ=DAILY")
        val (draft, target) = stored.opened(EditScope.AllEvents)
        assertTrue(resolver.updateEvent(draft.startingOn(LocalDate.of(2026, 11, 2)), target))
        assertEquals(at("2026-10-26T10:00:00"), written().getAsLong(Events.DTSTART))
    }

    @Test
    fun aWeeklySeriesMovedToAnotherDayRepeatsOnThatDay() {
        val stored = detail(begin = at("2026-12-29T10:00:00"), rule = "FREQ=WEEKLY;BYDAY=TU")
        val (draft, target) = stored.opened(EditScope.AllEvents)
        assertTrue(resolver.updateEvent(draft.startingOn(LocalDate.of(2026, 12, 30)), target))
        assertEquals("FREQ=WEEKLY;BYDAY=WE", written().getAsString(Events.RRULE))
        assertEquals(at("2026-12-23T10:00:00"), written().getAsLong(Events.DTSTART))
    }

    @Test
    fun aSeriesMovedAmongItsOwnDaysStillStartsOnOneOfThem() {
        val stored = detail(begin = at("2026-12-11T10:00:00"), rule = "FREQ=WEEKLY;BYDAY=MO,WE,FR")
        val first = stored.copy(seriesStart = at("2026-12-07T10:00:00"))
        val (draft, target) = first.opened(EditScope.AllEvents)
        // Friday to Monday is three days, which would put the first event on a Thursday.
        assertTrue(resolver.updateEvent(draft.startingOn(LocalDate.of(2026, 12, 14)), target))
        assertEquals("FREQ=WEEKLY;BYDAY=MO,WE,FR", written().getAsString(Events.RRULE))
        assertEquals(at("2026-12-11T10:00:00"), written().getAsLong(Events.DTSTART))
    }

    // Stores a series that began on [first], moves its occurrence on [from] to [to] and gives the new start and rule.
    private fun moving(rule: String, first: String, from: String, to: String): Pair<Long, String?> {
        val stored = detail(begin = at("${from}T10:00:00"), rule = rule).copy(seriesStart = at("${first}T10:00:00"))
        val (draft, target) = stored.opened(EditScope.AllEvents)
        assertTrue(resolver.updateEvent(draft.startingOn(LocalDate.parse(to)), target))
        return written().getAsLong(Events.DTSTART) to written().getAsString(Events.RRULE)
    }

    @Test
    fun aSeriesEveryOtherWeekHappensOnTheDayItIsMovedTo() {
        val rule = "FREQ=WEEKLY;INTERVAL=2;BYDAY=MO,FR"
        // Weeks count from Monday, so the start has to be an even number of weeks before the chosen day.
        val toTuesday = moving(rule, first = "2026-12-07", from = "2026-12-25", to = "2026-12-29")
        assertEquals(at("2026-12-15T10:00:00") to "FREQ=WEEKLY;INTERVAL=2;BYDAY=TU,FR", toTuesday)
        val toMonday = moving(rule, first = "2026-12-07", from = "2026-12-25", to = "2026-12-28")
        assertEquals(at("2026-12-14T10:00:00") to rule, toMonday)
        // A calendar can hold any interval. Such a series happens in its first week alone.
        val rare = "FREQ=WEEKLY;INTERVAL=1000000000;BYDAY=MO"
        val moved = moving(rare, first = "2026-12-07", from = "2026-12-07", to = "2026-12-14")
        assertEquals(at("2026-12-14T10:00:00") to rare, moved)
    }

    @Test
    fun aMonthlySeriesHappensOnTheDayItIsMovedTo() {
        val monthly = "FREQ=MONTHLY"
        val across = moving(monthly, first = "2026-01-28", from = "2026-02-28", to = "2026-03-01")
        assertEquals(at("2026-02-01T10:00:00") to monthly, across)
        // February has no 31st, so the series begins with the next month that has one.
        val toLast = moving(monthly, first = "2026-02-28", from = "2026-03-28", to = "2026-03-31")
        assertEquals(at("2026-03-31T10:00:00") to monthly, toLast)
        val later = moving(monthly, first = "2026-02-15", from = "2026-12-15", to = "2026-12-20")
        assertEquals(at("2026-02-20T10:00:00") to monthly, later)
        val yearly = moving("FREQ=YEARLY", first = "2023-02-28", from = "2028-02-28", to = "2028-03-01")
        assertEquals(at("2023-03-01T10:00:00") to "FREQ=YEARLY", yearly)
    }

    @Test
    fun aSeriesTurnedIntoOneEventEndsWhenTheEditorSays() {
        // The clocks go forward this night. The series is eight hours long, so its editor shows an end at six.
        val night = detail(begin = at("2026-03-07T22:00:00"), rule = "FREQ=DAILY")
        val stored = night.copy(instance = night.instance.copy(end = night.instance.begin + 8 * HOUR))
        val (draft, target) = stored.opened(EditScope.AllEvents)
        assertEquals(LocalDateTime.of(2026, 3, 8, 6, 0), draft.end)
        assertTrue(resolver.updateEvent(draft.repeating(null), target))
        assertEquals(at("2026-03-08T06:00:00"), written().getAsLong(Events.DTEND))
    }

    @Test
    fun aSeriesCannotBeginAtATimeTheClocksSkip() {
        // The first event would be at 03:30, and every later one with it.
        val gap = LocalDateTime.of(2026, 3, 8, 2, 30)
        val nightly = EventDraft(calendarId = 1, start = gap, end = gap.plusHours(2), zone = zone)
            .repeating(Frequency.Daily)
        assertEquals(setOf(Problem.StartSkipped), nightly.problems())
        assertTrue(nightly.startingOn(LocalDate.of(2026, 3, 9)).problems().isEmpty())
        assertTrue(nightly.repeating(null).problems().isEmpty())
        // A later occurrence moved to 02:30 takes the first one, which was that morning, along.
        val stored = detail(begin = at("2026-03-20T10:00:00"), rule = "FREQ=DAILY")
        val old = stored.copy(seriesStart = at("2026-03-08T10:00:00"))
        val (draft, target) = old.opened(EditScope.AllEvents)
        assertEquals(setOf(Problem.StartSkipped), draft.startingAtTime(LocalTime.of(2, 30)).problems(target))
        // An event that was already moved by the clocks can still be renamed.
        val shifted = detail(begin = at("2026-03-08T03:30:00"), rule = "FREQ=DAILY")
        val (same, kept) = shifted.copy(seriesStart = at("2026-03-01T02:30:00")).opened(EditScope.AllEvents)
        assertTrue(same.copy(title = "Backup").problems(kept).isEmpty())
    }

    @Test
    fun aSeriesEditedOnAClockChangeNightKeepsItsLength() {
        // This night is an hour short, so the usual eight hours from ten last until seven.
        val night = detail(begin = at("2026-03-07T22:00:00"), rule = "FREQ=DAILY")
        val stored = night.copy(instance = night.instance.copy(end = night.instance.begin + 8 * HOUR))
        val (draft, target) = stored.opened(EditScope.AllEvents)
        assertTrue(resolver.updateEvent(draft.copy(title = "Night shift"), target))
        assertEquals("P28800S", written().getAsString(Events.DURATION))
        assertTrue(resolver.updateEvent(draft.startingAtTime(LocalTime.of(21, 0)), target))
        assertEquals("P28800S", written().getAsString(Events.DURATION))
        assertTrue(resolver.updateEvent(draft.endingAtTime(LocalTime.of(7, 0)), target))
        assertEquals("P32400S", written().getAsString(Events.DURATION))
    }

    @Test
    fun allDayEventsNameTheirZoneTheWayTheStorageAsks() {
        val day = LocalDateTime.of(2026, 12, 29, 9, 0)
        val draft = EventDraft(calendarId = 1, start = day, end = day.plusHours(1), zone = zone, isAllDay = true)
        assertTrue(resolver.insertEvent(draft))
        assertEquals("UTC", written().getAsString(Events.EVENT_TIMEZONE))
        val (occurrence, target) = detail(rule = "FREQ=DAILY").opened(EditScope.ThisEvent)
        assertTrue(resolver.insertException(occurrence.copy(isAllDay = true), target))
        assertEquals("UTC", written().getAsString(Events.EVENT_TIMEZONE))
    }

    @Test
    fun aSeriesThatListsItsDatesKeepsThem() {
        val (draft, target) = detail(dates = DATES).opened(EditScope.AllEvents)
        assertEquals(Repeat.Raw(""), draft.repeat)
        assertTrue(resolver.updateEvent(draft.copy(title = "Retro"), target))
        val values = requireNotNull(calendar.writes.single().values)
        // The length is stored, as for every series, and the dates are left alone.
        assertEquals("P3600S", values.getAsString(Events.DURATION))
        assertFalse(values.containsKey(Events.RDATE))
        assertNull(values.getAsString(Events.RRULE))
    }

    @Test
    fun aSeriesThatListsItsDatesIsNotMovedHalfway() {
        listOf("", "FREQ=WEEKLY;BYDAY=SU").forEach { rule ->
            val (draft, target) = detail(rule = rule, dates = DATES).opened(EditScope.AllEvents)
            assertEquals(Repeat.Raw(rule), draft.repeat)
            assertFalse(resolver.updateEvent(draft.startingAtTime(LocalTime.of(15, 0)), target))
            assertTrue(calendar.writes.isEmpty())
        }
    }

    @Test
    fun aNewRepeatTakesThePlaceOfTheListedDates() {
        val (draft, target) = detail(dates = DATES).opened(EditScope.AllEvents)
        val weekly = draft.startingAtTime(LocalTime.of(15, 0)).repeating(Frequency.Weekly)
        assertTrue(resolver.updateEvent(weekly, target))
        assertEquals("FREQ=WEEKLY", written().getAsString(Events.RRULE))
        assertTrue(written().containsKey(Events.RDATE))
        assertNull(written().getAsString(Events.RDATE))
        assertEquals(at("2026-10-25T15:00:00"), written().getAsLong(Events.DTSTART))
    }

    @Test
    fun aRepeatIsReadInTheTimeZoneOfItsEvent() {
        // The seventh in Tokyo is still the sixth here, where the rule would seem to name another day.
        val tokyo = ZoneId.of("Asia/Tokyo")
        val begin = LocalDateTime.of(2026, 12, 7, 9, 0).atZone(tokyo).toInstant().toEpochMilli()
        val stored = detail(begin = begin, rule = "FREQ=MONTHLY;BYMONTHDAY=7").copy(zone = tokyo.id, seriesStart = begin)
        assertEquals(Repeat.Rule(Recurrence(Frequency.Monthly)), stored.repeat(zone))
    }

    @Test
    fun savingAnEventThatIsGoneFails() {
        val (draft, target) = detail().opened(EditScope.AllEvents)
        calendar.stored.clear()
        assertFalse(resolver.guarded(false) { updateEvent(draft.copy(title = "Retro"), target) })
    }

    @Test
    fun oneOccurrenceIsStoredWithItsChangesInOneGo() {
        val (draft, target) = detail(rule = "FREQ=DAILY").opened(EditScope.ThisEvent)
        val changed = draft.copy(
            guests = listOf("grace@example.com"),
            reminders = listOf(30),
            permissions = GuestPermissions(isModifyAllowed = true, isInviteAllowed = false, isGuestListVisible = false),
        )
        assertTrue(resolver.insertException(changed, target))
        val exception = calendar.writes.first()
        val created = FakeCalendar.NEW_ID + 1
        assertEquals(Events.CONTENT_EXCEPTION_URI.buildUpon().appendPath(EVENT.toString()).build(), exception.uri)
        val values = requireNotNull(exception.values)
        assertEquals(secondHalfPastOne, values.getAsLong(Events.ORIGINAL_INSTANCE_TIME))
        assertEquals(secondHalfPastOne, values.getAsLong(Events.DTSTART))
        assertEquals(1, values.getAsInteger(Events.GUESTS_CAN_MODIFY))
        assertEquals(0, values.getAsInteger(Events.GUESTS_CAN_INVITE_OTHERS))
        assertEquals(0, values.getAsInteger(Events.GUESTS_CAN_SEE_GUESTS))
        // Everything after the exception belongs to the event it created.
        val children = calendar.writes.drop(1)
        assertEquals(listOf("delete", "insert", "delete", "insert"), children.map { it.kind })
        assertEquals(listOf(created.toString()), children[0].args)
        assertEquals(created, children[1].values?.getAsLong(Reminders.EVENT_ID))
        assertEquals(30, children[1].values?.getAsInteger(Reminders.MINUTES))
        assertEquals(listOf(created.toString(), "ada@example.com"), children[2].args)
        assertEquals(created, children[3].values?.getAsLong(Attendees.EVENT_ID))
        assertEquals("grace@example.com", children[3].values?.getAsString(Attendees.ATTENDEE_EMAIL))
    }

    @Test
    fun deletingOneOccurrenceOfADatedSeriesLeavesTheSeries() {
        calendar.datedEvent(
            id = EVENT,
            title = "Review",
            begin = secondHalfPastOne,
            end = secondHalfPastOne + HOUR,
            dates = "20261101T093000Z,20261108T093000Z",
        )
        val range = TimeRange(secondHalfPastOne - HOUR, secondHalfPastOne + 2 * HOUR)
        val occurrence = resolver.queryInstances(range, "").single()
        assertTrue(occurrence.isRecurring)
        assertTrue(resolver.deleteEvent(occurrence, EditScope.ThisEvent))
        val write = calendar.writes.single()
        assertEquals("insert", write.kind)
        assertEquals(Events.STATUS_CANCELED, write.values?.getAsInteger(Events.STATUS))
    }

    @Test
    fun aStartInTheSkippedHourCannotEndBeforeItIsStored() {
        // 02:30 does not exist on the morning the clocks go forward, so it is stored as 03:30.
        val start = LocalDateTime.of(2026, 3, 8, 2, 30)
        val draft = EventDraft(calendarId = 1, start = start, end = start.plusMinutes(30), zone = zone)
        assertEquals(setOf(Problem.EndsBeforeStart), draft.problems())
        assertTrue(draft.copy(end = start.plusMinutes(90)).problems().isEmpty())
        assertTrue(draft.copy(zone = ZoneOffset.UTC).problems().isEmpty())
    }

    @Test
    fun anEndMovedWithinTheRepeatedHourStaysAfterTheStart() {
        // The event runs from the second 01:30 to 02:30. Its end is brought back to 01:45, which also happens twice.
        val (draft, target) = detail().opened(EditScope.AllEvents)
        val shorter = draft.copy(end = draft.start.plusMinutes(15))
        assertTrue(shorter.problems(target).isEmpty())
        assertTrue(resolver.updateEvent(shorter, target))
        val values = requireNotNull(calendar.writes.single().values)
        assertEquals(secondHalfPastOne, values.getAsLong(Events.DTSTART))
        assertEquals(secondHalfPastOne + QUARTER, values.getAsLong(Events.DTEND))
    }

    @Test
    fun movingASavedEventOutOfTheRepeatedHourStoresItsLength() {
        // Saved from the first 01:30 to the second 01:15, three quarters of an hour.
        val first = secondHalfPastOne - HOUR
        val saved = detail(begin = first).let { it.copy(instance = it.instance.copy(end = first + 3 * QUARTER)) }
        val (draft, target) = saved.opened(EditScope.AllEvents)
        assertEquals(LocalDateTime.of(2026, 11, 1, 1, 15), draft.end)
        // Five minutes later it runs from the first 01:35 to the second 01:20.
        val later = draft.startingAtTime(LocalTime.of(1, 35), target)
        assertEquals(LocalDateTime.of(2026, 11, 1, 1, 20), later.end)
        assertEquals(first + 5 * 60 * 1000, later.schedule(target).begin)
        assertEquals(first + 5 * 60 * 1000 + 3 * QUARTER, later.schedule(target).end)
        // An hour earlier it ends at 01:15 as before, but at the first 01:15, not the stored second one.
        val earlier = draft.startingAtTime(LocalTime.of(0, 30), target)
        assertEquals(draft.end, earlier.end)
        assertTrue(resolver.updateEvent(earlier, target))
        val values = requireNotNull(calendar.writes.single().values)
        assertEquals(first - HOUR, values.getAsLong(Events.DTSTART))
        assertEquals(first - HOUR + 3 * QUARTER, values.getAsLong(Events.DTEND))
    }

    @Test
    fun aNewEventCanRunThroughTheRepeatedHour() {
        // From 01:30 to 01:15 that morning can only be the first 01:30 and the second 01:15.
        val start = LocalDateTime.of(2026, 11, 1, 1, 30)
        val through = EventDraft(calendarId = 1, start = start, end = start.minusMinutes(15), zone = zone)
        assertTrue(through.problems().isEmpty())
        assertEquals(3 * QUARTER, through.schedule().end - through.schedule().begin)
        // On any other morning it is a mistake, and so is an end before the hour began.
        assertEquals(setOf(Problem.EndsBeforeStart), through.copy(end = start.minusMinutes(45)).problems())
        val nextDay = start.plusDays(1)
        val mistake = through.copy(start = nextDay, end = nextDay.minusMinutes(15))
        assertEquals(setOf(Problem.EndsBeforeStart), mistake.problems())
    }

    @Test
    fun editingStartInTheRepeatedHourPreservesItsOffset() {
        // The event runs from the second 01:30 to the second 01:55. Moving only the start to 01:40 stays in PST.
        val base = detail()
        val stored = base.copy(instance = base.instance.copy(end = secondHalfPastOne + 25 * MINUTE))
        val (draft, target) = stored.opened(EditScope.AllEvents)
        val moved = draft.copy(start = LocalDateTime.of(2026, 11, 1, 1, 40))
        assertTrue(moved.problems(target).isEmpty())
        assertTrue(resolver.updateEvent(moved, target))
        val values = requireNotNull(calendar.writes.single().values)
        assertEquals(secondHalfPastOne + 10 * MINUTE, values.getAsLong(Events.DTSTART))
        assertEquals(secondHalfPastOne + 25 * MINUTE, values.getAsLong(Events.DTEND))
    }

    @Test
    fun anEndThatMovesIntoTheRepeatedHourKeepsTheLengthShown() {
        // The stored end is in standard time, and the new one belongs to the summer time before the change.
        val winter = LocalDateTime.of(2026, 12, 8, 10, 0).atZone(zone).toInstant().toEpochMilli()
        val (moving, movedTarget) = detail(begin = winter).opened(EditScope.AllEvents)
        val moved = moving.startingOn(LocalDate.of(2026, 11, 1)).startingAtTime(LocalTime.of(0, 30))
        assertEquals(LocalDateTime.of(2026, 11, 1, 1, 30), moved.end)
        assertTrue(resolver.updateEvent(moved, movedTarget))

        val midnight = LocalDateTime.of(2026, 11, 1, 0, 30).atZone(zone).toInstant().toEpochMilli()
        val long = detail(begin = midnight).run { copy(instance = instance.copy(end = midnight + 7 * HOUR / 2)) }
        val (shortening, shortTarget) = long.opened(EditScope.AllEvents)
        assertEquals(LocalDateTime.of(2026, 11, 1, 3, 0), shortening.end)
        assertTrue(resolver.updateEvent(shortening.endingAtTime(LocalTime.of(1, 30)), shortTarget))

        val lengths = calendar.writes.mapNotNull { it.values }.map {
            it.getAsLong(Events.DTEND) - it.getAsLong(Events.DTSTART)
        }
        assertEquals(listOf(HOUR, HOUR), lengths)
    }

    @Test
    fun aSpringForwardGapEditFromTheShiftedHourIsNotTreatedAsKept() {
        // On 2026-03-08 in Los Angeles, 02:30 resolves to 03:30 PDT, the same epoch millis as 03:30.
        val shifted = detail(begin = at("2026-03-08T03:30:00"), rule = "FREQ=DAILY")
        val startingThatDay = shifted.copy(seriesStart = at("2026-03-08T03:30:00"))
        val (firstDraft, firstTarget) = startingThatDay.opened(EditScope.AllEvents)
        assertEquals(setOf(Problem.StartSkipped), firstDraft.startingAtTime(LocalTime.of(2, 30)).problems(firstTarget))

        // When the series started on a normal day, editing 03:30 -> 02:30 is valid and moves DTSTART to 02:30.
        val startingEarlier = shifted.copy(seriesStart = at("2026-03-01T03:30:00"))
        val (earlierDraft, earlierTarget) = startingEarlier.opened(EditScope.AllEvents)
        val edited = earlierDraft.startingAtTime(LocalTime.of(2, 30))
        assertTrue(edited.problems(earlierTarget).isEmpty())
        assertTrue(resolver.updateEvent(edited, earlierTarget))
        assertEquals(at("2026-03-01T02:30:00"), written().getAsLong(Events.DTSTART))

        // An RDATE series edited from 03:30 to 02:30 is treated as moved (torn) and refused.
        calendar.writes.clear()
        val dated = detail(begin = at("2026-03-08T03:30:00"), dates = DATES)
        val (datedDraft, datedTarget) = dated.opened(EditScope.AllEvents)
        assertFalse(resolver.updateEvent(datedDraft.startingAtTime(LocalTime.of(2, 30)), datedTarget))
        assertTrue(calendar.writes.isEmpty())
    }

    @Test
    fun aWeeklySeriesStartingOutsideItsDaysStaysOnOrBeforeTheEditedDay() {
        val rules = listOf(
            "FREQ=WEEKLY;BYDAY=MO,TU,WE,TH,FR",
            "FREQ=WEEKLY;INTERVAL=2;BYDAY=MO,TU,WE,TH,FR",
            "FREQ=WEEKLY;INTERVAL=1000000000;BYDAY=MO,TU,WE,TH,FR",
            "FREQ=WEEKLY;BYDAY=MO,TU,WE,TH,FR;UNTIL=20270104T075959Z",
        )
        rules.forEach { rule ->
            val stored = detail(begin = at("2027-01-02T10:00:00"), rule = rule)
                .copy(seriesStart = at("2027-01-02T10:00:00"))
            val (draft, target) = stored.opened(EditScope.AllEvents)
            assertTrue(rule, resolver.updateEvent(draft.startingAtTime(LocalTime.of(11, 0)), target))
            assertEquals(rule, at("2027-01-02T11:00:00"), written().getAsLong(Events.DTSTART))
            assertTrue(rule, resolver.updateEvent(draft.startingOn(LocalDate.of(2027, 1, 3)), target))
            assertEquals(rule, at("2027-01-03T10:00:00"), written().getAsLong(Events.DTSTART))
        }
    }

    @Test
    fun changingFrequencyOrIntervalKeepsTheEditedDayInTheSeries() {
        // Daily -> Weekly (no BYDAY) keeps the edited occurrence's weekday.
        val daily = detail(begin = at("2026-12-10T10:00:00"), rule = "FREQ=DAILY")
            .copy(seriesStart = at("2026-12-07T10:00:00"))
        val (dailyDraft, dailyTarget) = daily.opened(EditScope.AllEvents)
        val toWeeklyTime = dailyDraft.repeating(Frequency.Weekly).startingAtTime(LocalTime.of(11, 0))
        assertTrue(resolver.updateEvent(toWeeklyTime, dailyTarget))
        assertEquals(at("2026-12-10T11:00:00"), written().getAsLong(Events.DTSTART))
        val toWeeklyDay = dailyDraft.repeating(Frequency.Weekly).startingOn(LocalDate.of(2026, 12, 11))
        assertTrue(resolver.updateEvent(toWeeklyDay, dailyTarget))
        assertEquals(at("2026-12-11T10:00:00"), written().getAsLong(Events.DTSTART))

        // Weekly (no BYDAY) interval 1 -> 2 keeps the moved day on step.
        val weekly = detail(begin = at("2026-12-14T10:00:00"), rule = "FREQ=WEEKLY")
            .copy(seriesStart = at("2026-12-07T10:00:00"))
        val (weeklyDraft, weeklyTarget) = weekly.opened(EditScope.AllEvents)
        val everyOther = weeklyDraft.copy(repeat = Repeat.Rule(Recurrence(Frequency.Weekly, interval = 2)))
            .startingOn(LocalDate.of(2026, 12, 15))
        assertTrue(resolver.updateEvent(everyOther, weeklyTarget))
        assertEquals(at("2026-12-15T10:00:00"), written().getAsLong(Events.DTSTART))

        // Daily interval 1 -> 2 aligns DTSTART so the edited day stays an occurrence.
        val tenDay = detail(begin = at("2026-12-10T10:00:00"), rule = "FREQ=DAILY")
            .copy(seriesStart = at("2026-12-01T10:00:00"))
        val (tenDraft, tenTarget) = tenDay.opened(EditScope.AllEvents)
        val everyTwoDays = tenDraft.copy(repeat = Repeat.Rule(Recurrence(Frequency.Daily, interval = 2)))
            .startingAtTime(LocalTime.of(11, 0))
        assertTrue(resolver.updateEvent(everyTwoDays, tenTarget))
        assertEquals(at("2026-12-02T11:00:00"), written().getAsLong(Events.DTSTART))

        // Daily starting Jan 31 edited on Feb 1 -> Monthly does not jump back to Jan 1.
        val monthEnd = detail(begin = at("2026-02-01T10:00:00"), rule = "FREQ=DAILY")
            .copy(seriesStart = at("2026-01-31T10:00:00"))
        val (endDraft, endTarget) = monthEnd.opened(EditScope.AllEvents)
        val toMonthly = endDraft.repeating(Frequency.Monthly).startingAtTime(LocalTime.of(11, 0))
        assertTrue(resolver.updateEvent(toMonthly, endTarget))
        assertEquals(at("2026-02-01T11:00:00"), written().getAsLong(Events.DTSTART))
    }

    @Test
    fun aSeriesSpanningFallBackTurnedIntoOneEventEndsWhenTheEditorSays() {
        // The clocks go back this night. An eight-hour series shows an end at 06:00, which is nine real hours later.
        val night = detail(begin = at("2026-10-31T22:00:00"), rule = "FREQ=DAILY")
        val stored = night.copy(instance = night.instance.copy(end = night.instance.begin + 8 * HOUR))
        val (draft, target) = stored.opened(EditScope.AllEvents)
        assertEquals(LocalDateTime.of(2026, 11, 1, 6, 0), draft.end)
        assertTrue(resolver.updateEvent(draft.repeating(null), target))
        assertEquals(at("2026-11-01T06:00:00"), written().getAsLong(Events.DTEND))
    }

    private companion object {
        const val EVENT = 7L
        const val DATES = "20261101T093000Z,20261108T093000Z"
        const val MINUTE = 60_000L
        const val QUARTER = HOUR / 4
    }
}
