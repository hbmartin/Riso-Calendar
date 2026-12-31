package me.haroldmartin.risocalendar

import android.content.ClipboardManager
import android.content.Context
import android.widget.Magnifier
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.withKeyDown
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import me.haroldmartin.risocalendar.calendar.Access
import me.haroldmartin.risocalendar.calendar.CalendarState
import me.haroldmartin.risocalendar.settings.Settings
import me.haroldmartin.risocalendar.settings.SettingsModel
import me.haroldmartin.risocalendar.settings.SettingsStore
import me.haroldmartin.risocalendar.settings.ThemeChoice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.CompletableDeferred

internal object NoPlatform : Platform {
    override val version = "1.2.3"

    override fun requestCalendarAccess() = Unit

    override fun requestNotifications() = Unit

    override fun openNotificationSettings() = Unit

    override fun openAppSettings() = Unit

    override fun openAccounts() = Unit

    override fun openReleases() = false
}

/** A long press on text shows a magnifier. The real one crashes because Robolectric has no surface for it. */
@Implements(Magnifier::class)
class NoMagnifier {
    @Implementation
    fun show(sourceX: Float, sourceY: Float, x: Float, y: Float) = Unit
}

@RunWith(AndroidJUnit4::class)
class AppTest {
    @get:Rule val ui = createComposeRule()

    private class Memory : SettingsStore {
        var saved = Settings()
        var fail = false
        var readGate: CompletableDeferred<Unit>? = null
        var writeGate: CompletableDeferred<Unit>? = null
        var readCount = 0
        val writes = mutableListOf<Settings>()
        var failWrite: Int? = null

        override suspend fun read(): Settings {
            readCount++
            readGate?.await()
            return if (fail) throw IOException() else saved
        }

        override suspend fun save(settings: Settings) {
            writes.add(settings)
            writeGate?.await()
            if (fail || failWrite == writes.size) throw IOException()
            saved = settings
        }
    }

    private val store = Memory()

    private fun openSettings(keyboard: Boolean = false, platform: Platform = NoPlatform) {
        ui.setContent {
            val input = LocalInputModeManager.current
            LaunchedEffect(keyboard) {
                if (keyboard) input.requestInputMode(InputMode.Keyboard)
            }
            val model = androidx.compose.runtime.remember { SettingsModel(store) }
            val state by model.state.collectAsState()
            // Settings are reachable before calendar access is granted, so these tests need no calendar.
            val calendar = CalendarState(today = LocalDate.EPOCH, zone = ZoneOffset.UTC, now = 0, access = Access.Denied)
            App(state, calendar, AppHost(model::update, model::retry, onAction = {}, platform = platform))
        }
        ui.onNodeWithText("Settings").performClick()
    }

    @Test
    fun defaultsAndCommittedPreferences() {
        openSettings()
        ui.onNodeWithText("System").assertIsSelected()
        ui.onNodeWithText("Hardware paging").assertIsOn().performClick().assertIsOff()
        ui.onNodeWithText("Ink").performClick().assertIsSelected()
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithText("Settings").assertHasClickAction()
        assertEquals(Settings(ThemeChoice.Ink, false), store.saved)
    }

    @Test
    fun checkingForUpdatesOpensTheNewestRelease() {
        var opened = 0
        val browser = object : Platform by NoPlatform {
            override fun openReleases(): Boolean {
                opened++
                return true
            }
        }
        openSettings(platform = browser)
        ui.onNodeWithText("Version 1.2.3").performScrollTo().assertExists()
        ui.onNodeWithText("Check for updates").performScrollTo().performClick()
        ui.waitForIdle()
        assertEquals(1, opened)
        ui.onNodeWithText("No web browser found", substring = true).assertDoesNotExist()
    }

