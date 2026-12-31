package preview

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import me.haroldmartin.riso.RisoColors
import me.haroldmartin.riso.RisoPaging
import me.haroldmartin.riso.RisoScaffold
import me.haroldmartin.riso.RisoThemeDefaults
import me.haroldmartin.riso.RisoTopBar
import me.haroldmartin.risocalendar.Platform
import me.haroldmartin.risocalendar.calendar.Access
import me.haroldmartin.risocalendar.calendar.CalendarScreen
import me.haroldmartin.risocalendar.calendar.CalendarState
import me.haroldmartin.risocalendar.calendar.Loaded
import me.haroldmartin.risocalendar.calendar.Notice
import me.haroldmartin.risocalendar.calendar.PaneTab
import me.haroldmartin.risocalendar.calendar.Prompt
import me.haroldmartin.risocalendar.calendar.ScreenLinks
import me.haroldmartin.risocalendar.calendar.SearchState
import me.haroldmartin.risocalendar.calendar.board
import me.haroldmartin.risocalendar.calendar.lists
import me.haroldmartin.risocalendar.calendar.opened
import me.haroldmartin.risocalendar.calendar.with
import me.haroldmartin.risocalendar.data.Frequency
import me.haroldmartin.risocalendar.data.Recurrence
import me.haroldmartin.risocalendar.data.Repeat
import me.haroldmartin.risocalendar.data.RepeatEnd
import me.haroldmartin.risocalendar.data.WORK_DAYS
import me.haroldmartin.risocalendar.editor.EditorDialog
import me.haroldmartin.risocalendar.editor.EditorPage
import me.haroldmartin.risocalendar.editor.EditorState
import me.haroldmartin.risocalendar.editor.newDraft
import me.haroldmartin.risocalendar.diagnostics.sampleData
import me.haroldmartin.risocalendar.settings.Settings
import me.haroldmartin.risocalendar.settings.SettingsExtras
import me.haroldmartin.risocalendar.settings.SettingsScreen
import me.haroldmartin.risocalendar.settings.SettingsState
import me.haroldmartin.risocalendar.settings.Status
import me.haroldmartin.risocalendar.settings.UpdateSettings
import me.haroldmartin.risocalendar.settings.ViewMode
import me.haroldmartin.risocalendar.settings.ViewOptions
import me.haroldmartin.risocalendar.ui.AppTheme
import me.haroldmartin.risocalendar.ui.formats
import java.time.LocalDate
import java.time.ZoneOffset

// A fixed day keeps the reviewed references valid whenever they are regenerated.
private val TODAY: LocalDate = LocalDate.of(2026, 12, 29)
private const val HIDDEN_CALENDAR = 3L

private object NoPlatform : Platform {
    override val version = "1.2.3"
    override fun requestCalendarAccess() = Unit
    override fun requestNotifications() = Unit
    override fun openNotificationSettings() = Unit
    override fun openAppSettings() = Unit
    override fun openAccounts() = Unit
    override fun openReleases() = true
}

