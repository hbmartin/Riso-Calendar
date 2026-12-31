package me.haroldmartin.risocalendar.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import me.haroldmartin.riso.RisoButton
import me.haroldmartin.riso.RisoConfirmationDialog
import me.haroldmartin.riso.RisoDialog
import me.haroldmartin.riso.RisoPickerAction
import me.haroldmartin.riso.RisoTheme
import me.haroldmartin.riso.risoVerticalScroll
import me.haroldmartin.risocalendar.R
import me.haroldmartin.risocalendar.data.EditScope

private val PROMPT_WIDTH = 440.dp

/** Asks the question in [prompt] and sends back the answer. Dismissing the dialog changes nothing. */
@Composable
internal fun PromptDialog(prompt: Prompt, onAction: (CalendarAction) -> Unit) {
    when {
        prompt == Prompt.EditScope -> ScopeDialog(R.string.ask_edit_scope, onAction)
        prompt == Prompt.Discard -> ConfirmDialog(R.string.ask_discard, R.string.discard, onAction)
        prompt is Prompt.Delete && prompt.isRecurring -> ScopeDialog(R.string.ask_delete_scope, onAction)
        else -> ConfirmDialog(R.string.ask_delete, R.string.delete, onAction)
    }
}

@Composable
private fun ConfirmDialog(question: Int, action: Int, onAction: (CalendarAction) -> Unit) {
    RisoConfirmationDialog(
        title = stringResource(question),
        message = stringResource(R.string.no_undo),
        confirm = RisoPickerAction(label = stringResource(action), onClick = { onAction(Pick.Confirm()) }),
        dismissLabel = stringResource(R.string.cancel),
        onDismissRequest = { onAction(Pick.Dismiss) },
        modifier = Modifier.widthIn(max = PROMPT_WIDTH),
    )
}

// The library's confirmation has a single way forward. A series has two: this event or all of them.
@Composable
private fun ScopeDialog(question: Int, onAction: (CalendarAction) -> Unit) {
    val answers = listOf(
        R.string.this_event to Pick.Confirm(EditScope.ThisEvent),
        R.string.all_events to Pick.Confirm(EditScope.AllEvents),
        R.string.cancel to Pick.Dismiss,
    )
    RisoDialog(onDismissRequest = { onAction(Pick.Dismiss) }, modifier = Modifier.widthIn(max = PROMPT_WIDTH)) {
        Column(
            modifier = Modifier.padding(RisoTheme.spacing.large).risoVerticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.medium),
        ) {
            Text(stringResource(question), style = RisoTheme.typography.title)
            answers.forEach { (label, answer) ->
                RisoButton(onClick = { onAction(answer) }) { Text(stringResource(label)) }
            }
        }
    }
}
