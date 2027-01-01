# Focus Grove 🌳

**Grow a tree while you study. Block distractions. Stay private.**

Focus Grove is a free, offline Android focus timer for students. Plant a tree,
start a session, and watch it grow as you focus. Open a blocked app and a calm
breathing pause screen brings you back.

![Focus timer](publishing/screenshots/01-focus-timer.png)

## Features

- **Focus modes** — Pomodoro, Deep Work, Sprint, Flow State, plus your own
  **Custom Plan** (name, focus minutes, break minutes, rounds)
- **Subjects** — English, Hindi, Maths, Chemistry, Physics, and your own subjects
- **Growing tree** — animated tree that grows with your session, full-screen timer,
  flip clock and other clock faces, portrait + landscape layouts
- **Shield** — choose distracting apps to block during focus sessions, with a
  breathing pause screen instead of the app
- **Strict Mode** — blocked apps stay blocked for a set time, with an emergency
  unlock that makes you pause and think first
- **Ambient sounds** — Rain, Forest, Café, Waves, Fireplace and Brown Noise,
  generated on-device, mixable, with one simple volume slider
- **Background running** — timer and sounds keep going with the screen off or
  another app in front, with a live notification
- **Progress** — This Week chart, today stats, streaks, calendar with automatic
  Present/Absent, achievements, Screen Time, Goals & Thoughts
- **Themes** — 12 Day/Dark themes (5 free, 7 Premium), 6 tree types (Oak/Pine free; Cherry Blossom/Banyan/Palm/Maple Premium)
- **Premium (₹100/month, ₹499/6 months, ₹899/year, no ads)** — Insights, My Garden, Backup & export, Saved ambient mixes, Streak freeze; Basic vs Pro table on Premium page

## Privacy

- **No internet permission at all** — the app cannot send anything anywhere
- No ads, no trackers, no analytics; optional local account/profile (Google email/mobile) stored only on phone
- All data (sessions, goals, settings) stays only on your phone
- App blocking uses Android Accessibility only to see which app is in front
  (package name only, never screen content)

See [PRIVACY.md](PRIVACY.md).

## Download

Get `FocusGrove.apk` from the Releases page (when published), or build from source.
Android 8.0 (API 26) or newer.

> Note: the APK is currently signed with a debug key for sideloading/testing.
> A release-signed build is needed before Play Store submission.

## Build from source

Requires JDK 17 and Android SDK (platform 34, build-tools 34.0.0):

```bash
./build.sh
```

This produces `FocusGrove.apk`. No Gradle, no external libraries — plain Java
and Android Canvas.

## Screenshots

| Focus | Shield | Ambient | Progress |
|---|---|---|---|
| ![Focus](publishing/screenshots/01-focus-timer.png) | ![Shield](publishing/screenshots/02-shield.png) | ![Ambient](publishing/screenshots/03-ambient.png) | ![Progress](publishing/screenshots/04-progress.png) |

*Promotional graphics; replace with real device screenshots for store listings.*

## License

To be confirmed by the author before store submission (MIT recommended for F-Droid/Orion).

## Final v39 update (1 Jan 2027)
- Local account/profile on first open: Continue with Google (system account chooser) or name + email/mobile, Skip allowed. Stored only on phone, no sync, no password.
- Premium (no ads): ₹100/month, ₹499/6 months, ₹899/year. Basic vs Pro comparison table on Premium page. Real payment pending Play Billing + Play developer account; test unlock labelled in-app.
- Tree types: Oak/Pine free; Cherry Blossom/Banyan/Palm/Maple Premium.
- 12 themes (5 free, 7 Premium), Insights, My Garden, Backup & export, Saved ambient mixes, Streak freeze, Premium badge.
- APK: FocusGrove-v39.apk, 243,458 bytes, SHA-256 7144b5f65a1d0d36e741b875b995f629387083b62fe5273827148f94ccf7e2f5, debug-signed, no INTERNET.
