package me.haroldmartin.risocalendar.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.haroldmartin.riso.RisoButton
import me.haroldmartin.riso.RisoCheckboxRow
import me.haroldmartin.riso.RisoColorChoice
import me.haroldmartin.riso.RisoColorChooser
import me.haroldmartin.riso.RisoIconButton
import me.haroldmartin.riso.RisoPagedScroll
import me.haroldmartin.riso.RisoPickerAction
import me.haroldmartin.riso.RisoPickerDialog
import me.haroldmartin.riso.RisoSectionHeading
import me.haroldmartin.riso.RisoTheme
import me.haroldmartin.risocalendar.R
import me.haroldmartin.risocalendar.data.CalendarInfo
import me.haroldmartin.risocalendar.settings.colorOf
import me.haroldmartin.risocalendar.ui.CalendarMark

private val SWATCH_SIZE = 22.dp

/** The device's calendars by account. Each can be hidden and given one of the palette's colors. */
@Composable
internal fun ColumnScope.CalendarsPane(board: Board, links: ScreenLinks) {
    var coloring by rememberSaveable { mutableStateOf<Long?>(null) }
    val accounts = board.state.calendars.groupBy { it.accountName }
    RisoPagedScroll(modifier = Modifier.weight(1f), paging = links.paging) {
        accounts.forEach { (account, calendars) ->
            RisoSectionHeading(account.ifBlank { stringResource(R.string.on_device) })
            calendars.forEach { calendar ->
                CalendarLine(calendar = calendar, board = board, links = links, onColor = { coloring = calendar.id })
            }
        }
        RisoButton(onClick = { links.onAction(Device.Sync) }) { Text(stringResource(R.string.sync_now)) }
    }
    board.state.calendars.find { it.id == coloring }?.let { calendar ->
        ColorDialog(calendar = calendar, board = board, links = links, onClose = { coloring = null })
    }
}

@Composable
private fun CalendarLine(
    calendar: CalendarInfo,
    board: Board,
    links: ScreenLinks,
    onColor: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val look = board.looks[calendar.id]
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RisoCheckboxRow(
            checked = calendar.id !in board.settings.hidden,
            onCheckedChange = { isShown ->
                links.onUpdate { it.copy(hidden = if (isShown) it.hidden - calendar.id else it.hidden + calendar.id) }
            },
            modifier = Modifier.weight(1f),
        ) { Text(text = calendar.name, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        RisoIconButton(onClick = onColor, contentDescription = stringResource(R.string.color_of, calendar.name)) {
            if (look != null) CalendarMark(look, size = SWATCH_SIZE)
        }
    }
}

@Composable
private fun ColorDialog(calendar: CalendarInfo, board: Board, links: ScreenLinks, onClose: () -> Unit) {
    RisoPickerDialog(
        onDismissRequest = onClose,
        title = stringResource(R.string.color_of, calendar.name),
        primaryPane = {
            RisoColorChooser(
                selection = RisoColorChoice.Palette(board.settings.colorOf(calendar)),
                onSelectionChange = { choice ->
                    val color = (choice as? RisoColorChoice.Palette)?.value
                    if (color != null) links.onUpdate { it.copy(colors = it.colors + (calendar.id to color)) }
                    onClose()
                },
                showRandom = false,
                paging = links.paging,
            )
        },
        dismiss = RisoPickerAction(label = stringResource(R.string.close), onClick = onClose),
        paging = links.paging,
    )
}
