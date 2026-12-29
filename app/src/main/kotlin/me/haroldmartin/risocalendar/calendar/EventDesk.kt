package me.haroldmartin.risocalendar.calendar

import me.haroldmartin.risocalendar.data.CalendarRepository
import me.haroldmartin.risocalendar.data.EditScope
import me.haroldmartin.risocalendar.data.EditTarget
import me.haroldmartin.risocalendar.data.EventInstance
import me.haroldmartin.risocalendar.data.Rsvp
import me.haroldmartin.risocalendar.editor.EditorState
import me.haroldmartin.risocalendar.editor.forNewEvents
import me.haroldmartin.risocalendar.editor.isDirty
import me.haroldmartin.risocalendar.editor.newDraft
import me.haroldmartin.risocalendar.editor.problems
import me.haroldmartin.risocalendar.editor.toDraft
import me.haroldmartin.risocalendar.settings.Settings
import me.haroldmartin.risocalendar.settings.ViewMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the desk shares with the model that owns it. Reloading re-reads the device's calendars. */
internal data class DeskLinks(
    val repository: CalendarRepository,
    val scope: CoroutineScope,
    val settings: () -> Settings,
    val onReload: () -> Unit,
)

/** Opens, answers, writes and deletes single events on behalf of the calendar model. */
internal class EventDesk(private val current: MutableStateFlow<CalendarState>, private val links: DeskLinks) {
    private val repository = links.repository

    /** Loads the detail of [instance]. An event that has vanished from the device closes its own detail. */
    suspend fun showDetail(instance: EventInstance) {
        val detail = repository.detail(instance)
        current.update { state ->
            when {
                state.selected != instance -> state
                detail == null -> state.copy(selected = null, detail = null)
                else -> state.copy(detail = detail)
            }
        }
    }

    fun pick(action: Pick, mode: ViewMode) {
        when (action) {
            is Pick.Open -> {
                current.update { it.opened(action.instance, mode, action.isRevealed) }
                links.scope.launch { showDetail(action.instance) }
            }
            Pick.Close -> {
                current.update { it.copy(selected = null, detail = null) }
            }
            is Pick.Answer -> {
                answer(action.rsvp)
            }
            Pick.Edit -> {
                val isRecurring = current.value.detail?.run { instance.isRecurring }
                if (isRecurring == true) current.update { it.copy(prompt = Prompt.EditScope) }
                if (isRecurring == false) edit(EditScope.AllEvents)
            }
            Pick.Delete -> {
                current.update { state -> state.copy(prompt = state.selected?.let { Prompt.Delete(it.isRecurring) }) }
            }
            is Pick.Confirm -> {
                confirm(action.scope)
            }
            Pick.Dismiss -> {
                current.update { it.copy(prompt = null, notice = null) }
            }
        }
    }

    private fun confirm(scope: EditScope) {
        val prompt = current.value.prompt
        current.update { it.copy(prompt = null) }
        when (prompt) {
            Prompt.EditScope -> edit(scope)
            is Prompt.Delete -> delete(scope)
            Prompt.Discard -> current.update { it.copy(editor = null) }
            null -> Unit
        }
    }

    private fun edit(scope: EditScope) {
        val state = current.value
        val detail = state.detail
        if (detail != null) {
            val owner = state.calendars.find { it.id == detail.instance.calendarId }?.ownerAccount.orEmpty()
            val draft = detail.toDraft(scope, state, owner)
            val target = EditTarget(detail = detail, scope = scope, opened = draft)
            current.update { it.copy(editor = EditorState(draft = draft, target = target)) }
            suggest()
        }
    }

    // Guests from other events make adding the same people again quicker.
    private fun suggest() {
        links.scope.launch {
            val guests = repository.knownGuests()
            current.update { it.copy(editor = it.editor?.copy(suggestions = guests)) }
        }
    }

    private fun delete(scope: EditScope) {
        val instance = current.value.selected
        if (instance != null) {
            links.scope.launch {
                val isDone = repository.delete(instance, scope)
                current.update { state ->
                    if (isDone) state.copy(selected = null, detail = null) else state.copy(notice = Notice.DeleteFailed)
                }
                links.onReload()
            }
        }
    }

    private fun answer(rsvp: Rsvp) {
        val instance = current.value.selected
        if (instance != null) {
            links.scope.launch {
                if (!repository.respond(instance, rsvp)) current.update { it.copy(notice = Notice.AnswerFailed) }
                links.onReload()
            }
        }
    }

    fun write(action: Write) {
        val editor = current.value.editor
        when (action) {
            is Write.New -> {
                val state = current.value
                val settings = links.settings()
                val draft = state.calendars.forNewEvents(settings.events)?.let { calendar ->
                    state.newDraft(calendar, settings, action.start)
                }
                val notice = Notice.NoCalendar.takeIf { draft == null }
                current.update { it.copy(editor = draft?.let(::EditorState), notice = notice) }
                suggest()
            }
            is Write.Change -> {
                current.update { it.copy(editor = editor?.copy(draft = action.edit(editor.draft))) }
            }
            Write.Save -> {
                if (editor != null && !editor.isSaving && editor.problems().isEmpty()) save(editor)
            }
            is Write.Close -> {
                val isAsking = editor?.isDirty == true && !action.isForced
                current.update { state ->
                    if (isAsking) state.copy(prompt = Prompt.Discard) else state.copy(editor = null, prompt = null)
                }
            }
        }
    }

    private fun save(editor: EditorState) {
        current.update { it.copy(editor = editor.copy(isSaving = true)) }
        links.scope.launch {
            val isDone = repository.save(editor.draft, editor.target)
            current.update { state ->
                if (isDone) state.copy(editor = null) else state.copy(editor = editor, notice = Notice.SaveFailed)
            }
            links.onReload()
        }
    }
}
