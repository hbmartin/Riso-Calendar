package me.haroldmartin.risocalendar.calendar

import androidx.activity.ComponentDialog
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CompletableDeferred
import me.haroldmartin.riso.RisoPaletteColor
import me.haroldmartin.risocalendar.App
import me.haroldmartin.risocalendar.AppHost
import me.haroldmartin.risocalendar.Platform
import me.haroldmartin.risocalendar.data.CalendarRepository
import me.haroldmartin.risocalendar.data.EditTarget
import me.haroldmartin.risocalendar.data.EventDetail
import me.haroldmartin.risocalendar.data.EventDraft
import me.haroldmartin.risocalendar.data.EventInstance
import me.haroldmartin.risocalendar.data.Frequency
import me.haroldmartin.risocalendar.diagnostics.SampleCalendar
import me.haroldmartin.risocalendar.editor.repeating
import me.haroldmartin.risocalendar.editor.startingOn
import me.haroldmartin.risocalendar.settings.Settings
import me.haroldmartin.risocalendar.settings.SettingsModel
import me.haroldmartin.risocalendar.settings.SettingsStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

private const val LANDSCAPE = "w1280dp-h800dp-land-mdpi"
private const val PORTRAIT = "w800dp-h1280dp-port-mdpi"
private const val SMALL = "w360dp-h640dp-port-mdpi"

@RunWith(AndroidJUnit4::class)
class CalendarScreenTest {
    @get:Rule val ui = createComposeRule()

    private class Memory : SettingsStore {
        var saved = Settings()

        override suspend fun read(): Settings = saved

        override suspend fun save(settings: Settings) {
            saved = settings
        }
    }

    private class Recorder : Platform {
        val calls = mutableListOf<String>()
        override val version = "1.2.3"

        override fun requestCalendarAccess() {
            calls += "calendar"
        }

        override fun requestNotifications() {
            calls += "notifications"
        }

        override fun openNotificationSettings() {
            calls += "notification settings"
        }

        override fun openAppSettings() {
            calls += "app settings"
        }

        override fun openAccounts() {
            calls += "accounts"
        }

        override fun openReleases(): Boolean = calls.add("releases")
    }

    private val clock = Clock.fixed(Instant.parse("2026-12-29T10:10:00Z"), ZoneOffset.UTC)
    private val store = Memory()
    private val platform = Recorder()
    private var back: OnBackPressedDispatcher? = null
    private lateinit var model: CalendarModel

    private fun show(isGranted: Boolean = true, repository: CalendarRepository = SampleCalendar(clock)) {
        val settings = SettingsModel(store)
        model = CalendarModel(
            repository = repository,
            settings = { settings.state.value.settings },
            saved = SavedStateHandle(),
            clock = { clock },
        )
        model.onAction(Device.Access(isGranted))
        ui.setContent {
            back = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            val saved by settings.state.collectAsState()
            val state by model.state.collectAsState()
            App(saved, state, AppHost(settings::update, settings::retry, model::onAction, platform))
        }
        ui.waitForIdle()
    }

    private fun pressBack() {
        ui.runOnUiThread { back?.onBackPressed() }
        ui.waitForIdle()
    }

    // A dialog is a window of its own with its own Back handling.
    private fun pressBackInDialog() {
        ui.waitForIdle()
        ui.runOnUiThread { (ShadowDialog.getLatestDialog() as ComponentDialog).onBackPressedDispatcher.onBackPressed() }
        ui.waitForIdle()
    }

