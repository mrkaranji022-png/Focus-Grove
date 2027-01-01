# Focus Grove v39 — Stores & Earning (honest guide)

## Current state
- APK: FocusGrove-v39.apk (235,020 bytes), package com.focusgrove.app, debug-signed, no INTERNET.
- GitHub upload attempted again 2027-01-01: **403 Resource not accessible by integration** on create_repository for mrkaranji022-png. Nothing uploaded.
- No accounts created, nothing paid, nothing submitted to sketchy sites.

## Exact user steps for GitHub (only you can do)
1. Open https://github.com/apps/meta-muse-ai/installations/new — choose All repositories, press Install. OR create public repo `focus-grove` yourself on github.com, then in the App settings select it.
2. Tell Muse "repo ban gaya" — then files/README/screenshots can be pushed. APK release attach is via GitHub web UI (Releases → Draft → upload FocusGrove-v39.apk), connector has no release-create.

## Stores
| Store | Can APK go? | Cost / requirement |
|---|---|---|
| Google Play | Yes, after work | $25 one-time developer account + identity verification (your own account, Muse cannot pay/submit). Needs release keystore (not debug), AAB, real screenshots, privacy policy URL, accessibility/usage-stats declarations, target API compliance. Listing text ready in PLAY_STORE_LISTING.md |
| Apple App Store | **No** | Android APK cannot go to Apple Store. Needs a separate iOS app built in Swift/Xcode on a Mac, Apple Developer $99/year. |
| Orion Store (orionstore.io) | Yes | Free, FOSS. Needs public GitHub repo + APK release first, then Submit in app / issue to RookieEnough/Orion-Data. Draft ready: ORION_SUBMISSION.md |
| F-Droid | Yes | Free. Needs public source repo, FOSS license (MIT recommended — not yet chosen), reproducible build metadata. Submission via merge request. |
| IzzyOnDroid | Yes | Free. Needs public repo + APK releases with consistent signing. |
| Aurora Store | No submission | It mirrors Play Store; appears automatically if on Play. |
| APKPure / similar | Caution | Many clone/mirror sites; submitting can cause copies you don't control. Not submitted. |
| Samsung Galaxy Store / Amazon Appstore | Possible | Free developer accounts (your own), separate review. Amazon accepts APK. |

## How to earn money (realistic)
1. **Premium / in-app purchase (best fit):** free app + paid unlock (extra trees/themes/sounds/strict features) via Google Play Billing. Needs Play account + INTERNET + billing library. Typical price ₹99–₹299 one-time or subscription. Money only if users download and buy — no guarantee.
2. **Paid app:** charge upfront on Play. Fewer downloads, simpler. Needs Play account.
3. **Ads (AdMob):** needs AdMob account (yours), INTERNET permission, ads SDK — breaks current "no internet, data stays on phone" privacy promise; users dislike ads in focus apps; income needs many daily users.
4. **Donations:** GitHub Sponsors / UPI link in README. Free, small amounts.
5. **No website "pays for apps" reliably** — sites promising payment for uploading APKs are usually scams/mirrors. Avoid.

Realistic expectation: first need users (Play listing, GitHub, social media/Reels). Income starts only after downloads; no fixed salary from any store.

## Final v39 attempt (1 Jan 2027)
- GitHub create_repository retried for mrkaranji022-png/Focus-Grove: **403 Resource not accessible by integration**. Nothing uploaded. Install/select repositories: https://github.com/apps/meta-muse-ai/installations/new
- Premium plans in app: ₹100/month, ₹499/6 months, ₹899/year, no ads. Charging requires Play developer account ($25) + Play Billing products + release-signed AAB.
- Apple App Store: Android APK cannot be submitted; needs separate iOS app + $99/year.
- Orion/F-Droid/IzzyOnDroid: prepared, blocked on public GitHub repo + APK release (and license choice for F-Droid).

## v44 update (1 Jan 2027)
- v44: 12 trees (1 free Oak, 11 Premium), 8 royal themes (1 free, 7 Premium), Google AdMob ads in free version only (Premium ad-free), optional Firebase email/password cloud account with sync/restore. APK `Focus Grove.apk`, 5,666,717 bytes, SHA-256 0653dc7dd8dcb00a6c9d4e46cd854b3e5f221ba6a34e90d44a2bb2118bedf71d.
- NOTE: AdMob/Firebase are proprietary Google services — F-Droid main repo will likely reject; IzzyOnDroid may accept with anti-feature notes. Orion/GitHub release route unaffected.
