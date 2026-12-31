# Developing your app

Open the repository root in Android Studio. Choose JDK 21 for Gradle in the IDE and point `JAVA_HOME` and your shell `PATH` to the same JDK. Use the checked-in Gradle wrapper. No sibling checkout or local Maven publication is needed.

## Prepare a machine

Install the Android SDK command-line tools through SDK Manager. Set `ANDROID_HOME` to the SDK directory and put `platform-tools` and `cmdline-tools/latest/bin` on `PATH`. Accept the SDK licenses for this installation. Install the build packages through SDK Manager or run

```sh
sdkmanager "platforms;android-37.1" "build-tools;37.0.0" "platform-tools"
./gradlew --version
./scripts/verify.sh --quick
```

The minimum device API is 29. The target is 37. The compiler needs the 37.1 platform. A local `sdk.dir` in `local.properties` also works. The helpers use Bash and Python 3.10+ with the standard library. On a machine with an unavailable Gradle cache, set `GRADLE_USER_HOME` to a writable directory before building. The first build needs the network for Gradle, Maven artifacts and Robolectric's Android runtime. Runtime functionality is offline.

## How the app is organized

All code is in the `:app` module, under `app/src/main/kotlin/me/haroldmartin/risocalendar`.

| Package | What it holds |
| --- | --- |
| `data` | Events, calendars and drafts, `CalendarRepository`, its `CalendarContract` implementation `DeviceCalendar`, repeat rules and date math. |
| `settings` | `Settings`, its DataStore, `SettingsModel` and the Settings screen. |
| `calendar` | `CalendarModel`, the screen's state and actions, the Week, Month and Year views, the side pane and its lists, the event detail and first-run screens. |
| `editor` | The new event and edit event dialog with its pages for dates, times, time zone, repeat, calendar and reminders. |
| `reminders` | The receiver that turns the calendar storage's reminder broadcasts into notifications. |
| `widget` | The Agenda, Month and Today widgets, drawn with `RemoteViews`. |
| `ui` | Small shared pieces: the theme, formats and the calendar mark. |

Screens depend on `CalendarRepository`, never on the device's calendar storage. Tests and the debug **Sample calendar** use the in-memory `SampleCalendar` from the debug source set. A feature that needs new calendar data starts in the repository interface, then `DeviceCalendar` and `SampleCalendar`.

`CalendarModel` takes one `CalendarAction` at a time and exposes one immutable `CalendarState`. `Board` joins that state with the settings for drawing. Add a screen behavior as an action, handle it in the model or `EventDesk`, and cover it with a host test in `app/src/test`.

Keep these rules when changing the screens.

1. Use `RisoTheme` typography, colors and spacing, and take controls from Riso Compose before drawing one here. `CalendarScreen` gives `RisoScaffold` the calendar and the side pane, side by side or stacked by the window's shape, so the layout also holds in split screen. Each pane scrolls itself. Lists use `RisoPagedScroll`, which shows page buttons only when the content overflows.
2. Give every calendar cue a second form besides color. Calendars have a shape mark, the selected day is filled, the open event is framed or inverted, and unanswered invitations have a text label.
3. Redraw only when something changed. The model reloads when the view moves, when an event opens, when the settings change, on resume, after it writes an event and when the calendar storage reports a change. Widgets redraw after a write or a settings change, when the storage reports a change and on one inexact alarm for the next event end or midnight. Nothing runs on a timer.
4. Edit `app/src/main/res/drawable/press.xml` to replace the black foreground vector. The adaptive icon at `res/mipmap-anydpi/ic_launcher.xml` uses the same silhouette for its monochrome mask. Check a small icon on light, dark and themed launchers, including circular crops. Review `res/values/strings.xml`, application ID, license and privacy policy before distribution.

### Where behavior lives