    // The day buttons of the editor's date page. The month behind the dialog describes its days the same way.
    private fun dayChoice(date: String) =
        ui.onNode(hasContentDescription(date) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))

    private fun inPane(tag: String, text: String) = ui.onNode(hasText(text) and hasAnyAncestor(hasTestTag(tag)))

    private fun bounds(tag: String): Rect = ui.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot

    private fun SemanticsNodeInteraction.bounds(): Rect = fetchSemanticsNode().boundsInRoot

    // A tap that doesn't depend on how far a list or the timeline happens to be scrolled.
    private fun SemanticsNodeInteraction.tap() = performSemanticsAction(SemanticsActions.OnClick)

    private fun assertTodayIsInLineWithTheToggle() {
        val today = inPane(TAG_CALENDAR, "Today").assertHasClickAction().bounds()
        val year = inPane(TAG_CALENDAR, "Year").bounds()
        assertTrue("Today follows the toggle", today.left >= year.right)
        assertTrue("Today shares the toggle's line", today.center.y in year.top..year.bottom)
        assertTrue("Today sits at the end of the header", bounds(TAG_CALENDAR).right - today.right < today.width)
    }

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun aWideWindowHasTheSidePaneOnTheLeftThird() {
        show()
        val side = bounds(TAG_SIDE)
        val calendar = bounds(TAG_CALENDAR)
        assertTrue(side.right <= calendar.left)
        assertEquals(2f, calendar.width / side.width, 0.05f)
        ui.onNodeWithTag(TAG_INVITES).assertDoesNotExist()
        inPane(TAG_SIDE, "Agenda").assertIsSelected()
        inPane(TAG_SIDE, "Calendars").assertHasClickAction()
        inPane(TAG_SIDE, "Invites (2)").assertHasClickAction()
        inPane(TAG_CALENDAR, "Month").assertIsSelected()
        inPane(TAG_CALENDAR, "December 2026").assertExists()
        assertTodayIsInLineWithTheToggle()
        ui.onNodeWithText("New event").assertHasClickAction()
        assertTrue(ui.onNodeWithText("New event").bounds().top >= calendar.bottom)
    }

    @Test
    @Config(qualifiers = PORTRAIT)
    fun aTallWindowHasTheCalendarOnTopAndInvitesLowerRight() {
        show()
        val side = bounds(TAG_SIDE)
        val calendar = bounds(TAG_CALENDAR)
        val invites = bounds(TAG_INVITES)
        assertTrue(calendar.bottom <= side.top)
        assertTrue(calendar.bottom <= invites.top)
        assertTrue(side.right <= invites.left)
        assertEquals(1f, side.width / invites.width, 0.05f)
        assertEquals(1f, calendar.height / side.height, 0.05f)
        assertEquals(calendar.width, invites.right - side.left, 1f)
        inPane(TAG_INVITES, "Invites (2)").assertExists()
        inPane(TAG_INVITES, "Book club").assertHasClickAction()
        inPane(TAG_SIDE, "Agenda").assertIsSelected()
        inPane(TAG_SIDE, "Invites (2)").assertDoesNotExist()
        assertTodayIsInLineWithTheToggle()
        ui.onNodeWithText("New event").assertHasClickAction()
    }

    @Test
    @Config(qualifiers = SMALL)
    fun aSmallReaderKeepsEveryPartWithinReach() {
        show()
        val root = ui.onRoot().bounds()
        listOf(TAG_CALENDAR, TAG_SIDE, TAG_INVITES).forEach { tag ->
            val pane = bounds(tag)
            assertTrue("$tag is on screen", pane.width > 0 && pane.height > 0 && pane.bottom <= root.bottom)
        }
        // The header wraps here. Today still ends the toggle's line.
        val today = inPane(TAG_CALENDAR, "Today").assertHasClickAction().bounds()
        val year = inPane(TAG_CALENDAR, "Year").bounds()
        assertTrue(today.left >= year.right && today.center.y in year.top..year.bottom)
        ui.onNodeWithText("New event").assertHasClickAction()
        ui.onNodeWithText("Settings").assertHasClickAction()
    }

    private fun agendaEventOpensInBothPanes() {
        show()
        ui.onNodeWithContentDescription("Next").performClick()
        inPane(TAG_CALENDAR, "January 2027").assertExists()
        inPane(TAG_SIDE, "Dentist").tap()
        inPane(TAG_CALENDAR, "December 2026").assertExists()
        inPane(TAG_SIDE, "12 Elm Street").assertExists()
        inPane(TAG_SIDE, "Back").assertHasClickAction()
        inPane(TAG_SIDE, "Lunch with Mira").assertDoesNotExist()
        pressBack()
        inPane(TAG_SIDE, "12 Elm Street").assertDoesNotExist()
        inPane(TAG_SIDE, "Lunch with Mira").assertExists()
        inPane(TAG_SIDE, "Dentist").tap()
        inPane(TAG_SIDE, "Back").performClick()
        inPane(TAG_SIDE, "Lunch with Mira").assertExists()
    }

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun anAgendaEventOpensInTheCalendarAndTheSidePaneWhenWide() = agendaEventOpensInBothPanes()

    @Test
    @Config(qualifiers = PORTRAIT)
    fun anAgendaEventOpensInTheCalendarAndTheSidePaneWhenTall() = agendaEventOpensInBothPanes()

    private fun calendarEventOpensInTheSidePane() {
        show()
        inPane(TAG_CALENDAR, "Week").performClick().assertIsSelected()
        inPane(TAG_CALENDAR, "Design review").tap()
        inPane(TAG_SIDE, "Room 4").assertExists()
        inPane(TAG_CALENDAR, "Week").assertIsSelected()
        pressBack()
        inPane(TAG_SIDE, "Room 4").assertDoesNotExist()
        inPane(TAG_SIDE, "Agenda").assertIsSelected()
    }

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun aCalendarEventOpensInTheSidePaneWhenWide() = calendarEventOpensInTheSidePane()

    @Test
    @Config(qualifiers = PORTRAIT)
    fun aCalendarEventOpensInTheSidePaneWhenTall() = calendarEventOpensInTheSidePane()

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun aMonthInTheYearViewCanBeOpenedByAScreenReader() {
        show()
        inPane(TAG_CALENDAR, "Year").performClick()
        val march = ui.onNode(hasContentDescription("March", substring = true) and hasAnyAncestor(hasTestTag(TAG_CALENDAR)))
        march.assertHasClickAction().tap()
        inPane(TAG_CALENDAR, "March 2026").assertExists()
    }

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun todayBringsTheCalendarBackFromAnyView() {
        show()
        ui.onNodeWithContentDescription("Previous").performClick().performClick()
        inPane(TAG_CALENDAR, "October 2026").assertExists()
        inPane(TAG_CALENDAR, "Today").performClick()
        inPane(TAG_CALENDAR, "December 2026").assertExists()
        inPane(TAG_CALENDAR, "Year").performClick().assertIsSelected()
        inPane(TAG_CALENDAR, "2026").assertExists()
        ui.onNodeWithContentDescription("Next").performClick()
        inPane(TAG_CALENDAR, "2027").assertExists()
        inPane(TAG_CALENDAR, "Today").performClick()
        inPane(TAG_CALENDAR, "2026").assertExists()
    }

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun backLeavesTheDetailBeforeTheSearch() {
        show()
        ui.onNodeWithText("Search").performClick()
        ui.onNode(hasSetTextAction()).performTextInput("dent")
        inPane(TAG_SIDE, "Dentist").tap()
        inPane(TAG_SIDE, "12 Elm Street").assertExists()
        pressBack()
        inPane(TAG_SIDE, "12 Elm Street").assertDoesNotExist()
        ui.onNode(hasSetTextAction()).assertExists()
        inPane(TAG_SIDE, "Dentist").assertExists()
        pressBack()
        ui.onNode(hasSetTextAction()).assertDoesNotExist()
        inPane(TAG_SIDE, "Agenda").assertIsSelected()
    }

    @Test
    @Config(qualifiers = PORTRAIT)
    fun answeringAnInvitationClearsItFromTheInbox() {
        show()
        inPane(TAG_INVITES, "Book club").tap()
        inPane(TAG_SIDE, "Going?").assertExists()
        inPane(TAG_SIDE, "Yes").tap()
        inPane(TAG_INVITES, "Book club").assertDoesNotExist()
        inPane(TAG_INVITES, "Invites (1)").assertExists()
        inPane(TAG_SIDE, "Yes").assertIsSelected()
    }

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun hidingACalendarAndChoosingItsColorAreSaved() {
        show()
        val team = model.state.value.calendars.first { it.name == "Team" }
        inPane(TAG_SIDE, "Calendars").performClick()
        inPane(TAG_SIDE, "Team").tap()
        ui.waitForIdle()
        assertEquals(setOf(team.id), store.saved.hidden)
        ui.onNodeWithContentDescription("Color of Team").tap()
        ui.onNode(hasContentDescription("Purple")).tap()
        ui.waitForIdle()
        assertEquals(mapOf(team.id to RisoPaletteColor.Purple), store.saved.colors)
        ui.onNode(hasContentDescription("Purple")).assertDoesNotExist()
        inPane(TAG_SIDE, "Agenda").performClick()
        inPane(TAG_SIDE, "Lunch with Mira").assertExists()
        inPane(TAG_SIDE, "Design review").assertDoesNotExist()
        inPane(TAG_CALENDAR, "Design review").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun aNewEventIsWrittenInTheDialogAndShowsInTheAgenda() {
        show()
        ui.onNodeWithText("New event").performClick()
        ui.onNodeWithText("Save").assertHasClickAction()
        ui.onAllNodes(hasSetTextAction())[0].performTextInput("Picnic")
        ui.onNode(hasText("Starts")).tap()
        ui.onNodeWithText("Start date").assertExists()
        dayChoice("Wed, Dec 30, 2026").tap()
        ui.onNode(hasText("Starts") and hasText("Wed, Dec 30, 2026")).assertExists()
        ui.onNode(hasText("Ends") and hasText("Wed, Dec 30, 2026")).assertExists()
        ui.onNodeWithText("Save").performClick()
        ui.onNodeWithText("Save").assertDoesNotExist()
        inPane(TAG_SIDE, "Picnic").assertHasClickAction()
        val saved = model.state.value.agenda.first { it.title == "Picnic" }
        assertEquals(Instant.parse("2026-12-30T10:30:00Z").toEpochMilli(), saved.begin)
        assertEquals(Instant.parse("2026-12-30T11:30:00Z").toEpochMilli(), saved.end)
    }

    @Test
    @Config(qualifiers = PORTRAIT)
    fun anEventThatEndsBeforeItStartsCannotBeSaved() {
        show()
        ui.onNodeWithText("New event").performClick()
        ui.onNode(hasText("Ends")).tap()
        ui.onNodeWithText("End date").assertExists()
        dayChoice("Mon, Dec 28, 2026").tap()
        ui.onNodeWithText("The event ends before it starts.").assertExists()
        ui.onNodeWithText("Save").assertIsNotEnabled()
    }

    @Test
    @Config(qualifiers = PORTRAIT)
    fun leavingAChangedDraftAsksBeforeDiscardingIt() {
        show()
        ui.onNodeWithText("New event").performClick()
        ui.onAllNodes(hasSetTextAction())[0].performTextInput("Picnic")
        pressBackInDialog()
        ui.onNodeWithText("Discard").assertHasClickAction()
        ui.onNodeWithText("Save").assertExists()
        ui.onNodeWithText("Discard").performClick()
        ui.onNodeWithText("Save").assertDoesNotExist()
        assertTrue(model.state.value.agenda.none { it.title == "Picnic" })
    }

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun backOnAnEditorPageReturnsToTheForm() {
        show()
        ui.onNodeWithText("New event").performClick()
        ui.onNode(hasText("Repeat")).tap()
        ui.onNodeWithText("Weekly").performClick().assertIsSelected()
        ui.onNodeWithText("On a date").performClick()
        ui.onNode(hasText("Last day of the series")).tap()
        dayChoice("Fri, Jan 29, 2027").assertIsSelected()
        pressBackInDialog()
        ui.onNodeWithText("The series ends").assertExists()
        pressBackInDialog()
        ui.onNode(hasText("Repeat") and hasText("Every week until", substring = true)).assertExists()
        ui.onNodeWithText("Save").assertHasClickAction()
    }

    private fun aFailedSaveIsToldInTheEditor() {
        val real = SampleCalendar(clock)
        val answers = mutableListOf<CompletableDeferred<Boolean>>()
        val slow = object : CalendarRepository by real {
            override suspend fun save(draft: EventDraft, target: EditTarget?): Boolean =
                CompletableDeferred<Boolean>().also { answers += it }.await() && real.save(draft, target)
        }
        show(repository = slow)
        ui.onNodeWithText("New event").performClick()
        val title = ui.onAllNodes(hasSetTextAction())[0]
        title.performTextInput("Picnic")
        ui.onNodeWithText("Save").performClick()
        // The draft is on its way, so the field must not show words that would not be stored.
        title.performTextInput(" in the park")
        title.assert(hasText("Picnic")).assert(!hasText("in the park", substring = true))
        ui.onNode(hasText("Repeat")).tap()
        ui.onNodeWithText("Weekly").assertDoesNotExist()
        ui.onNodeWithText("Save").assertExists()
        answers[0].complete(false)
        val failure = "Could not save the event. Your changes are still in the editor."
        ui.onNode(hasText(failure) and hasAnyAncestor(isDialog())).assertIsDisplayed()
        ui.onNodeWithText("Save").assertIsEnabled().performClick()
        ui.onNodeWithText(failure).assertDoesNotExist()
        answers[1].complete(true)
        ui.onNodeWithText("Save").assertDoesNotExist()
        assertEquals("Picnic", model.state.value.agenda.single { it.title.startsWith("Picnic") }.title)
    }

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun aFailedSaveIsToldInTheWideEditor() = aFailedSaveIsToldInTheEditor()

    @Test
    @Config(qualifiers = SMALL)
    fun aFailedSaveIsToldInTheSmallEditor() = aFailedSaveIsToldInTheEditor()

    @Test
    @Config(qualifiers = PORTRAIT)
    fun aSeriesTheClocksWouldShiftSaysWhyItCannotBeSaved() {
        show()
        val gap = LocalDateTime.of(2026, 3, 8, 2, 30)
        val edit = { change: (EventDraft) -> EventDraft -> ui.runOnUiThread { model.onAction(Write.Change(change)) } }
        ui.runOnUiThread { model.onAction(Write.New(gap)) }
        edit { it.copy(title = "Backup", zone = ZoneId.of("America/New_York")).repeating(Frequency.Daily) }
        val reason = "The clocks skip this time on the first day of the series. Choose another time or day."
        ui.onNodeWithText(reason).assertExists()
        ui.onNodeWithText("Save").assertIsNotEnabled()
        edit { it.startingOn(LocalDate.of(2026, 3, 9)) }
        ui.onNodeWithText(reason).assertDoesNotExist()
        ui.onNodeWithText("Save").assertIsEnabled()
    }

    @Test
    @Config(qualifiers = PORTRAIT)
    fun remindersFromOtherAppsSayWhenTheyFire() {
        val real = SampleCalendar(clock)
        val custom = object : CalendarRepository by real {
            override suspend fun detail(instance: EventInstance): EventDetail? =
                real.detail(instance)?.copy(reminders = listOf(-540, -1, 7))
        }
        show(repository = custom)
        inPane(TAG_SIDE, "Dentist").tap()
        listOf("9 hours after the start", "Calendar's default", "7 minutes before").forEach {
            ui.onNodeWithText("Reminder: $it").assertExists()
        }
    }

    @Test
    @Config(qualifiers = PORTRAIT)
    fun withoutAccessTheAppAsksOnlyWhenTold() {
        show(isGranted = false)
        assertTrue(platform.calls.isEmpty())
        ui.onNodeWithText("New event").assertDoesNotExist()
        ui.onNodeWithText("Settings").assertHasClickAction()
        ui.onNodeWithText("Allow calendar access").performClick()
        assertEquals(listOf("calendar"), platform.calls)
        model.onAction(Device.Access(isGranted = true))
        ui.waitForIdle()
        inPane(TAG_SIDE, "Lunch with Mira").assertExists()
        ui.onNodeWithText("New event").assertHasClickAction()
    }
}
