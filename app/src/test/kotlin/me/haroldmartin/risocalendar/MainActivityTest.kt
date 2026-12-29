package me.haroldmartin.risocalendar

import android.app.Application
import android.content.Intent
import android.os.Parcel
import android.os.Parcelable
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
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
        writeToParcel(parcel, 0)
        parcel.setDataPosition(0)
        return Intent.CREATOR.createFromParcel(parcel).also { parcel.recycle() }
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
    fun aSenderCannotSetWhatTheCalendarRestores() {
        // These are the names the calendar saves its own view under.
        startsWith(Intent(Intent.ACTION_MAIN).putExtra("anchor", "not a day"))
        startsWith(Intent(Intent.ACTION_MAIN).putExtra("anchor", Long.MAX_VALUE))
        startsWith(Intent(Intent.ACTION_MAIN).putExtra("mode", 7).putExtra("tab", 7))
    }
}
