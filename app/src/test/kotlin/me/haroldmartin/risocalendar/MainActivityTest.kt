package me.haroldmartin.risocalendar

import android.app.Application
import android.content.Intent
import android.os.Bundle
import android.os.Parcel
import android.os.Parcelable
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import me.haroldmartin.risocalendar.calendar.CalendarModel
import me.haroldmartin.risocalendar.calendar.Nav
import me.haroldmartin.risocalendar.calendar.PaneTab
import me.haroldmartin.risocalendar.settings.ViewMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class MainActivityTest {
    private val app: Application = RuntimeEnvironment.getApplication()

    // It has no CREATOR, so reading it back fails the way a class from another app does.
    private class Unreadable : Parcelable {
        override fun describeContents() = 0

        override fun writeToParcel(dest: Parcel, flags: Int) = Unit
    }

    // The intent as it arrives from another app: packed, and only unpacked once somebody reads the extras.
    private fun Intent.delivered(): Intent {
        val parcel = Parcel.obtain()
        return try {
            writeToParcel(parcel, 0)
            parcel.setDataPosition(0)
            Intent.CREATOR.createFromParcel(parcel)
        } finally {
            parcel.recycle()
        }
    }

    private fun startsWith(intent: Intent) {
        Robolectric.buildActivity(MainActivity::class.java, intent.delivered()).use { controller ->
            controller.setup()
            assertEquals(Lifecycle.State.RESUMED, controller.get().lifecycle.currentState)
        }
    }

    @Test
    fun aColdStartSurvivesExtrasItCannotRead() {
        startsWith(Intent(Intent.ACTION_MAIN).putExtra("stranger", Unreadable()))
        startsWith(app.launchIntent(LaunchRequest.Day(LocalDate.of(2026, 12, 29))).putExtra("stranger", Unreadable()))
    }

    @Test
    fun aNewIntentSurvivesExtrasItCannotRead() {
        Robolectric.buildActivity(MainActivity::class.java, Intent(Intent.ACTION_MAIN)).use { controller ->
            controller.setup()
            val unreadable = Intent(Intent.ACTION_VIEW).putExtra("stranger", Unreadable()).delivered()
            controller.newIntent(unreadable)
            assertEquals(Lifecycle.State.RESUMED, controller.get().lifecycle.currentState)
        }
    }

    @Test
    fun theNewestReleaseOpensInTheBrowser() {
        Robolectric.buildActivity(MainActivity::class.java, Intent(Intent.ACTION_MAIN)).use { controller ->
            val activity = controller.setup().get()
            assertTrue(activity.openReleases())
            val sent = shadowOf(activity).nextStartedActivity
            assertEquals(Intent.ACTION_VIEW, sent.action)
            assertTrue(sent.hasCategory(Intent.CATEGORY_BROWSABLE))
            assertEquals("https://github.com/hbmartin/Riso-Calendar/releases/latest", sent.dataString)
            assertTrue(Regex("""\d+(\.\d+)+.*""").matches(activity.version))
        }
    }

    @Test
    fun aDeviceWithoutABrowserIsReported() {
        shadowOf(app).checkActivities(true)
        Robolectric.buildActivity(MainActivity::class.java, Intent(Intent.ACTION_MAIN)).use { controller ->
            assertFalse(controller.setup().get().openReleases())
        }
    }

    @Test
    fun aSenderCannotSetWhatTheCalendarRestores() {
        // These are the names the calendar saves its own view under.
        startsWith(Intent(Intent.ACTION_MAIN).putExtra("anchor", "not a day"))
        startsWith(Intent(Intent.ACTION_MAIN).putExtra("anchor", Long.MAX_VALUE))
        startsWith(Intent(Intent.ACTION_MAIN).putExtra("mode", 7).putExtra("tab", 7))
        val spoofed = Intent(Intent.ACTION_MAIN)
            .putExtra("mode", ViewMode.Year.name)
            .putExtra("tab", PaneTab.Calendars.name)
            .putExtra("anchor", LocalDate.of(2020, 1, 1).toEpochDay())
        Robolectric.buildActivity(MainActivity::class.java, spoofed.delivered()).use { controller ->
            controller.setup()
            val state = ViewModelProvider(controller.get())[CalendarModel::class.java].state.value
            assertNull(state.mode)
            assertEquals(PaneTab.Agenda, state.tab)
            assertNotEquals(LocalDate.of(2020, 1, 1), state.anchor)
        }
    }

    @Test
    fun aSavedViewStillRestoresAcrossProcessDeath() {
        val chosen = LocalDate.of(2027, 2, 14)
        val saved = Bundle()
        Robolectric.buildActivity(MainActivity::class.java, Intent(Intent.ACTION_MAIN)).use { first ->
            first.setup()
            val model = ViewModelProvider(first.get())[CalendarModel::class.java]
            model.onAction(Nav.Mode(ViewMode.Year))
            model.onAction(Nav.Day(chosen))
            model.onAction(Nav.Tab(PaneTab.Calendars))
            first.saveInstanceState(saved)
        }
        val spoofed = Intent(Intent.ACTION_MAIN)
            .putExtra("mode", ViewMode.Week.name)
            .putExtra("tab", PaneTab.Invites.name)
            .putExtra("anchor", LocalDate.of(2020, 1, 1).toEpochDay())
        Robolectric.buildActivity(MainActivity::class.java, spoofed.delivered()).use { restored ->
            restored.setup(saved)
            val state = ViewModelProvider(restored.get())[CalendarModel::class.java].state.value
            assertEquals(ViewMode.Year, state.mode)
            assertEquals(chosen, state.anchor)
            assertEquals(PaneTab.Calendars, state.tab)
        }
    }
}
