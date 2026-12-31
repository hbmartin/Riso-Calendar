package me.haroldmartin.risocalendar

/** The things only Android can do for the screens: ask for permissions, open system settings and the browser. */
internal interface Platform {
    /** The installed version, as its release is named. */
    val version: String

    fun requestCalendarAccess()

    fun requestNotifications()

    fun openNotificationSettings()

    fun openAppSettings()

    fun openAccounts()

    /** Shows the newest release in the browser. It returns false when the device has no browser. */
    fun openReleases(): Boolean
}
