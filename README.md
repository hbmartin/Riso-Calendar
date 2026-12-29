# Riso Calendar

Android application `me.haroldmartin.risocalendar`.

## Run locally

Install JDK 21 and Android SDK Platform 37.1, Build Tools 37.0.0 and Platform Tools. Set `JAVA_HOME` and `ANDROID_HOME`. Use Bash and Python 3.10+ for the helper scripts. Android Studio and ordinary Gradle builds work without Python. The first build downloads dependencies. The app works offline.

```sh
./scripts/verify.sh --quick
adb devices -l
./scripts/install-debug.sh --serial SERIAL
```

Open the root directory in Android Studio or run `./gradlew :app:assembleDebug`. Diagnostics appears only in debug builds. Its **Sample calendar** switch fills the app with synthetic events, so the screens can be tried on an emulator or a device without an account.

## What it does

Riso Calendar is a calendar for e-ink tablets and readers, built on [Riso Compose](https://github.com/hbmartin/Riso-Compose). It shows the calendars of the accounts already on the device, such as Google, through Android's calendar storage. The app has no sign-in of its own and no Internet permission. The account's own sync delivers changes, invitations and answers.

- **Layout.** A wide window puts the side pane on the left third and the calendar on the right two thirds. A tall window puts the calendar on the top half, the side pane on the lower left and the invitations inbox on the lower right.
- **Calendar.** Week, Month and Year views, previous and next, and a Today button in line with the view toggle.
- **Side pane.** The upcoming agenda, the list of calendars, the invitations inbox, search and the detail of the selected event. Selecting an event anywhere shows it in the calendar and opens its detail. Back closes the detail first.
- **Events.** Create, edit and delete events, with guests, repeat schedules, reminders, time zone, availability and visibility. Answer invitations with Yes, Maybe or No.
- **Calendars.** Show or hide each calendar and give it one of the Riso colors. Each calendar also has a shape mark, so calendars stay apart on black-and-white screens.
- **Reminders and widgets.** Optional reminder pop-ups, and Agenda, Month and Today widgets for the home screen.
- **Settings.** Theme, hardware paging, week start, default view, time format, week numbers, day start, declined events, and defaults for new events.

The app asks for calendar access when you choose **Allow calendar access**, and for notifications only when you switch reminder pop-ups on.

- [Build, test and customize](docs/DEVELOPMENT.md)
- [E-ink behavior and device checks](docs/DEVICE-TESTING.md)
- [Sign and publish to GitHub Releases](docs/RELEASING.md)
- [License](LICENSE.txt)

Review the icon, backup policy, description, privacy choices and license before distribution. Publishing starts disabled.
