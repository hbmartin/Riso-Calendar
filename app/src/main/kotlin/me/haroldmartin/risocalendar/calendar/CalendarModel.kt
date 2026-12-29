package me.haroldmartin.risocalendar.calendar

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import me.haroldmartin.risocalendar.LaunchRequest
import me.haroldmartin.risocalendar.data.CalendarRepository
import me.haroldmartin.risocalendar.data.TimeRange
import me.haroldmartin.risocalendar.settings.Settings
import me.haroldmartin.risocalendar.settings.ViewMode
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val KEY_MODE = "mode"
private const val KEY_ANCHOR = "anchor"
private const val KEY_TAB = "tab"

private fun SavedStateHandle.restore(clock: Clock): CalendarState {
    val today = LocalDate.now(clock)
    return CalendarState(
        today = today,
        zone = clock.zone,
        now = clock.millis(),
        mode = ViewMode.entries.find { it.name == get<String>(KEY_MODE) },
        anchor = get<Long>(KEY_ANCHOR)?.let(LocalDate::ofEpochDay) ?: today,
        tab = PaneTab.entries.find { it.name == get<String>(KEY_TAB) } ?: PaneTab.Agenda,
    )
}

/**
 * Owns the calendar screen's state. It reloads whenever the view moves or the device reports a change to its
 * calendars, and never on a timer. The clock is asked afresh each time so a new time zone takes effect on resume.
 */
internal class CalendarModel(
    private val repository: CalendarRepository,
    private val settings: () -> Settings,
    private val clock: () -> Clock = Clock::systemDefaultZone,
    private val saved: SavedStateHandle = SavedStateHandle(),
) : ViewModel() {
    private val current = MutableStateFlow(saved.restore(clock()))
    val state = current.asStateFlow()
    private val loads = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    private val queries = MutableStateFlow("")
    private val desk = EventDesk(
        current = current,
        links = DeskLinks(repository, viewModelScope, settings) { loads.tryEmit(Unit) },
    )

    init {
        viewModelScope.launch { loads.collectLatest { load() } }
        viewModelScope.launch {
            current.map { it.access == Access.Granted }.distinctUntilChanged().collectLatest { isGranted ->
                if (isGranted) {
                    loads.emit(Unit)
                    repository.changes.collect { loads.emit(Unit) }
                }
            }
        }
        viewModelScope.launch {
            queries.collectLatest { query ->
                val range = current.value.searchRange()
                val found = if (query.isBlank()) emptyList() else repository.instances(range, query.trim())
                val zone = current.value.zone
                current.update { it.copy(search = it.search?.copy(results = found.inOrder(zone).take(LIST_LIMIT))) }
            }
        }
    }

    private fun mode(): ViewMode = current.value.mode ?: settings().view.defaultView

    fun onAction(action: CalendarAction) {
        when (action) {
            is Nav -> {
                val mode = mode()
                current.update { it.navigate(action, mode) }
                saved[KEY_MODE] = current.value.mode?.name
                saved[KEY_ANCHOR] = current.value.anchor.toEpochDay()
                saved[KEY_TAB] = current.value.tab.name
            }
            is Pick -> {
                desk.pick(action, mode())
            }
            is Find -> {
                find(action)
            }
            is Write -> {
                desk.write(action)
            }
            is Device -> {
                device(action)
            }
        }
        loads.tryEmit(Unit)
    }

    private suspend fun load() {
        val before = current.value
        if (before.access == Access.Granted) {
            val now = clock().millis()
            val loaded = Loaded(
                calendars = repository.calendars(),
                events = repository.instances(before.viewRange(mode())),
                agenda = repository.instances(before.agendaRange()),
                invites = repository.instances(inviteRange(now)),
                now = now,
            )
            current.update { it.with(loaded) }
            current.value.selected?.let { desk.showDetail(it) }
        }
    }

    private fun find(action: Find) {
        when (action) {
            Find.Open -> current.update { it.copy(search = it.search ?: SearchState()) }
            is Find.Query -> current.update { it.copy(search = it.search?.copy(query = action.text)) }
            Find.Close -> current.update { it.copy(search = null) }
        }
        queries.value = current.value.search?.query.orEmpty()
    }

    private fun device(action: Device) {
        when (action) {
            is Device.Access -> {
                val access = if (action.isGranted) Access.Granted else Access.Denied
                current.update { it.copy(access = access) }
            }
            Device.Resume -> {
                current.update { it.movedTo(LocalDate.now(clock()), clock().zone) }
            }
            Device.Sync -> {
                viewModelScope.launch { repository.sync() }
            }
            is Device.Launch -> {
                launch(action.request)
            }
        }
    }

    private fun launch(request: LaunchRequest) {
        when (request) {
            is LaunchRequest.Day -> {
                onAction(Nav.Day(request.date))
            }
            LaunchRequest.NewEvent -> {
                onAction(Write.New())
            }
            is LaunchRequest.Event -> {
                viewModelScope.launch {
                    val found = repository.instances(TimeRange(request.begin, request.end + 1))
                    val match = found.find { it.eventId == request.eventId && it.begin == request.begin }
                    match?.let { onAction(Pick.Open(it)) }
                }
            }
        }
    }
}
