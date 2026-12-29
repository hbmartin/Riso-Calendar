package me.haroldmartin.risocalendar.calendar

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import me.haroldmartin.risocalendar.LaunchRequest
import me.haroldmartin.risocalendar.data.CalendarRepository
import me.haroldmartin.risocalendar.data.TimeRange
import me.haroldmartin.risocalendar.settings.Settings
import me.haroldmartin.risocalendar.settings.ViewMode
import me.haroldmartin.risocalendar.settings.visible
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val KEY_MODE = "mode"
private const val KEY_ANCHOR = "anchor"
private const val KEY_TAB = "tab"

private data class LoadSettings(val defaultView: ViewMode, val isDeclinedShown: Boolean, val hidden: Set<Long>)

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

private fun CalendarAction.needsReload(): Boolean = when (this) {
    is Nav -> this !is Nav.Tab
    is Pick -> this is Pick.Open && isRevealed
    is Device -> this == Device.Resume || this == Device.Sync
    is Find, is Write -> false
}

/**
 * Owns the calendar screen's state. It reloads when the view moves, when load-affecting settings change and when
 * the device reports a change to its calendars, and never on a timer. The clock is asked afresh each time so a new
 * time zone takes effect on resume. After each change to an event it calls [onWritten].
 */
internal class CalendarModel(
    private val repository: CalendarRepository,
    private val settings: () -> Settings,
    private val saved: SavedStateHandle,
    private val clock: () -> Clock = Clock::systemDefaultZone,
    onWritten: () -> Unit = {},
) : ViewModel() {
    private val current = MutableStateFlow(saved.restore(clock()))
    val state = current.asStateFlow()
    private val loads = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    private val searches = MutableSharedFlow<String>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    private val requests = MutableStateFlow<LaunchRequest?>(null)
    private val settled = MutableStateFlow(false)
    private val loadedSettings = MutableStateFlow<LoadSettings?>(null)
    private val desk = EventDesk(
        current = current,
        links = DeskLinks(
            repository = repository,
            scope = viewModelScope,
            settings = settings,
            now = { clock().millis() },
            onWritten = {
                loads.tryEmit(Unit)
                onWritten()
            },
        ),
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
        viewModelScope.launch { searches.collectLatest { search(it) } }
        viewModelScope.launch { requests.filterNotNull().collectLatest { answer(it) } }
    }

    private fun mode(): ViewMode = current.value.mode ?: settings().view.defaultView

    private fun loadSettings() =
        settings().run { LoadSettings(view.defaultView, isDeclinedShown = view.isDeclinedShown, hidden = hidden) }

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
        // Only actions that change the visible range or device clock reload. Typing, switching tabs, opening an
        // already-loaded event or queuing a launch request do not, and writes reload once stored.
        // Switching tabs and opening an event in view still move the clock on, so finished events leave the agenda.
        when {
            action.needsReload() -> loads.tryEmit(Unit)
            action is Nav || action is Pick.Open -> current.update { it.asOf(clock().millis()) }
        }
    }

    /**
     * Reads the calendar again when settings that affect loaded data were just read or changed. Call it once the
     * saved settings are read, and not before: what a widget or a reminder asked for waits for the first call.
     */
    fun onSettingsChanged() {
        settled.value = true
        if (loadedSettings.value != loadSettings()) loads.tryEmit(Unit)
    }

    private suspend fun load() {
        val before = current.value
        if (before.access == Access.Granted) {
            // Noted before reading, so a setting changed and changed back during the read is not taken for unchanged.
            loadedSettings.value = loadSettings()
            val now = clock().millis()
            val loaded = Loaded(
                calendars = repository.calendars(),
                events = repository.instances(before.viewRange(mode())),
                agenda = repository.instances(before.agendaRange()),
                invites = repository.instances(inviteRange(now)),
                now = now,
            )
            val shown = settings()
            current.update { it.with(loaded, shown) }
            current.value.selected?.let { desk.showDetail(it) }
            // Re-run any open search through the single search pipeline so reloads cannot race typing.
            current.value.search?.let { searches.tryEmit(it.query) }
        }
    }

    private suspend fun search(query: String) {
        val range = current.value.searchRange()
        val found = if (query.isBlank()) emptyList() else repository.instances(range, query.trim())
        // Hidden events go before the list is cut, so they take up no room in it.
        val shown = settings().visible(found)
        current.update { state ->
            // A search that finishes late must not replace the results for what was typed since. Its results are
            // put in order for the time zone they are shown in, which may have changed while it ran.
            val open = state.search?.takeIf { it.query == query }
            val results = shown.inOrder(state.zone).take(LIST_LIMIT)
            if (open == null) state else state.copy(search = open.copy(results = results))
        }
    }

    private fun find(action: Find) {
        when (action) {
            Find.Open -> {
                current.update { it.copy(search = it.search ?: SearchState()) }
            }
            is Find.Query -> {
                current.update { it.copy(search = it.search?.copy(query = action.text)) }
                searches.tryEmit(action.text)
            }
            Find.Close -> {
                current.update { it.copy(search = null) }
                searches.tryEmit("")
            }
        }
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
                requests.value = action.request
            }
        }
    }

    // A widget or a reminder can ask for something before the settings and the calendars are read. The request
    // waits for both, here where a rotation cannot lose it, because a new event takes its calendar, length and
    // reminder from them. Without access there is nothing to show, and it is dropped.
    private suspend fun answer(request: LaunchRequest) {
        settled.first { it }
        val ready = current.first { it.access == Access.Denied || (it.access == Access.Granted && it.isLoaded) }
        requests.compareAndSet(request, null)
        if (ready.access == Access.Granted) launch(request)
    }

    private suspend fun launch(request: LaunchRequest) {
        when (request) {
            is LaunchRequest.Day -> {
                onAction(Nav.Day(request.date))
            }
            LaunchRequest.NewEvent -> {
                onAction(Write.New())
            }
            is LaunchRequest.Event -> {
                val found = repository.instances(TimeRange(request.begin, request.end + 1))
                val match = found.find { it.eventId == request.eventId && it.begin == request.begin }
                match?.let { onAction(Pick.Open(it)) }
            }
        }
    }
}
