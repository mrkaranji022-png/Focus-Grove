# Google Play Store listing pack — Focus Grove

## Honest status (read first)
- Play publishing needs **your own Google Play developer account**: one-time
  **US$25** fee, identity verification, and your own payment/tax details.
  Muse cannot create the account, pay, or submit for you.
- The current APK is **debug-signed** and targetSdk 34. Before submitting you need:
  1. A **release keystore** (keep it backed up safely — losing it means you can
     never update the app again; never share it or its password in chat)
  2. An **AAB** (Android App Bundle) built with bundletool/Gradle, release-signed
  3. Target API level meeting Play's current requirement at submission time
     (check in Play Console; may need targetSdk bump + retest)
  4. Real device screenshots (the graphics in this pack are promotional mockups)
  5. A public privacy-policy URL (host PRIVACY.md, e.g. GitHub Pages)
  6. Accessibility-service declaration in Play Console (prominent disclosure +
     why blocking needs it) — Google reviews this strictly; approval not guaranteed
  7. Data Safety form: "No data collected, no data shared"
  8. Content rating questionnaire, target audience, app category: Education/Productivity

## Title (30 chars max)
Focus Grove: Study Timer

## Short description (80 chars max)
Grow a tree while you study. Block apps, relax with sounds. 100% offline.

## Full description
🌳 Grow your focus, one session at a time.

Focus Grove turns studying into growing a tree. Plant a seed, start your
session, and watch your tree grow while you focus. Leave for a distracting
app and Shield gently brings you back with a calm breathing pause.

⏱️ FOCUS YOUR WAY
• Pomodoro, Deep Work, Sprint and Flow State modes
• Create your own Custom Plan — your minutes, your breaks, your rounds
• Subjects like English, Hindi, Maths, Chemistry, Physics, plus your own
• Beautiful flip clock, full-screen timer, portrait and landscape

🛡️ BLOCK DISTRACTIONS
• Shield blocks the apps you choose during focus sessions
• Strict Mode keeps them blocked for a set time
• Breathing pause screen instead of doom-scrolling

🎧 RELAXING AMBIENT SOUNDS
• Rain, Forest, Café, Waves, Fireplace and Brown Noise
• Natural, gentle sounds you can mix, generated on your device
• Timer and sounds keep running in the background

📈 SEE YOUR PROGRESS
• This Week chart, streaks, today stats and a study calendar
• Achievements, Screen Time, Goals & Thoughts

🔒 PRIVATE BY DESIGN
• No internet permission — nothing can leave your phone
• No ads, no trackers, no account
• All your data stays only on your device

Perfect for students preparing for school, boards and competitive exams.
Plant a tree today. 🌿

## Feature list (for forms)
Pomodoro timer, custom study plans, subjects, app blocker, strict mode,
ambient sounds, background timer, streaks, calendar, achievements, themes,
offline, no ads.

## Assets in this pack
- icon-512.png (512×512)
- feature-graphic-1024x500.png
- screenshots/01–04 (1080×1920 promotional graphics — replace with real
  device screenshots before submitting; Play can reject misleading screenshots)

## AAB status
Not built: bundletool is not installed and the app has no Gradle project.
Build path: add Gradle wrapper + signing config with a release keystore,
or use bundletool build-bundle from aapt2 proto resources. Do this only after
the developer account exists and the release keystore is created and backed up.

## v39 listing additions
Premium subscription (to configure in Play Console): ₹100/month, ₹499/6 months, ₹899/year; no ads. Premium unlocks extra trees/themes/sounds/clock faces, Insights, My Garden, Backup/export, Saved mixes, Streak freeze. Play Billing integration + products + release AAB still required before charging anyone.

## v44 update (1 Jan 2027)
- v44: 12 trees (1 free Oak, 11 Premium), 8 royal themes (1 free, 7 Premium), Google AdMob ads in free version only (Premium ad-free), optional Firebase email/password cloud account with sync/restore. APK `Focus Grove.apk`, 5,666,717 bytes, SHA-256 0653dc7dd8dcb00a6c9d4e46cd854b3e5f221ba6a34e90d44a2bb2118bedf71d.
- NOTE: AdMob/Firebase are proprietary Google services — F-Droid main repo will likely reject; IzzyOnDroid may accept with anti-feature notes. Orion/GitHub release route unaffected.
