package me.haroldmartin.risocalendar

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toDrawable
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.lifecycle.DEFAULT_ARGS_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.MutableCreationExtras
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import me.haroldmartin.risocalendar.calendar.CalendarModel
import me.haroldmartin.risocalendar.calendar.Device
import me.haroldmartin.risocalendar.diagnostics.calendarRepository
import me.haroldmartin.risocalendar.diagnostics.sampleMode
import me.haroldmartin.risocalendar.reminders.createReminderChannel
import me.haroldmartin.risocalendar.settings.DeviceSettings
import me.haroldmartin.risocalendar.settings.SettingsModel
import me.haroldmartin.risocalendar.settings.Status
import me.haroldmartin.risocalendar.widget.refreshWidgets
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private val CALENDAR_PERMISSIONS = arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)

// A saved state handle starts out with the extras of the intent. Any app can send those, so it starts empty instead.
private fun CreationExtras.withoutIntentExtras(): CreationExtras =
    MutableCreationExtras(this).apply { set(DEFAULT_ARGS_KEY, Bundle()) }

// Some e-readers ship without the standard settings screens.
private fun Activity.show(intent: Intent) {
    try {
        startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        startActivity(Intent(Settings.ACTION_SETTINGS))
    }
}

class MainActivity :
    ComponentActivity(),
    Platform {
    override val version: String by lazy(LazyThreadSafetyMode.NONE) {
        packageManager.getPackageInfo(packageName, 0).versionName.orEmpty()
    }

    override val defaultViewModelCreationExtras: CreationExtras
        get() = super.defaultViewModelCreationExtras.withoutIntentExtras()

    private val settings: SettingsModel by viewModels {
        viewModelFactory { initializer { SettingsModel(DeviceSettings(applicationContext)) } }
    }
    private val calendar: CalendarModel by viewModels {
        viewModelFactory {
            initializer {
                CalendarModel(
                    repository = calendarRepository(applicationContext),
                    settings = { settings.state.value.settings },
                    saved = createSavedStateHandle(),
                    // Widgets follow a change made here at once, without waiting for the calendar to announce it.
                    onWritten = { refreshWidgets(applicationContext) },
                )
            }
        }
    }
    private val calendarAccess = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        reportAccess()
        refreshWidgets(applicationContext)
    }
    private val notifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) open(intent)
        lifecycleScope.launch { sampleMode.collect { reportAccess() } }
        // Widgets draw from the saved settings, so they follow every change once it is stored.
        lifecycleScope.launch {
            settings.state
                .filter { it.status == Status.Ready }
                .map { it.settings }
                .distinctUntilChanged()
                .collect { refreshWidgets(applicationContext) }
        }
        // The calendar reads its view and fills its lists under the settings, so it hears of them once they are
        // read and follows every change after that.
        lifecycleScope.launch {
            settings.state
                .filter { it.status != Status.Loading }
                .map { it.settings }
                .distinctUntilChanged()
                .collect { calendar.onSettingsChanged() }
        }
        val host = AppHost(
            onUpdate = settings::update,
            onRetry = settings::retry,
            onAction = calendar::onAction,
            platform = this,
        )
        setContent {
            val state by settings.state.collectAsStateWithLifecycle()
            val events by calendar.state.collectAsStateWithLifecycle()
            val colors = state.settings.theme.palette()
            SideEffect {
                window.setBackgroundDrawable(colors.background.toArgb().toDrawable())
                val bars = WindowCompat.getInsetsController(window, window.decorView)
                bars.isAppearanceLightStatusBars = colors.background == Color.White
                bars.isAppearanceLightNavigationBars = colors.background == Color.White
            }
            App(settings = state, calendar = events, host = host)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        open(intent)
    }

    // The day may have changed, and access may have been granted in the system settings, while the app was away.
    override fun onResume() {
        super.onResume()
        reportAccess()
        calendar.onAction(Device.Resume)
    }

    // A widget or a reminder names what to show. Anything else in the intent is ignored. The calendar keeps the
    // request until it can answer it, so nothing here has to outlive a rotation.
    private fun open(intent: Intent) {
        intent.toLaunchRequest()?.let { calendar.onAction(Device.Launch(it)) }
    }

    private fun reportAccess() {
        val isGranted = CALENDAR_PERMISSIONS.all { permission ->
            ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
        }
        calendar.onAction(Device.Access(isGranted || sampleMode.value))
    }

    override fun requestCalendarAccess() = calendarAccess.launch(CALENDAR_PERMISSIONS)

    // The channel exists before the first reminder, so it can be tuned in the system settings right away.
    override fun requestNotifications() {
        createReminderChannel()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    override fun openNotificationSettings() = show(
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName),
    )

    override fun openAppSettings() = show(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)),
    )

    override fun openAccounts() = show(Intent(Settings.ACTION_SYNC_SETTINGS))

    // Some e-readers have no browser. The settings screen says so, since no system screen can help.
    override fun openReleases(): Boolean = try {
        val intent = Intent(Intent.ACTION_VIEW, "https://${getString(R.string.releases_address)}".toUri())
            .addCategory(Intent.CATEGORY_BROWSABLE)
        startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}
