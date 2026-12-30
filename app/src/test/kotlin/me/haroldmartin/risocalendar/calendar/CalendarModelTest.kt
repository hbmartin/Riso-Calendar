package me.haroldmartin.risocalendar.calendar

import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import me.haroldmartin.risocalendar.LaunchRequest
import me.haroldmartin.risocalendar.data.CalendarInfo
import me.haroldmartin.risocalendar.data.CalendarRepository
import me.haroldmartin.risocalendar.data.EditScope
import me.haroldmartin.risocalendar.data.EditTarget
import me.haroldmartin.risocalendar.data.EventDraft
import me.haroldmartin.risocalendar.data.EventInstance
import me.haroldmartin.risocalendar.data.Frequency
import me.haroldmartin.risocalendar.data.Repeat
import me.haroldmartin.risocalendar.data.Rsvp
import me.haroldmartin.risocalendar.data.TimeRange
import me.haroldmartin.risocalendar.data.dayRange
import me.haroldmartin.risocalendar.diagnostics.SampleCalendar
import me.haroldmartin.risocalendar.editor.Problem
import me.haroldmartin.risocalendar.editor.problems
import me.haroldmartin.risocalendar.settings.EventDefaults
import me.haroldmartin.risocalendar.settings.Settings
import me.haroldmartin.risocalendar.settings.TimeFormat
import me.haroldmartin.risocalendar.settings.ViewMode
import me.haroldmartin.risocalendar.settings.ViewOptions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred

@RunWith(AndroidJUnit4::class)
class CalendarModelTest {
    private val today = LocalDate.of(2026, 12, 29)
    private var clock: Clock = Clock.fixed(Instant.parse("2026-12-29T10:10:00Z"), ZoneOffset.UTC)
    private var settings = Settings()
    private val calendar = SampleCalendar(clock)
    private var writes = 0

    // The activity tells the model once the saved settings are read. Most tests start from there.
    private fun model(
        repository: CalendarRepository = calendar,
        saved: SavedStateHandle = SavedStateHandle(),
        isSettled: Boolean = true,
    ) = CalendarModel(
        repository = repository,
        settings = { settings },
        clock = { clock },
        saved = saved,
        onWritten = { writes++ },
    ).also { if (isSettled) it.onSettingsChanged() }

    private fun CalendarModel.act(vararg actions: CalendarAction): CalendarState {
        actions.forEach {
            onAction(it)
            shadowOf(Looper.getMainLooper()).idle()
        }
        return state.value
    }

    private fun granted(repository: CalendarRepository = calendar) =
        model(repository).also { it.act(Device.Access(isGranted = true)) }

    private fun CalendarState.event(title: String): EventInstance =
        (agenda + events + invites).first { it.title == title }

    @Test
    fun nothingIsReadBeforeAccessIsGranted() {
        val model = model()
        assertEquals(Access.Unknown, model.state.value.access)
        val denied = model.act(Device.Access(isGranted = false))
        assertEquals(Access.Denied, denied.access)
        assertFalse(denied.isLoaded)
        assertTrue(denied.calendars.isEmpty())
    }

    @Test
    fun grantingAccessLoadsCalendarsAgendaAndInvites() {
        val state = granted().state.value
        assertTrue(state.isLoaded)
        assertEquals(listOf("Personal", "Team", "Holidays", "Family"), state.calendars.map { it.name })
        assertEquals(state.agenda.sortedBy { it.begin }.map { it.begin }, state.agenda.map { it.begin })
        assertTrue(state.agenda.none { it.end <= state.now && !it.isAllDay })
        assertEquals(setOf("Quarterly planning", "Book club"), state.invites.map { it.title }.toSet())
        assertTrue(state.invites.all { it.rsvp == Rsvp.Invited })
    }

    @Test
    fun openingAnAgendaEventTurnsTheCalendarToItAndShowsItsDetail() {
        val model = granted()
        val flight = model.state.value.event("Flight to Lisbon")
        val state = model.act(Pick.Open(flight))
        assertEquals(LocalDate.of(2027, 1, 10), state.anchor)
        assertEquals(flight, state.selected)
        assertEquals("Flight to Lisbon", state.detail?.instance?.title)
        assertTrue("the view holds the event's month", state.events.any { it.title == "Flight to Lisbon" })
        // The agenda keeps starting from the selected day.
        assertEquals(today, state.selectedDay)
    }

    @Test
    fun openingAnEventFromTheYearViewShowsItsMonth() {
        val model = granted()
        model.act(Nav.Mode(ViewMode.Year))
        val state = model.act(Pick.Open(model.state.value.event("Flight to Lisbon")))
        assertEquals(ViewMode.Month, state.mode)
        assertEquals(YearMonth.of(2027, 1), YearMonth.from(state.anchor))
    }

    @Test
    fun tappingAnEventInTheCalendarLeavesTheViewWhereItIs() {
        val model = granted()
        model.act(Nav.Mode(ViewMode.Week), Nav.Step(isForward = true))
        val before = model.state.value
        val dentist = before.event("Dentist")
        val state = model.act(Pick.Open(dentist, isRevealed = false))
        assertEquals(before.anchor, state.anchor)
        assertEquals(ViewMode.Week, state.mode)
        assertEquals("12 Elm Street", state.detail?.instance?.location)
        val closed = model.act(Pick.Close)
        assertNull(closed.selected)
        assertNull(closed.detail)
        assertEquals(before.anchor, closed.anchor)
    }

