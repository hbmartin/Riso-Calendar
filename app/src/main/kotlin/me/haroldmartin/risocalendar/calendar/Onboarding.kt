package me.haroldmartin.risocalendar.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import me.haroldmartin.riso.RisoButton
import me.haroldmartin.riso.RisoLink
import me.haroldmartin.riso.RisoTheme
import me.haroldmartin.riso.risoVerticalScroll
import me.haroldmartin.risocalendar.R

/** Explains why the app wants calendar access. The system prompt appears only after the button is pressed. */
@Composable
internal fun AccessPrompt(links: ScreenLinks, modifier: Modifier = Modifier) {
    Message(title = stringResource(R.string.access_title), body = stringResource(R.string.access_body), modifier) {
        RisoButton(onClick = links.platform::requestCalendarAccess) { Text(stringResource(R.string.allow_access)) }
        Text(stringResource(R.string.access_hint), style = RisoTheme.typography.supporting)
        RisoLink(text = stringResource(R.string.app_settings), onClick = links.platform::openAppSettings)
    }
}

/** Shown when the device has no calendar yet: how to add an account, and a way to sync again. */
@Composable
internal fun NoCalendars(links: ScreenLinks, modifier: Modifier = Modifier) {
    Message(title = stringResource(R.string.empty_title), body = stringResource(R.string.empty_body), modifier) {
        RisoButton(onClick = links.platform::openAccounts) { Text(stringResource(R.string.open_accounts)) }
        RisoButton(onClick = { links.onAction(Device.Sync) }) { Text(stringResource(R.string.sync_now)) }
    }
}

@Composable
private fun Message(title: String, body: String, modifier: Modifier = Modifier, actions: @Composable () -> Unit) {
    Column(
        modifier = modifier
            .widthIn(max = RisoTheme.layout.singlePaneMaxWidth)
            .risoVerticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.medium),
    ) {
        Text(title, Modifier.semantics { heading() }, style = RisoTheme.typography.title)
        Text(body)
        actions()
    }
}
