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
import me.haroldmartin.risocalendar.diagnostics.SampleCalendar
import me.haroldmartin.risocalendar.editor.Problem
import me.haroldmartin.risocalendar.editor.problems
import me.haroldmartin.risocalendar.settings.EventDefaults
import me.haroldmartin.risocalendar.settings.Settings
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
import java.time.ZoneOffset

@RunWith(AndroidJUnit4::class)
class CalendarModelTest {
    private val today = LocalDate.of(2026, 12, 29)
    private var clock: Clock = Clock.fixed(Instant.parse("2026-12-29T10:10:00Z"), ZoneOffset.UTC)
    private var settings = Settings()
    private val calendar = SampleCalendar(clock)

    private fun model(
        repository: CalendarRepository = calendar,
        saved: SavedStateHandle = SavedStateHandle(),
    ) = CalendarModel(repository = repository, settings = { settings }, clock = { clock }, saved = saved)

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
}
