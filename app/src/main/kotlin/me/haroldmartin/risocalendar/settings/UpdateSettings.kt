package me.haroldmartin.risocalendar.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import me.haroldmartin.riso.RisoActionRow
import me.haroldmartin.riso.RisoTheme
import me.haroldmartin.risocalendar.R

/**
 * The installed version and a way to look for a newer one. The app can't go online, so the browser shows the newest
 * release. The address stays readable for devices that have no browser.
 */
@Composable
internal fun UpdateSettings(extras: SettingsExtras) {
    var isBrowserMissing by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.medium)) {
        Text(stringResource(R.string.updates_section), style = RisoTheme.typography.title)
        Text(stringResource(R.string.installed_version, extras.version))
        RisoActionRow(onClick = { isBrowserMissing = !extras.onReleases() }) {
            Text(stringResource(R.string.check_for_updates))
        }
        Text(
            stringResource(R.string.updates_hint, stringResource(R.string.releases_address)),
            style = RisoTheme.typography.supporting,
        )
        if (isBrowserMissing) Text(stringResource(R.string.no_browser))
    }
}
