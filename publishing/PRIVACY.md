# Focus Grove — Privacy Policy

Last updated: 1 January 2027 (v44)

Focus Grove is designed to be private by design. Your focus data
stays on your phone unless you create a cloud account (below).
Internet is also used for advertising in the free version,
described honestly below.

## Data stored on your device

The following is stored only on your phone, in the app's private
storage, and is deleted when you uninstall the app. It is never
sent to the developer or to any third party:

- Focus sessions, subjects, streaks, calendar and statistics
- Goals and thoughts you write
- Settings such as theme, clock face, ambient sounds and
  blocked-app choices
- Optional profile (name / email / mobile you type in the app)
- Premium unlock state (never synced, never trusted from cloud)

## Cloud account (optional, v44)

If you create a cloud account with email + password, the app uses
**Firebase Authentication** and **Cloud Firestore** (Google) to
back up your sessions, trees, subjects, garden, goals and settings
to a document only your account can read (`users/{your-id}`), so a
new phone can restore them after sign-in. Your password is handled
by Firebase and is never stored by the app. Signing out stops sync;
your cloud backup remains until you ask for it to be deleted.
Phone OTP is not enabled yet (it needs SMS quota/billing), so a
mobile number is only a profile field. Google's privacy policy:
https://policies.google.com/privacy

## Advertising (free version only)

The free version shows ads from **Google AdMob** (Google Mobile
Ads SDK). To serve and measure ads, Google may collect and
process data such as your device's **advertising ID**, IP
address, device information and ad interaction data, under
Google's own privacy policy:
https://policies.google.com/technologies/ads

- Ads appear only as a small banner on the Home/You tabs and an
  occasional interstitial after a completed session — never
  during a focus session, full-screen timer or block screen.
- **Premium users see no ads**, and the ads SDK is not
  initialised for them.
- You can reset or delete your advertising ID, or opt out of ad
  personalisation, in your phone's Settings (Privacy > Ads).

## Permissions and why they are used

- **Internet / network state** — Google AdMob ads in the free
  version, and Firebase cloud account/sync if you sign in.
- **Advertising ID (AD_ID and related AdServices permissions)** —
  only for Google AdMob ads in the free version.
- **Usage access (PACKAGE_USAGE_STATS)** — only to show your
  Screen Time inside the app. This information never leaves your
  phone.
- **Accessibility service** — only to detect which app is in the
  foreground (its package name) so Shield/Strict Mode can block
  apps you chose. It cannot read screen content
  (`canRetrieveWindowContent=false`).
- **Notifications** — timer, break and completion reminders.
- **Foreground service + wake lock** — so the timer and ambient
  sounds keep running in the background and with the screen off.
- **Receive boot completed** — required by the ads SDK's
  background work library (WorkManager).

## Children

The app is not directed at children. The free version contains
Google ads as described above; Premium contains no ads.

## Contact

Questions: open an issue on the project's GitHub repository.
