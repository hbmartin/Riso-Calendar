package me.haroldmartin.risocalendar.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import me.haroldmartin.riso.RisoActionRow
import me.haroldmartin.riso.RisoBanner
import me.haroldmartin.riso.RisoButton
import me.haroldmartin.riso.RisoGlyphKind
import me.haroldmartin.riso.RisoRadioGroup
import me.haroldmartin.riso.RisoSectionHeading
import me.haroldmartin.riso.RisoSwitchRow
import me.haroldmartin.riso.RisoTheme
import me.haroldmartin.risocalendar.R

@Composable
internal fun SettingsScreen(
    state: SettingsState,
    onUpdate: (SettingsEdit) -> Unit,
    onRetry: () -> Unit,
    extras: SettingsExtras = SettingsExtras(),
) {
    Column(verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.medium)) {
        // The model serializes writes. Disabling a focused row even briefly drops keyboard focus.
        val hasReadError = state.status == Status.ReadError || state.status == Status.RetryingRead
        val hasWriteError = state.status == Status.WriteError || state.status == Status.RetryingWrite
        val isEnabled = state.status != Status.Loading && !hasReadError
        val settings = state.settings
        if (hasReadError || hasWriteError) {
            val error = if (hasReadError) R.string.read_error else R.string.write_error
            RisoBanner(message = stringResource(error), glyph = RisoGlyphKind.Error) {
                RisoButton(onClick = onRetry) { Text(stringResource(R.string.retry)) }
            }
        }
        RisoSectionHeading(stringResource(R.string.theme))
        RisoRadioGroup(
            options = ThemeChoice.entries,
            selected = settings.theme,
            onSelectionChange = { choice -> onUpdate { it.copy(theme = choice) } },
            enabled = isEnabled,
        ) { choice ->
            val label = when (choice) {
                ThemeChoice.System -> R.string.system
                ThemeChoice.Paper -> R.string.paper
                ThemeChoice.Ink -> R.string.ink
            }
            Text(stringResource(label))
        }
        RisoSwitchRow(
            checked = settings.isHardwarePagingEnabled,
            onCheckedChange = { checked -> onUpdate { it.copy(isHardwarePagingEnabled = checked) } },
            enabled = isEnabled,
        ) { Text(stringResource(R.string.hardware_paging)) }
        Text(stringResource(R.string.paging_hint), style = RisoTheme.typography.supporting)
        ViewSettings(options = settings.view, isEnabled = isEnabled) { edit ->
            onUpdate { it.copy(view = edit(it.view)) }
        }
        EventSettings(defaults = settings.events, extras = extras, isEnabled = isEnabled) { edit ->
            onUpdate { it.copy(events = edit(it.events)) }
        }
        RisoActionRow(onClick = extras.onCalendars) { Text(stringResource(R.string.calendars_and_colors)) }
        UpdateSettings(extras)
    }
}
