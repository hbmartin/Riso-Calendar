package me.haroldmartin.risocalendar.calendar

import me.haroldmartin.risocalendar.data.CalendarInfo
import me.haroldmartin.risocalendar.data.EventDetail
import me.haroldmartin.risocalendar.data.EventInstance
import me.haroldmartin.risocalendar.editor.EditorState
import me.haroldmartin.risocalendar.settings.ViewMode
import java.time.LocalDate
import java.time.ZoneId

/** Whether the app may read the device's calendars. Unknown until the activity has checked. */
internal enum class Access { Unknown, Denied, Granted }

/** What the side pane lists when no event is open. */
internal enum class PaneTab { Agenda, Calendars, Invites }

/** Something that went wrong and stays on screen until dismissed. */
internal enum class Notice { NoCalendar, SaveFailed, DeleteFailed, AnswerFailed }

/** A question that must be answered before an action goes ahead. */
internal sealed interface Prompt {
    /** Which occurrences of a repeating event an edit applies to. */
    data object EditScope : Prompt

    /** Confirms a deletion, and for a repeating event asks which occurrences go. */
    data class Delete(val isRecurring: Boolean) : Prompt

    /** Confirms closing the editor with unsaved changes. */
    data object Discard : Prompt
}

/** An open search and what it has found so far. */
internal data class SearchState(val query: String = "", val results: List<EventInstance> = emptyList())

/**
 * Everything the calendar screen shows. The anchor is the day the calendar view is turned to, the selected day is
 * the one the agenda starts from, and a null mode means the view chosen in the settings. The events are
 * unfiltered and the screen hides what the settings ask it to. The agenda and the invites already leave that out,
 * so their length limit counts only what is shown. The agenda's candidates are all it was picked from, before that
 * limit.
 */
internal data class CalendarState(
    val today: LocalDate,
    val zone: ZoneId,
    val now: Long,
    val access: Access = Access.Unknown,
    val mode: ViewMode? = null,
    val anchor: LocalDate = today,
    val selectedDay: LocalDate = today,
    val tab: PaneTab = PaneTab.Agenda,
    val calendars: List<CalendarInfo> = emptyList(),
    val events: List<EventInstance> = emptyList(),
    val agenda: List<EventInstance> = emptyList(),
    val agendaCandidates: List<EventInstance> = emptyList(),
    val invites: List<EventInstance> = emptyList(),
    val selected: EventInstance? = null,
    val detail: EventDetail? = null,
    val search: SearchState? = null,
    val editor: EditorState? = null,
    val prompt: Prompt? = null,
    val notice: Notice? = null,
    val isLoaded: Boolean = false,
)

/** Fresh data from the device, read at [now]. */
internal data class Loaded(
    val calendars: List<CalendarInfo>,
    val events: List<EventInstance>,
    val agenda: List<EventInstance>,
    val invites: List<EventInstance>,
    val now: Long,
)
