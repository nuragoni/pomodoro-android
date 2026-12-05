# Pomodoro Study for Android

Native Android (Kotlin + Jetpack Compose) version of the desktop Pomodoro Study app, with the **same icon**
(white progress ring on an indigo rounded square; adaptive + themed/monochrome variants, matching ring in the status bar).
Works fully offline. Min Android 8.0 (API 26), target Android 14.

## Get the APK (pick one)
**A. GitHub (no installs):** create a GitHub repo, upload this folder, open *Actions > Build Android APK > Run workflow*.
When it finishes, download the `PomodoroStudy-debug-apk` artifact, unzip it, copy `app-debug.apk` to your phone and tap it
(allow "Install unknown apps" for your file manager/browser when asked).

**B. Android Studio:** open this folder, let it sync, then *Build > Build APK(s)*; the file is
`app/build/outputs/apk/debug/app-debug.apk`. Command line (with Gradle 8.7 + JDK 17 + Android SDK 34):
`gradle :app:assembleDebug`.

## Features (parity with the desktop app)
- Pomodoro timer 25/5/15, long break every 4; all durations customisable (presets + custom); auto-transition on/off
- Start/Pause/Resume/Skip/Reset with confirmation; pause is excluded from study time; skipped/incomplete never count as completed
- **Notification-area controls**: ongoing notification with live countdown (system chronometer), **Pause/Resume** and **Skip**
  buttons; when auto-transition is off, the "session complete" notification has a **Start break / Start studying** button
- Push notifications when a study session or break ends, when goals are reached, and a daily summary at 21:00
- Six distinct sounds (study done, break done, pause, resume, long break, goal) – 8 selectable tones, preview, volume, mute, vibration
- Dashboard: ring timer, session dots, today's progress, streaks, quick actions, session-complete celebration, motivational line
- Analytics: 10 periods incl. custom range, 9 statistics, hourly/weekly/monthly/yearly charts (tap for details), heatmap,
  study-vs-break donut, trends, insights
- History: sessions/daily/weekly views, search, filters, date range, **CSV export**
- Goals: daily hours, daily Pomodoros, weekly hours with progress and notifications
- Focus mode (hides navigation, keeps the screen on)
- Light/dark/system theme, accent colours
- Backup/restore of the database, reset statistics (with confirmation)
- Timer is wall-clock based: survives sleep/Doze/process death. An exact alarm ends each phase on time even with the screen off.
  After a phone restart a running timer is restored *paused* with only the time that really ran.

## Good to know
- Allow notifications when asked (Android 13+). For rock-solid timing, set battery usage to **Unrestricted**
  (Settings > Battery optimisation settings in the app).
- The notification has Pause/Resume and Skip but deliberately no Reset (to prevent accidents).
- Built as a debug-signed APK for personal use. For the Play Store you would add a release signing key.
- Data lives in app storage; use Settings > Data > Back up to keep a copy.

## Tests
`tools/run_core_checks.sh` compiles the core logic (timer engine, analytics, sound synthesis) and runs 12 checks on the JVM;
`gradle :app:testDebugUnitTest` runs the same checks under JUnit.
