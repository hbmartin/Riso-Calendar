package me.haroldmartin.risocalendar.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import me.haroldmartin.riso.RisoActionRow
import me.haroldmartin.riso.RisoSectionHeading
import me.haroldmartin.riso.RisoTheme
import me.haroldmartin.risocalendar.R

/**
 * The installed version and a way to look for a newer one. The app can't go online, so the browser shows the newest
 * release. The address stays readable for devices that have no browser.
 */
@Composable
internal fun UpdateSettings(extras: SettingsExtras) {
    var isBrowserMissing by rememberSaveable { mutableStateOf(false) }
    val input = LocalInputModeManager.current
    Column(verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.medium)) {
        RisoSectionHeading(stringResource(R.string.updates_section))
        if (extras.version.isNotBlank()) Text(stringResource(R.string.installed_version, extras.version))
        RisoActionRow(onClick = { isBrowserMissing = !extras.onReleases() }) {
            Text(stringResource(R.string.check_for_updates))
        }
        if (isBrowserMissing) {
            Text(
                text = stringResource(R.string.no_browser),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        // A long press selects the address. Keys skip it, because it would take focus without showing it.
        SelectionContainer(Modifier.focusProperties { canFocus = input.inputMode == InputMode.Touch }) {
            Text(
                text = stringResource(R.string.updates_hint, stringResource(R.string.releases_address)),
                style = RisoTheme.typography.supporting,
            )
        }
    }
}