- `MainActivity` enables edge-to-edge drawing, collects lifecycle-aware state and sets the window surface and bar contrast. The OS launch window follows the system theme. An explicit Paper or Ink override takes effect when local preferences load, so the launch window may briefly differ on a cold start.
- `App` shows the calendar, restores the Settings route and handles Back. Theme defaults to System. Paper and Ink force the light and dark Riso palettes. The initial loading surface is blank.
- `MainActivity` also owns what needs an activity: the permission prompts, links into the system settings, the link to the latest release, and the requests from widgets and reminders, which it validates in `LaunchRequest` before acting on them.
- `SettingsStore` reads and atomically saves every setting together in app-private Preferences DataStore, including each calendar's color and whether it is hidden. Rows keep keyboard focus during saves. `SettingsModel` displays the last confirmed values and combines new edits into the next write. Repeated taps while the switch still shows On all request Off. After a write failure, Retry or a new edit saves the latest requested combination. A read failure exposes defaults with editing disabled until Retry succeeds. The error message and Retry stay in place during either retry. Keep stored key names and enum values stable or provide a migration.
- `src/debug` provides Diagnostics. `src/release` supplies a no-op entry. Put synthetic data and debugging controls in the debug source set. Avoid polling, continuous animations, timer-driven redraws and transient-only errors.
- The manifest disables backup. The rules in `res/xml/backup_rules.xml` exclude all nine storage domains from cloud backup and device transfer, including the files directory that holds DataStore preferences. The app needs no Internet permission, sign-in, Play Services or vendor SDK. **Check for updates** in Settings hands the address in `releases_address` to the browser, and the app itself never asks GitHub anything. It holds `READ_CALENDAR` and `WRITE_CALENDAR` for the device's calendars and `POST_NOTIFICATIONS` for reminder pop-ups, and asks for each only when the user chooses to. Events stay in the device's calendar storage. The app stores only its settings. Review the data policy, tests and release checks together when adding a capability.

## Run checks

| Purpose | Command |
| --- | --- |
| Compile and test on the host | `./scripts/verify.sh --quick` |
| Host UI tests only | `./gradlew :app:testDebugUnitTest` |
| Lint and Detekt | `./gradlew :app:lintDebug :app:detektMain` |
| Compare preview images | `./gradlew :app:validateDebugScreenshotTest` |
| Complete local verification | `./scripts/verify.sh` |
| Inspect the unsigned release | `./scripts/check-release.sh` |

Full verification includes the quick tasks, Python script tests, static analysis, screenshot comparison, instrumentation compilation and release inspection. It never selects a connected device. Reports are under `app/build/reports/` and `build/reports/`. Host UI tests use Robolectric at API 35. The device workflow runs the restart check separately.

CI also tests two Semgrep rules for Android command-line tool paths and atomic sandbox recovery writes. To run the same checks locally with Semgrep 1.190.0, use

```sh
semgrep --test config/semgrep
semgrep scan --error --config config/semgrep/android.yml --config config/semgrep/recovery.yml \
  .github/actions .github/workflows scripts/device.py
```

Previews in `app/src/screenshotTest/kotlin/preview/Screens.kt` fix the day, the sample events, size, palette, locale and font scale. They cover Week, Month and Year in landscape and portrait, a 6-inch window, a phone, the event detail, the side pane's lists, a question, the editor and its pages, the first-run screens, Ink, and double-size RTL. To accept an intentional change, run `./gradlew :app:updateDebugScreenshotTest`, inspect the images in `app/src/screenshotTestDebug/reference/` and commit them with the UI change. A screenshot plugin path encoding bug can cause `NoSuchFileException` in checkouts with non-ASCII characters in the absolute path. Use an ASCII checkout path for these tasks. Spaces in the path and Unicode in the app label work.

## Maintain a generated project

Git ignores `build/` and `output/` across modules and keeps those names available in source packages. If a module itself is named `output` or `build`, add an exception for its exact directory at the end of the root `.gitignore`. For example, `!/features/output/` tracks that module while its generated `build/` and `output/` folders stay ignored.

Keep `.riso.json` as a record of the original identity. Adopt future template improvements as reviewed patches. The project builds independently. Compare Gradle wrapper checksums, `gradle/libs.versions.toml`, SDK versions in CI and scripts, Riso behavior, settings migrations and release checks when upgrading. Use the published Riso dependency. Review `config/detekt/detekt.yml` and `app/lint.xml` before accepting rule changes. Lint skips `GradleDependency` and `AndroidGradlePluginVersion` so newer library, Gradle and Android Gradle Plugin releases remain advisory. Other enabled lint warnings still fail verification.

GitHub Actions runs host verification and disposable emulator tests. Dependabot checks Gradle dependencies and action pins weekly. Review grouped updates, inspect screenshot diffs, then exercise the supported API endpoints and an in-place update before [publishing](RELEASING.md).