    @Test
    fun steppingMovesByTheViewAndTodayComesBack() {
        val model = granted()
        assertEquals(today.plusMonths(1), model.act(Nav.Step(isForward = true)).anchor)
        assertEquals(today.plusMonths(1).plusWeeks(1), model.act(Nav.Mode(ViewMode.Week), Nav.Step(true)).anchor)
        val year = model.act(Nav.Mode(ViewMode.Year), Nav.Step(isForward = false))
        assertEquals(today.plusMonths(1).plusWeeks(1).minusYears(1), year.anchor)
        val day = model.act(Nav.Day(LocalDate.of(2027, 3, 3)))
        assertEquals(LocalDate.of(2027, 3, 3), day.selectedDay)
        val back = model.act(Nav.Today)
        assertEquals(today, back.anchor)
        assertEquals(today, back.selectedDay)
        assertEquals(ViewMode.Year, back.mode)
    }

    @Test
    fun selectingADayStartsTheAgendaThere() {
        val model = granted()
        val state = model.act(Nav.Day(today.plusDays(8)))
        assertEquals(today.plusDays(8), state.anchor)
        assertTrue(state.agenda.any { it.title == "Book club" })
        assertTrue(state.agenda.none { it.title == "Dentist" })
    }

    @Test
    fun tappingAMonthInTheYearOpensIt() {
        val model = granted()
        val state = model.act(Nav.Mode(ViewMode.Year), Nav.Month(YearMonth.of(2026, 3)))
        assertEquals(ViewMode.Month, state.mode)
        assertEquals(LocalDate.of(2026, 3, 1), state.anchor)
        assertEquals(today, model.act(Nav.Month(YearMonth.of(2026, 12))).anchor)
    }

    @Test
    fun theViewFollowsTheSettingUntilOneIsChosen() {
        settings = Settings(view = ViewOptions(defaultView = ViewMode.Week))
        val model = granted()
        assertNull(model.state.value.mode)
        assertEquals(today.plusWeeks(1), model.act(Nav.Step(isForward = true)).anchor)
    }

    @Test
    fun aNewEventStartsAtTheNextHalfHourWithTheDefaults() {
        settings = Settings(events = EventDefaults(durationMinutes = 45, reminderMinutes = 30))
        val model = granted()
        val draft = model.act(Write.New()).editor?.draft
        assertEquals(LocalDateTime.of(2026, 12, 29, 10, 30), draft?.start)
        assertEquals(LocalDateTime.of(2026, 12, 29, 11, 15), draft?.end)
        assertEquals(listOf(30), draft?.reminders)
        assertEquals("Personal", model.state.value.calendars.first { it.id == draft?.calendarId }.name)
        val other = model.act(Write.Close(), Nav.Day(today.plusDays(2)), Write.New()).editor?.draft
        assertEquals(LocalDateTime.of(2026, 12, 31, 9, 0), other?.start)
    }

    @Test
    fun aNewEventGoesToTheChosenDefaultCalendar() {
        val family = granted().state.value.calendars.first { it.name == "Family" }
        settings = Settings(events = EventDefaults(calendarId = family.id))
        assertEquals(family.id, granted().act(Write.New()).editor?.draft?.calendarId)
    }

    @Test
    fun savingANewEventAddsItAndClosesTheEditor() {
        val model = granted()
        val state = model.act(
            Write.New(),
            Write.Change { it.copy(title = "Picnic", location = "Riverside", guests = listOf("mira@example.com")) },
            Write.Save,
        )
        assertNull(state.editor)
        assertNull(state.notice)
        val picnic = state.event("Picnic")
        assertEquals("Riverside", picnic.location)
        val detail = model.act(Pick.Open(picnic)).detail
        assertEquals(listOf("mira@example.com"), detail?.attendees?.map { it.email })
    }

    @Test
    fun aDraftWithAProblemIsNotSaved() {
        val model = granted()
        val state = model.act(Write.New(), Write.Change { it.copy(title = "Oops", end = it.start.minusHours(1)) }, Write.Save)
        assertEquals(setOf(Problem.EndsBeforeStart), state.editor?.draft?.problems())
        assertFalse(state.editor?.isSaving ?: true)
        assertTrue(state.events.none { it.title == "Oops" })
    }

    @Test
    fun closingAChangedDraftAsksFirst() {
        val model = granted()
        assertNull("an untouched draft just closes", model.act(Write.New(), Write.Close()).editor)
        val asked = model.act(Write.New(), Write.Change { it.copy(title = "Draft") }, Write.Close())
        assertEquals(Prompt.Discard, asked.prompt)
        assertNotNull(asked.editor)
        val kept = model.act(Pick.Dismiss)
        assertNull(kept.prompt)
        assertEquals("Draft", kept.editor?.draft?.title)
        val discarded = model.act(Write.Close(), Pick.Confirm())
        assertNull(discarded.editor)
        assertNull(discarded.prompt)
    }

    @Test
    fun aFailedSaveKeepsTheDraftAndSaysSo() {
        val failing = object : CalendarRepository by calendar {
            override suspend fun save(draft: EventDraft, target: EditTarget?): Boolean = false
        }
        val state = granted(failing).act(Write.New(), Write.Change { it.copy(title = "Picnic") }, Write.Save)
        assertEquals(Notice.SaveFailed, state.notice)
        assertEquals("Picnic", state.editor?.draft?.title)
        assertFalse(state.editor?.isSaving ?: true)
    }

    @Test
    fun withoutAWritableCalendarANewEventExplainsWhy() {
        val readOnly = object : CalendarRepository by calendar {
            override suspend fun calendars(): List<CalendarInfo> = calendar.calendars().map { it.copy(isWritable = false) }
        }
        val state = granted(readOnly).act(Write.New())
        assertNull(state.editor)
        assertEquals(Notice.NoCalendar, state.notice)
        assertNull(granted(readOnly).act(Write.New(), Pick.Dismiss).notice)
    }

