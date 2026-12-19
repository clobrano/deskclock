# Deskclock

Turns a spare Android phone into a fullscreen desk display: a very large clock and today's
Google Calendar agenda, plus Google Tasks due today. Events come from the phone's own calendar
database (kept up to date by Google Calendar sync), so there is no server and no feed parsing.

| Landscape | Portrait |
|---|---|
| <img src="docs/landscape.png" width="480"> | <img src="docs/portrait.png" width="180"> |

The layout follows the phone's rotation. Long press anywhere to open settings.

## What it does (MVP)

- **Big clock**: 24-hour `HH:MM`, tabular digits, updated on the minute boundary from the
  system's time tick. Date below it in the phone's language. The colon blinks once per
  second (can be turned off), and small seconds after the minutes can be turned on.
- **Today's agenda**: all-day events first, then timed events by start time. All of today's
  events stay visible all day: ended ones are dimmed, the event in progress is marked **NOW**,
  the next one **NEXT** with a relative time ("in 25 min"). Each event has a strip in its
  calendar colour. If they don't fit, the oldest ended events collapse into "N earlier" first,
  then later events are summarised as "+N more". When nothing is left, it says "Nothing else
  today" and shows tomorrow's first event, dimmed.
- **Always fresh**: re-queries when the calendar provider changes, every minute and at
  midnight.
- **Fullscreen** immersive mode, screen kept on while the app is in front.
- **Settings** (long press): pick which calendars and which Google Tasks lists to show.
- **Google Tasks** (optional): tasks due today or overdue, below the events, refreshed every
  5 minutes. Read-only.
- **Without calendar permission** it shows the clock alone with a button to grant access.
- **Night mode**: between set hours (default 23:00–07:00) only a dim, low-contrast clock is
  shown, the agenda is hidden and the backlight is turned down. On/off and hours in settings.
- **Burn-in protection**: the whole display moves a few pixels every 3 minutes (on by
  default, can be turned off in settings).

- **Update check**: at start and every 12 hours the app asks GitHub for this repository's
  latest release. If it is newer, a small "Update available" note appears on the clock, and
  settings offer **Download and install**, which fetches the APK and opens Android's
  installer. The first time, Android asks you to allow installs from Deskclock. Automatic
  checks can be turned off in settings.
- **Save to Downloads**: settings can also save the latest release APK to the phone's
  Downloads folder (with a download notification). The file stays there even if Deskclock is
  uninstalled, so you can install it from the notification or a file manager.

Calendar events are read on the phone and never leave it. The internet is used only for the
Google Tasks API and for the update check, which asks GitHub for the latest release and sends
nothing about you or your calendar.

> **Updates need a stable signing key.** Android only installs an update signed with the
> same key as the installed app. CI's debug key changes on every run, so until the
> `DESKCLOCK_*` signing secrets are set (see below), the installer will refuse the update.
> Use **Save to Downloads**, uninstall Deskclock, then install the saved APK.

Not yet built (later milestones): declined/free filtering, 12-hour format and font options.

## Build

Requirements: JDK 17+ and the Android SDK command-line tools (platform 35, build-tools).

```bash
echo "sdk.dir=$HOME/Android/Sdk" > local.properties   # or set ANDROID_HOME
./gradlew assembleDebug
```

Run the tests (logic tests plus screenshots rendered on the JVM into `app/build/screenshots/`):

```bash
./gradlew testDebugUnitTest
```

### Signed release build

Create a keystore once and keep it safe (Google Tasks sign-in is tied to its fingerprint):

```bash
keytool -genkeypair -v -keystore deskclock-release.jks -alias deskclock -keyalg RSA -keysize 2048 -validity 10000
```

Then add a `keystore.properties` next to `settings.gradle.kts` (it is git-ignored):

```properties
storeFile=deskclock-release.jks
storePassword=...
keyAlias=deskclock
keyPassword=...
```

```bash
./gradlew assembleRelease
```

### GitHub Actions

`.github/workflows/build.yml` runs the tests and builds an APK on every push and pull request
(downloadable from the run's artifacts). When you publish a GitHub release, it attaches
`deskclock-<tag>.apk` to it.

To get a release-signed APK from CI, add these repository secrets:

| Secret | Value |
|---|---|
| `DESKCLOCK_KEYSTORE_BASE64` | `base64 -w0 deskclock-release.jks` |
| `DESKCLOCK_KEYSTORE_PASSWORD` | keystore password |
| `DESKCLOCK_KEY_ALIAS` | `deskclock` |
| `DESKCLOCK_KEY_PASSWORD` | key password |

Without them CI builds a debug-signed APK, whose signing key changes on every run, so
Google Tasks sign-in will not work with it and each install needs `adb uninstall` first.

## Install

1. Enable Developer options and USB debugging (or wireless debugging) on the phone.
2. Install:
   ```bash
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```
3. Open the app once and grant calendar access.

## Phone setup

- In Google Calendar's settings, make sure the calendars you want are synced to the phone.
- Exclude Deskclock from battery optimisation so the OS doesn't kill it overnight.
- Keep it on a charger; the screen stays on while the app is open.

## Google Tasks setup (optional)

The Tasks API needs an OAuth client in a Google Cloud project, registered for the
fingerprint of the key that signs your APK. One-time setup:

1. In the [Google Cloud console](https://console.cloud.google.com/), create a project.
2. **APIs & Services → Library**: enable the **Google Tasks API**.
3. **OAuth consent screen**: user type *External*, publishing status *Testing*, and add your
   Google account as a test user. Add the scope `.../auth/tasks.readonly`.
4. **Credentials → Create credentials → OAuth client ID → Android**:
   - Package name: `com.clobrano.deskclock`
   - SHA-1: from `./gradlew signingReport` (use the variant you install, debug or release).
5. On the phone: long press → **Sign in with Google**, pick the account, allow access.

While the consent screen is in *Testing* mode, Google may ask you to sign in again about
every 7 days; the agenda then shows "Tasks: sign in again from settings".

## Project layout

```
app/src/main/java/com/clobrano/deskclock/
  MainActivity.kt          fullscreen, keep-screen-on, permission + sign-in flows
  DeskViewModel.kt         combines clock, calendar and tasks into UI state
  clock/ClockTicker.kt     minute ticks from ACTION_TIME_TICK
  agenda/AgendaRepository  CalendarContract.Instances queries and change observer
  agenda/AgendaBuilder     NOW / NEXT / ordering logic (unit tested)
  tasks/TasksRepository    Google Tasks REST API with Play Services authorization
  settings/                DataStore preferences and the settings screen
  ui/                      clock face, agenda panel, theme
```
