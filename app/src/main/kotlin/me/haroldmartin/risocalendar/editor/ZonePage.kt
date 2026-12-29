package me.haroldmartin.risocalendar.editor

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import me.haroldmartin.riso.RisoRadioRow
import me.haroldmartin.riso.RisoTextField
import me.haroldmartin.riso.RisoTheme
import me.haroldmartin.risocalendar.R
import me.haroldmartin.risocalendar.ui.PagedColumn
import java.time.DateTimeException
import java.time.Instant
import java.time.ZoneId
import java.time.format.TextStyle

private const val ZONE_LIMIT = 30
private const val UTC = "UTC"

// Regions people recognise by a city. The catch-all groups hold duplicates under technical names.
private fun cityZones(): List<String> = ZoneId.getAvailableZoneIds()
    .asSequence()
    .filter { '/' in it && !it.startsWith("Etc/") && !it.startsWith("SystemV/") }
    .sorted()
    .toList()

// A fixed offset of zero is stored as "Z", which reads better by its name.
private fun String.spaced(): String = if (this == "Z") UTC else replace('_', ' ')

/** A zone as "Europe/Paris · UTC+01:00", with the offset in force when the screen was loaded. */
internal fun zoneLabel(id: String, form: EditorForm): String {
    val offset = try {
        ZoneId.of(id).rules.getOffset(Instant.ofEpochMilli(form.board.state.now))
    } catch (_: DateTimeException) {
        null
    }
    val shift = offset?.getDisplayName(TextStyle.FULL, form.board.formats.locale).orEmpty()
    val seconds = offset?.totalSeconds ?: 0
    return if (seconds == 0 || shift.isBlank()) id.spaced() else "${id.spaced()} · $UTC$shift"
}

/** The time zone the event's times are in. The device's zone comes first; typing a city finds the others. */
@Composable
internal fun ZonePage(form: EditorForm, modifier: Modifier = Modifier) {
    val search = rememberTextFieldState()
    val query = search.text.toString().trim()
    val chosen = form.editor.draft.zone.id
    val all = remember { cityZones() }
    val shown = remember(query, chosen, all) {
        val usual = listOf(chosen, form.board.state.zone.id, UTC)
        val found = all.asSequence().filter { query.isNotEmpty() && it.spaced().contains(query, ignoreCase = true) }
        (usual + found.take(ZONE_LIMIT)).distinct()
    }
    Column(modifier) {
        RisoTextField(state = search, modifier = Modifier.fillMaxWidth(), label = stringResource(R.string.find_city))
        PagedColumn(paging = form.paging, modifier = Modifier.weight(1f)) {
            shown.forEach { id ->
                RisoRadioRow(
                    selected = id == chosen,
                    onClick = {
                        form.onChange { it.copy(zone = ZoneId.of(id)) }
                        form.onPage(EditorPage.Form)
                    },
                ) { Text(zoneLabel(id, form)) }
            }
            if (query.isEmpty()) Text(stringResource(R.string.zone_hint), style = RisoTheme.typography.supporting)
        }
    }
}