    @Test
    fun editingASingleEventOpensItInTheEditor() {
        val model = granted()
        val state = model.act(Pick.Open(model.state.value.event("Dentist")), Pick.Edit)
        assertNull(state.prompt)
        assertEquals(EditScope.AllEvents, state.editor?.target?.scope)
        assertEquals("Dentist", state.editor?.draft?.title)
        assertEquals(LocalDateTime.of(2026, 12, 30, 15, 0), state.editor?.draft?.start)
        val saved = model.act(Write.Change { it.copy(title = "Dentist check-up") }, Write.Save)
        assertNull(saved.editor)
        assertTrue(saved.agenda.any { it.title == "Dentist check-up" })
        assertTrue(saved.agenda.none { it.title == "Dentist" })
        assertEquals("Dentist check-up", saved.detail?.instance?.title)
    }

    @Test
    fun editingARepeatingEventAsksWhichEvents() {
        val model = granted()
        val standup = model.state.value.agenda.first { it.title == "Standup" }
        val asked = model.act(Pick.Open(standup), Pick.Edit)
        assertEquals(Prompt.EditScope, asked.prompt)
        assertNull(asked.editor)
        val one = model.act(Pick.Confirm(EditScope.ThisEvent))
        assertEquals(EditScope.ThisEvent, one.editor?.target?.scope)
        assertEquals(Repeat.None, one.editor?.draft?.repeat)
        val all = model.act(Write.Close(), Pick.Edit, Pick.Confirm(EditScope.AllEvents))
        val rule = all.editor?.draft?.repeat as? Repeat.Rule
        assertEquals(Frequency.Weekly, rule?.recurrence?.frequency)
    }

    @Test
    fun deletingOneOccurrenceKeepsTheRestOfTheSeries() {
        val model = granted()
        val before = model.state.value.agenda.filter { it.title == "Standup" }
        val asked = model.act(Pick.Open(before.first()), Pick.Delete)
        assertEquals(Prompt.Delete(isRecurring = true), asked.prompt)
        val state = model.act(Pick.Confirm(EditScope.ThisEvent))
        assertNull(state.selected)
        assertNull(state.prompt)
        assertEquals(before.drop(1), state.agenda.filter { it.title == "Standup" })
    }

    @Test
    fun deletingAllEventsRemovesTheSeries() {
        val model = granted()
        val standup = model.state.value.agenda.first { it.title == "Standup" }
        val state = model.act(Pick.Open(standup), Pick.Delete, Pick.Confirm(EditScope.AllEvents))
        assertTrue(state.agenda.none { it.title == "Standup" })
        assertTrue(state.events.none { it.title == "Standup" })
    }

    @Test
    fun cancellingADeletionKeepsTheEvent() {
        val model = granted()
        val asked = model.act(Pick.Open(model.state.value.event("Dentist")), Pick.Delete)
        assertEquals(Prompt.Delete(isRecurring = false), asked.prompt)
        val state = model.act(Pick.Dismiss)
        assertNull(state.prompt)
        assertEquals("Dentist", state.detail?.instance?.title)
        assertTrue(state.agenda.any { it.title == "Dentist" })
    }

    @Test
    fun answeringAnInvitationTakesItOutOfTheInbox() {
        val model = granted()
        val club = model.state.value.invites.first { it.title == "Book club" }
        assertTrue(model.act(Pick.Open(club)).detail?.isAnswerable ?: false)
        val state = model.act(Pick.Answer(Rsvp.Accepted))
        assertEquals(listOf("Quarterly planning"), state.invites.map { it.title })
        assertEquals(Rsvp.Accepted, state.detail?.instance?.rsvp)
        assertEquals(Rsvp.Declined, model.act(Pick.Answer(Rsvp.Declined)).detail?.instance?.rsvp)
    }

    @Test
    fun searchFindsTitlesAndPlaces() {
        val model = granted()
        assertEquals(SearchState(), model.act(Find.Open).search)
        val byPlace = model.act(Find.Query("room 4")).search
        assertEquals(listOf("Design review"), byPlace?.results?.map { it.title }?.distinct())
        val byTitle = model.act(Find.Query("  lisbon ")).search
        assertEquals(listOf("Flight to Lisbon"), byTitle?.results?.map { it.title })
        assertTrue(model.act(Find.Query("")).search?.results?.isEmpty() ?: false)
        assertNull(model.act(Find.Close).search)
    }

    @Test
    fun aChangeOnTheDeviceShowsWithoutAnAction() {
        val model = granted()
        val dentist = model.state.value.event("Dentist")
        kotlinx.coroutines.runBlocking { calendar.delete(dentist, EditScope.AllEvents) }
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(model.state.value.agenda.none { it.title == "Dentist" })
    }

    @Test
    fun anEventThatVanishesClosesItsDetail() {
        val model = granted()
        val dentist = model.state.value.event("Dentist")
        model.act(Pick.Open(dentist))
        kotlinx.coroutines.runBlocking { calendar.delete(dentist, EditScope.AllEvents) }
        shadowOf(Looper.getMainLooper()).idle()
        assertNull(model.state.value.selected)
        assertNull(model.state.value.detail)
    }

