package me.haroldmartin.risocalendar.data

import android.app.Application
import android.content.ContentResolver
import android.provider.CalendarContract.Attendees
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Reminders
import androidx.test.ext.junit.runners.AndroidJUnit4
import me.haroldmartin.risocalendar.calendar.CalendarState
import me.haroldmartin.risocalendar.editor.Problem
import me.haroldmartin.risocalendar.editor.problems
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
import java.time.LocalDate
import java.time.LocalDateTime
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
        isRecurring: Boolean = rule.isNotBlank(),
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
            isRecurring = isRecurring,
            organizer = OWNER,
        )
        return EventDetail(
            instance = instance,
            zone = zone.id,
            rule = rule,
            seriesStart = begin - 7 * 24 * HOUR,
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

    @Test
    fun aMovedStartShiftsTheWholeSeries() {
        val stored = detail(rule = "FREQ=DAILY")
        val (draft, target) = stored.opened(EditScope.AllEvents)
        val later = draft.copy(start = draft.start.plusHours(2), end = draft.end.plusHours(2))
        assertTrue(resolver.updateEvent(later, target))
        val values = requireNotNull(calendar.writes.single().values)
        assertEquals(stored.seriesStart + 2 * HOUR, values.getAsLong(Events.DTSTART))
        assertEquals("P3600S", values.getAsString(Events.DURATION))
    }

    @Test
    fun aSeriesThatListsItsDatesKeepsThem() {
        val (draft, target) = detail(isRecurring = true).opened(EditScope.AllEvents)
        assertEquals(Repeat.Raw(""), draft.repeat)
        assertTrue(resolver.updateEvent(draft.copy(title = "Retro"), target))
        val values = requireNotNull(calendar.writes.single().values)
        // The length is stored, as for every series, and the dates are left alone.
        assertEquals("P3600S", values.getAsString(Events.DURATION))
        assertFalse(values.containsKey(Events.RDATE))
        assertNull(values.getAsString(Events.RRULE))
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

    private companion object {
        const val EVENT = 7L
        const val QUARTER = HOUR / 4
    }
}
