# Focus Grove — Growth & Monetization Strategy

Realistic plan. No fake installs, no bots, no review buying, no
policy violations — those get apps banned and AdMob accounts closed.
Money comes only from real users: Premium (₹100 / ₹499 / ₹899)
+ free-version AdMob ads. Zero-budget first; any paid ads only
with the owner's explicit approval and a fixed budget cap.

## Positioning (one line everywhere)

"Grow a tree while you study. Block distractions, keep your
streak, keep your data yours." Target first: Indian students
(school, JEE/NEET/UPSC aspirants) who study on Android phones —
Hindi + English content, because that audience is huge and
underserved by polished focus apps.

## ASO (store listing)

- Title: `Focus Grove: Study Timer & App Blocker`
- Short description (80 chars): grow trees, block apps, ambient
  sounds, streaks — mention "no ads in Premium".
- Keywords in long description, naturally: study timer, focus
  timer, pomodoro, app blocker, screen time, study planner,
  forest, tree, productivity, exam study.
- Screenshots: first 3 must sell — (1) tree growing mid-session,
  (2) Shield blocking Instagram, (3) garden/streak. Real device
  screenshots, big readable captions, Hindi caption variant later.
- Icon: current sprout; test one variant with darker background
  for contrast in store lists.
- Reply to every review within 24h (Hindi or English, matching
  the reviewer). Ask happy users in-app after a 7-day streak —
  never pay/incentivise ratings (policy violation).

## Distribution order

1. GitHub release (already live) — update to latest APK + notes.
2. Free stores that accept APKs: Orion Store, IzzyOnDroid,
   F-Droid (needs license + fastlane metadata; note: AdMob SDK
   is proprietary, so F-Droid main repo will likely reject the
   ads build — a no-ads flavor may be needed there).
3. Uptodown / APKPure / Aptoide developer submissions (free,
   review-based; use only official developer portals).
4. Google Play when ready: $25 one-time developer account,
   release signing + AAB, Play Billing for Premium, data-safety
   form (ads + Firebase account), accessibility declaration.
   Play is where real scale is — treat earlier stores as testing.
5. Own landing page (free static page) with APK + screenshots +
   privacy policy; link it in every post bio.

## Content plan (free, the real engine)

Shorts/Reels, 3–5 per week, Hindi voiceover + English captions
(or vice versa), 20–35 seconds, phone-recorded screen + face cam
optional. Hooks that work for study apps:

- "Phone uthaya to ped mar jayega" — start session, try to open
  Instagram, Shield blocks it, tree grows. (demo = product)
- 7-day streak challenge series: day 1..7, garden filling up.
- "JEE/NEET ke liye 4 ghante bina phone" — long Deep Work session
  timelapse with ambient rain sound.
- Before/after screen time: Screen Time page week 1 vs week 4.
- Exam-season series (boards/JEE/NEET/UPSC months): "last 30
  days revision timer", subject-wise sessions.
- Premium showcase without hard sell: royal themes, cherry
  blossom tree, insights — "free me bhi sab kaam karta hai".

Post same video to YouTube Shorts, Instagram Reels, and (if
account exists) Moj/Josh-style Indian short platforms. Pin a
comment with download link. Reply to comments asking features —
those become the roadmap and the next videos.

## Communities (help first, link second)

- Reddit: r/GetStudying, r/productivity, r/JEENEETards-style
  study subs — follow each sub's self-promo rules, post genuine
  study routine + app as the tool, not an ad.
- Telegram/Discord study groups: offer free Premium month to
  group admins/moderators in exchange for honest feedback
  (disclose it; never fake reviews).
- Quora Hindi/English: answer "best app to stop phone addiction
  while studying" type questions with real advice + mention.
- College/school ambassadors: 5–10 students, free Premium,
  they demo in class/hostel. Track with a simple code per person.

## In-app growth loops (build next, in this order)

1. Share card after session/streak milestone: tree + minutes +
   streak image, one-tap WhatsApp/Instagram share. This is the
   highest-ROI feature — users advertise for free.
2. Referral: invite friend → both get 7 days Premium. Needs
   cloud accounts (v44) + a simple referral code in Firestore;
   cap rewards, verify real installs, no self-referral.
3. Streak freeze already exists (Premium) — surface it when a
   streak is about to break; loss-aversion converts.
4. Gentle rating prompt after 3 completed sessions / 7-day
   streak, "Not now" always visible.
5. Weekly summary notification (opt-in): "This week: 6h 20m,
   14 trees" with share button.

## Premium conversion

- Free must stay genuinely useful (timer, Oak, Shield, stats) —
  trust converts better than crippling.
- Show Premium value at moment of desire: locked tree/theme tap
  → Premium page (already), insights after 7 days of data,
  garden after 10 trees.
- Keep ₹899/year as hero ("≈₹75/month, Best value"); test
  ₹499/6-month highlight during exam season.
- No fake discounts, no countdown pressure, no dark patterns.
- Play Billing before Play launch; UPI QR only for direct APK.

## Ads optimization (free version)

- Current: small banner Home/You + interstitial after session,
  max 1/30 min. Keep it light — heavy ads kill retention and
  ratings, which cost more than ad revenue.
- After ~1,000 daily users: try rewarded ad ("watch ad → 1 day
  streak freeze / unlock a theme for 24h"). Rewarded usually
  earns more per user than banners and users choose it.
- Watch AdMob reports: if interstitial close-rate/complaints
  rise, cut frequency. Never ads during focus/block screens.
- Complete AdMob payment profile + app-ads.txt/verification
  when a website exists; unverified apps get limited ads.

## Metrics (weekly, one page)

Installs, D1/D7 retention, sessions/user/week, streak ≥7 users,
Premium conversion %, ad revenue/user, crash-free %, rating.
North star: weekly users completing ≥3 sessions. If D7 retention
< 15%, fix onboarding/product before more promotion.

## 30-60-90 day plan

- Days 1–30: ship v44 everywhere free; landing page; 12–20
  shorts; share-card feature; reply to all feedback; fix top
  crash/UX issues; complete AdMob payment profile.
- Days 31–60: referral (7-day Premium both sides); rewarded ad
  test; 5 student ambassadors; Hindi store listing + captions;
  Play developer account + closed testing track.
- Days 61–90: Play launch (if testing clean); exam-season
  content push; first small paid test ONLY if organic retention
  is proven and owner approves a capped budget (e.g. ₹500–1,000
  Google App Campaign test, kill if cost/install > expected
  Premium+ads value per user).

## What NOT to do

Fake installs/reviews, click farms, incentivised ratings,
spamming groups, copying Forest's assets/text, promising
earnings, running paid ads without approval/budget cap, or
putting ads in Premium. One policy strike can end the AdMob
account and the app's income permanently.
