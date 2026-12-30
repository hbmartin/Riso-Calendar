package me.haroldmartin.risocalendar.calendar

import me.haroldmartin.risocalendar.data.TimeRange
import me.haroldmartin.risocalendar.data.dayRange
import me.haroldmartin.risocalendar.settings.ViewMode
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

private const val GRID_LEAD_DAYS = 7L
private const val GRID_TAIL_DAYS = 14L
private const val AGENDA_DAYS = 30L
private const val INVITE_DAYS = 120L
private const val SEARCH_PAST_DAYS = 60L
private const val SEARCH_AHEAD_DAYS = 400L

/** The most rows a list in the side pane holds. */
internal const val LIST_LIMIT = 60

private fun LocalDate.stepped(mode: ViewMode, isForward: Boolean): LocalDate {
    val amount = if (isForward) 1L else -1L
    return when (mode) {
        ViewMode.Week -> plusWeeks(amount)
        ViewMode.Month -> plusMonths(amount)
        ViewMode.Year -> plusYears(amount)
    }
}

/** Applies a navigation action while the calendar view shows [mode]. */
internal fun CalendarState.navigate(action: Nav, mode: ViewMode): CalendarState = when (action) {
    is Nav.Step -> copy(anchor = anchor.stepped(mode, action.isForward))
    Nav.Today -> copy(anchor = today, selectedDay = today)
    is Nav.Mode -> copy(mode = action.mode)
    is Nav.Day -> copy(anchor = action.date, selectedDay = action.date)
    is Nav.Month -> copy(mode = ViewMode.Month, anchor = action.month.dayToShow(today))
    is Nav.Tab -> copy(tab = action.tab)
}

private fun YearMonth.dayToShow(today: LocalDate): LocalDate = if (YearMonth.from(today) == this) today else atDay(1)

/** Carries the view over to a new day or time zone, following today when the view was showing today. */
internal fun CalendarState.movedTo(day: LocalDate, zone: ZoneId): CalendarState = copy(
    today = day,
    zone = zone,
    anchor = if (anchor == today) day else anchor,
    selectedDay = if (selectedDay == today) day else selectedDay,
)

/** The time the calendar view needs events for, with room for the partial weeks around a month. */
internal fun CalendarState.viewRange(mode: ViewMode): TimeRange = when (mode) {
    ViewMode.Year -> {
        dayRange(anchor.withDayOfYear(1), anchor.withDayOfYear(anchor.lengthOfYear()), zone)
    }
    ViewMode.Week, ViewMode.Month -> {
        val month = YearMonth.from(anchor)
        dayRange(month.atDay(1).minusDays(GRID_LEAD_DAYS), month.atEndOfMonth().plusDays(GRID_TAIL_DAYS), zone)
    }
}

/** The time the agenda covers, from the selected day on. */
internal fun CalendarState.agendaRange(): TimeRange = dayRange(selectedDay, selectedDay.plusDays(AGENDA_DAYS), zone)

/** The time in which unanswered invitations are still worth showing, from the whole of the day at [now] on. */
internal fun CalendarState.inviteRange(now: Long): TimeRange {
    val day = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    return dayRange(day, day.plusDays(INVITE_DAYS), zone)
}

/** The time a search looks through. */
internal fun CalendarState.searchRange(): TimeRange =
    dayRange(today.minusDays(SEARCH_PAST_DAYS), today.plusDays(SEARCH_AHEAD_DAYS), zone)
