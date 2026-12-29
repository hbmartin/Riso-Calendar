package me.haroldmartin.risocalendar.calendar

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import me.haroldmartin.riso.RisoPaletteColor
import me.haroldmartin.risocalendar.data.EventInstance
import me.haroldmartin.risocalendar.data.firstDay
import me.haroldmartin.risocalendar.data.lastDay
import me.haroldmartin.risocalendar.data.weekOf
import me.haroldmartin.risocalendar.settings.Settings
import me.haroldmartin.risocalendar.settings.ViewMode
import me.haroldmartin.risocalendar.settings.colorOf
import me.haroldmartin.risocalendar.settings.toDay
import me.haroldmartin.risocalendar.settings.visible
import me.haroldmartin.risocalendar.ui.CalendarLook
import me.haroldmartin.risocalendar.ui.Formats
import me.haroldmartin.risocalendar.ui.formats
import me.haroldmartin.risocalendar.ui.is24Hour
import me.haroldmartin.risocalendar.ui.look
import me.haroldmartin.risocalendar.ui.span
import java.time.DayOfWeek
import java.time.LocalDate

/**
 * Everything the calendar screen draws, worked out once from the state and the settings: the view in use, the
 * first day of the week, the events the user wants to see and how each calendar looks.
 */
internal data class Board(
    val state: CalendarState,
    val settings: Settings,
    val mode: ViewMode,
    val weekStart: DayOfWeek,
    val formats: Formats,
    val events: List<EventInstance>,
    val agenda: List<EventInstance>,
    val invites: List<EventInstance>,
    val looks: Map<Long, CalendarLook>,
)

private val UNKNOWN_LOOK = RisoPaletteColor.Black.look(name = "")

/** Builds the board for [state] under [settings]. */
internal fun board(state: CalendarState, settings: Settings, formats: Formats): Board = Board(
    state = state,
    settings = settings,
    mode = state.mode ?: settings.view.defaultView,
    weekStart = settings.view.weekStart.toDay(formats.locale),
    formats = formats,
    events = settings.visible(state.events),
    agenda = settings.visible(state.agenda),
    invites = state.invites.filter { it.calendarId !in settings.hidden },
    looks = state.calendars.associate { it.id to settings.colorOf(it).look(it.name) },
)

/** Remembers the board until the state, the settings or the device's locale and clock style change. */
@Composable
internal fun rememberBoard(state: CalendarState, settings: Settings): Board {
    val context = LocalContext.current
    val locale = LocalLocale.current.platformLocale
    val is24Hour = settings.view.timeFormat.is24Hour(context)
    val formats = remember(locale, is24Hour) { formats(locale, is24Hour) }
    return remember(state, settings, formats) { board(state, settings, formats) }
}

/** How the calendar that holds [event] looks. */
internal fun Board.look(event: EventInstance): CalendarLook = looks[event.calendarId] ?: UNKNOWN_LOOK

/** Whether [event] is the one open in the side pane. */
internal fun Board.isOpen(event: EventInstance): Boolean =
    state.selected?.let { it.eventId == event.eventId && it.begin == event.begin } == true

/** The visible events on each day from [first] to [last]. An event that spans days appears on each of them. */
internal fun Board.eventsByDay(first: LocalDate, last: LocalDate): Map<LocalDate, List<EventInstance>> = events
    .asSequence()
    .flatMap { event ->
        val from = maxOf(event.firstDay(state.zone), first)
        val to = minOf(event.lastDay(state.zone), last)
        generateSequence(from) { it.plusDays(1) }.takeWhile { it <= to }.map { it to event }
    }
    .groupBy({ it.first }, { it.second })

/** The name of the period the calendar view shows. */
internal fun Board.periodTitle(): String = when (mode) {
    ViewMode.Month -> {
        formats.month.format(state.anchor)
    }
    ViewMode.Year -> {
        state.anchor.year.toString()
    }
    ViewMode.Week -> {
        val days = weekOf(state.anchor, weekStart)
        formats.span(days.firstOrNull() ?: state.anchor, days.lastOrNull() ?: state.anchor)
    }
}
