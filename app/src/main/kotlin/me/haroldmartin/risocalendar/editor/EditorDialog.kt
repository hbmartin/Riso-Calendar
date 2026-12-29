package me.haroldmartin.risocalendar.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import me.haroldmartin.riso.RisoLayoutMode
import me.haroldmartin.riso.RisoPaging
import me.haroldmartin.riso.RisoPickerAction
import me.haroldmartin.riso.RisoPickerDialog
import me.haroldmartin.riso.RisoTheme
import me.haroldmartin.risocalendar.R
import me.haroldmartin.risocalendar.calendar.Board
import me.haroldmartin.risocalendar.calendar.CalendarAction
import me.haroldmartin.risocalendar.calendar.Notice
import me.haroldmartin.risocalendar.calendar.NoticeLine
import me.haroldmartin.risocalendar.calendar.ScreenLinks
import me.haroldmartin.risocalendar.calendar.Write
import me.haroldmartin.risocalendar.data.EventDraft
import me.haroldmartin.risocalendar.ui.WithLayout

private val TWO_PANE_WIDTH = 840.dp

/** The pages of the editor. All but the form set one field and lead back to the page they were opened from. */
internal enum class EditorPage {
    Form,
    Calendar,
    StartDate,
    EndDate,
    StartTime,
    EndTime,
    Zone,
    Repeat,
    RepeatUntil,
    Reminders,
}

/** What every part of the editor works with: the draft, how to change it and how to turn to another page. */
internal data class EditorForm(
    val editor: EditorState,
    val board: Board,
    val paging: RisoPaging,
    val onChange: ((EventDraft) -> EventDraft) -> Unit,
    val onPage: (EditorPage) -> Unit,
)

/** What typing does to the draft, or `null` while the draft is being saved and nothing typed would be kept. */
internal fun EditorForm.typing(edit: (EventDraft, String) -> EventDraft): ((String) -> Unit)? =
    if (editor.isSaving) null else { text -> onChange { edit(it, text) } }

/** The page [this] was opened from. */
internal fun EditorPage.parent(): EditorPage =
    if (this == EditorPage.RepeatUntil) EditorPage.Repeat else EditorPage.Form

/**
 * The new event and edit event dialog. Choosing a date, a time, a time zone or a repeat turns the same dialog to
 * a page for that one choice, so no dialog ever opens on top of another. Back steps out of such a page first.
 * It opens on the form unless [start] names another page.
 */
@Composable
internal fun EditorDialog(
    editor: EditorState,
    board: Board,
    links: ScreenLinks,
    start: EditorPage = EditorPage.Form,
) {
    var page by rememberSaveable { mutableStateOf(start) }
    val isEditable = !editor.isSaving
    val form = EditorForm(
        editor = editor,
        board = board,
        paging = links.paging,
        onChange = { links.onAction(Write.Change(it)) },
        onPage = { if (!editor.isSaving) page = it },
    )
    val isForm = page == EditorPage.Form
    val isSplit = isForm && isRoomy()
    val back: () -> Unit = {
        when {
            isForm -> links.onAction(Write.Close())
            isEditable -> page = page.parent()
        }
    }
    val save = RisoPickerAction(
        label = stringResource(R.string.save),
        onClick = { links.onAction(Write.Save) },
        enabled = isEditable && editor.problems().isEmpty(),
    )
    // The dialog always has one pane, and the form splits itself in two. Riso Compose 0.4.0 fails with a Compose
    // runtime error when a pane that gains a text field moves between its one- and two-pane arrangements.
    val layout = RisoTheme.layout
    WithLayout(if (isSplit) layout.copy(singlePaneMaxWidth = layout.dialogMaxWidth) else layout) {
        RisoPickerDialog(
            onDismissRequest = back,
            title = pageTitle(page, editor),
            primaryPane = {
                if (isForm) FormPage(form, isSplit, links.onAction) else EditorPageContent(page, form)
            },
            layoutMode = RisoLayoutMode.SinglePane,
            dismiss = RisoPickerAction(label = stringResource(R.string.cancel), onClick = back).takeIf { isForm },
            confirm = if (isForm) save else RisoPickerAction(label = stringResource(R.string.done), onClick = back),
            paging = links.paging,
        )
    }
}

// A failed save is told above the form, where it stays in view however far the form is scrolled.
@Composable
private fun FormPage(
    form: EditorForm,
    isSplit: Boolean,
    onAction: (CalendarAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val failure = form.board.state.notice?.takeIf { it == Notice.SaveFailed }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small)) {
        failure?.let { NoticeLine(it, onAction) }
        val pane = Modifier.weight(1f, fill = false)
        if (isSplit) SplitForm(form, pane) else EventPane(form = form, hasMore = true, modifier = pane)
    }
}

// What, when and where on one side; who, reminders and notes on the other.
@Composable
private fun SplitForm(form: EditorForm, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(RisoTheme.layout.paneGap)) {
        EventPane(form, hasMore = false, modifier = Modifier.weight(1f).fillMaxHeight())
        MorePane(form, Modifier.weight(1f).fillMaxHeight())
    }
}

// Two panes need the width of a tablet in landscape. Anything narrower gets one long page.
@Composable
@ReadOnlyComposable
private fun isRoomy(): Boolean {
    val width = LocalWindowInfo.current.containerSize.width
    return with(LocalDensity.current) { width.toDp() } >= TWO_PANE_WIDTH
}

@Composable
@ReadOnlyComposable
private fun pageTitle(page: EditorPage, editor: EditorState): String {
    val title = when (page) {
        EditorPage.Form -> if (editor.target == null) R.string.new_event else R.string.edit_event
        EditorPage.Calendar -> R.string.calendar
        EditorPage.StartDate -> R.string.start_date
        EditorPage.EndDate -> R.string.end_date
        EditorPage.StartTime -> R.string.start_time
        EditorPage.EndTime -> R.string.end_time
        EditorPage.Zone -> R.string.time_zone
        EditorPage.Repeat -> R.string.repeat
        EditorPage.RepeatUntil -> R.string.repeat_end_date
        EditorPage.Reminders -> R.string.reminders
    }
    return stringResource(title)
}