    @Test
    fun aMissingBrowserIsExplainedAboveTheAddressAndClearsOnceOpened() {
        var hasBrowser = false
        val browser = object : Platform by NoPlatform {
            override fun openReleases(): Boolean = hasBrowser
        }
        openSettings(platform = browser)
        val check = ui.onNodeWithText("Check for updates").performScrollTo()
        check.performClick()
        val message = ui.onNodeWithText("No web browser found", substring = true)
            .performScrollTo()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
        val hint = ui.onNodeWithText("github.com/hbmartin/Riso-Calendar/releases/latest", substring = true)
            .performScrollTo()
            .assertExists()
        assertTrue(message.fetchSemanticsNode().boundsInRoot.top < hint.fetchSemanticsNode().boundsInRoot.top)
        // A second try changes nothing, so the message stays.
        check.performScrollTo().performClick()
        ui.onNodeWithText("No web browser found", substring = true).assertExists()
        // Once a browser is available, opening the release clears the error.
        hasBrowser = true
        check.performScrollTo().performClick()
        ui.onNodeWithText("No web browser found", substring = true).assertDoesNotExist()
    }

    @Test
    fun keyboardActivatesCheckForUpdatesAndKeepsFocus() {
        openSettings(keyboard = true)
        val check = ui.onNodeWithText("Check for updates").performScrollTo()
        check.performSemanticsAction(SemanticsActions.RequestFocus)
        check.assertIsFocused().performKeyInput { pressKey(Key.Enter) }
        check.assertIsFocused()
        ui.onNodeWithText("No web browser found", substring = true).assertExists()
    }

    @Test
    fun keysSkipTheReleaseAddress() {
        openSettings(keyboard = true)
        val check = ui.onNodeWithText("Check for updates").performScrollTo()
        check.performSemanticsAction(SemanticsActions.RequestFocus)
        check.assertIsFocused().performKeyInput { pressKey(Key.DirectionDown) }
        ui.onNodeWithText("Diagnostics").assertIsFocused()
    }

