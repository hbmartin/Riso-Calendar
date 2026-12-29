package me.haroldmartin.risocalendar.editor

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import me.haroldmartin.riso.RisoActionRow
import me.haroldmartin.riso.RisoMarkPosition
import me.haroldmartin.riso.RisoTextField
import me.haroldmartin.riso.RisoTheme

/** Turns typing away without changing how the field looks or moving its focus, which would redraw the screen. */
internal val LockedInput = InputTransformation { revertAllChanges() }

/**
 * A text field that starts from [initial] and reports every change. The draft, not the field, is the truth. Without
 * [onText] the field takes no typing.
 */
@Composable
internal fun DraftField(
    initial: String,
    label: String,
    onText: ((String) -> Unit)?,
    modifier: Modifier = Modifier,
    lines: TextFieldLineLimits = TextFieldLineLimits.SingleLine,
) {
    val state = rememberTextFieldState(initial)
    val onChange by rememberUpdatedState(onText)
    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() }.collect { onChange?.invoke(it) }
    }
    RisoTextField(
        state = state,
        modifier = modifier.fillMaxWidth(),
        label = label,
        lineLimits = lines,
        inputTransformation = LockedInput.takeIf { onText == null },
    )
}

/** A field whose value is chosen on a page of its own. The small label says what the value is. */
@Composable
internal fun FieldRow(
    label: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    RisoActionRow(onClick = onClick, modifier = modifier, enabled = enabled, markPosition = RisoMarkPosition.End) {
        Column(Modifier.weight(1f)) {
            if (label.isNotBlank()) Text(label, style = RisoTheme.typography.supporting)
            Text(value)
        }
    }
}

/** Why the draft cannot be saved, next to the field that causes it. */
@Composable
internal fun ProblemText(message: Int, modifier: Modifier = Modifier) {
    Text(stringResource(message), modifier, style = RisoTheme.typography.label)
}
