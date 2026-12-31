package me.haroldmartin.risocalendar

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import me.haroldmartin.riso.RisoPaging
import me.haroldmartin.riso.RisoScaffold
import me.haroldmartin.riso.RisoTheme
import me.haroldmartin.riso.RisoThemeDefaults
import me.haroldmartin.riso.RisoTopBar
import me.haroldmartin.risocalendar.calendar.CalendarScreen
import me.haroldmartin.risocalendar.calendar.CalendarState
import me.haroldmartin.risocalendar.calendar.Nav
import me.haroldmartin.risocalendar.calendar.PaneTab
import me.haroldmartin.risocalendar.calendar.ScreenLinks
import me.haroldmartin.risocalendar.calendar.rememberBoard
import me.haroldmartin.risocalendar.diagnostics.Diagnostics
import me.haroldmartin.risocalendar.editor.EditorDialog
import me.haroldmartin.risocalendar.settings.SettingsExtras
import me.haroldmartin.risocalendar.settings.SettingsScreen
import me.haroldmartin.risocalendar.settings.SettingsState
import me.haroldmartin.risocalendar.settings.Status
import me.haroldmartin.risocalendar.settings.ThemeChoice
import me.haroldmartin.risocalendar.ui.AppTheme

@Composable
@ReadOnlyComposable
internal fun ThemeChoice.palette() = when (this) {
    ThemeChoice.System -> RisoThemeDefaults.systemThemeColors()
    ThemeChoice.Paper -> RisoThemeDefaults.colors
    ThemeChoice.Ink -> RisoThemeDefaults.darkColors
}

@Composable
internal fun App(settings: SettingsState, calendar: CalendarState, host: AppHost) {
    var isSettingsOpen by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = isSettingsOpen) { isSettingsOpen = false }
    AppTheme(colors = settings.settings.theme.palette()) {
        val paging = RisoPaging(keys = settings.settings.isHardwarePagingEnabled)
        if (settings.status == Status.Loading) {
            Box(Modifier.fillMaxSize().background(RisoTheme.colors.background))
        } else if (isSettingsOpen) {
            val extras = SettingsExtras(
                calendars = calendar.calendars,
                onCalendars = {
                    host.onAction(Nav.Tab(PaneTab.Calendars))
                    isSettingsOpen = false
                },
                onNotificationsRequest = host.platform::requestNotifications,
                onNotificationSettings = host.platform::openNotificationSettings,
                version = host.platform.version,
                onReleases = host.platform::openReleases,
            )
            Diagnostics(paging = paging) { tools ->
                RisoScaffold(
                    paging = paging,
                    topBar = {
                        RisoTopBar(title = stringResource(R.string.settings), onBack = { isSettingsOpen = false })
                    },
                    primaryPane = {
                        SettingsScreen(
                            state = settings,
                            onUpdate = host.onUpdate,
                            onRetry = host.onRetry,
                            extras = extras,
                        )
                        tools()
                    },
                )
            }
        } else {
            val board = rememberBoard(calendar, settings.settings)
            val links = ScreenLinks(
                paging = paging,
                onAction = host.onAction,
                onUpdate = host.onUpdate,
                onSettings = { isSettingsOpen = true },
                platform = host.platform,
            )
            CalendarScreen(board, links)
            calendar.editor?.let { editor -> EditorDialog(editor = editor, board = board, links = links) }
        }
    }
}