    @Test
    @Config(shadows = [NoMagnifier::class])
    fun aLongPressSelectsTheReleaseAddressToCopy() {
        openSettings()
        ui.onNodeWithText("github.com/hbmartin/Riso-Calendar/releases/latest", substring = true)
            .performScrollTo()
            .performTouchInput { longClick() }
        // The selection handles have windows of their own, so the screen is the first root.
        ui.onAllNodes(isRoot()).onFirst().performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(Key.C) } }
        val clipboard = ApplicationProvider.getApplicationContext<Context>().getSystemService(ClipboardManager::class.java)
        val copied = clipboard.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
        assertTrue(copied.isNotBlank() && copied in "github.com/hbmartin/Riso-Calendar/releases/latest")
    }

    @Test
    fun aBlankVersionDoesNotRenderADanglingLabel() {
        val blank = object : Platform by NoPlatform {
            override val version = ""
        }
        openSettings(platform = blank)
        ui.onNodeWithText("Updates").performScrollTo().assertExists()
        ui.onNodeWithText("Version ", substring = true).assertDoesNotExist()
    }

    @Test
    fun keyboardFocusSurvivesSlowWrite() {
        val gate = CompletableDeferred<Unit>()
        store.writeGate = gate
        openSettings(keyboard = true)
        val ink = ui.onNodeWithText("Ink")
        ink.performSemanticsAction(SemanticsActions.RequestFocus)
        ink.assertIsFocused().performKeyInput { pressKey(Key.Enter) }
        ink.assertIsFocused().assertIsEnabled()
        ui.onNodeWithText("Hardware paging").assertIsEnabled()
        ui.onNodeWithText("System").assertIsSelected()
        gate.complete(Unit)
        ink.assertIsSelected().assertIsFocused()
    }

    @Test
    fun pagingDuringThemeSavePersistsBothEditsInOrder() {
        val gate = CompletableDeferred<Unit>()
        store.writeGate = gate
        openSettings()
        ui.onNodeWithText("Ink").performClick()
        ui.onNodeWithText("Hardware paging").performClick()
        ui.waitForIdle()
        assertEquals(listOf(Settings(ThemeChoice.Ink, true)), store.writes)
        gate.complete(Unit)
        ui.onNodeWithText("Ink").assertIsSelected()
        ui.onNodeWithText("Hardware paging").assertIsOff()
        assertEquals(Settings(ThemeChoice.Ink, false), store.saved)
        assertEquals(2, store.writes.size)
    }

    @Test
    fun repeatedOffRequestsDuringSlowSaveStayOff() {
        val gate = CompletableDeferred<Unit>()
        store.writeGate = gate
        openSettings()
        val paging = ui.onNodeWithText("Hardware paging")
        paging.assertIsOn().performClick().assertIsOn().performClick()
        gate.complete(Unit)
        paging.assertIsOff()
        assertEquals(listOf(Settings(isHardwarePagingEnabled = false)), store.writes)
        paging.performClick().assertIsOn()
    }

    @Test
    fun repeatedOffRequestDuringWriteRetryStaysOff() {
        store.failWrite = 1
        openSettings()
        val paging = ui.onNodeWithText("Hardware paging")
        paging.performClick()
        val gate = CompletableDeferred<Unit>()
        store.writeGate = gate
        ui.onNodeWithText("Retry").performClick()
        paging.performScrollTo().assertIsOn().performClick()
        gate.complete(Unit)
        paging.assertIsOff()
        assertEquals(false, store.saved.isHardwarePagingEnabled)
        assertEquals(2, store.writes.size)
    }

    @Test
    fun writeRetryKeepsItsTargetUntilTheSaveFinishes() {
        store.failWrite = 1
        openSettings()
        ui.onNodeWithText("Ink").performClick()
        val gate = CompletableDeferred<Unit>()
        store.writeGate = gate
        val retry = ui.onNodeWithText("Retry").performScrollTo()
        val bounds = retry.fetchSemanticsNode().boundsInRoot
        retry.performClick()
        assertEquals(bounds, retry.fetchSemanticsNode().boundsInRoot)
        retry.performClick()
        ui.waitForIdle()
        assertEquals(2, store.writes.size)
        gate.complete(Unit)
        retry.assertDoesNotExist()
        ui.onNodeWithText("Ink").assertIsSelected()
        assertEquals(ThemeChoice.Ink, store.saved.theme)
        assertEquals(2, store.writes.size)
    }

    @Test
    fun queuedEditsCoalesceAndRetryFromLastSuccessfulWrite() {
        val gate = CompletableDeferred<Unit>()
        store.writeGate = gate
        store.failWrite = 2
        openSettings()
        ui.onNodeWithText("Paper").performClick()
        ui.onNodeWithText("Hardware paging").performClick()
        ui.onNodeWithText("Ink").performClick()
        gate.complete(Unit)
        ui.onNodeWithText("Paper").assertIsSelected()
        ui.onNodeWithText("Hardware paging").assertIsOn()
        assertEquals(Settings(ThemeChoice.Paper, true), store.saved)
        val desired = Settings(ThemeChoice.Ink, false)
        assertEquals(listOf(store.saved, desired), store.writes)
        ui.onNodeWithText("Retry").performClick()
        ui.onNodeWithText("Ink").assertIsSelected()
        ui.onNodeWithText("Hardware paging").assertIsOff()
        assertEquals(desired, store.saved)
    }

    @Test
    fun editingAfterFailedSavePreservesOtherQueuedChanges() {
        val gate = CompletableDeferred<Unit>()
        store.writeGate = gate
        store.failWrite = 1
        openSettings()
        ui.onNodeWithText("Paper").performClick()
        ui.onNodeWithText("Hardware paging").performClick()
        gate.complete(Unit)
        ui.onNodeWithText("Retry").assertExists()
        ui.onNodeWithText("Ink").performScrollTo().performClick()
        ui.onNodeWithText("Ink").assertIsSelected()
        ui.onNodeWithText("Hardware paging").assertIsOff()
        assertEquals(Settings(ThemeChoice.Ink, false), store.saved)
    }

    @Test
    fun togglingAgainAfterFailureUsesTheVisibleSwitch() {
        store.failWrite = 1
        openSettings()
        val paging = ui.onNodeWithText("Hardware paging")
        paging.performClick().assertIsOn()
        ui.onNodeWithText("Retry").assertExists()
        paging.performScrollTo().performClick().assertIsOff()
        assertEquals(false, store.saved.isHardwarePagingEnabled)
    }

    @Test
    fun slowReadRetryKeepsSettingsVisibleAndProtectsStoredValues() {
        store.fail = true
        store.saved = Settings(ThemeChoice.Paper, false)
        openSettings(keyboard = true)
        store.fail = false
        val gate = CompletableDeferred<Unit>()
        store.readGate = gate
        val retry = ui.onNodeWithText("Retry")
        retry.performSemanticsAction(SemanticsActions.RequestFocus)
        retry.performKeyInput { pressKey(Key.Enter) }
        retry.assertIsFocused().performKeyInput { pressKey(Key.Enter) }
        ui.onNodeWithText("Hardware paging").assertIsNotEnabled()
        assertEquals(2, store.readCount)
        gate.complete(Unit)
        ui.onNodeWithText("Paper").assertIsSelected()
        ui.onNodeWithText("Hardware paging").assertIsEnabled().assertIsOff()
    }

    @Test
    fun failedReadDoesNotOverwritePreferences() {
        store.saved = Settings(ThemeChoice.Paper, false)
        store.fail = true
        openSettings()
        ui.onNodeWithText("Could not load settings. Using defaults.").assertExists()
        store.fail = false
        ui.onNodeWithText("Retry").performClick()
        ui.onNodeWithText("Paper").assertIsSelected()
        ui.onNodeWithText("Hardware paging").assertIsOff()
    }

    @Test
    fun failedWriteRetainsSelectionAndCanRetry() {
        openSettings()
        store.fail = true
        ui.onNodeWithText("Ink").performClick()
        ui.onNodeWithText("System").assertIsSelected()
        assertEquals(Settings(), store.saved)
        store.fail = false
        ui.onNodeWithText("Retry").performClick()
        ui.onNodeWithText("Ink").assertIsSelected()
        assertEquals(ThemeChoice.Ink, store.saved.theme)
    }

    private fun focusLongItem() {
        ui.onNodeWithText("Diagnostics").performScrollTo().performClick()
        ui.onNodeWithText("Long item").performScrollTo().performClick()
        ui.onNodeWithTag("test-pane").performScrollTo().performSemanticsAction(SemanticsActions.RequestFocus)
        ui.onNodeWithText("Focus · Read-only pane", substring = true).assertExists()
    }

    @Test
    fun focusedPanePagesInBothDirections() {
        openSettings()
        focusLongItem()
        ui.onNodeWithTag("test-pane").performKeyInput { pressKey(Key.VolumeDown) }
        ui.onNodeWithText("Last page movement · Forward", substring = true).assertExists()
        ui.onNodeWithTag("test-pane").performKeyInput { pressKey(Key.VolumeUp) }
        ui.onNodeWithText("Last page movement · Backward", substring = true).assertExists()
    }

    @Test
    fun disabledHardwarePagingLeavesTheViewportStill() {
        openSettings()
        ui.onNodeWithText("Hardware paging").performScrollTo().performClick().assertIsOff()
        focusLongItem()
        ui.onNodeWithTag("test-pane").performKeyInput { pressKey(Key.VolumeDown) }
        ui.onNodeWithText("Last page movement · None", substring = true).assertExists()
    }

    @Test
    fun debugFixturesAreIsolated() {
        openSettings()
        ui.onNodeWithText("Diagnostics").performScrollTo().performClick()
        ui.onNodeWithText("Write failure").performScrollTo().performClick()
        ui.onNodeWithText("Retry").performScrollTo().performClick()
        ui.onNodeWithText("Ink").performScrollTo().performClick()
        ui.onNodeWithText("Reset").performScrollTo().performClick()
        ui.onNodeWithText("No items").assertExists()
        assertEquals(Settings(), store.saved)
    }
}