    @Test
    fun widgetsAndRemindersOpenTheRightPlace() {
        val model = granted()
        val dentist = model.state.value.event("Dentist")
        val day = model.act(Device.Launch(LaunchRequest.Day(LocalDate.of(2027, 2, 14))))
        assertEquals(LocalDate.of(2027, 2, 14), day.selectedDay)
        val opened = model.act(Device.Launch(LaunchRequest.Event(dentist.eventId, dentist.begin, dentist.end)))
        assertEquals("Dentist", opened.detail?.instance?.title)
        assertEquals(today.plusDays(1), opened.anchor)
        val unknown = model.act(Pick.Close, Device.Launch(LaunchRequest.Event(eventId = 9999, begin = 1, end = 2)))
        assertNull(unknown.selected)
        assertNotNull(model.act(Device.Launch(LaunchRequest.NewEvent)).editor)
    }

    @Test
    fun theViewSurvivesTheProcess() {
        val saved = SavedStateHandle()
        model(saved = saved).act(
            Device.Access(isGranted = true),
            Nav.Mode(ViewMode.Week),
            Nav.Day(LocalDate.of(2027, 1, 20)),
            Nav.Tab(PaneTab.Calendars),
        )
        val restored = model(saved = saved).state.value
        assertEquals(ViewMode.Week, restored.mode)
        assertEquals(LocalDate.of(2027, 1, 20), restored.anchor)
        assertEquals(PaneTab.Calendars, restored.tab)
        assertEquals(today, restored.today)
    }

    @Test
    fun comingBackOnANewDayFollowsTodayOnlyWhenItWasShowing() {
        val following = granted()
        val away = granted().also { it.act(Nav.Day(LocalDate.of(2027, 1, 20))) }
        clock = Clock.fixed(Instant.parse("2026-12-30T07:00:00Z"), ZoneOffset.ofHours(2))
        val moved = following.act(Device.Resume)
        assertEquals(today.plusDays(1), moved.today)
        assertEquals(today.plusDays(1), moved.anchor)
        assertEquals(today.plusDays(1), moved.selectedDay)
        assertEquals(ZoneOffset.ofHours(2), moved.zone)
        val kept = away.act(Device.Resume)
        assertEquals(today.plusDays(1), kept.today)
        assertEquals(LocalDate.of(2027, 1, 20), kept.anchor)
    }

    @Test
    fun aWidgetRequestWaitsForTheCalendars() {
        val model = model()
        val early = model.act(Device.Launch(LaunchRequest.NewEvent))
        assertNull(early.editor)
        assertNull(early.notice)
        val ready = model.act(Device.Access(isGranted = true))
        assertNotNull(ready.editor)
        assertNull(ready.notice)
        // The request ran once: closing the editor does not bring it back.
        assertNull(model.act(Write.Close(isForced = true), Nav.Today).editor)
    }

    @Test
    fun aWidgetRequestIsDroppedWithoutAccess() {
        val model = model()
        model.act(Device.Launch(LaunchRequest.NewEvent), Device.Access(isGranted = false))
        val later = model.act(Device.Access(isGranted = true))
        assertTrue(later.isLoaded)
        assertNull(later.editor)
    }

    @Test
    fun aWidgetRequestWaitsForTheSettings() {
        val family = granted().state.value.calendars.first { it.name == "Family" }
        val model = model(isSettled = false)
        val early = model.act(Device.Access(isGranted = true), Device.Launch(LaunchRequest.NewEvent))
        assertTrue(early.isLoaded)
        assertNull(early.editor)
        // The settings arrive, and the new event goes to the calendar they name.
        settings = Settings(events = EventDefaults(calendarId = family.id))
        model.onSettingsChanged()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(family.id, model.state.value.editor?.draft?.calendarId)
        assertNull(model.act(Write.Close(isForced = true), Nav.Today).editor)
    }

    @Test
    fun aSearchThatEndsLateIsOrderedForTheNewTimeZone() {
        fun event(title: String, begin: Long, isAllDay: Boolean) = EventInstance(
            eventId = begin,
            calendarId = 1,
            title = title,
            location = "",
            begin = begin,
            end = begin + 1,
            isAllDay = isAllDay,
            rsvp = Rsvp.None,
            isRecurring = false,
            organizer = "",
        )
        // Half past eleven at night in UTC is the next morning in Tokyo, the day of the all-day event.
        val late = event("Late", Instant.parse("2026-12-29T23:30:00Z").toEpochMilli(), isAllDay = false)
        val allDay = event("All day", Instant.parse("2026-12-30T00:00:00Z").toEpochMilli(), isAllDay = true)
        val gate = CompletableDeferred<Unit>()
        val searches = AtomicInteger()
        val slow = object : CalendarRepository by calendar {
            override suspend fun instances(range: TimeRange, query: String): List<EventInstance> {
                // Only the first search is held open.
                if (query.isNotEmpty() && searches.incrementAndGet() == 1) gate.await()
                return if (query.isEmpty()) calendar.instances(range, query) else listOf(allDay, late)
            }
        }
        val model = granted(slow)
        assertEquals(emptyList<EventInstance>(), model.act(Find.Open, Find.Query("a")).search?.results)
        clock = Clock.fixed(clock.instant(), ZoneId.of("Asia/Tokyo"))
        // Coming back in Tokyo searches again, and that search finishes first.
        assertEquals(listOf(allDay, late), model.act(Device.Resume).search?.results)
        gate.complete(Unit)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(2, searches.get())
        assertEquals(listOf(allDay, late), model.state.value.search?.results)
    }

