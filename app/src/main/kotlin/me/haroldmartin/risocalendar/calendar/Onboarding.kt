package me.haroldmartin.risocalendar.calendar

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import me.haroldmartin.riso.RisoButton
import me.haroldmartin.riso.RisoEmptyState
import me.haroldmartin.riso.RisoGlyphKind
import me.haroldmartin.riso.RisoLink
import me.haroldmartin.riso.RisoTheme
import me.haroldmartin.risocalendar.Platform
import me.haroldmartin.risocalendar.R

/** Explains why the app wants calendar access. The system prompt appears only after the button is pressed. */
@Composable
internal fun AccessPrompt(platform: Platform, modifier: Modifier = Modifier) {
    RisoEmptyState(
        message = stringResource(R.string.access_title),
        modifier = modifier,
        supporting = stringResource(R.string.access_body),
        glyph = RisoGlyphKind.Calendar,
    ) {
        RisoButton(onClick = platform::requestCalendarAccess) { Text(stringResource(R.string.allow_access)) }
        Text(
            text = stringResource(R.string.access_hint),
            textAlign = TextAlign.Center,
            style = RisoTheme.typography.supporting,
        )
        RisoLink(text = stringResource(R.string.app_settings), onClick = platform::openAppSettings)
    }
}

/** Shown when the device has no calendar yet: how to add an account, and a way to sync again. */
@Composable
internal fun NoCalendars(links: ScreenLinks, modifier: Modifier = Modifier) {
    RisoEmptyState(
        message = stringResource(R.string.empty_title),
        modifier = modifier,
        supporting = stringResource(R.string.empty_body),
        glyph = RisoGlyphKind.Calendar,
    ) {
        RisoButton(onClick = links.platform::openAccounts) { Text(stringResource(R.string.open_accounts)) }
        RisoButton(onClick = { links.onAction(Device.Sync) }) { Text(stringResource(R.string.sync_now)) }
    }
}
