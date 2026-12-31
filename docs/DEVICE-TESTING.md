# Testing on e-ink and emulators

Use an unlocked, authorized Android device or disposable emulator at API 29 or newer. Leave at least 150 MiB free in device data storage. Select the exact serial from the first command and substitute it for `SERIAL`.

```sh
adb devices -l
./scripts/install-debug.sh --serial SERIAL
./scripts/device-test.sh --serial SERIAL
```

The install helper builds and launches the ID ending in `.debug`. It requests an in-place install and preserves its data. A signature mismatch stops installation. Recover the original debug key or choose a fresh emulator. The helper never uninstalls a conflicting app.

Some e-readers automatically freeze newly installed apps. If the test cannot resolve its launcher on such a device, keep the screen awake and use `./scripts/device-test.sh --serial SERIAL --enable-sandbox`. This waits for the install policy to settle and enables disabled packages only among the two temporary packages installed by the current run. It leaves the device-wide freeze policy and existing apps alone.

## What the automated test does

The device helper builds with `-PisolatedDeviceTest`, which replaces `.debug` with `.sandbox` for this invocation. Release always uses the base ID. The helper checks APK identities and the AndroidJUnitRunner target, then refuses either pre-existing sandbox package. It installs only `.sandbox` and `.sandbox.test`. Run one device test at a time per checkout. Use the helper for this test because invoking individual cases out of order skips the setup.

1. Start with System and hardware paging enabled. Save Ink and switch paging off. Observe the saved selections, recreate the activity and check the route and settings.
2. End the first instrumentation process, force-stop the sandbox and start a separate instrumentation invocation. Verify both preferences, capture the app's Settings surface and use Back to reach the calendar.
3. Require a complete pass for each named test. Save device information, test results and the synthetic screenshot in `build/reports/device/`. The serial is for local selection only. Review any new fixture data before sharing reports.
4. Remove the test APK and sandbox installed by this run. Preserve ordinary debug and release installations.

After an explicit package rejection, a user restriction or a refusal for insufficient internal storage, fix the cause and retry. If the run is interrupted, inspect `build/sandbox-install.json` before cleaning build output. Match its serial to the connected device. Check each name under `installed` and any `pending` package with `adb -s SERIAL shell pm path PACKAGE`.

An install recorded as `pending` may have completed before ADB lost contact. The runner only uninstalls packages it confirmed installing. A pending entry alone cannot establish ownership. If ownership is clear, remove that run's package with `adb -s SERIAL uninstall PACKAGE`, test APK first. Remove the local recovery file once those packages are absent. If ownership is unclear, keep the packages and use a fresh emulator. Do not clear an existing app to unblock the test.

## Manual acceptance

Run on an API 29 phone, an API 37 phone and a wide window. Include a real BOOX Note Air4 C before a template release. Use an offline device with synthetic data. Record the build, OS, window size, density, font scale, navigation mode, e-ink refresh mode and observed behavior. A screenshot cannot establish refresh quality or ghosting.

### Calendar

Host tests run against synthetic events. The points below need a device, and the ones marked **account** need a Google account that syncs on it, with the Google Calendar app installed. Use a test account and a second address you control for invitations.

