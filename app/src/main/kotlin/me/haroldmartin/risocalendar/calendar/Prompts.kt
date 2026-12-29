package me.haroldmartin.risocalendar.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import me.haroldmartin.riso.RisoButton
import me.haroldmartin.riso.RisoDialog
import me.haroldmartin.riso.RisoTheme
import me.haroldmartin.riso.risoVerticalScroll
import me.haroldmartin.risocalendar.R
import me.haroldmartin.risocalendar.data.EditScope

private val PROMPT_WIDTH = 440.dp
private val PROMPT_HEIGHT = 360.dp

/** Asks the question in [prompt] and sends back the answer. Dismissing the dialog changes nothing. */
@Composable
internal fun PromptDialog(prompt: Prompt, onAction: (CalendarAction) -> Unit) {
    val isSeries = prompt == Prompt.EditScope || (prompt as? Prompt.Delete)?.isRecurring == true
    val question = when (prompt) {
        Prompt.EditScope -> R.string.ask_edit_scope
        is Prompt.Delete -> if (prompt.isRecurring) R.string.ask_delete_scope else R.string.ask_delete
        Prompt.Discard -> R.string.ask_discard
    }
    val confirm = if (prompt == Prompt.Discard) R.string.discard else R.string.delete
    RisoDialog(
        onDismissRequest = { onAction(Pick.Dismiss) },
        modifier = Modifier.widthIn(max = PROMPT_WIDTH).heightIn(max = PROMPT_HEIGHT),
    ) {
        Column(
            modifier = Modifier.padding(RisoTheme.spacing.large).risoVerticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.medium),
        ) {
            Text(stringResource(question), style = RisoTheme.typography.title)
            if (isSeries) {
                RisoButton(onClick = { onAction(Pick.Confirm(EditScope.ThisEvent)) }) {
                    Text(stringResource(R.string.this_event))
                }
                RisoButton(onClick = { onAction(Pick.Confirm(EditScope.AllEvents)) }) {
                    Text(stringResource(R.string.all_events))
                }
            } else {
                RisoButton(onClick = { onAction(Pick.Confirm()) }) { Text(stringResource(confirm)) }
            }
            RisoButton(onClick = { onAction(Pick.Dismiss) }) { Text(stringResource(R.string.cancel)) }
        }
    }
}
