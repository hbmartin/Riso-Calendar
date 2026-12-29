package me.haroldmartin.risocalendar.calendar

import me.haroldmartin.risocalendar.LaunchRequest
import me.haroldmartin.risocalendar.data.EditScope
import me.haroldmartin.risocalendar.data.EventDraft
import me.haroldmartin.risocalendar.data.EventInstance
import me.haroldmartin.risocalendar.data.Rsvp
import me.haroldmartin.risocalendar.settings.ViewMode
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

/** Everything a person or the device can ask of the calendar screen. */
internal sealed interface CalendarAction

/** Moves around the calendar view and the side pane. */
internal sealed interface Nav : CalendarAction {
    data class Step(val isForward: Boolean) : Nav

    data object Today : Nav

    data class Mode(val mode: ViewMode) : Nav

    data class Day(val date: LocalDate) : Nav

    data class Month(val month: YearMonth) : Nav

    data class Tab(val tab: PaneTab) : Nav
}

/** Works with one event. Revealing an event also turns the calendar view to it. */
internal sealed interface Pick : CalendarAction {
    data class Open(val instance: EventInstance, val isRevealed: Boolean = true) : Pick

    data object Close : Pick

    data class Answer(val rsvp: Rsvp) : Pick

    data object Edit : Pick

    data object Delete : Pick

    /** Answers the open prompt. The scope matters only for repeating events. */
    data class Confirm(val scope: EditScope = EditScope.AllEvents) : Pick

    /** Closes the open prompt or notice without doing anything. */
    data object Dismiss : Pick
}

/** Searches event titles, places and descriptions. */
internal sealed interface Find : CalendarAction {
    data object Open : Find

    data class Query(val text: String) : Find

    data object Close : Find
}

/** Drives the event editor. A null start means the next sensible time on the selected day. */
internal sealed interface Write : CalendarAction {
    data class New(val start: LocalDateTime? = null) : Write

    data class Change(val edit: (EventDraft) -> EventDraft) : Write

    data object Save : Write

    data class Close(val isForced: Boolean = false) : Write
}

/** Comes from Android rather than from a tap inside the screen. */
internal sealed interface Device : CalendarAction {
    data class Access(val isGranted: Boolean) : Device

    data object Resume : Device

    data object Sync : Device

    data class Launch(val request: LaunchRequest) : Device
}