    // Counts whole reads of the calendars and lets a test hold a write open.
    private inner class Watched(val gate: CompletableDeferred<Unit> = CompletableDeferred(Unit)) :
        CalendarRepository by calendar {
        val reads = AtomicInteger()
        val ranges = CopyOnWriteArrayList<TimeRange>()

        override suspend fun calendars(): List<CalendarInfo> {
            reads.incrementAndGet()
            return calendar.calendars()
        }

        override suspend fun instances(range: TimeRange, query: String): List<EventInstance> {
            ranges += range
            return calendar.instances(range, query)
        }

        override suspend fun save(draft: EventDraft, target: EditTarget?): Boolean {
            gate.await()
            return calendar.save(draft, target)
        }

        override suspend fun delete(instance: EventInstance, scope: EditScope): Boolean {
            gate.await()
            return calendar.delete(instance, scope)
        }
    }

    @Test
    fun typingDoesNotReadTheCalendarsAgain() {
        val watched = Watched()
        val model = granted(watched)
        model.act(Write.New())
        val before = watched.reads.get()
        model.act(Write.Change { it.copy(title = "P") }, Write.Change { it.copy(title = "Pi") })
        model.act(Write.Close(isForced = true), Find.Open, Find.Query("d"), Find.Query("de"), Find.Close)
        assertEquals(before, watched.reads.get())
        // Moving the view still does.
        model.act(Nav.Step(isForward = true))
        assertEquals(before + 1, watched.reads.get())
    }

    @Test
    fun aSearchFollowsAChangeOnTheDevice() {
        val model = granted()
        val found = model.act(Find.Open, Find.Query("dentist")).search?.results.orEmpty()
        assertEquals(listOf("Dentist"), found.map { it.title })
        kotlinx.coroutines.runBlocking { calendar.delete(found.first(), EditScope.AllEvents) }
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(SearchState(query = "dentist"), model.state.value.search)
    }

    @Test
    fun aDeleteLeavesAnEventOpenedMeanwhileAlone() {
        val watched = Watched(CompletableDeferred())
        val model = granted(watched)
        val dentist = model.state.value.event("Dentist")
        val flight = model.state.value.event("Flight to Lisbon")
        model.act(Pick.Open(dentist), Pick.Delete, Pick.Confirm(), Pick.Open(flight))
        watched.gate.complete(Unit)
        shadowOf(Looper.getMainLooper()).idle()
        val state = model.state.value
        assertEquals("Flight to Lisbon", state.selected?.title)
        assertEquals("Flight to Lisbon", state.detail?.instance?.title)
        assertTrue(state.agenda.none { it.title == "Dentist" })
    }

    @Test
    fun nothingChangesAnEventWhileItIsBeingStored() {
        val watched = Watched(CompletableDeferred())
        val model = granted(watched)
        val saving = model.act(Write.New(), Write.Change { it.copy(title = "Picnic") }, Write.Save)
        assertTrue(saving.editor?.isSaving ?: false)
        val meanwhile = model.act(
            Write.Change { it.copy(title = "Lost edit") },
            Write.Close(isForced = true),
            Write.New(),
        )
        assertEquals("Picnic", meanwhile.editor?.draft?.title)
        assertTrue(meanwhile.editor?.isSaving ?: false)
        watched.gate.complete(Unit)
        shadowOf(Looper.getMainLooper()).idle()
        val state = model.state.value
        assertNull(state.editor)
        assertTrue(state.agenda.any { it.title == "Picnic" })
        assertTrue(state.agenda.none { it.title == "Lost edit" })
    }

    @Test
    fun aListIsFilledWithWhatTheSettingsShow() {
        val begin = clock.millis() + 3_600_000L
        fun event(id: Long, calendarId: Long, rsvp: Rsvp) = EventInstance(
            eventId = id,
            calendarId = calendarId,
            title = "Event $id",
            location = "",
            begin = begin + id,
            end = begin + id + 1,
            isAllDay = false,
            rsvp = rsvp,
            isRecurring = false,
            organizer = "",
        )
        // More hidden and declined events than a list holds come before the ones to show.
        val hidden = (1L..LIST_LIMIT).map { event(it, calendarId = 3, rsvp = Rsvp.Invited) }
        val declined = (LIST_LIMIT + 1L..2 * LIST_LIMIT).map { event(it, calendarId = 1, rsvp = Rsvp.Declined) }
        val shown = (1L..3L).map { event(2 * LIST_LIMIT + it, calendarId = 1, rsvp = Rsvp.Invited) }
        val crowded = object : CalendarRepository by calendar {
            override suspend fun instances(range: TimeRange, query: String) = hidden + declined + shown
        }
        settings = Settings(view = ViewOptions(isDeclinedShown = false), hidden = setOf(3L))
        val state = granted(crowded).state.value
        assertEquals(shown, state.agenda)
        assertEquals(shown, state.invites)
    }

