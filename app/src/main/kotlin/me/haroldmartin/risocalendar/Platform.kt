package me.haroldmartin.risocalendar

/** The things only Android can do for the screens: ask for permissions and open system settings. */
internal interface Platform {
    fun requestCalendarAccess()

    fun requestNotifications()

    fun openNotificationSettings()

    fun openAppSettings()

    fun openAccounts()
}
