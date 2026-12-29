package me.haroldmartin.risocalendar.editor

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import me.haroldmartin.riso.RisoPickerAction
import me.haroldmartin.riso.RisoPickerDialog
import me.haroldmartin.risocalendar.R
import me.haroldmartin.risocalendar.calendar.Board
import me.haroldmartin.risocalendar.calendar.ScreenLinks
import me.haroldmartin.risocalendar.calendar.Write

/** The new event and edit event dialog. */
@Composable
internal fun EditorDialog(editor: EditorState, board: Board, links: ScreenLinks) {
    RisoPickerDialog(
        onDismissRequest = { links.onAction(Write.Close()) },
        title = stringResource(if (editor.target == null) R.string.new_event else R.string.edit_event),
        primaryPane = { Text(board.formats.full.format(editor.draft.start)) },
        dismiss = RisoPickerAction(stringResource(R.string.cancel), onClick = { links.onAction(Write.Close()) }),
        confirm = RisoPickerAction(label = stringResource(R.string.save), onClick = { links.onAction(Write.Save) }),
        paging = links.paging,
    )
}