    @Test
    fun aNewDefaultViewReadsItsOwnRange() {
        val watched = Watched()
        val model = granted(watched)
        val year = dayRange(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), ZoneOffset.UTC)
        assertFalse(year in watched.ranges)
        settings = Settings(view = ViewOptions(defaultView = ViewMode.Year))
        model.onSettingsChanged()
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(year in watched.ranges)
    }

    @Test
    fun aSettingChangedBackDuringAReadIsReadAgain() {
        var gate = CompletableDeferred(Unit)
        val ranges = CopyOnWriteArrayList<TimeRange>()
        val slow = object : CalendarRepository by calendar {
            override suspend fun instances(range: TimeRange, query: String): List<EventInstance> {
                ranges += range
                gate.await()
                return calendar.instances(range, query)
            }
        }
        settings = Settings(view = ViewOptions(defaultView = ViewMode.Year))
        val model = granted(slow)
        gate = CompletableDeferred()
        settings = Settings(view = ViewOptions(defaultView = ViewMode.Month))
        model.onSettingsChanged()
        shadowOf(Looper.getMainLooper()).idle()
        ranges.clear()
        settings = Settings(view = ViewOptions(defaultView = ViewMode.Year))
        model.onSettingsChanged()
        gate.complete(Unit)
        shadowOf(Looper.getMainLooper()).idle()
        val year = dayRange(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), ZoneOffset.UTC)
        assertTrue(year in ranges)
        // Month view extends into Jan 2027, whereas the 2026 Year range stops on Dec 31 (excluding Flight to Lisbon).
        assertTrue(model.state.value.events.none { it.title == "Flight to Lisbon" })
    }

    @Test
    fun aLoadKeepsOneSettingsSnapshotAcrossSuspensions() {
        val gate = CompletableDeferred<Unit>()
        val ranges = CopyOnWriteArrayList<TimeRange>()
        var flip = false
        val slow = object : CalendarRepository by calendar {
            override suspend fun calendars(): List<CalendarInfo> {
                if (flip) gate.await()
                return calendar.calendars()
            }

            override suspend fun instances(range: TimeRange, query: String): List<EventInstance> {
                ranges += range
                return calendar.instances(range, query)
            }
        }
        settings = Settings(view = ViewOptions(defaultView = ViewMode.Year))
        val model = granted(slow)
        ranges.clear()
        flip = true
        model.act(Device.Resume)
        // Settings transiently flip while calendars() is suspended, then conflate back without onSettingsChanged().
        settings = Settings(view = ViewOptions(defaultView = ViewMode.Month), hidden = setOf(1L, 2L))
        gate.complete(Unit)
        shadowOf(Looper.getMainLooper()).idle()
        settings = Settings(view = ViewOptions(defaultView = ViewMode.Year))
        val year = dayRange(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), ZoneOffset.UTC)
        assertTrue("queried range matches the snapshot taken at load start", year in ranges)
        assertTrue("agenda filtering matches the same snapshot", model.state.value.agenda.isNotEmpty())
    }

    @Test
    fun aSearchLeavesOutHiddenCalendarsBeforeItIsCut() {
        val shown = granted().state.value.event("Dentist")
        val hidden = List(LIST_LIMIT) { shown.copy(eventId = 1000L + it, calendarId = 99) }
        val crowded = object : CalendarRepository by calendar {
            override suspend fun instances(range: TimeRange, query: String): List<EventInstance> =
                if (query.isBlank()) calendar.instances(range) else hidden + shown
        }
        settings = Settings(hidden = setOf(99L))
        val model = granted(crowded)
        assertEquals(listOf(shown), model.act(Find.Open, Find.Query("dentist")).search?.results)
        settings = Settings(hidden = setOf(99L, shown.calendarId))
        model.onSettingsChanged()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(emptyList<EventInstance>(), model.state.value.search?.results)
    }

    @Test
    fun askingForANewEventKeepsTheOneBeingWritten() {
        val model = granted()
        model.act(Write.New(), Write.Change { it.copy(title = "Draft") })
        assertEquals("Draft", model.act(Device.Launch(LaunchRequest.NewEvent)).editor?.draft?.title)
    }

    @Test
    fun aNewEventStartsFromTheTimeItIsAskedFor() {
        val model = granted()
        clock = Clock.fixed(Instant.parse("2026-12-29T13:40:00Z"), ZoneOffset.UTC)
        assertEquals(LocalDateTime.of(2026, 12, 29, 14, 0), model.act(Write.New()).editor?.draft?.start)
    }

    @Test
    fun aFailureIsForgottenOnTheNextTryAndWhenTheEditorCloses() {
        val gate = CompletableDeferred<Unit>()
        var tries = 0
        val failing = object : CalendarRepository by calendar {
            override suspend fun save(draft: EventDraft, target: EditTarget?): Boolean {
                if (tries++ > 0) gate.await()
                return false
            }
        }
        val model = granted(failing)
        model.act(Write.New(), Write.Change { it.copy(title = "Picnic") }, Write.Save)
        assertEquals(Notice.SaveFailed, model.state.value.notice)
        assertNull(model.act(Write.Save).notice)
        gate.complete(Unit)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(Notice.SaveFailed, model.state.value.notice)
        val closed = model.act(Write.Close(), Pick.Confirm())
        assertNull(closed.editor)
        assertNull(closed.notice)
    }

    @Test
    fun everyChangeToAnEventIsReportedForTheWidgets() {
        val model = granted()
        model.act(Write.New(), Write.Change { it.copy(title = "Picnic") })
        assertEquals(0, writes)
        model.act(Write.Save)
        assertEquals(1, writes)
        model.act(Pick.Open(model.state.value.event("Picnic")), Pick.Delete, Pick.Confirm())
        assertEquals(2, writes)
        model.act(Pick.Open(model.state.value.event("Book club")), Pick.Answer(Rsvp.Accepted))
        assertEquals(3, writes)
    }

    @Test
    fun displayOnlySettingsAndTabsDoNotReloadCalendars() {
        val watched = Watched()
        val model = granted(watched)
        val before = watched.reads.get()
        model.onSettingsChanged()
        shadowOf(Looper.getMainLooper()).idle()
        settings = Settings(view = ViewOptions(timeFormat = TimeFormat.TwentyFour))
        model.onSettingsChanged()
        shadowOf(Looper.getMainLooper()).idle()
        val dentist = model.state.value.event("Dentist")
        model.act(Nav.Tab(PaneTab.Calendars), Nav.Tab(PaneTab.Agenda), Pick.Open(dentist, isRevealed = false))
        assertEquals(before, watched.reads.get())
        // Changing hidden calendars still reloads.
        settings = settings.copy(hidden = setOf(2L))
        model.onSettingsChanged()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(before + 1, watched.reads.get())
    }

    @Test
    fun finishedEventsLeaveTheAgendaWithoutReadingTheCalendars() {
        val watched = Watched()
        val model = granted(watched)
        val before = watched.reads.get()
        val first = model.state.value.agenda.first { !it.isAllDay }
        val second = model.state.value.agenda.first { !it.isAllDay && it.end > first.end }
        clock = Clock.fixed(Instant.ofEpochMilli(first.end), ZoneOffset.UTC)
        val switched = model.act(Nav.Tab(PaneTab.Calendars))
        assertEquals(first.end, switched.now)
        assertFalse(first in switched.agenda)
        assertTrue(second in switched.agenda)
        clock = Clock.fixed(Instant.ofEpochMilli(second.end), ZoneOffset.UTC)
        assertFalse(second in model.act(Pick.Open(second, isRevealed = false)).agenda)
        assertEquals(before, watched.reads.get())
    }

    @Test
    fun closingDetailSearchOrEditorDropsFinishedEventsWithoutReading() {
        clock = Clock.fixed(Instant.parse("2026-12-29T09:00:00Z"), ZoneOffset.UTC)
        val watched = Watched()
        val model = granted(watched)
        val before = watched.reads.get()
        val tomorrow = Instant.parse("2026-12-30T00:00:00Z").toEpochMilli()
        val timed = model.state.value.agenda.filter { !it.isAllDay && it.end < tomorrow }
        val first = timed[0]
        val second = timed.first { it.end > first.end }
        val third = timed.first { it.end > second.end }
        // Leaving detail open until an event ends drops it on Back (Pick.Close).
        model.act(Pick.Open(first, isRevealed = false))
        clock = Clock.fixed(Instant.ofEpochMilli(first.end), ZoneOffset.UTC)
        assertFalse(first in model.act(Pick.Close).agenda)
        // Closing Search drops newly finished events without a reload.
        model.act(Find.Open)
        clock = Clock.fixed(Instant.ofEpochMilli(second.end), ZoneOffset.UTC)
        assertFalse(second in model.act(Find.Close).agenda)
        // Discarding an edited draft also drops newly finished events without a reload.
        model.act(Write.New(), Write.Change { it.copy(title = "Temp") })
        clock = Clock.fixed(Instant.ofEpochMilli(third.end), ZoneOffset.UTC)
        assertFalse(third in model.act(Write.Close(), Pick.Confirm()).agenda)
        assertEquals(before, watched.reads.get())
    }

    @Test
    fun finishedInvitationsLeaveAndBackfillWithoutReading() {
        val start = clock.millis() + 60_000L
        fun invite(id: Long, offsetMinutes: Long, lengthMinutes: Long = 1L) = EventInstance(
            eventId = id,
            calendarId = 1,
            title = "Invite $id",
            location = "",
            begin = start + offsetMinutes * 60_000L,
            end = start + (offsetMinutes + lengthMinutes) * 60_000L,
            isAllDay = false,
            rsvp = Rsvp.Invited,
            isRecurring = false,
            organizer = "",
        )
        // Event 1 repeats soon after; events 2..(LIST_LIMIT + 1) fill past the limit so the last one can backfill.
        val firstEnded = invite(id = 1L, offsetMinutes = 0L)
        val firstNext = invite(id = 1L, offsetMinutes = 5L)
        val secondEnded = invite(id = 2L, offsetMinutes = 1L)
        val rest = (3L..LIST_LIMIT + 1L).map { id -> invite(id = id, offsetMinutes = id + 10L) }
        val pool = listOf(firstEnded, firstNext, secondEnded) + rest
        val watched = Watched()
        val crowded = object : CalendarRepository by watched {
            override suspend fun instances(range: TimeRange, query: String) = pool
        }
        val model = granted(crowded)
        val before = watched.reads.get()
        assertEquals(LIST_LIMIT, model.state.value.invites.size)
        assertEquals(firstEnded, model.state.value.invites.first())

        // Once the first occurrence of event 1 ends, its next occurrence stays in the inbox.
        clock = Clock.fixed(Instant.ofEpochMilli(firstEnded.end), ZoneOffset.UTC)
        val afterFirst = model.act(Nav.Tab(PaneTab.Invites))
        assertTrue(firstNext in afterFirst.invites)
        assertFalse(firstEnded in afterFirst.invites)

        // Once event 2 ends, the (LIST_LIMIT + 1)th invitation moves up into its place.
        clock = Clock.fixed(Instant.ofEpochMilli(secondEnded.end), ZoneOffset.UTC)
        val afterSecond = model.act(Nav.Tab(PaneTab.Agenda))
        assertFalse(secondEnded in afterSecond.invites)
        assertEquals(LIST_LIMIT, afterSecond.invites.size)
        assertTrue(rest.last() in afterSecond.invites)
        assertEquals(before, watched.reads.get())
    }

    // An all-day invitation for 29 December, in storage that answers a read with what overlaps the range it is given.
    private val allDayInvite = EventInstance(
        eventId = 1,
        calendarId = 1,
        title = "Offsite",
        location = "",
        begin = Instant.parse("2026-12-29T00:00:00Z").toEpochMilli(),
        end = Instant.parse("2026-12-30T00:00:00Z").toEpochMilli(),
        isAllDay = true,
        rsvp = Rsvp.Invited,
        isRecurring = false,
        organizer = "",
    )

    private inner class AllDayInvite(watched: Watched) : CalendarRepository by watched {
        override suspend fun instances(range: TimeRange, query: String): List<EventInstance> =
            listOf(allDayInvite).filter { it.begin < range.end && it.end > range.begin }
    }

    private fun clockAt(text: String, zone: String): Clock =
        LocalDateTime.parse(text).atZone(ZoneId.of(zone)).run { Clock.fixed(toInstant(), this.zone) }

    @Test
    fun anAllDayInvitationStaysUntilTheLocalDayIsOver() {
        // The day ends at midnight UTC in storage, which is four in the afternoon in Los Angeles.
        val zone = "America/Los_Angeles"
        clock = clockAt("2026-12-29T15:55:00", zone)
        val watched = Watched()
        val model = granted(AllDayInvite(watched))
        assertEquals(listOf(allDayInvite), model.state.value.invites)
        val before = watched.reads.get()
        clock = clockAt("2026-12-29T16:05:00", zone)
        assertEquals(listOf(allDayInvite), model.act(Nav.Tab(PaneTab.Invites)).invites)
        assertEquals(before, watched.reads.get())
        // Reading the calendars again finds it too.
        assertEquals(listOf(allDayInvite), model.act(Device.Resume).invites)
        assertEquals(before + 1, watched.reads.get())
        clock = clockAt("2026-12-30T00:00:00", zone)
        assertEquals(emptyList<EventInstance>(), model.act(Nav.Tab(PaneTab.Agenda)).invites)
    }

    @Test
    fun anAllDayInvitationLeavesOnceTheLocalDayIsOver() {
        // Midnight UTC is nine in the morning of the next day in Tokyo.
        clock = clockAt("2026-12-29T23:55:00", "Asia/Tokyo")
        val model = granted(AllDayInvite(Watched()))
        assertEquals(listOf(allDayInvite), model.state.value.invites)
        clock = clockAt("2026-12-30T00:05:00", "Asia/Tokyo")
        assertEquals(emptyList<EventInstance>(), model.act(Device.Resume).invites)
    }

    @Test
    fun crossingMidnightOrChangingZoneReloadsOnTabOrClose() {
        val watched = Watched()
        val model = granted(watched)
        val before = watched.reads.get()
        clock = Clock.fixed(Instant.parse("2026-12-30T01:00:00Z"), ZoneOffset.UTC)
        val nextDay = model.act(Nav.Tab(PaneTab.Calendars))
        assertEquals(today.plusDays(1), nextDay.today)
        assertEquals(today.plusDays(1), nextDay.anchor)
        assertEquals(today.plusDays(1), nextDay.selectedDay)
        assertEquals(before + 1, watched.reads.get())

        val dentist = nextDay.event("Dentist")
        model.act(Pick.Open(dentist, isRevealed = false))
        clock = Clock.fixed(Instant.parse("2026-12-30T01:05:00Z"), ZoneId.of("Asia/Tokyo"))
        val zoned = model.act(Pick.Close)
        assertEquals(ZoneId.of("Asia/Tokyo"), zoned.zone)
        assertEquals(before + 2, watched.reads.get())
    }

    @Test
    fun aNoOpTabTapLeavesStateUnchangedWhenNothingFinished() {
        val model = granted()
        val before = model.state.value
        clock = Clock.fixed(clock.instant().plusSeconds(1), ZoneOffset.UTC)
        val after = model.act(Nav.Tab(PaneTab.Agenda))
        assertTrue(before === after)
    }

    @Test
    fun laterEventsTakeThePlaceOfFinishedOnes() {
        val dentist = granted().state.value.event("Dentist")
        val begin = clock.millis()
        val many = List(LIST_LIMIT + 1) { dentist.copy(eventId = 1000L + it, begin = begin, end = begin + 1 + it) }
        val crowded = object : CalendarRepository by calendar {
            override suspend fun instances(range: TimeRange, query: String) = many
        }
        val model = granted(crowded)
        assertEquals(many.dropLast(1), model.state.value.agenda)
        clock = Clock.fixed(Instant.ofEpochMilli(many.first().end), ZoneOffset.UTC)
        assertEquals(many.drop(1), model.act(Nav.Tab(PaneTab.Calendars)).agenda)
    }

    @Test
    fun anotherDaysAgendaKeepsItsEarlierEvents() {
        val model = granted()
        val earlier = model.act(Nav.Day(today.minusDays(1))).agenda
        assertTrue(earlier.isNotEmpty())
        assertEquals(earlier, model.act(Nav.Tab(PaneTab.Calendars)).agenda)
    }

    @Test
    fun invitationsAreOrderedBeforeTheLimitCutsThem() {
        val begin = clock.millis() + 3_600_000L
        val ordered = (1L..LIST_LIMIT + 5L).map { id ->
            EventInstance(
                eventId = id,
                calendarId = 1,
                title = "Invite $id",
                location = "",
                begin = begin + id * 60_000L,
                end = begin + (id + 1) * 60_000L,
                isAllDay = false,
                rsvp = Rsvp.Invited,
                isRecurring = false,
                organizer = "",
            )
        }
        val reversed = object : CalendarRepository by calendar {
            override suspend fun instances(range: TimeRange, query: String) = ordered.reversed()
        }
        val invites = granted(reversed).state.value.invites
        assertEquals(LIST_LIMIT, invites.size)
        assertEquals(ordered.take(LIST_LIMIT).map { it.eventId }, invites.map { it.eventId })
    }
}