private fun sample(mode: ViewMode, open: String? = null): CalendarState {
    val data = sampleData(TODAY, ZoneOffset.UTC)
    val now = TODAY.atTime(8, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
    val events = data.events.map { it.instance }
    val start = CalendarState(today = TODAY, zone = ZoneOffset.UTC, now = now, access = Access.Granted, mode = mode)
    val fresh = Loaded(data.calendars, events, events, events, now)
    val loaded = start.with(fresh, fresh.lists(start, Settings()))
    val detail = data.events.find { it.instance.title == open && it.instance.begin >= now } ?: return loaded
    return loaded.opened(detail.instance, mode, isRevealed = true).copy(detail = detail)
}

@Composable
private fun Calendar(
    state: CalendarState,
    settings: Settings = Settings(),
    colors: RisoColors = RisoThemeDefaults.colors,
) {
    val locale = LocalConfiguration.current.locales[0]
    AppTheme(colors) {
        val links = ScreenLinks(RisoPaging(), onAction = {}, onUpdate = {}, onSettings = {}, platform = NoPlatform)
        CalendarScreen(board(state, settings, formats(locale, is24Hour = false)), links)
    }
}

@PreviewTest
@Preview(name = "Landscape", widthDp = 1280, heightDp = 900, locale = "en")
@Preview(name = "Portrait", widthDp = 900, heightDp = 1280, locale = "en")
@Preview(name = "SmallPortrait", widthDp = 540, heightDp = 720, locale = "en")
@Preview(name = "Phone", widthDp = 360, heightDp = 640, locale = "en")
@Preview(name = "PhoneLandscape", widthDp = 800, heightDp = 360, locale = "en")
@Composable
private fun Month() {
    Calendar(sample(ViewMode.Month), Settings(view = ViewOptions(isWeekNumberShown = true)))
}

@PreviewTest
@Preview(name = "Landscape", widthDp = 1280, heightDp = 900, locale = "en")
@Preview(name = "Portrait", widthDp = 900, heightDp = 1280, locale = "en")
@Preview(name = "SmallLandscape", widthDp = 720, heightDp = 540, locale = "en")
@Composable
private fun Week() {
    Calendar(sample(ViewMode.Week, open = "Design review"))
}

@PreviewTest
@Preview(name = "Landscape", widthDp = 1280, heightDp = 900, locale = "en")
@Preview(name = "Portrait", widthDp = 900, heightDp = 1280, locale = "en")
@Composable
private fun Year() {
    Calendar(sample(ViewMode.Year), colors = RisoThemeDefaults.darkColors)
}

@PreviewTest
@Preview(name = "Invite", widthDp = 900, heightDp = 1280, locale = "en")
@Preview(name = "LargeRtl", widthDp = 800, heightDp = 1100, locale = "ar", fontScale = 2f)
@Composable
private fun Detail() {
    Calendar(sample(ViewMode.Month, open = "Quarterly planning"))
}

@PreviewTest
@Preview(name = "Calendars", widthDp = 1024, heightDp = 768, locale = "en")
@Composable
private fun Side() {
    Calendar(sample(ViewMode.Month).copy(tab = PaneTab.Calendars), Settings(hidden = setOf(HIDDEN_CALENDAR)))
}

@PreviewTest
@Preview(name = "Invites", widthDp = 540, heightDp = 720, locale = "en")
@Composable
private fun Inbox() {
    Calendar(sample(ViewMode.Month).copy(tab = PaneTab.Invites, notice = Notice.AnswerFailed))
}

@PreviewTest
@Preview(name = "Discard", widthDp = 900, heightDp = 700, locale = "en")
@Composable
private fun Question() {
    Calendar(sample(ViewMode.Month).copy(prompt = Prompt.Discard))
}

@PreviewTest
@Preview(name = "Results", widthDp = 1024, heightDp = 768, locale = "en")
@Composable
private fun Search() {
    val state = sample(ViewMode.Week)
    val found = state.events.filter { it.title.startsWith("B") }
    Calendar(state.copy(search = SearchState(query = "b", results = found), notice = Notice.SaveFailed))
}

@PreviewTest
@Preview(name = "Access", widthDp = 540, heightDp = 720, locale = "en")
@Composable
private fun FirstRun() {
    Calendar(sample(ViewMode.Month).copy(access = Access.Denied))
}

@PreviewTest
@Preview(name = "Empty", widthDp = 900, heightDp = 600, locale = "en")
@Composable
private fun NoAccounts() {
    Calendar(sample(ViewMode.Month).copy(calendars = emptyList()))
}

private fun draft(state: CalendarState): EditorState {
    val calendar = state.calendars.first { it.isWritable }
    val blank = state.newDraft(calendar, Settings(), TODAY.atTime(14, 0))
    val rule = Recurrence(Frequency.Weekly, interval = 2, days = WORK_DAYS, end = RepeatEnd.Count(10))
    val filled = blank.copy(
        title = "Planning workshop",
        location = "Room 4",
        guests = listOf("mira@example.com", "sam@example.com"),
        repeat = Repeat.Rule(rule),
    )
    return EditorState(draft = filled, original = blank, suggestions = listOf("lena@example.com"))
}

@Composable
private fun Editor(page: EditorPage = EditorPage.Form, notice: Notice? = null) {
    val state = sample(ViewMode.Month).copy(notice = notice)
    val locale = LocalConfiguration.current.locales[0]
    AppTheme(RisoThemeDefaults.colors) {
        val links = ScreenLinks(RisoPaging(), onAction = {}, onUpdate = {}, onSettings = {}, platform = NoPlatform)
        val board = board(state, Settings(), formats(locale, is24Hour = false))
        EditorDialog(editor = draft(state), board = board, links = links, start = page)
    }
}

@PreviewTest
@Preview(name = "Wide", widthDp = 1280, heightDp = 900, locale = "en")
@Preview(name = "Narrow", widthDp = 540, heightDp = 720, locale = "en")
@Composable
private fun EditorForm() {
    Editor()
}

@PreviewTest
@Preview(name = "Wide", widthDp = 1280, heightDp = 900, locale = "en")
@Preview(name = "Narrow", widthDp = 540, heightDp = 720, locale = "en")
@Composable
private fun EditorFailure() {
    Editor(notice = Notice.SaveFailed)
}

@PreviewTest
@Preview(name = "Date", widthDp = 540, heightDp = 720, locale = "en")
@Composable
private fun EditorDate() {
    Editor(EditorPage.StartDate)
}

@PreviewTest
@Preview(name = "Time", widthDp = 540, heightDp = 720, locale = "en")
@Composable
private fun EditorTime() {
    Editor(EditorPage.StartTime)
}

@PreviewTest
@Preview(name = "Repeat", widthDp = 540, heightDp = 720, locale = "en")
@Composable
private fun EditorRepeat() {
    Editor(EditorPage.Repeat)
}

@PreviewTest
@Preview(name = "Zone", widthDp = 540, heightDp = 720, locale = "en")
@Composable
private fun EditorZone() {
    Editor(EditorPage.Zone)
}

@PreviewTest
@Preview(name = "Ink", widthDp = 400, heightDp = 840, locale = "en")
@Preview(name = "Large", widthDp = 360, heightDp = 700, locale = "ar", fontScale = 2f)
@Composable
private fun Preferences() {
    AppTheme(RisoThemeDefaults.darkColors) {
        RisoScaffold(
            topBar = { RisoTopBar(title = "Settings", onBack = {}) },
            primaryPane = { SettingsScreen(SettingsState(status = Status.Ready), {}, {}) },
        )
    }
}

@PreviewTest
@Preview(name = "Paper", widthDp = 540, heightDp = 360, locale = "en")
@Preview(name = "Large", widthDp = 360, heightDp = 700, locale = "ar", fontScale = 2f)
@Composable
private fun Updates() {
    AppTheme(RisoThemeDefaults.colors) {
        RisoScaffold(primaryPane = { UpdateSettings(SettingsExtras(version = "1.2.3")) })
    }
}
