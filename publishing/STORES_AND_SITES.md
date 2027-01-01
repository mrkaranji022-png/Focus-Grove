# Where Focus Grove can be published — honest list

Nothing below was submitted automatically. No accounts were created in the
user's name, and nothing was sent to sketchy APK sites.

## 1. GitHub (user's account: mrkaranji022-png) — attempted, see report
- Public repo `focus-grove` with README, source, privacy policy, screenshots.
- APK belongs in GitHub **Releases** (binary). The connected GitHub tool can
  push text files but cannot create releases or upload binaries, so the APK
  release step must be done by the user in the GitHub web UI
  (repo → Releases → Draft a new release → attach Focus Grove.apk),
  unless repo creation itself is blocked by the GitHub App install step.

## 2. Orion Store — prepared, not submitted
What it is: a free/open-source Android app store (orionstore.io), native app,
catalog data in the `RookieEnough/Orion-Data` GitHub repo. It pulls apps from
public GitHub/GitLab/Codeberg releases. Note honestly: Orion is a small
community store, not Google Play; its catalog also includes modified apps,
so decide if you want your app listed alongside those.
Requirements to submit:
- A public GitHub repo for Focus Grove with a **release containing the APK**
  (Orion resolves updates from repo releases)
- Then either: use **Submit app** inside the Orion Store app, or open an
  issue on the Orion-Data repo with the submission text in
  `ORION_SUBMISSION.md`
- Approval is by Orion maintainers; listing is not guaranteed or instant.
Prepared: `ORION_SUBMISSION.md` (ready to paste). Not submitted yet because
the public repo + APK release must exist first.

## 3. F-Droid — best free-store fit, needs work
- Only free/open-source apps; builds from public source itself, no APK upload.
- Needs: public repo, FOSS license file (MIT proposed), tagged releases,
  fastlane metadata (descriptions/icon/screenshots), then a merge request to
  `fdroiddata` on GitLab (user needs a GitLab account) or a Request for
  Packaging issue. Review takes time; the manual no-Gradle build may need
  packaging help from F-Droid maintainers.
- Focus Grove qualifies in spirit: no internet, no trackers, no proprietary libs.

## 4. IzzyOnDroid — easier F-Droid-compatible repo
- Accepts APKs from GitHub releases of open-source apps, with its own review.
- Needs public repo + release APK + submission request to IzzyOnDroid.

## 5. Google Play Store — see PLAY_STORE_LISTING.md
- Needs user's own developer account (US$25 + identity verification),
  release-signed AAB, real screenshots, privacy URL, accessibility declaration.

## 6. Aurora Store — no separate submission
- Aurora is an unofficial Play Store client. Publishing on Google Play is
  what makes an app appear there; there is no Aurora developer submission.

## 7. APKPure / APKMirror / Uptodown etc. — NOT submitted, caution
- These mirror APKs; some accept developer submissions, but quality/ownership
  control is weak, clones and fake "updates" are common, and submitting a
  debug-signed APK widely makes future signature changes painful.
- Recommendation: skip until a release-signed build exists; then only submit
  yourself from official developer pages, never via random "upload APK" sites.

## Recommended order
1. GitHub public repo + APK release (free, you control it)
2. Orion Store submission (uses the GitHub release)
3. IzzyOnDroid, then F-Droid
4. Google Play when ready to pay US$25 and do identity verification

## Final v39 status
Publishing pack updated to v39. GitHub upload retried 1 Jan 2027 and blocked 403. No store submission completed; Play/Apple/Orion/F-Droid/Izzy steps above remain, with user accounts/payment where noted.

## v44 update (1 Jan 2027)
- v44: 12 trees (1 free Oak, 11 Premium), 8 royal themes (1 free, 7 Premium), Google AdMob ads in free version only (Premium ad-free), optional Firebase email/password cloud account with sync/restore. APK `Focus Grove.apk`, 5,666,717 bytes, SHA-256 0653dc7dd8dcb00a6c9d4e46cd854b3e5f221ba6a34e90d44a2bb2118bedf71d.
- NOTE: AdMob/Firebase are proprietary Google services — F-Droid main repo will likely reject; IzzyOnDroid may accept with anti-feature notes. Orion/GitHub release route unaffected.
