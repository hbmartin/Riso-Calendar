# Riso Calendar

Android application `me.haroldmartin.risocalendar`.

## Install and update

Riso Calendar runs on Android 10 or newer. Download the `.apk` file from the [latest release](https://github.com/hbmartin/Riso-Calendar/releases/latest), open it on the device and confirm the installation. Android asks once whether your browser or file manager may install apps. A newer version installs over the old one and keeps your settings.

The app never goes online, so it can't tell you about a new version by itself. Choose the way that suits you:

- **In the app.** **Settings → Check for updates** shows the version you have and opens the latest release in your browser.
- **Obtainium.** Add `https://github.com/hbmartin/Riso-Calendar` as an app in [Obtainium](https://github.com/ImranR98/Obtainium). It looks for new releases and offers to install them.
- **GitHub.** On the repository page choose **Watch → Custom → Releases** to be notified about each release.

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

- **Layout.** The calendar comes first. A wide window puts it on the left two thirds with the side pane on the right. A tall window puts it on top with the side pane below. The bar above both names the period and holds the view controls. Search, Settings and **New event** are below both.
- **Calendar.** Week, Month and Year views, previous and next, and a Today button in line with the view toggle.
- **Side pane.** Tabs for the upcoming agenda, the list of calendars and the invitations inbox. Search and the detail of the selected event take their place while they are open. Selecting an event anywhere shows it in the calendar and opens its detail. Back closes the detail first.
- **Events.** Create, edit and delete events, with guests, repeat schedules, reminders, time zone, availability and visibility. Answer invitations with Yes, Maybe or No.
- **Calendars.** Show or hide each calendar and give it one of the Riso colors. Each calendar also has a shape mark, so calendars stay apart on black-and-white screens.
- **Reminders and widgets.** Optional reminder pop-ups, and Agenda, Month and Today widgets for the home screen.
- **Settings.** Theme, hardware paging, week start, default view, time format, week numbers, day start, declined events, defaults for new events, and a link to the latest release.

The app asks for calendar access when you choose **Allow calendar access**, and for notifications only when you switch reminder pop-ups on.

- [Build, test and customize](docs/DEVELOPMENT.md)
- [E-ink behavior and device checks](docs/DEVICE-TESTING.md)
- [Sign and publish to GitHub Releases](docs/RELEASING.md)
- [License](LICENSE.txt)

Review the icon, backup policy, description, privacy choices and license before distribution. The release workflow does nothing until it is [switched on](docs/RELEASING.md#enable-automated-signing).