- **First run.** A fresh install shows the explanation and **Allow calendar access**. The system prompt appears only after that button. Deny it and check the screen still explains what to do, and that Settings stays reachable. With access but no account, the screen offers the account settings.
- **Sample calendar.** In a debug build, switch **Settings → Diagnostics → Sample calendar** on to check every screen without an account. Switch it off before the account checks.
- **Orientation.** Rotate with the detail open, with search open, with the editor open on the form and on a date page, and after scrolling the week. The same event, page and view should still show. Check the wide layout has the calendar on the left and the side pane on the right third, and the tall layout has the calendar on top and the side pane below it. Repeat on a 6-inch reader and in split screen.
- **Selection.** Tap an event in the agenda, in the invitations inbox and in search results. The calendar moves to it and marks it, and the side pane shows its detail. Tap an event in each of Week and Month, and a month in Year. Back, by button and by swipe, closes the detail before anything else. **Today** returns the calendar and the agenda to today.
- **Sync (account).** Create, edit and delete an event here and see it on calendar.google.com after a sync. Change an event on the web and see it here after **Sync now** without restarting the app.
- **Invitations (account).** Add a guest to a new event. The guest receives an email once the account syncs. Edit the event and remove the guest. Invite the test account from the second address, then answer Yes, Maybe and No from the inbox and the detail. The organizer sees each answer.
- **Repeating events (account).** Create weekly, weekday, monthly and yearly events, one ending on a date and one after a number of times. Edit and delete with **This event** and with **All events**, and compare with the web. Change only the title of a series made on the web that repeats on several weekdays every other week and ends on a date. Its days and its last occurrence must stay the same on the web. Change one occurrence of a series that has guests and a reminder: add a guest, remove one, change the reminder and what guests may do. That occurrence shows all four changes on the web, and the rest of the series shows none. If a series that lists its dates is at hand, for example from an imported file, **This event** must never remove the others. It may report that the change could not be made.
- **Clock changes.** In a time zone with daylight saving time, put an event at 10:00 on a day the clocks change and check the Week view draws it at 10:00. Change only the title of an event in the hour that happens twice and check its time has not moved. Move one occurrence of a daily series from before the change to after it, with **All events**, and check every occurrence keeps its time of day.
- **Reminders.** Switch **Reminder pop-ups** on, allow notifications, and create an event with a reminder a few minutes out. The notification shows the title, time and place. Tapping it opens the event. **Dismiss** and swiping it away both clear it. Give an event two reminders and leave the first on screen. The second makes itself heard too. Give an event with the same start and end a reminder at its start. If another calendar app also handles calendar reminders, expect either duplicate notifications or a missed one when the other app marks the shared system alert row fired first; turn reminders off in one of the apps.
- **Widgets.** Add the Agenda, Month and Today widgets. Resize the Agenda widget. Tap a row, a day, the date and **+**. Then start the app cold from the widget: press Home, end the app's process with `adb -s SERIAL shell am kill me.haroldmartin.risocalendar.debug` and tap **+** again. The new event dialog opens without a message about a missing calendar, also when the device is rotated right after the tap. Force-stopping the app is a separate check. From Android 15 it switches the app's widgets off until the app is opened again, so force-stop the app, open it from the launcher and check the widgets respond and redraw again. Check each redraws after a change to an event, a hidden calendar, a new color, the clock format and the date rolling over, and that none of them flickers while nothing changes. Check them on the launcher's light and dark themes and before calendar access is granted.
- **Large text and RTL.** At 200% text and in an RTL language, check the header, the Month cells, the week timeline, the editor's date and time pages and the widgets.

### App shell

- Cold-start with both system palettes. Inspect the splash, background, bar contrast and any flash when a stored override differs. Confirm static content stops redrawing. Check small launcher icons on both backgrounds.
- Use Settings, Back, rotation, split screen, gesture and three-button navigation. At 200% text size, wrap labels, reach the last action and check the page buttons where space permits. Repeat in RTL. If the feature uses a keyboard, check access to actions while the IME is visible.
- Choose **Settings → Check for updates**. The browser opens the latest release and Back returns to Settings. The version shown is the installed one. On a device with no browser, or with every browser disabled, a message under **Check for updates** says so and stays, and a long press on the release address below it selects text to copy. Keys and the D-pad skip the address.
- Focus Ink with the keyboard or D-pad and press Enter. Check that the row keeps focus through the save, the other controls stay legible and the next directional key moves from Ink.
- In debug, open **Settings → Diagnostics**. Compare measured window dimensions, scale, palette and input mode. Select **Long item**, focus the read-only pane with a keyboard or directional input and observe its focus, viewport and last movement. **Reset** returns to empty content. **Right to left** exercises Arabic text.
- Swipe the content up and down. The page stays still under the finger and turns once on release. With hardware paging enabled, Page Down or Volume Down advances a focused overflowing pane. Page Up or Volume Up goes back. An enclosing scroll can take over at a nested boundary. At the outer boundary a volume key reaches Android. Confirm it never activates an adjacent control. With paging off, volume keys control sound, Page keys keep platform scrolling and a swipe still turns the page. The time zone list is an exception with Riso Compose 0.6.0: while focus is in the list, these keys turn its pages even with paging off. The fix for [issue 134](https://github.com/hbmartin/Riso-Compose/issues/134) comes in a later release.
- Exercise **Load failure** and **Write failure**. The message and Retry must stay available. Change settings inside a recovered example and leave Diagnostics. Confirm the real preferences are unaffected. No diagnostics entry should appear in a release.
- Repeat a cold start after changing real preferences. Check a signed update without clearing storage. Record any unavailable hardware keys or untested cases explicitly.
