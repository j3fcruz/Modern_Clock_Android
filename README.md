# PatronHubDevs Modern Clock

Offline Android clock app (package `com.patronhubdevs.modernclock`): digital/analog clocks, bedside mode, advanced alarms, built-in + imported sounds, smart dismiss challenges, stopwatch, timers, world clock, Customization Studio, 9 home-screen widgets. Kotlin, Jetpack Compose + Material 3, Room, DataStore, Hilt, Coroutines/Flow, Glance, Java Time. minSdk 26, target/compile SDK 36.

## Build status (read this first)
**This source tree has NOT been compiled, linted, or run on a device.** It was written in an environment with no Android SDK and no access to Google Maven. Only the pure-Kotlin logic in `core/` was compiled and tested (see Tests). All Android-layer code (data, alarm, ui, widget, di) is unverified and may contain compile errors that the first Gradle build will reveal.

## Build locally
Requires JDK 17+ and the Android SDK (platform 36, build-tools). The Gradle wrapper (8.14.3) is included; on Windows use `gradlew.bat`.
```
./gradlew clean testDebugUnitTest lintDebug assembleDebug
./gradlew connectedDebugAndroidTest      # emulator/device required
./gradlew assembleRelease bundleRelease  # needs your own signing config
```
Set `sdk.dir` in `local.properties`. The first build exports the Room schema to `app/schemas/`; commit it.

## Architecture
Single module, package-by-layer: `core/` (pure Kotlin: recurrence, DST, snooze, timer/stopwatch math, sound synthesis, challenges, widget styling), `data/` (Room entities/DAOs, DataStore settings, repositories), `alarm/` (AlarmManager scheduler, receivers, foreground ring service, audio, notifications), `ui/` (Compose screens + ViewModels, 6-tab navigation), `widget/`, `di/` (Hilt). Room entities double as domain models (deliberate: avoids a mapping layer with no benefit here).

Key decisions
- Alarms are stored as local wall-clock rules; the next trigger is recomputed from rule + current zone, so reboot, timezone and DST changes are handled by `restoreAll()`. DST gap: shifted forward; overlap: first occurrence.
- Alarms use `AlarmManager.setAlarmClock` (never WorkManager). Timers use exact-while-idle.
- Alarm audio uses `USAGE_ALARM`; foreground service type `mediaPlayback` only while ringing.
- Clock/stopwatch/timer/world widgets use RemoteViews with platform TextClock/AnalogClock/Chronometer (self-updating, no polling). Next-alarm and quick-alarm widgets use Glance.

## Versioning
Semantic versioning: `versionName` MAJOR.MINOR.PATCH (new features → minor, fixes only → patch) and `versionCode` +1 on every delivered build, both in `app/build.gradle.kts`. Every release also needs a `Changelog.kt` entry (a unit test enforces it). Delivered archives are named `Clock_v<versionName>_build<versionCode>.zip`.

## About screen (PatronHubDevs Android About Signature v1.1)
Settings → About (`ui/settings/AboutScreen.kt`, logic in `core/about/`). Every value is read at runtime/build time (package ID from the Android context, version/build type from BuildConfig, Android version from `Build.VERSION`, ZXing/CameraX versions from the Gradle version catalog). The What's New text lives in `core/about/Changelog.kt`; **add an entry for every release** (a unit test fails otherwise). The product website is intentionally unset (`AboutConfig.PRODUCT_WEBSITE = null`) until PatronHubDevs assigns one; set it to the assigned `https://<product>.patronhubdevs.com` URL and the entry appears. No LibVLC entry (not used).

## Permissions
| Permission | Why |
|---|---|
| USE_EXACT_ALARM / SCHEDULE_EXACT_ALARM (≤ API 32) | Exact alarm and timer delivery |
| POST_NOTIFICATIONS | Alarm/timer notifications (Android 13+) |
| USE_FULL_SCREEN_INTENT | Show the ring screen over the lock screen |
| FOREGROUND_SERVICE(+_MEDIA_PLAYBACK) | Play alarm sound while ringing |
| RECEIVE_BOOT_COMPLETED | Re-schedule after reboot |
| WAKE_LOCK, VIBRATE | Ringing |
| CAMERA (optional) | Only for the QR dismiss challenge |

No INTERNET permission, no ads, no analytics. Sounds are imported through the Storage Access Framework (no storage permission).

## Tests
- JVM unit tests in `app/src/test` (pure `core/` logic). 69 passed when run via the embedded Kotlin compiler with a JUnit shim in the authoring environment; `./gradlew testDebugUnitTest` has not been run.
- Instrumented tests in `app/src/androidTest` (in-memory Room + repository scheduling, reboot/timezone restore, duplicate rejection, widget config persistence, no-INTERNET check). Never executed. No Compose UI tests or migration tests yet (the schema JSON does not exist until the first build).

## Known limitations
- Weather module not implemented.
- Not compiled or device-tested (see above).
- UI strings are English and mostly hardcoded.
- Alarms do not fire before first unlock after reboot (no direct-boot support).
- Widgets: no seconds; analog hands move once a minute; world-clock widget offsets can be stale across a DST change until the next refresh.
- Holidays apply only to saved alarms (skip dates per alarm).
- Android 15 forbids starting a mediaPlayback foreground service from BOOT_COMPLETED: an alarm overdue at boot is recorded as missed with a notification.
- One alarm rings at a time; a new one marks the previous as missed.
