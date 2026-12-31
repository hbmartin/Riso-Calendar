package me.haroldmartin.risocalendar.editor

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import me.haroldmartin.riso.RisoSearchPicker
import me.haroldmartin.risocalendar.R
import me.haroldmartin.risocalendar.calendar.Board
import java.time.DateTimeException
import java.time.Instant
import java.time.ZoneId
import java.time.format.TextStyle

private const val UTC = "UTC"

// Regions people recognise by a city. The catch-all groups hold duplicates under technical names.
private fun cityZones(): List<String> = ZoneId.getAvailableZoneIds()
    .filter { '/' in it && !it.startsWith("Etc/") && !it.startsWith("SystemV/") }
    .sorted()

// A fixed offset of zero is stored as "Z", which reads better by its name.
private fun String.spaced(): String = if (this == "Z") UTC else replace('_', ' ')

/** A zone as "Europe/Paris · UTC+01:00", with the offset in force when the screen was loaded. */
internal fun zoneLabel(id: String, board: Board): String {
    val offset = try {
        ZoneId.of(id).rules.getOffset(Instant.ofEpochMilli(board.state.now))
    } catch (_: DateTimeException) {
        null
    }
    val shift = offset?.getDisplayName(TextStyle.FULL, board.formats.locale).orEmpty()
    val seconds = offset?.totalSeconds ?: 0
    return if (seconds == 0 || shift.isBlank()) id.spaced() else "${id.spaced()} · $UTC$shift"
}

/** The time zone the event's times are in. The zone in use, the device's and UTC come before the cities. */
@Composable
internal fun ZonePage(form: EditorForm, modifier: Modifier = Modifier) {
    val chosen = form.editor.draft.zone.id
    val device = form.board.state.zone.id
    val labels = remember(chosen, device) {
        (listOf(chosen, device, UTC) + cityZones()).distinctBy { it.spaced() }
            .associateWith { zoneLabel(it, form.board) }
    }
    RisoSearchPicker(
        options = remember(labels) { labels.keys.toList() },
        selected = chosen,
        onSelectionChange = { id ->
            form.onChange { it.copy(zone = ZoneId.of(id)) }
            form.onPage(EditorPage.Form)
        },
        label = stringResource(R.string.find_city),
        modifier = modifier,
    ) { labels[it].orEmpty() }
}
