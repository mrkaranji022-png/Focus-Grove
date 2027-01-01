package com.focusgrove.app;

import android.app.Activity;
import android.app.AppOpsManager;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.app.AlertDialog;
import android.accounts.AccountManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.provider.Settings;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.LinearGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.animation.ValueAnimator;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.Choreographer;
import android.view.MotionEvent;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.text.InputType;
import android.util.Patterns;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class MainActivity extends Activity {

    private static final String PREFS = "focus_grove";
    private static final int IDLE = 0, RUNNING = 1, DONE = 2, WITHERED = 3;

    private SharedPreferences prefs;
    private boolean coldStart = false;
    private View splashView;
    private TreeView tree;
    private TextView statusText, statsText, historyText, durationText;
    private FlipClockView timerText;
    private TextView blockStatusText;
    private TextView greetingText, dateText, motivationText;
    private TextView screenTimeText;
    private LinearLayout screenTimeLayout;
    private TextView calTitle, calDetail, calSummary;
    private LinearLayout calGrid, attendanceRow;
    private Calendar calMonth;
    private String selectedDayKey = null;
    private Button mainButton, secondaryButton, minusButton, plusButton;
    private LinearLayout presetRow, adjustRow, subjectLayout, modeLayout, sessionLengthCard;
    private TextView sessionLengthValue, sessionLengthCaption;
    private TextView subjectTitle, modeTitle, modeDescText, subjectStatsText;
    private int selectedMinutes = 25;
    private String selectedSubject = "Math";
    private String selectedMode = "Pomodoro";
    private int pomodoroRounds = 4;
    private String currentSubject = "Math";
    private String currentMode = "Pomodoro";
    private String phase = "focus"; // focus | break | longbreak
    private int round = 1;
    private int roundsTotal = 4;
    private long startTimeMs = 0;
    private String lastStatsDay = "";
    private static final String[] PRESET_SUBJECTS =
            {"English", "Hindi", "Math", "Chemistry", "Physics"};
    private static final String[] MODES =
            {"Pomodoro", "Deep Work", "Sprint", "Flow State"};
    private int state = IDLE;
    private long endTimeMs = 0;
    private long totalMs = 0;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable seedResetRunnable;
    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            tick();
            if (state == RUNNING) handler.postDelayed(this, msToNextSecond());
        }
    };

    /** Delay until the displayed second flips, so the flip clock lands
     *  exactly on the second boundary instead of drifting. */
    private long msToNextSecond() {
        long now = System.currentTimeMillis();
        long delay;
        if ("Flow State".equals(currentMode) && "focus".equals(phase) && !isSegmented()) {
            delay = 1000L - ((now - startTimeMs) % 1000L);
        } else {
            long left = endTimeMs - now;
            delay = left <= 0 ? 60L : ((left - 1L) % 1000L) + 1L;
        }
        return Math.max(40L, Math.min(1000L, delay));
    }

    // ---- v9 animation helpers (cubic easing, springy presses) ----
    static final PathInterpolator EASE_OUT =
            new PathInterpolator(0.22f, 1f, 0.36f, 1f);       // easeOutCubic-ish
    static final PathInterpolator EASE_IN_OUT =
            new PathInterpolator(0.65f, 0f, 0.35f, 1f);       // easeInOutCubic
    static final OvershootInterpolator SPRING = new OvershootInterpolator(1.6f);

    /** Press feedback: scale to 0.97 on touch down, spring back on release.
     *  Returns false so the normal click/ripple still happens. */
    private void pressEffect(final View v) {
        v.setOnTouchListener((view, ev) -> {
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    try { view.performHapticFeedback(
                            android.view.HapticFeedbackConstants.KEYBOARD_TAP); }
                    catch (Exception ignored) { }
                    view.animate().cancel();
                    view.animate().scaleX(0.97f).scaleY(0.97f)
                            .setDuration(110).setInterpolator(EASE_OUT).start();
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    view.animate().scaleX(1f).scaleY(1f)
                            .setDuration(320).setInterpolator(SPRING).start();
                    break;
            }
            return false;
        });
    }

    /** Subtle pop used for the selected nav icon / main button. */
    private void pop(final View v) {
        v.animate().cancel();
        v.setScaleX(0.82f); v.setScaleY(0.82f);
        v.animate().scaleX(1f).scaleY(1f).setDuration(380)
                .setInterpolator(new OvershootInterpolator(2.4f)).start();
    }

    /** Count coins up in the status line on completion. */
    private void countUpCoins(final String prefix, final int coins) {
        ValueAnimator a = ValueAnimator.ofInt(0, coins);
        a.setDuration(900);
        a.setInterpolator(EASE_OUT);
        a.addUpdateListener(anim -> statusText.setText(
                prefix + " +" + anim.getAnimatedValue() + " coins"));
        a.start();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        coldStart = savedInstanceState == null;
        prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        selectedMinutes = prefs.getInt("selectedMinutes", 25);
        selectedSubject = prefs.getString("selectedSubject", "Math");
        selectedMode = prefs.getString("selectedMode", "Pomodoro");
        pomodoroRounds = prefs.getInt("pomodoroRounds", 4);
        planFocus = prefs.getInt("planFocus", 25);
        planBreak = prefs.getInt("planBreak", 5);
        Notify.scheduleAll(this);
        Ui.apply(prefs);
        if (savedInstanceState != null) {
            restoreTab = savedInstanceState.getInt("tab", -1);
            restoreScroll = savedInstanceState.getInt("scroll", 0);
        }
        Premium.enforceExpiry(prefs);
        premiumSeenAtBuild = Premium.isUnlocked(prefs);
        Ads.init(this, prefs); // free users only; Premium = no SDK
        buildUi();
        restoreSession();
        // Process may have been killed (recents swipe): revive the
        // foreground service for a restored session / ambient mix /
        // Strict Mode so everything continues exactly as left.
        SessionService.sync(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (bannerAd != null) try { bannerAd.resume(); } catch (Throwable ignored) { }
        SessionService.activityForeground = true;
        if (prefs != null && uiBuilt) {
            boolean expired = Premium.enforceExpiry(prefs);
            if (expired) stopPremiumSounds();
            if (Premium.isUnlocked(prefs) != premiumSeenAtBuild) {
                // Premium was unlocked / locked / expired on a
                // sub-page: rebuild in place (same tab + scroll,
                // session and ambient keep running) so every gate,
                // label, theme and tile updates immediately.
                premiumSeenAtBuild = Premium.isUnlocked(prefs);
                recreateKeepingTab();
                return;
            }
        }
        syncSessionFromPrefs();
        refreshGreeting();
        Premium.refreshTreeStyle(prefs);
        if (timerText != null) {
            String face = prefs.getString("clockFace", "Flip");
            if (Premium.isPremiumFace(face) && !Premium.isUnlocked(prefs))
                face = "Flip";
            timerText.setFace(face);
        }
        refreshBlockSection();
        refreshHome();
        refreshYou();
        refreshAmbientButtons();
        refreshTodayRow(); // date may have rolled over while away
        if (currentTab == 1) renderShieldApps();
        if (screenTimeLoadedOnce) refreshScreenTime(); // first load is lazy
        if (state == RUNNING) {
            // Pick up pause/resume done in full-screen mode.
            boolean pPaused = prefs.getBoolean("paused", false);
            if (pPaused != paused) {
                paused = pPaused;
                pauseStartMs = prefs.getLong("pauseStartMs", 0);
                pausedGrowth = paused
                        ? prefs.getFloat("pausedGrowth", -1f) : -1f;
                if (!paused && tree != null) tree.unfreeze();
                endTimeMs = prefs.getLong("endTimeMs", endTimeMs);
                startTimeMs = prefs.getLong("startTimeMs", startTimeMs);
                if (playPauseButton != null)
                    playPauseButton.setText(paused ? "Resume" : "Pause");
                if (paused && statusText != null)
                    statusText.setText("Paused. Your tree is waiting for you.");
                if (!paused) setupRunningUi();
            }
            handler.removeCallbacks(ticker);
            if (!paused) handler.post(ticker);
            else renderSessionClock(); // frozen at the pause moment
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            refreshBlockSection();
            if (currentTab == 1) renderShieldApps();
        }
    }

    @Override
    protected void onDestroy() {
        if (bannerAd != null) try { bannerAd.destroy(); } catch (Throwable ignored) { }
        // Ambient + timer live in SessionService: rotating or leaving
        // the app must not cut them.
        super.onDestroy();
    }

    @Override
    protected void onPause() {
        if (bannerAd != null) try { bannerAd.pause(); } catch (Throwable ignored) { }
        super.onPause();
        SessionService.activityForeground = false;
        handler.removeCallbacks(ticker);
        // Remember exactly where the user left the app (tab + scroll),
        // written synchronously so a recents-swipe kill right after
        // cannot lose it.
        if (prefs != null && uiBuilt) {
            SharedPreferences.Editor e = prefs.edit()
                    .putInt("lastTab", currentTab);
            Object tag = tabPages[currentTab] != null
                    ? tabPages[currentTab].getTag() : null;
            if (tag instanceof ScrollView)
                e.putInt("lastScroll" + currentTab,
                        ((ScrollView) tag).getScrollY());
            e.commit();
        }
    }

    /** Pick up phase changes / completion done by SessionService while
     *  this activity was in the background. */
    private void syncSessionFromPrefs() {
        if (prefs == null || state != RUNNING) return;
        if (prefs.getInt("state", IDLE) != RUNNING) {
            state = DONE; paused = false; pausedGrowth = -1f;
            if (tree != null) tree.unfreeze();
            handler.removeCallbacks(ticker);
            if (playPauseButton != null) playPauseButton.setText("Start");
            tree.setProgress(1f, false);
            timerText.setText("00:00");
            refreshIdleKeepMessage();
            statusText.setText("Session complete. Your tree has grown!");
            refreshStats(); refreshTodayRow();
            return;
        }
        String pPhase = prefs.getString("phase", phase);
        long pEnd = prefs.getLong("endTimeMs", endTimeMs);
        if (!pPhase.equals(phase) || pEnd != endTimeMs) {
            phase = pPhase; endTimeMs = pEnd;
            totalMs = prefs.getLong("totalMs", totalMs);
            startTimeMs = prefs.getLong("startTimeMs", startTimeMs);
            round = prefs.getInt("round", round);
            roundsTotal = prefs.getInt("roundsTotal", roundsTotal);
            setupRunningUi();
        }
    }

    private void maybeRequestNotifPermission() {
        if (android.os.Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(
                        "android.permission.POST_NOTIFICATIONS")
                        != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            try {
                requestPermissions(new String[]{
                        "android.permission.POST_NOTIFICATIONS"}, 7);
            } catch (Exception ignored) { }
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt("tab", currentTab);
        Object tag = tabPages[currentTab] != null ? tabPages[currentTab].getTag() : null;
        outState.putInt("scroll", tag instanceof ScrollView
                ? ((ScrollView) tag).getScrollY() : 0);
    }

    /** Recreate for theme/accent change, staying on the same tab + scroll. */
    private void recreateKeepingTab() {
        prefs.edit().putInt("restoreTab", currentTab).apply();
        Object tag = tabPages[currentTab].getTag();
        if (tag instanceof ScrollView) {
            prefs.edit().putInt("restoreScroll", ((ScrollView) tag).getScrollY()).apply();
        }
        recreate();
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private TextView label(String text, float size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        if (size >= 26) t.setLetterSpacing(-0.015f);
        else if (size >= 19) t.setLetterSpacing(0.005f);
        t.setLineSpacing(0f, 1.12f);
        if (bold) t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
        return t;
    }

    private Button button(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(16);
        b.setTypeface(b.getTypeface(), android.graphics.Typeface.BOLD);
        Ui.styleSecondary(b, this);
        pressEffect(b);
        return b;
    }

    private void refreshGreeting() {
        if (greetingText == null) return;
        Calendar now = Calendar.getInstance();
        int hour = now.get(Calendar.HOUR_OF_DAY);
        int day = now.get(Calendar.DAY_OF_YEAR);
        String greeting;
        String[] lines;
        if (hour >= 5 && hour < 12) {
            greeting = "Good morning";
            lines = new String[]{
                    "A fresh morning, a fresh start. Plant your first tree of the day.",
                    "Small focus now, big results later. Begin with one session.",
                    "The day is yours. Give your best hours to your goals."};
        } else if (hour >= 12 && hour < 17) {
            greeting = "Good afternoon";
            lines = new String[]{
                    "Half the day is still yours. One focused session can change it.",
                    "Stay steady this afternoon — your tree is waiting to grow.",
                    "A calm mind and a clear goal. Keep going, one session at a time."};
        } else if (hour >= 17 && hour < 21) {
            greeting = "Good evening";
            lines = new String[]{
                    "End the day strong. One last session before you rest.",
                    "Evenings are for finishing what the morning promised.",
                    "Grow one more tree tonight — future you will thank you."};
        } else {
            greeting = "Good night";
            lines = new String[]{
                    "Late hours, quiet mind. A short session, then good rest.",
                    "Rest is part of growth too. Finish gently, sleep well.",
                    "One small tree tonight, a stronger tomorrow."};
        }
        greetingText.setText(greeting);
        dateText.setText(new SimpleDateFormat("EEEE, d MMMM", Locale.ENGLISH)
                .format(now.getTime()).toUpperCase(Locale.ENGLISH));
        motivationText.setText(lines[day % lines.length]);
    }

    // ---- v6 tabbed UI (warm parchment style, original design) ----

    private LinearLayout[] tabPages = new LinearLayout[5];
    private LinearLayout[] navButtons = new LinearLayout[5];
    private TextView[] navLabels = new TextView[5];
    private NavIconView[] navIcons = new NavIconView[5];
    private int currentTab = 0;
    private boolean uiBuilt = false;
    // Premium state the built UI reflects; if it changes while a
    // sub-page is open (unlock / relock / expiry), rebuild once on
    // return so no locked label or dimmed theme is left stale.
    private boolean premiumSeenAtBuild = false;
    private int restoreTab = -1;
    private int restoreScroll = 0;
    private TextView goalText, goalProgressText, weekTotalText, weekLegendText;
    private LinearLayout weekChart;
    private TextView shieldStatusText, shieldRulesText, shieldHintText;
    private Button shieldA11yButton;
    private LinearLayout shieldAppList;
    private EditText shieldSearch;
    private boolean shieldFilterBlocked = false;
    private boolean shieldLoaded = false;
    private java.util.List<String[]> shieldApps; // [pkg, label]
    private TextView studyingText, modePillText;
    private Button[] ambientButtons = new Button[6];
    private TextView todayRowText, todayStreakText, todayMinText, todaySessText;
    private android.widget.HorizontalScrollView subjectScroll, modeScroll;
    private LinearLayout goalBarFill, goalBarTrack;
    private TextView treeCaptionText, focusPhaseText, focusDotsText;
    private GlossView treeGloss, timerGloss;
    private Button playPauseButton;
    private int planFocus = 25, planBreak = 5;
    private boolean paused = false;
    private long pauseStartMs = 0;
    // Exact displayed tree growth at the pause moment (-1 = none).
    // Persisted so a paused tree reopens at exactly the same size.
    private float pausedGrowth = -1f;
    private final AmbientPlayer ambient = SessionService.ambient();
    private boolean landscape() {
        return getResources().getConfiguration().orientation
                == Configuration.ORIENTATION_LANDSCAPE;
    }
    private LinearLayout goalsListLayout, thoughtsListLayout;
    private EditText goalInput, thoughtInput;
    private TextView profileNameText, profileLevelText, profileStatsText, avatarText;
    private TextView accountEmailText;
    private TextView accountStatusText;
    private TextView premiumBadgeText;
    private Button accountButton;
    private static final int REQ_CHOOSE_GOOGLE = 3201;
    private AlertDialog accountSheet;
    private LinearLayout xpBarFill;
    private float xpFracShown = 0.01f;
    private ValueAnimator xpAnim;
    private static final String[] TAB_NAMES = {"Focus", "Shield", "Home", "Goals", "You"};
    private static final String[] TAB_ICONS = {"\u23F1", "\uD83D\uDEE1", "\u25A6", "\uD83D\uDC64", "\uD83C\uDFAF"};
    private static final int[] SUBJECT_COLORS = {
            0xFF1D6FB8, 0xFF9C27B0, 0xFF43A047, 0xFFFF9800, 0xFFE53935,
            0xFF00897B, 0xFF5E35B1, 0xFF6D4C41};

    private TextView leftLabel(String text, float size, int color, boolean bold) {
        TextView t = label(text, size, color, bold);
        t.setGravity(Gravity.START);
        return t;
    }

    private TextView eyebrow(String text) {
        TextView t = leftLabel(text, 12, Ui.PRIMARY, true);
        t.setLetterSpacing(0.14f);
        return t;
    }

    private TextView sectionTitle(String text) {
        TextView t = leftLabel(text, 18, Ui.TEXT, true);
        t.setPadding(0, dp(14), 0, dp(8));
        return t;
    }

    private LinearLayout tabPage(LinearLayout parent) {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackground(Ui.pageBackground());
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        if (landscape()) page.setPadding(dp(16), dp(10), dp(16), dp(14));
        else page.setPadding(dp(20), dp(22), dp(20), dp(26));
        scroll.addView(page);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        scroll.setVisibility(View.GONE);
        parent.addView(scroll);
        page.setTag(scroll);
        return page;
    }

    private View navIndicator;
    private LinearLayout navBar;
    // v43 AdMob banner (free users only, Home/You tabs only).
    private FrameLayout bannerWrap;
    private com.google.android.gms.ads.AdView bannerAd;
    private boolean bannerLoaded = false;
    private boolean navIndicatorPlaced = false;

    private void moveNavIndicator(int index, boolean animate) {
        if (navIndicator == null || navBar == null) return;
        navBar.post(() -> {
            FrameLayout.LayoutParams lp =
                    (FrameLayout.LayoutParams) navIndicator.getLayoutParams();
            if (landscape()) {
                int inner = navBar.getHeight() - dp(16);
                if (inner <= 0) return;
                int itemH = inner / 5;
                lp.width = navBar.getWidth() - dp(16);
                lp.height = itemH;
                navIndicator.setLayoutParams(lp);
                float target = dp(8) + index * itemH;
                navIndicator.setTranslationX(dp(8));
                if (animate && navIndicatorPlaced) {
                    navIndicator.animate().cancel();
                    navIndicator.animate().translationY(target)
                            .setDuration(380).setInterpolator(EASE_OUT).start();
                } else {
                    navIndicator.setTranslationY(target);
                    navIndicatorPlaced = true;
                }
                return;
            }
            int inner = navBar.getWidth() - dp(16);
            if (inner <= 0) return;
            int itemW = inner / 5;
            if (lp.width != itemW) {
                lp.width = itemW;
                navIndicator.setLayoutParams(lp);
            }
            float target = dp(8) + index * itemW;
            if (animate && navIndicatorPlaced) {
                navIndicator.animate().cancel();
                navIndicator.animate().translationX(target)
                        .setDuration(380).setInterpolator(EASE_OUT).start();
            } else {
                navIndicator.setTranslationX(target);
                navIndicatorPlaced = true;
            }
        });
    }

    private void showTab(int index) {
        boolean changed = index != currentTab;
        int dir = index > currentTab ? 1 : -1;
        if (changed && uiBuilt && prefs != null) {
            Object oldTag = tabPages[currentTab] != null
                    ? tabPages[currentTab].getTag() : null;
            SharedPreferences.Editor e = prefs.edit()
                    .putInt("lastTab", index);
            if (oldTag instanceof ScrollView)
                e.putInt("lastScroll" + currentTab,
                        ((ScrollView) oldTag).getScrollY());
            e.commit();
        }
        currentTab = index;
        for (int i = 0; i < 5; i++) {
            Object tag = tabPages[i].getTag();
            if (tag instanceof View) ((View) tag).setVisibility(
                    i == index ? View.VISIBLE : View.GONE);
            navLabels[i].setTextColor(i == index ? Ui.ON_PRIMARY : Ui.MUTED);
            navIcons[i].setColor(i == index ? Ui.ON_PRIMARY : Ui.MUTED);
        }
        moveNavIndicator(index, changed);
        if (changed) {
            pop(navIcons[index]);
            Object tag = tabPages[index].getTag();
            if (tag instanceof View) {
                View page = (View) tag;
                page.animate().cancel();
                page.setAlpha(0f);
                page.setTranslationX(dir * dp(26));
                page.setTranslationY(dp(6));
                page.animate().alpha(1f).translationX(0f).translationY(0f)
                        .setDuration(340).setInterpolator(EASE_OUT).start();
            }
            // Staggered fade-up of the page's cards (light, once per open).
            LinearLayout content = tabPages[index];
            int kids = Math.min(content.getChildCount(), 9);
            for (int i = 0; i < kids; i++) {
                View child = content.getChildAt(i);
                child.animate().cancel();
                child.setAlpha(0f);
                child.setTranslationY(dp(16));
                child.animate().alpha(1f).translationY(0f)
                        .setStartDelay(35L * i).setDuration(380)
                        .setInterpolator(EASE_OUT).start();
            }
        }
        if (bannerWrap != null) {
            boolean bannerTab = index == 2 || index == 4;
            bannerWrap.setTag(bannerTab);
            if (!bannerTab) bannerWrap.setVisibility(View.GONE);
            else if (bannerAd != null && bannerLoaded)
                bannerWrap.setVisibility(View.VISIBLE);
        }
        if (index == 0) { refreshTodayRow(); if (splashView == null) handler.postDelayed(this::playFocusGloss, 160); }
        if (index == 2) { refreshGreeting(); refreshHome(); }
        if (index == 1) { refreshBlockSection(); loadShieldApps(); }
        if (index == 3) refreshGoalsTab();
        if (index == 4) refreshYou();
    }

    private void buildUi() {
        Ui.apply(prefs);
        final boolean land = landscape();
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(land ? LinearLayout.HORIZONTAL
                : LinearLayout.VERTICAL);
        root.setBackground(Ui.pageBackground());
        LinearLayout pagesWrap = new LinearLayout(this);
        pagesWrap.setOrientation(LinearLayout.VERTICAL);
        pagesWrap.setLayoutParams(land
                ? new LinearLayout.LayoutParams(0,
                        LinearLayout.LayoutParams.MATCH_PARENT, 1f)
                : new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        for (int i = 0; i < 5; i++) tabPages[i] = tabPage(pagesWrap);
        // v43: small banner above the nav, Home/You only, free only.
        // GONE until an ad loads; collapses on no-fill/offline.
        bannerWrap = new FrameLayout(this);
        bannerWrap.setVisibility(View.GONE);
        bannerWrap.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        pagesWrap.addView(bannerWrap);
        if (Ads.adsAllowed(prefs))
            bannerAd = Ads.attachBanner(this, bannerWrap, prefs, () -> {
                bannerLoaded = true;
                if (currentTab == 2 || currentTab == 4)
                    bannerWrap.setVisibility(View.VISIBLE);
            });
        buildFocusTab(tabPages[0]);
        buildShieldTab(tabPages[1]);
        buildHomeTab(tabPages[2]);
        buildGoalsTab(tabPages[3]);
        buildYouTab(tabPages[4]);

        // Pill navigation: bottom bar in portrait, side rail in
        // landscape (like the reference screenshot).
        LinearLayout navWrap = new LinearLayout(this);
        if (land) navWrap.setPadding(dp(12), dp(12), dp(2), dp(12));
        else navWrap.setPadding(dp(14), dp(6), dp(14), dp(12));
        FrameLayout navFrame = new FrameLayout(this);
        navFrame.setBackground(Ui.gradient(Ui.CARD, Ui.CARD_ALT, 32, this));
        navFrame.setElevation(dp(6));
        navIndicator = new View(this);
        navIndicator.setBackground(Ui.gradient(Ui.PRIMARY, Ui.PRIMARY_DARK, 26, this));
        FrameLayout.LayoutParams indLp = new FrameLayout.LayoutParams(
                dp(60), dp(62));
        if (!land) indLp.topMargin = dp(8);
        navIndicator.setLayoutParams(indLp);
        navFrame.addView(navIndicator);
        LinearLayout nav = new LinearLayout(this);
        navBar = nav;
        nav.setOrientation(land ? LinearLayout.VERTICAL
                : LinearLayout.HORIZONTAL);
        nav.setPadding(dp(8), dp(8), dp(8), dp(8));
        for (int i = 0; i < 5; i++) {
            final int idx = i;
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);
            item.setLayoutParams(land
                    ? new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
                    : new LinearLayout.LayoutParams(0, dp(62), 1f));
            item.setClickable(true);
            item.setFocusable(true);
            NavIconView icon = new NavIconView(this, i);
            icon.setLayoutParams(new LinearLayout.LayoutParams(
                    dp(land ? 24 : 26), dp(land ? 24 : 26)));
            TextView lbl = label(TAB_NAMES[i], 11.5f, Ui.MUTED, true);
            lbl.setPadding(0, dp(2), 0, 0);
            item.addView(icon);
            item.addView(lbl);
            item.setOnClickListener(v -> showTab(idx));
            pressEffect(item);
            navButtons[i] = item;
            navLabels[i] = lbl;
            navIcons[i] = icon;
            nav.addView(item);
        }
        navFrame.addView(nav, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                land ? FrameLayout.LayoutParams.MATCH_PARENT
                        : FrameLayout.LayoutParams.WRAP_CONTENT));
        navWrap.addView(navFrame, land
                ? new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.MATCH_PARENT)
                : new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT));
        if (land) {
            navWrap.setLayoutParams(new LinearLayout.LayoutParams(dp(98),
                    LinearLayout.LayoutParams.MATCH_PARENT));
            root.addView(navWrap);
            root.addView(pagesWrap);
        } else {
            root.addView(pagesWrap);
            root.addView(navWrap);
        }
        FrameLayout shell = new FrameLayout(this);
        shell.addView(root, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        setContentView(shell);
        if (coldStart) showWelcomeSplash(shell);

        refreshSubjectChips();
        refreshModeChips();
        refreshIdle();
        int initialTab = restoreTab;
        if (initialTab < 0) initialTab = prefs.getInt("restoreTab", -1);
        // Cold start after process death: reopen on the tab the user
        // left (first ever launch defaults to Focus).
        if (initialTab < 0) initialTab = prefs.getInt("lastTab", 0);
        if (initialTab < 0 || initialTab > 4) initialTab = 0;
        final int scrollTo = restoreScroll > 0 ? restoreScroll
                : prefs.getInt("restoreScroll", 0) > 0
                        ? prefs.getInt("restoreScroll", 0)
                        : prefs.getInt("lastScroll" + initialTab, 0);
        prefs.edit().remove("restoreTab").remove("restoreScroll").apply();
        showTab(initialTab);
        uiBuilt = true;
        if (scrollTo > 0) {
            Object tag = tabPages[initialTab].getTag();
            if (tag instanceof ScrollView) {
                final ScrollView sv = (ScrollView) tag;
                sv.post(() -> sv.scrollTo(0, scrollTo));
            }
        }
        handler.postDelayed(() -> {
            refreshStats();
            refreshScreenTime();
            refreshHome();
        }, 160);
        if (coldStart) handler.postDelayed(this::maybePromptAccount, 2100);
    }


    /** Elegant cold-start welcome: sprout logo, "Welcome", app name, tagline.
     *  No name/title. Fades into Focus after ~1.6s; tap skips. */
    private void showWelcomeSplash(final FrameLayout shell) {
        LinearLayout splash = new LinearLayout(this);
        splash.setOrientation(LinearLayout.VERTICAL);
        splash.setGravity(Gravity.CENTER);
        splash.setPadding(dp(36), dp(36), dp(36), dp(36));
        splash.setBackground(Ui.pageBackground());
        splash.setClickable(true);

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.mipmap.ic_launcher);
        logo.setContentDescription("Focus Grove logo");
        LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams(dp(136), dp(136));
        logoLp.gravity = Gravity.CENTER_HORIZONTAL;
        logo.setLayoutParams(logoLp);
        logo.setElevation(dp(8));
        splash.addView(logo);

        TextView welcome = label("Welcome", 42, Ui.TEXT, true);
        welcome.setPadding(0, dp(28), 0, 0);
        splash.addView(welcome);

        TextView appName = label("FOCUS GROVE", 15, Ui.PRIMARY, true);
        appName.setLetterSpacing(0.22f);
        appName.setPadding(0, dp(8), 0, 0);
        splash.addView(appName);

        TextView tagline = label("Grow your focus, one tree at a time.",
                15, Ui.MUTED, false);
        tagline.setPadding(dp(12), dp(14), dp(12), 0);
        splash.addView(tagline);

        View line = new View(this);
        line.setBackground(Ui.rounded(Ui.PRIMARY, 3, this));
        LinearLayout.LayoutParams lineLp = new LinearLayout.LayoutParams(dp(56), dp(4));
        lineLp.gravity = Gravity.CENTER_HORIZONTAL;
        lineLp.setMargins(0, dp(30), 0, 0);
        line.setLayoutParams(lineLp);
        splash.addView(line);

        shell.addView(splash, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        splashView = splash;

        // Soft spring entrance, staggered.
        View[] parts = {logo, welcome, appName, tagline, line};
        for (int i = 0; i < parts.length; i++) {
            View v = parts[i];
            v.setAlpha(0f);
            v.setTranslationY(dp(18));
            if (v == logo) { v.setScaleX(0.82f); v.setScaleY(0.82f); }
            v.animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f)
                    .setStartDelay(90L * i).setDuration(620)
                    .setInterpolator(i == 0 ? SPRING : EASE_OUT).start();
        }
        final Runnable dismiss = () -> {
            if (splashView == null) return;
            final View sv = splashView;
            splashView = null;
            sv.animate().cancel();
            handler.postDelayed(this::playFocusGloss, 220);
            sv.animate().alpha(0f).scaleX(1.04f).scaleY(1.04f)
                    .setDuration(380).setInterpolator(EASE_IN_OUT)
                    .withEndAction(() -> shell.removeView(sv)).start();
        };
        splash.setOnClickListener(v -> { handler.removeCallbacks(dismiss); dismiss.run(); });
        handler.postDelayed(dismiss, 1600);
    }

    // ---- HOME ----
    private void buildHomeTab(LinearLayout page) {
        dateText = eyebrow("");
        page.addView(dateText);
        greetingText = leftLabel("", 32, Ui.TEXT, true);
        greetingText.setPadding(0, dp(4), 0, 0);
        page.addView(greetingText);
        motivationText = leftLabel("", 14.5f, Ui.MUTED, false);
        motivationText.setPadding(0, dp(6), dp(24), dp(10));
        page.addView(motivationText);
        refreshGreeting();

        LinearLayout goal = Ui.card(this);
        page.addView(goal);
        TextView flag = label("\u2691", 26, Ui.PRIMARY, true);
        flag.setBackground(Ui.rounded(Ui.CHIP_SEL, 18, this));
        LinearLayout.LayoutParams flagLp = new LinearLayout.LayoutParams(dp(56), dp(56));
        flagLp.gravity = Gravity.CENTER_HORIZONTAL;
        flagLp.setMargins(0, dp(4), 0, dp(10));
        flag.setLayoutParams(flagLp);
        goal.addView(flag);
        goalText = label("", 24, Ui.TEXT, true);
        goal.addView(goalText);
        goalProgressText = label("", 15, Ui.MUTED, false);
        goalProgressText.setPadding(dp(10), dp(6), dp(10), dp(12));
        goal.addView(goalProgressText);
        goalBarTrack = new LinearLayout(this);
        goalBarTrack.setOrientation(LinearLayout.HORIZONTAL);
        goalBarTrack.setBackground(Ui.rounded(Ui.BORDER, 8, this));
        goalBarFill = new LinearLayout(this);
        goalBarFill.setBackground(Ui.rounded(Ui.GREEN, 8, this));
        goalBarTrack.addView(goalBarFill, new LinearLayout.LayoutParams(0, dp(9), 0.01f));
        View goalRest = new View(this);
        goalBarTrack.addView(goalRest, new LinearLayout.LayoutParams(0, dp(9), 0.99f));
        goalBarTrack.setTag(goalRest);
        LinearLayout.LayoutParams gbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(9));
        gbLp.setMargins(dp(6), 0, dp(6), dp(14));
        goalBarTrack.setLayoutParams(gbLp);
        goal.addView(goalBarTrack);
        Button setGoal = button("+  Set goal");
        Ui.stylePrimary(setGoal, this);
        setGoal.setTextSize(17);
        setGoal.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(58)));
        setGoal.setOnClickListener(v -> showGoalDialog());
        goal.addView(setGoal);

        LinearLayout week = Ui.card(this);
        page.addView(week);
        week.addView(leftLabel("This week", 18, Ui.TEXT, true));
        weekTotalText = leftLabel("", 36, Ui.TEXT, true);
        week.addView(weekTotalText);
        week.addView(leftLabel("focused this week", 14, Ui.MUTED, false));
        weekChart = new LinearLayout(this);
        weekChart.setOrientation(LinearLayout.HORIZONTAL);
        weekChart.setGravity(Gravity.BOTTOM);
        LinearLayout.LayoutParams chartLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(150));
        chartLp.setMargins(0, dp(12), 0, dp(4));
        weekChart.setLayoutParams(chartLp);
        week.addView(weekChart);
        weekLegendText = leftLabel("", 15, Ui.TEXT, false);
        week.addView(weekLegendText);

        // Screen time card
        LinearLayout cur = Ui.card(this);
        page.addView(cur);
        cur.addView(leftLabel("Screen time today", 18, Ui.TEXT, true));
        screenTimeText = leftLabel("", 16, Ui.TEXT, true);
        screenTimeText.setPadding(0, dp(6), 0, dp(6));
        cur.addView(screenTimeText);
        screenTimeLayout = new LinearLayout(this);
        screenTimeLayout.setOrientation(LinearLayout.VERTICAL);
        cur.addView(screenTimeLayout);
        Button usageBtn = button("Open Usage Access Settings");
        usageBtn.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(52)));
        usageBtn.setOnClickListener(v -> {
            try { startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)); }
            catch (Exception e) { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
        });
        cur.addView(usageBtn);
        TextView usageHint = leftLabel(
                "Usage is read only on this phone, never stored or sent anywhere.", 13, Ui.MUTED, false);
        usageHint.setPadding(0, dp(6), 0, 0);
        cur.addView(usageHint);

        buildCalendarCard(page);
    }

    private void buildCalendarCard(LinearLayout page) {
        LinearLayout cur = Ui.card(this);
        page.addView(cur);
        cur.addView(leftLabel("Forest calendar", 16, Ui.TEXT, true));
        TextView calSub = leftLabel(
                "Green days grew a tree. Tap a day to see its sessions.",
                12.5f, Ui.MUTED, false);
        cur.addView(calSub);
        calMonth = Calendar.getInstance();
        calMonth.set(Calendar.DAY_OF_MONTH, 1);
        LinearLayout calNav = new LinearLayout(this);
        calNav.setOrientation(LinearLayout.HORIZONTAL);
        calNav.setGravity(Gravity.CENTER_VERTICAL);
        Button prevMonth = button("\u2039");
        prevMonth.setLayoutParams(new LinearLayout.LayoutParams(dp(44), dp(40)));
        prevMonth.setOnClickListener(v -> { calMonth.add(Calendar.MONTH, -1); refreshCalendar(); });
        calTitle = label("", 18, Ui.TEXT, true);
        calTitle.setLayoutParams(new LinearLayout.LayoutParams(0, dp(40), 1f));
        Button nextMonth = button("\u203A");
        nextMonth.setLayoutParams(new LinearLayout.LayoutParams(dp(44), dp(40)));
        nextMonth.setOnClickListener(v -> { calMonth.add(Calendar.MONTH, 1); refreshCalendar(); });
        calNav.addView(prevMonth);
        calNav.addView(calTitle);
        calNav.addView(nextMonth);
        cur.addView(calNav);
        calGrid = new LinearLayout(this);
        calGrid.setOrientation(LinearLayout.VERTICAL);
        cur.addView(calGrid);
        calSummary = leftLabel("", 13.5f, Ui.TEXT, true);
        calSummary.setPadding(0, dp(8), 0, 0);
        cur.addView(calSummary);
        calDetail = leftLabel("", 13.5f, Ui.MUTED, false);
        calDetail.setPadding(0, dp(10), 0, dp(8));
        cur.addView(calDetail);
    }

    private void showGoalDialog() {
        final int[] options = {30, 60, 90, 120, 180, 240};
        String[] labels = new String[options.length];
        for (int i = 0; i < options.length; i++)
            labels[i] = options[i] < 60 ? options[i] + " minutes"
                    : (options[i] / 60) + (options[i] % 60 == 0 ? " hour" : "h 30m")
                      + (options[i] > 60 ? "s" : "");
        new AlertDialog.Builder(this)
                .setTitle("Daily focus goal")
                .setItems(labels, (d, w) -> {
                    prefs.edit().putInt("dailyGoalMin", options[w]).apply();
                    refreshHome();
                })
                .show();
    }

    /** Today minutes/sessions counted from the real session log
     *  (grown entries whose event day is today, local time), so
     *  Today, This Week, streak and calendar can never disagree. */
    private int[] todayLogStats() {
        String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        int mins = 0, sess = 0;
        List<LogEntry> entries = logByDay().get(today);
        if (entries != null) for (LogEntry e : entries) if (e.grown) {
            mins += e.minutes; sess++;
        }
        return new int[]{mins, sess};
    }
    private int todayMinutes() { return todayLogStats()[0]; }

    private void refreshHome() {
        if (goalText == null) return;
        int goalMin = prefs.getInt("dailyGoalMin", 60);
        int done = todayMinutes();
        goalText.setText("Your goal \u00B7 " + (goalMin < 60 ? goalMin + "m"
                : (goalMin / 60) + "h" + (goalMin % 60 == 0 ? "" : " 30m")));
        goalProgressText.setText(done >= goalMin
                ? "Goal reached today \uD83C\uDF89  " + done + " min focused. Well done!"
                : done + " of " + goalMin + " min done today. "
                  + "Your saved target is ready whenever you are.");
        if (goalBarFill != null && goalBarTrack != null) {
            float frac = Math.max(0.01f, Math.min(1f, done / (float) goalMin));
            goalBarFill.setLayoutParams(new LinearLayout.LayoutParams(0, dp(9), frac));
            Object rest = goalBarTrack.getTag();
            if (rest instanceof View) ((View) rest).setLayoutParams(
                    new LinearLayout.LayoutParams(0, dp(9), 1f - frac));
        }
        refreshWeekChart();
        refreshCalendar(); // v45: calendar bottom stats stay fresh
    }

    private void refreshWeekChart() {
        if (weekChart == null) return;
        Map<String, List<LogEntry>> byDay = logByDay();
        SimpleDateFormat keyFmt = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        Calendar monday = Calendar.getInstance();
        int dow = monday.get(Calendar.DAY_OF_WEEK); // Sun=1
        int back = (dow + 5) % 7; // days since Monday
        monday.add(Calendar.DAY_OF_YEAR, -back);
        String[] names = {"M", "T", "W", "T", "F", "S", "S"};
        int[] mins = new int[7];
        Map<String, Integer> bySubject = new HashMap<String, Integer>();
        int total = 0, max = 1;
        for (int i = 0; i < 7; i++) {
            Calendar day = (Calendar) monday.clone();
            day.add(Calendar.DAY_OF_YEAR, i);
            List<LogEntry> entries = byDay.get(keyFmt.format(day.getTime()));
            if (entries != null) for (LogEntry e : entries) if (e.grown) {
                mins[i] += e.minutes;
                Integer c = bySubject.get(e.subject);
                bySubject.put(e.subject, (c == null ? 0 : c) + e.minutes);
            }
            total += mins[i];
            max = Math.max(max, mins[i]);
        }
        final int weekTotal = total;
        ValueAnimator countUp = ValueAnimator.ofInt(0, weekTotal);
        countUp.setDuration(700); countUp.setInterpolator(EASE_OUT);
        countUp.addUpdateListener(a -> {
            int v = (Integer) a.getAnimatedValue();
            weekTotalText.setText(v < 60 ? v + "m" : (v / 60) + "h " + (v % 60) + "m");
        });
        countUp.start();
        weekChart.removeAllViews();
        String todayKey = keyFmt.format(new Date());
        for (int i = 0; i < 7; i++) {
            Calendar day = (Calendar) monday.clone();
            day.add(Calendar.DAY_OF_YEAR, i);
            boolean isToday = todayKey.equals(keyFmt.format(day.getTime()));
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            col.setLayoutParams(new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.MATCH_PARENT, 1f));
            TextView val = label(mins[i] > 0 ? mins[i] + "m" : "", 11, Ui.MUTED, false);
            col.addView(val);
            View bar = new View(this);
            Ui.roundView(bar, this, mins[i] > 0 ? Ui.GREEN : Ui.BORDER, 8);
            int barH = mins[i] > 0 ? Math.max(dp(14), dp(105) * mins[i] / max) : dp(6);
            LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(dp(26), barH);
            barLp.setMargins(0, dp(2), 0, dp(4));
            bar.setLayoutParams(barLp);
            col.addView(bar);
            // Bars grow up with a stagger when Home opens.
            if (currentTab == 2) {
                bar.setPivotY(barH);
                bar.setScaleY(0f);
                bar.animate().scaleY(1f).setStartDelay(55L * i)
                        .setDuration(620).setInterpolator(EASE_OUT).start();
                val.setAlpha(0f);
                val.animate().alpha(1f).setStartDelay(150L + 55L * i)
                        .setDuration(350).start();
            }
            TextView dn = label(names[i], 13, isToday ? Ui.TEXT : Ui.MUTED, isToday);
            col.addView(dn);
            weekChart.addView(col);
        }
        if (bySubject.isEmpty()) {
            weekLegendText.setText("No focus yet this week. Plant your first tree in Focus.");
        } else {
            List<Map.Entry<String, Integer>> sorted =
                    new ArrayList<Map.Entry<String, Integer>>(bySubject.entrySet());
            java.util.Collections.sort(sorted, (a, b) -> b.getValue() - a.getValue());
            StringBuilder sb = new StringBuilder();
            for (Map.Entry<String, Integer> e : sorted) {
                if (sb.length() > 0) sb.append("\n");
                sb.append("\u25CF ").append(e.getValue()).append("m  ").append(e.getKey());
            }
            weekLegendText.setText(sb.toString());
        }
    }

    // ---- SHIELD ----
    private void buildShieldTab(LinearLayout page) {
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = leftLabel("Shield", 32, Ui.TEXT, true);
        title.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(title);
        shieldRulesText = label("", 14, Ui.TEXT, true);
        shieldRulesText.setBackground(Ui.rounded(Ui.CHIP_BG, 20, this));
        shieldRulesText.setPadding(dp(14), dp(8), dp(14), dp(8));
        head.addView(shieldRulesText);
        shieldRulesText.setOnClickListener(v -> showShieldSheet());
        pressEffect(shieldRulesText);
        page.addView(head);
        TextView sub = leftLabel("Make distraction a little harder.", 15, Ui.MUTED, false);
        sub.setPadding(0, dp(2), 0, dp(8));
        page.addView(sub);

        LinearLayout status = Ui.card(this);
        page.addView(status);
        status.setOnClickListener(v -> showShieldSheet());
        status.addView(eyebrow("YOUR ATTENTION, PROTECTED"));
        shieldStatusText = leftLabel("", 17, Ui.TEXT, true);
        shieldStatusText.setPadding(0, dp(6), 0, dp(6));
        status.addView(shieldStatusText);
        blockStatusText = leftLabel("", 14, Ui.MUTED, false);
        status.addView(blockStatusText);
        Button openA11y = button("Open Accessibility Settings");
        shieldA11yButton = openA11y;
        Ui.stylePrimary(openA11y, this);
        LinearLayout.LayoutParams oaLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(54));
        oaLp.setMargins(0, dp(10), 0, 0);
        openA11y.setLayoutParams(oaLp);
        openA11y.setOnClickListener(v -> openAccessibilitySettings());
        status.addView(openA11y);
        TextView hint = leftLabel(
                "In Settings: Accessibility > Installed apps > Focus Grove > turn On. "
                + "Focus Grove only checks which app is open \u2014 it cannot read your "
                + "screen or anything you type. Blocking works offline.", 13, Ui.MUTED, false);
        hint.setPadding(0, dp(6), 0, 0);
        shieldHintText = hint;
        status.addView(hint);
        Button previewPause = button("Preview the pause screen");
        LinearLayout.LayoutParams ppLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(52));
        ppLp.setMargins(0, dp(10), 0, 0);
        previewPause.setLayoutParams(ppLp);
        previewPause.setOnClickListener(v -> {
            Intent i = new Intent(this, BlockActivity.class);
            i.putExtra(BlockActivity.EXTRA_PREVIEW, true);
            startActivity(i);
        });
        status.addView(previewPause);

        shieldSearch = new EditText(this);
        shieldSearch.setHint("Search every app...");
        shieldSearch.setSingleLine(true);
        shieldSearch.setTextColor(Ui.TEXT);
        shieldSearch.setHintTextColor(Ui.MUTED);
        shieldSearch.setBackground(Ui.rounded(Ui.CARD, 22, this));
        shieldSearch.setPadding(dp(18), dp(14), dp(18), dp(14));
        LinearLayout.LayoutParams searchLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(56));
        searchLp.setMargins(0, dp(8), 0, dp(8));
        shieldSearch.setLayoutParams(searchLp);
        shieldSearch.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { renderShieldApps(); }
            public void afterTextChanged(android.text.Editable s) { }
        });
        page.addView(shieldSearch);

        LinearLayout filters = new LinearLayout(this);
        filters.setOrientation(LinearLayout.HORIZONTAL);
        final Button allBtn = button("All apps");
        final Button blockedBtn = button("Blocked only");
        for (Button b : new Button[]{allBtn, blockedBtn}) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(48), 1f);
            lp.setMargins(dp(4), dp(2), dp(4), dp(6));
            b.setLayoutParams(lp);
            filters.addView(b);
        }
        Runnable styleFilters = () -> {
            Ui.styleChip(allBtn, this, !shieldFilterBlocked);
            Ui.styleChip(blockedBtn, this, shieldFilterBlocked);
        };
        allBtn.setOnClickListener(v -> { shieldFilterBlocked = false; styleFilters.run(); renderShieldApps(); });
        blockedBtn.setOnClickListener(v -> { shieldFilterBlocked = true; styleFilters.run(); renderShieldApps(); });
        styleFilters.run();
        page.addView(filters);

        page.addView(sectionTitle("Choose what to block"));
        shieldAppList = new LinearLayout(this);
        shieldAppList.setOrientation(LinearLayout.VERTICAL);
        page.addView(shieldAppList);
    }

    private void loadShieldApps() {
        if (shieldLoaded) { renderShieldApps(); return; }
        shieldLoaded = true;
        shieldAppList.removeAllViews();
        shieldAppList.addView(leftLabel("Loading apps...", 15, Ui.MUTED, false));
        new Thread(() -> {
            java.util.List<String[]> apps = new ArrayList<String[]>();
            try {
                android.content.pm.PackageManager pm = getPackageManager();
                Intent main = new Intent(Intent.ACTION_MAIN)
                        .addCategory(Intent.CATEGORY_LAUNCHER);
                java.util.Set<String> exempt = BlockStore.exemptPackages(this);
                java.util.Set<String> seen = new java.util.HashSet<String>();
                for (android.content.pm.ResolveInfo ri :
                        pm.queryIntentActivities(main, 0)) {
                    String pkg = ri.activityInfo.packageName;
                    if (exempt.contains(pkg) || !seen.add(pkg)) continue;
                    apps.add(new String[]{pkg, ri.loadLabel(pm).toString()});
                }
                java.util.Collections.sort(apps,
                        (a, b) -> a[1].compareToIgnoreCase(b[1]));
            } catch (Exception ignored) { }
            shieldApps = apps;
            handler.post(this::renderShieldApps);
        }).start();
    }

    private void renderShieldApps() {
        if (shieldAppList == null || shieldApps == null) return;
        String q = shieldSearch == null ? ""
                : shieldSearch.getText().toString().trim().toLowerCase(Locale.US);
        java.util.Set<String> blocked = BlockStore.blockedApps(this);
        shieldAppList.removeAllViews();
        int shown = 0;
        for (String[] app : shieldApps) {
            final String pkg = app[0], name = app[1];
            boolean isBlocked = blocked.contains(pkg);
            if (shieldFilterBlocked && !isBlocked) continue;
            if (!q.isEmpty() && !name.toLowerCase(Locale.US).contains(q)) continue;
            if (++shown > 120) break;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(Ui.rounded(Ui.CARD, 22, this));
            row.setElevation(dp(1));
            row.setPadding(dp(16), dp(12), dp(16), dp(12));
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rowLp.setMargins(0, dp(5), 0, dp(5));
            row.setLayoutParams(rowLp);
            android.widget.ImageView icon = new android.widget.ImageView(this);
            icon.setLayoutParams(new LinearLayout.LayoutParams(dp(44), dp(44)));
            try { icon.setImageDrawable(getPackageManager().getApplicationIcon(pkg)); }
            catch (Exception ignored) { }
            row.addView(icon);
            LinearLayout texts = new LinearLayout(this);
            texts.setOrientation(LinearLayout.VERTICAL);
            texts.setPadding(dp(12), 0, dp(8), 0);
            texts.setLayoutParams(new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            TextView nm = leftLabel(name, 17, Ui.TEXT, false);
            nm.setSingleLine(true);
            nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
            texts.addView(nm);
            texts.addView(leftLabel(isBlocked
                    ? "Blocked during focus" : "Open \u2014 not restricted",
                    13, isBlocked ? Ui.PRIMARY : Ui.MUTED, false));
            row.addView(texts);
            android.widget.Switch sw = new android.widget.Switch(this);
            sw.setChecked(isBlocked);
            try {
                int[][] states = {{android.R.attr.state_checked}, {}};
                sw.setThumbTintList(new android.content.res.ColorStateList(states,
                        new int[]{Ui.PRIMARY, Ui.BORDER}));
                sw.setTrackTintList(new android.content.res.ColorStateList(states,
                        new int[]{Ui.CHIP_SEL, Ui.BORDER}));
            } catch (Exception ignored) { }
            final TextView status = (TextView) texts.getChildAt(1);
            if (BlockStore.strictActive(this)) sw.setEnabled(false);
            sw.setOnCheckedChangeListener((btn, checked) -> {
                if (BlockStore.strictActive(this)) { sw.setChecked(!checked); toast("Strict Mode is on"); return; }
                BlockStore.setBlocked(this, pkg, checked);
                status.setText(checked ? "Blocked during focus"
                        : "Open \u2014 not restricted");
                status.setTextColor(checked ? Ui.PRIMARY : Ui.MUTED);
                pop(sw);
                refreshBlockSection();
                // Let the switch thumb finish sliding before any re-render.
                if (shieldFilterBlocked && !checked) {
                    handler.postDelayed(this::renderShieldApps, 420);
                }
            });
            row.addView(sw);
            shieldAppList.addView(row);
        }
        if (shown == 0) {
            shieldAppList.addView(leftLabel(shieldFilterBlocked
                    ? "No blocked apps yet. Turn on a switch to block an app during focus."
                    : "No apps found.", 15, Ui.MUTED, false));
        }
    }

    // ---- FOCUS ----
    private android.widget.HorizontalScrollView chipScroll(LinearLayout row) {
        android.widget.HorizontalScrollView hsv =
                new android.widget.HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        hsv.setClipToPadding(false);
        hsv.setPadding(0, dp(2), dp(20), dp(2));
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, 0, dp(8), 0);
        hsv.addView(row, new android.widget.HorizontalScrollView.LayoutParams(
                android.widget.HorizontalScrollView.LayoutParams.WRAP_CONTENT,
                android.widget.HorizontalScrollView.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(-dp(4), 0, -dp(20), 0);
        hsv.setLayoutParams(lp);
        return hsv;
    }

    private void buildFocusTab(LinearLayout page) {
        final boolean land = landscape();
        // Photo layout: centered mode pill at top (tap opens ALL modes).
        // Landscape: tree beside the clock, like the reference rotated.
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER);
        modePillText = label("", 16, Ui.TEXT, true);
        modePillText.setBackground(Ui.rounded(Ui.CARD_ALT, 26, this));
        modePillText.setPadding(dp(24), dp(land ? 8 : 13), dp(24), dp(land ? 8 : 13));
        modePillText.setClickable(true);
        pressEffect(modePillText);
        modePillText.setOnClickListener(v -> {
            if (state == RUNNING) { toast("Mode is locked during a session"); return; }
            showModeSheet();
        });
        head.addView(modePillText);
        page.addView(head);

        // Mode chips
        modeTitle = sectionTitle("Mode");
        modeTitle.setVisibility(View.GONE);
        page.addView(modeTitle);
        modeLayout = new LinearLayout(this);
        modeLayout.setOrientation(LinearLayout.VERTICAL);
        modeLayout.setVisibility(View.GONE);
        page.addView(modeLayout);
        modeDescText = leftLabel("", 13.5f, Ui.MUTED, false);
        modeDescText.setVisibility(View.GONE);
        page.addView(modeDescText);

        // Landscape hero row: tree card left, study/clock column right.
        LinearLayout heroRow = null;
        LinearLayout rightCol = null;
        if (land) {
            heroRow = new LinearLayout(this);
            heroRow.setOrientation(LinearLayout.HORIZONTAL);
            heroRow.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams heroLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            heroLp.setMargins(0, dp(6), 0, 0);
            page.addView(heroRow, heroLp);
            rightCol = new LinearLayout(this);
            rightCol.setOrientation(LinearLayout.VERTICAL);
            rightCol.setLayoutParams(new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1.55f));
        }
        final LinearLayout studyParent = land ? rightCol : page;

        // Studying + subject chips (horizontal, like the reference)
        studyingText = leftLabel("", 17, Ui.MUTED, false);
        studyingText.setPadding(dp(4), dp(land ? 0 : 18), 0, dp(2));
        studyParent.addView(studyingText);
        subjectTitle = sectionTitle("Subject");
        subjectTitle.setVisibility(View.GONE);
        page.addView(subjectTitle);
        subjectLayout = new LinearLayout(this);
        subjectScroll = chipScroll(subjectLayout);
        studyParent.addView(subjectScroll);

        // HERO: tree scene card on top
        FrameLayout treeCard = new FrameLayout(this);
        treeCard.setBackground(Ui.rounded(Ui.CARD, 28, this));
        treeCard.setElevation(dp(4));
        tree = new TreeView(this);
        treeCard.addView(tree, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, dp(248)));
        treeGloss = new GlossView(this, 28, Ui.dark);
        treeCard.addView(treeGloss, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, dp(248)));
        // Tap tree = start / pause; long-press = full screen.
        // No sticker/glyph overlay on the tree.
        Button expandBtn = button("Full");
        expandBtn.setOnTouchListener(null);
        expandBtn.setTextSize(13);
        expandBtn.setBackground(Ui.rounded(Ui.cardAlpha(0xCC), 20, this));
        expandBtn.setTextColor(Ui.PRIMARY_DARK);
        FrameLayout.LayoutParams expLp = new FrameLayout.LayoutParams(dp(58), dp(42));
        expLp.gravity = Gravity.TOP | Gravity.END;
        expLp.setMargins(0, dp(10), dp(10), 0);
        expandBtn.setLayoutParams(expLp);
        expandBtn.setOnClickListener(v -> openFullScreen());
        treeCard.addView(expandBtn);
        treeCard.setClickable(true);
        treeCard.setOnClickListener(v -> {
            haptic(treeCard);
            togglePlayPause();
        });
        treeCard.setOnLongClickListener(v -> { openFullScreen(); return true; });
        if (land) {
            LinearLayout.LayoutParams tcLp = new LinearLayout.LayoutParams(
                    0, dp(248), 1f);
            tcLp.setMargins(0, 0, dp(14), 0);
            heroRow.addView(treeCard, tcLp);
            heroRow.addView(rightCol);
        } else {
            LinearLayout.LayoutParams tcLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            tcLp.setMargins(0, 0, 0, dp(6));
            page.addView(treeCard, tcLp);
        }

        // TIMER below the tree (compact, like the recording)
        timerText = new FlipClockView(this);
        timerText.setText(fmt(planFocus * 60000L));
        FrameLayout timerWrap = new FrameLayout(this);
        int timerH = land ? 112 : 172;
        timerWrap.addView(timerText, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, dp(timerH)));
        timerGloss = new GlossView(this, 24, Ui.dark);
        timerWrap.addView(timerGloss, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, dp(timerH)));
        LinearLayout.LayoutParams timerLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(timerH));
        timerLp.setMargins(0, dp(land ? 4 : 10), 0, dp(2));
        studyParent.addView(timerWrap, timerLp);
        timerWrap.setClickable(true);
        timerWrap.setOnClickListener(v -> openFullScreen());
        LinearLayout phaseParent = page;
        if (land) {
            LinearLayout phaseRow = new LinearLayout(this);
            phaseRow.setOrientation(LinearLayout.HORIZONTAL);
            phaseRow.setGravity(Gravity.CENTER);
            rightCol.addView(phaseRow);
            phaseParent = phaseRow;
        }
        focusPhaseText = label("Focus", 16, Ui.PRIMARY, true);
        focusPhaseText.setPadding(0, dp(land ? 2 : 8), dp(land ? 10 : 0), 0);
        phaseParent.addView(focusPhaseText);
        focusDotsText = label("\u25CF  \u25CB", 13, Ui.PRIMARY, true);
        phaseParent.addView(focusDotsText);
        TextView fullLink = label("Full screen", 15, Ui.MUTED, false);
        fullLink.setPadding(dp(18), dp(land ? 4 : 10), dp(18), dp(land ? 2 : 6));
        fullLink.setClickable(true);
        pressEffect(fullLink);
        fullLink.setOnClickListener(v -> openFullScreen());
        phaseParent.addView(fullLink);

        durationText = label("", 15, Ui.PRIMARY, true);
        if (land) durationText.setVisibility(View.GONE);
        page.addView(durationText);
        LinearLayout actionRow = null;
        if (land) {
            actionRow = new LinearLayout(this);
            actionRow.setOrientation(LinearLayout.HORIZONTAL);
            actionRow.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams arLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            arLp.setMargins(0, dp(8), 0, 0);
            page.addView(actionRow, arLp);
        }
        final LinearLayout actionParent = land ? actionRow : page;
        statusText = label("Choose your focus time and plant a seed.", 15, Ui.MUTED, false);
        if (land) {
            statusText.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            statusText.setPadding(dp(4), dp(2), dp(12), dp(2));
            statusText.setLayoutParams(new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        } else {
            statusText.setPadding(dp(16), dp(5), dp(16), dp(12));
        }
        actionParent.addView(statusText);

        mainButton = button("Plant & Start Focus");
        mainButton.setTextSize(18);
        Ui.stylePrimary(mainButton, this);
        mainButton.setLayoutParams(land
                ? new LinearLayout.LayoutParams(dp(240), dp(50))
                : new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, dp(62)));
        mainButton.setOnClickListener(v -> {
            if (state != RUNNING) { maybeStartSession(); return; }
            if ("break".equals(phase)) skipBreak();
            else if ("longbreak".equals(phase)) finishLongBreak();
            else if ("Flow State".equals(currentMode) && !isSegmented()) finishFlow();
            else confirmGiveUp();
        });
        actionParent.addView(mainButton);

        mainButton.setOnTouchListener(null); // no start animation
        secondaryButton = button("Give Up");
        secondaryButton.setOnTouchListener(null);
        secondaryButton.setTextSize(16);
        Ui.styleDanger(secondaryButton, this);
        LinearLayout.LayoutParams secLp = land
                ? new LinearLayout.LayoutParams(dp(150), dp(50))
                : new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, dp(54));
        secLp.setMargins(land ? dp(8) : 0, land ? 0 : dp(8), 0, 0);
        secondaryButton.setLayoutParams(secLp);
        secondaryButton.setVisibility(View.GONE);
        secondaryButton.setOnClickListener(v -> {
            if ("break".equals(phase)) endPomodoroEarly();
            else confirmGiveUp();
        });
        actionParent.addView(secondaryButton);

        // Floating control bar
        LinearLayout floatBar = new LinearLayout(this);
        floatBar.setOrientation(LinearLayout.HORIZONTAL);
        floatBar.setGravity(Gravity.CENTER);
        floatBar.setBackground(Ui.rounded(Ui.CARD, 34, this));
        floatBar.setElevation(dp(7));
        floatBar.setPadding(dp(10), dp(land ? 6 : 9), dp(10), dp(land ? 6 : 9));
        LinearLayout.LayoutParams fbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        fbLp.setMargins(0, dp(land ? 8 : 14), 0, dp(4)); floatBar.setLayoutParams(fbLp);
        Button minus5 = button("-5"); Button resetBtn = button("Reset");
        playPauseButton = button("Start");
        Ui.stylePrimary(playPauseButton, this); playPauseButton.setTextSize(16);
        Button skipBtn = button("Skip"); Button plus5 = button("+5");
        // Plain controls: no press-scale animation on start/pause
        // or the floating control bar.
        for (Button b : new Button[]{minus5, resetBtn, playPauseButton, skipBtn, plus5})
            b.setOnTouchListener(null);
        minus5.setOnClickListener(v -> adjustRunning(-5));
        plus5.setOnClickListener(v -> adjustRunning(5));
        resetBtn.setOnClickListener(v -> resetSession());
        skipBtn.setOnClickListener(v -> skipPhase());
        playPauseButton.setOnClickListener(v -> togglePlayPause());
        for (Button b : new Button[]{minus5, resetBtn, skipBtn, plus5}) {
            b.setTextSize(13.5f);
            b.setPadding(dp(2), 0, dp(2), 0);
            b.setLayoutParams(new LinearLayout.LayoutParams(0, dp(land ? 46 : 54), 1f));
            floatBar.addView(b);
            if (b == resetBtn) {
                LinearLayout.LayoutParams ppLp = new LinearLayout.LayoutParams(
                        dp(land ? 130 : 84), dp(land ? 54 : 62));
                ppLp.setMargins(dp(6), 0, dp(6), 0);
                playPauseButton.setLayoutParams(ppLp);
                floatBar.addView(playPauseButton);
            }
        }
        if (land && actionRow != null)
            page.addView(floatBar, page.indexOfChild(actionRow));
        else page.addView(floatBar);

        // Session length, kept deliberately simple (v25): one card,
        // title + big minutes value, and a single control row
        // [-] 15 25 45 60 [+]. No rounds chips, no extra buttons:
        // minutes are the one thing this card changes, in every mode.
        LinearLayout lenCard = Ui.card(this);
        sessionLengthCard = lenCard;
        page.addView(lenCard);
        LinearLayout lenHead = new LinearLayout(this);
        lenHead.setOrientation(LinearLayout.HORIZONTAL);
        lenHead.setGravity(Gravity.CENTER_VERTICAL);
        TextView lenTitle = leftLabel("Session length", 16, Ui.TEXT, true);
        lenTitle.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        lenHead.addView(lenTitle);
        sessionLengthValue = label("25 min", 28, Ui.PRIMARY, true);
        lenHead.addView(sessionLengthValue);
        lenCard.addView(lenHead);
        // Segmented plans only: one quiet line so rounds/break are
        // visible without adding any controls for them here.
        sessionLengthCaption = leftLabel("", 13, Ui.MUTED, false);
        sessionLengthCaption.setPadding(0, dp(2), 0, 0);
        sessionLengthCaption.setVisibility(View.GONE);
        lenCard.addView(sessionLengthCaption);
        adjustRow = new LinearLayout(this);
        adjustRow.setOrientation(LinearLayout.HORIZONTAL);
        adjustRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        rowLp.setMargins(0, dp(12), 0, 0);
        adjustRow.setLayoutParams(rowLp);
        minusButton = button("\u2212");
        plusButton = button("+");
        minusButton.setTextSize(22);
        plusButton.setTextSize(22);
        minusButton.setContentDescription("5 minutes less");
        plusButton.setContentDescription("5 minutes more");
        LinearLayout.LayoutParams stepLp = new LinearLayout.LayoutParams(dp(44), dp(50));
        minusButton.setLayoutParams(stepLp);
        plusButton.setLayoutParams(new LinearLayout.LayoutParams(stepLp));
        minusButton.setOnClickListener(v -> adjustSelection(-1));
        plusButton.setOnClickListener(v -> adjustSelection(1));
        presetRow = new LinearLayout(this);
        presetRow.setOrientation(LinearLayout.HORIZONTAL);
        presetRow.setGravity(Gravity.CENTER);
        presetRow.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        adjustRow.addView(minusButton);
        adjustRow.addView(presetRow);
        adjustRow.addView(plusButton);
        lenCard.addView(adjustRow);


        // Ambient mix: 3-column tiles, layered (photo layout)
        LinearLayout ambHead = new LinearLayout(this);
        ambHead.setOrientation(LinearLayout.HORIZONTAL);
        ambHead.setGravity(Gravity.CENTER_VERTICAL);
        ambHead.setPadding(0, dp(16), 0, dp(2));
        TextView ambTitle = leftLabel("\u224B  Ambient mix", 19, Ui.TEXT, true);
        ambTitle.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        ambHead.addView(ambTitle);
        TextView stopAll = label("\u2299  Stop all", 15, Ui.PRIMARY, true);
        stopAll.setPadding(dp(12), dp(8), dp(4), dp(8));
        stopAll.setClickable(true);
        pressEffect(stopAll);
        stopAll.setOnClickListener(v -> { ambient.stop(); saveAmbientMask(); refreshAmbientButtons(); SessionService.sync(this); });
        ambHead.addView(stopAll);
        page.addView(ambHead);
        LinearLayout amb = Ui.card(this);
        page.addView(amb);
        String[] ambIcons = {"Rain", "Forest", "Cafe", "Waves", "Fireplace", "Brown Noise"};
        String[] ambGlyphs = {"\u2602", "\u2663", "\u2615", "\u2248", "\u2668", "\u25CF"};
        for (int r = 0; r < 2; r++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int c = 0; c < 3; c++) {
                final int idx = r * 3 + c;
                LinearLayout cell = new LinearLayout(this);
                cell.setOrientation(LinearLayout.VERTICAL);
                LinearLayout.LayoutParams cellLp = new LinearLayout.LayoutParams(0,
                        LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                cellLp.setMargins(dp(4), dp(8), dp(4), dp(2));
                cell.setLayoutParams(cellLp);
                Button b = button(ambGlyphs[idx] + "\n" + ambIcons[idx]);
                b.setTextSize(13);
                b.setPadding(dp(2), dp(6), dp(2), dp(6));
                b.setLayoutParams(new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, dp(84)));
                b.setOnClickListener(v -> {
                    if (Premium.isPremiumSound(idx) && !Premium.isUnlocked(prefs)
                            && !ambient.isOn(idx)) {
                        startActivity(new Intent(this, PremiumActivity.class));
                        return;
                    }
                    ambient.toggle(idx); saveAmbientMask(); refreshAmbientButtons();
                    if (ambient.anyOn()) maybeRequestNotifPermission();
                    SessionService.sync(this);
                });
                ambientButtons[idx] = b;
                cell.addView(b);
                row.addView(cell);
            }
            amb.addView(row);
        }
        // One master volume for the whole mix (no per-sound sliders).
        View volDiv = new View(this);
        volDiv.setBackgroundColor(Ui.BORDER);
        LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(1)));
        divLp.setMargins(dp(4), dp(14), dp(4), dp(4));
        volDiv.setLayoutParams(divLp);
        amb.addView(volDiv);
        LinearLayout volRow = new LinearLayout(this);
        volRow.setOrientation(LinearLayout.HORIZONTAL);
        volRow.setGravity(Gravity.CENTER_VERTICAL);
        volRow.setPadding(dp(4), dp(10), dp(4), dp(2));
        TextView volLabel = leftLabel("Volume", 14, Ui.TEXT, true);
        volRow.addView(volLabel);
        android.widget.SeekBar masterVol = new android.widget.SeekBar(this);
        masterVol.setMax(100);
        int savedVol = prefs.getInt("ambientVolume", 60);
        masterVol.setProgress(savedVol);
        ambient.setVolume(savedVol / 100f);
        LinearLayout.LayoutParams volLp = new LinearLayout.LayoutParams(0, dp(40), 1f);
        volLp.setMargins(dp(12), 0, 0, 0);
        masterVol.setLayoutParams(volLp);
        masterVol.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(android.widget.SeekBar sb, int pr, boolean u) {
                ambient.setVolume(pr / 100f);
                Object tag = sb.getTag();
                if (tag instanceof TextView) ((TextView) tag).setText(pr + "%");
                if (u) prefs.edit().putInt("ambientVolume", pr).apply();
            }
            public void onStartTrackingTouch(android.widget.SeekBar sb) { }
            public void onStopTrackingTouch(android.widget.SeekBar sb) {
                prefs.edit().putInt("ambientVolume", sb.getProgress()).commit();
            }
        });
        volRow.addView(masterVol);
        final TextView volPct = label(savedVol + "%", 14, Ui.MUTED, true);
        volPct.setPadding(dp(10), 0, dp(2), 0);
        volRow.addView(volPct);
        masterVol.setTag(volPct);
        amb.addView(volRow);
        // Restore the ambient mix exactly as left, even after the
        // process was killed: selection was saved on every toggle.
        // (On rotate/theme recreate the player is already playing,
        // so this is a no-op then.)
        if (!ambient.anyOn()) {
            int mask = prefs.getInt("ambientMask", 0);
            if (!Premium.isUnlocked(prefs)) mask &= Premium.freeSoundMask();
            if (mask != 0) ambient.restore(mask);
        }
        refreshAmbientButtons();

        // Today stats: three mini cards
        page.addView(sectionTitle("Today"));
        LinearLayout todayRow = new LinearLayout(this);
        todayRow.setOrientation(LinearLayout.HORIZONTAL);
        String[] statLabels = {"\uD83D\uDD25", "\u23F1", "\u2713"};
        TextView[] statValues = new TextView[3];
        for (int i = 0; i < 3; i++) {
            LinearLayout cell = Ui.card(this);
            cell.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams cellLp = new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            cellLp.setMargins(i == 0 ? 0 : dp(5), dp(4), i == 2 ? 0 : dp(5), dp(4));
            cell.setLayoutParams(cellLp);
            cell.setPadding(dp(8), dp(16), dp(8), dp(16));
            statValues[i] = label("0", 19, Ui.TEXT, true);
            cell.addView(label(statLabels[i], 18, Ui.PRIMARY, true));
            cell.addView(statValues[i]);
            todayRow.addView(cell);
        }
        todayStreakText = statValues[0];
        todayMinText = statValues[1];
        todaySessText = statValues[2];
        page.addView(todayRow);
        refreshTodayRow();
    }

    private void stopPremiumSounds() {
        boolean changed = false;
        for (int i = 0; i < 6; i++)
            if (Premium.isPremiumSound(i) && ambient.isOn(i)) {
                ambient.toggle(i);
                changed = true;
            }
        if (changed) {
            saveAmbientMask();
            SessionService.sync(this);
        }
    }

    private void openFullScreen() {
        startActivity(new Intent(this, FullScreenTimerActivity.class));
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
    }


        private void refreshAmbientButtons() {
        String[] base = {"\u2602\nRain", "\u2663\nForest",
                "\u2615\nCafe", "\u2248\nWaves",
                "\u2668\nFireplace", "\u25CF\nBrown Noise"};
        for (int i = 0; i < 6; i++) {
            if (ambientButtons[i] == null) continue;
            boolean on = ambient.isOn(i);
            Ui.styleChip(ambientButtons[i], this, on);
            boolean locked = Premium.isPremiumSound(i)
                    && !Premium.isUnlocked(prefs);
            ambientButtons[i].setText(base[i]
                    + (on ? "\n\u25CF On" : locked ? "\nPremium" : ""));
        }
    }

    // ---- YOU ----
    // ---- GOALS (My Goals & Thoughts, inline tab; same prefs data as before) ----
    private void buildGoalsTab(LinearLayout page) {
        page.addView(leftLabel("Goals", 30, Ui.TEXT, true));
        TextView sub = leftLabel("My Goals & Thoughts \u00B7 saved only on your phone.",
                14, Ui.MUTED, false);
        sub.setPadding(0, dp(2), 0, dp(8));
        page.addView(sub);

        LinearLayout goalsCard = Ui.card(this);
        page.addView(goalsCard);
        goalsCard.addView(leftLabel("My Goals", 18, Ui.TEXT, true));
        LinearLayout goalRow = new LinearLayout(this);
        goalRow.setOrientation(LinearLayout.HORIZONTAL);
        goalRow.setGravity(Gravity.CENTER_VERTICAL);
        goalRow.setPadding(0, dp(10), 0, 0);
        goalInput = new EditText(this);
        goalInput.setHint("Write a goal, e.g. Finish Physics chapter 3");
        goalInput.setSingleLine(true);
        goalInput.setTextColor(Ui.TEXT);
        goalInput.setHintTextColor(Ui.MUTED);
        goalInput.setBackground(Ui.rounded(Ui.BG, 14, this));
        goalInput.setPadding(dp(14), dp(8), dp(14), dp(8));
        goalInput.setLayoutParams(new LinearLayout.LayoutParams(0, dp(54), 1f));
        Button addGoal = button("Add");
        Ui.stylePrimary(addGoal, this);
        LinearLayout.LayoutParams addLp = new LinearLayout.LayoutParams(dp(84), dp(54));
        addLp.setMargins(dp(8), 0, 0, 0);
        addGoal.setLayoutParams(addLp);
        addGoal.setOnClickListener(v -> {
            String text = cleanLine(goalInput.getText().toString());
            if (text.isEmpty()) return;
            List<String> goals = loadGoalLines("goals");
            goals.add("0\t" + text);
            saveGoalLines("goals", goals);
            goalInput.setText("");
            refreshGoalsTab();
        });
        goalRow.addView(goalInput);
        goalRow.addView(addGoal);
        goalsCard.addView(goalRow);
        goalsListLayout = new LinearLayout(this);
        goalsListLayout.setOrientation(LinearLayout.VERTICAL);
        goalsCard.addView(goalsListLayout);

        LinearLayout thoughtsCard = Ui.card(this);
        page.addView(thoughtsCard);
        thoughtsCard.addView(leftLabel("My Thoughts", 18, Ui.TEXT, true));
        thoughtInput = new EditText(this);
        thoughtInput.setHint("Write your thought here\u2026");
        thoughtInput.setMinLines(2);
        thoughtInput.setGravity(Gravity.TOP);
        thoughtInput.setTextColor(Ui.TEXT);
        thoughtInput.setHintTextColor(Ui.MUTED);
        thoughtInput.setBackground(Ui.rounded(Ui.BG, 14, this));
        thoughtInput.setPadding(dp(14), dp(10), dp(14), dp(10));
        LinearLayout.LayoutParams tiLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(84));
        tiLp.setMargins(0, dp(10), 0, 0);
        thoughtInput.setLayoutParams(tiLp);
        thoughtsCard.addView(thoughtInput);
        Button addThought = button("Add Thought");
        Ui.stylePrimary(addThought, this);
        LinearLayout.LayoutParams atLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(54));
        atLp.setMargins(0, dp(8), 0, 0);
        addThought.setLayoutParams(atLp);
        addThought.setOnClickListener(v -> {
            String text = cleanLine(thoughtInput.getText().toString());
            if (text.isEmpty()) return;
            List<String> thoughts = loadGoalLines("thoughts");
            thoughts.add(0, System.currentTimeMillis() + "\t" + text);
            saveGoalLines("thoughts", thoughts);
            thoughtInput.setText("");
            refreshGoalsTab();
        });
        thoughtsCard.addView(addThought);
        thoughtsListLayout = new LinearLayout(this);
        thoughtsListLayout.setOrientation(LinearLayout.VERTICAL);
        thoughtsCard.addView(thoughtsListLayout);

        refreshGoalsTab();
    }

    private String cleanLine(String s) {
        return s.trim().replace("\n", " ").replace("\t", " ");
    }

    private List<String> loadGoalLines(String key) {
        List<String> list = new ArrayList<String>();
        String raw = prefs.getString(key, "");
        if (!raw.isEmpty()) {
            for (String l : raw.split("\n")) if (!l.trim().isEmpty()) list.add(l);
        }
        return list;
    }

    private void saveGoalLines(String key, List<String> lines) {
        StringBuilder sb = new StringBuilder();
        for (String l : lines) {
            if (sb.length() > 0) sb.append("\n");
            sb.append(l);
        }
        prefs.edit().putString(key, sb.toString()).apply();
    }

    private void refreshGoalsTab() {
        if (goalsListLayout == null) return;
        goalsListLayout.removeAllViews();
        final List<String> goals = loadGoalLines("goals");
        if (goals.isEmpty()) {
            TextView empty = leftLabel("No goals yet. Add your first goal above.",
                    15, Ui.MUTED, false);
            empty.setPadding(0, dp(10), 0, dp(6));
            goalsListLayout.addView(empty);
        } else {
            int done = 0;
            for (String g : goals) if (g.startsWith("1\t")) done++;
            TextView summary = leftLabel(done + " of " + goals.size() + " goals done",
                    14, Ui.MUTED, true);
            summary.setPadding(0, dp(10), 0, dp(4));
            goalsListLayout.addView(summary);
            // Progress bar
            LinearLayout barBg = new LinearLayout(this);
            barBg.setBackground(Ui.rounded(Ui.BG, 8, this));
            barBg.setLayoutParams(new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(10)));
            LinearLayout barFill = new LinearLayout(this);
            barFill.setBackground(Ui.rounded(Ui.PRIMARY, 8, this));
            final float goalFrac = goals.isEmpty() ? 0f : (float) done / goals.size();
            barFill.setLayoutParams(new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.MATCH_PARENT, 0.001f));
            ValueAnimator goalAnim = ValueAnimator.ofFloat(0.001f, Math.max(0.001f, goalFrac));
            goalAnim.setDuration(700);
            goalAnim.setInterpolator(EASE_OUT);
            goalAnim.addUpdateListener(a -> {
                float f = (Float) a.getAnimatedValue();
                barFill.setLayoutParams(new LinearLayout.LayoutParams(0,
                        LinearLayout.LayoutParams.MATCH_PARENT, f));
            });
            goalAnim.start();
            LinearLayout barRest = new LinearLayout(this);
            barRest.setLayoutParams(new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    goals.isEmpty() ? 1f : 1f - (float) done / goals.size()));
            barBg.setOrientation(LinearLayout.HORIZONTAL);
            barBg.addView(barFill);
            barBg.addView(barRest);
            goalsListLayout.addView(barBg);

            for (int i = 0; i < goals.size(); i++) {
                final int index = i;
                String entry = goals.get(i);
                boolean isDone = entry.startsWith("1\t");
                String text = entry.length() > 2 ? entry.substring(2) : entry;
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(0, dp(4), 0, dp(4));
                CheckBox check = new CheckBox(this);
                check.setChecked(isDone);
                check.setOnCheckedChangeListener((buttonView, isChecked) -> {
                    pop(buttonView);
                    List<String> current = loadGoalLines("goals");
                    if (index < current.size()) {
                        String e = current.get(index);
                        String t = e.length() > 2 ? e.substring(2) : e;
                        current.set(index, (isChecked ? "1\t" : "0\t") + t);
                        saveGoalLines("goals", current);
                    }
                    handler.postDelayed(this::refreshGoalsTab, 300);
                });
                row.addView(check);
                TextView tv = leftLabel(text, 16, isDone ? Ui.MUTED : Ui.TEXT, false);
                if (isDone) tv.setPaintFlags(tv.getPaintFlags()
                        | android.graphics.Paint.STRIKE_THRU_TEXT_FLAG);
                tv.setLayoutParams(new LinearLayout.LayoutParams(0,
                        LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                row.addView(tv);
                Button del = button("Delete");
                del.setTextSize(13);
                del.setLayoutParams(new LinearLayout.LayoutParams(dp(84), dp(46)));
                del.setOnClickListener(v -> {
                    List<String> current = loadGoalLines("goals");
                    if (index < current.size()) current.remove(index);
                    saveGoalLines("goals", current);
                    refreshGoalsTab();
                });
                row.addView(del);
                goalsListLayout.addView(row);
            }
        }

        thoughtsListLayout.removeAllViews();
        List<String> thoughts = loadGoalLines("thoughts");
        if (thoughts.isEmpty()) {
            TextView empty = leftLabel("No thoughts yet. Write your first one above.",
                    15, Ui.MUTED, false);
            empty.setPadding(0, dp(10), 0, dp(6));
            thoughtsListLayout.addView(empty);
            return;
        }
        SimpleDateFormat fmt = new SimpleDateFormat("EEE, dd MMM yyyy, hh:mm a", Locale.US);
        for (int i = 0; i < thoughts.size(); i++) {
            final int index = i;
            String entry = thoughts.get(i);
            int tab = entry.indexOf('\t');
            String dateText = "";
            String text = entry;
            if (tab > 0) {
                try {
                    dateText = fmt.format(new Date(Long.parseLong(entry.substring(0, tab))));
                } catch (NumberFormatException ignored) {
                    dateText = "";
                }
                text = entry.substring(tab + 1);
            }
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackground(Ui.rounded(Ui.BG, 18, this));
            card.setPadding(dp(14), dp(10), dp(14), dp(10));
            LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            cardLp.setMargins(0, dp(6), 0, dp(6));
            card.setLayoutParams(cardLp);
            if (!dateText.isEmpty()) card.addView(leftLabel(dateText, 12, Ui.MUTED, true));
            TextView body = leftLabel(text, 16, Ui.TEXT, false);
            body.setPadding(0, dp(4), 0, dp(6));
            card.addView(body);
            Button del = button("Delete");
            del.setTextSize(13);
            LinearLayout.LayoutParams delLp = new LinearLayout.LayoutParams(dp(84), dp(44));
            delLp.gravity = Gravity.END;
            del.setLayoutParams(delLp);
            del.setOnClickListener(v -> {
                List<String> current = loadGoalLines("thoughts");
                if (index < current.size()) current.remove(index);
                saveGoalLines("thoughts", current);
                refreshGoalsTab();
            });
            card.addView(del);
            thoughtsListLayout.addView(card);
        }
    }

    private void buildYouTab(LinearLayout page) {
        LinearLayout profile = Ui.card(this);
        page.addView(profile);
        profile.addView(eyebrow("YOUR SPACE"));
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        avatarText = label("", 24, Ui.PRIMARY_DARK, true);
        avatarText.setBackground(Ui.rounded(Ui.CHIP_SEL, 40, this));
        avatarText.setLayoutParams(new LinearLayout.LayoutParams(dp(76), dp(76)));
        head.addView(avatarText);
        LinearLayout nameCol = new LinearLayout(this);
        nameCol.setOrientation(LinearLayout.VERTICAL);
        nameCol.setPadding(dp(14), 0, dp(8), 0);
        nameCol.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        profileNameText = leftLabel("", 26, Ui.TEXT, true);
        nameCol.addView(profileNameText);
        profileLevelText = leftLabel("", 15, Ui.PRIMARY, true);
        nameCol.addView(profileLevelText);
        accountEmailText = leftLabel("", 13.5f, Ui.MUTED, false);
        accountEmailText.setSingleLine(true);
        accountEmailText.setEllipsize(android.text.TextUtils.TruncateAt.END);
        nameCol.addView(accountEmailText);
        premiumBadgeText = leftLabel("\u2605 PREMIUM", 12.5f, Ui.ON_PRIMARY, true);
        premiumBadgeText.setGravity(Gravity.CENTER);
        premiumBadgeText.setBackground(Ui.gradient(Ui.PRIMARY, Ui.PRIMARY_DARK, 12, this));
        premiumBadgeText.setPadding(dp(10), dp(3), dp(10), dp(3));
        LinearLayout.LayoutParams badgeLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        badgeLp.setMargins(0, dp(6), 0, 0);
        premiumBadgeText.setLayoutParams(badgeLp);
        premiumBadgeText.setVisibility(Premium.isUnlocked(prefs) ? View.VISIBLE : View.GONE);
        nameCol.addView(premiumBadgeText);
        LinearLayout xpTrack = new LinearLayout(this);
        xpTrack.setOrientation(LinearLayout.HORIZONTAL);
        xpTrack.setBackground(Ui.rounded(Ui.BORDER, 8, this));
        xpBarFill = new LinearLayout(this);
        xpBarFill.setBackground(Ui.rounded(Ui.PRIMARY, 8, this));
        xpTrack.addView(xpBarFill, new LinearLayout.LayoutParams(0, dp(10), 0.01f));
        View xpRest = new View(this);
        xpTrack.addView(xpRest, new LinearLayout.LayoutParams(0, dp(10), 0.99f));
        xpTrack.setTag(xpRest);
        LinearLayout.LayoutParams xpLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(10));
        xpLp.setMargins(0, dp(6), 0, 0);
        xpTrack.setLayoutParams(xpLp);
        nameCol.addView(xpTrack);
        head.addView(nameCol);
        Button editName = button("Edit");
        editName.setTextSize(14);
        editName.setLayoutParams(new LinearLayout.LayoutParams(dp(64), dp(52)));
        editName.setOnClickListener(v -> showEditProfileSheet());
        head.addView(editName);
        profile.addView(head);
        accountButton = button("Create account");
        accountButton.setTextSize(15);
        LinearLayout.LayoutParams accLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(54));
        accLp.setMargins(0, dp(14), 0, 0);
        accountButton.setLayoutParams(accLp);
        accountButton.setOnClickListener(v -> {
            if (Cloud.signedIn(prefs)) showCloudSheet();
            else showAccountSheet();
        });
        profile.addView(accountButton);
        accountStatusText = leftLabel("", 12.5f, Ui.MUTED, false);
        profile.addView(accountStatusText);

        LinearLayout appearance = Ui.card(this);
        page.addView(appearance);
        appearance.addView(leftLabel("Appearance", 18, Ui.TEXT, true));
        LinearLayout themeRow = new LinearLayout(this);
        themeRow.setOrientation(LinearLayout.HORIZONTAL);
        Button dayBtn = button("Day");
        Button darkBtn = button("Dark");
        for (Button b : new Button[]{dayBtn, darkBtn}) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(64), 1f);
            lp.setMargins(dp(4), dp(8), dp(4), dp(4));
            b.setLayoutParams(lp);
            themeRow.addView(b);
        }
        Ui.styleChip(dayBtn, this, !Ui.dark);
        Ui.styleChip(darkBtn, this, Ui.dark);
        dayBtn.setOnClickListener(v -> {
            prefs.edit().putBoolean("darkTheme", false).commit(); recreateKeepingTab();
        });
        darkBtn.setOnClickListener(v -> {
            prefs.edit().putBoolean("darkTheme", true).commit(); recreateKeepingTab();
        });
        appearance.addView(themeRow);
        appearance.addView(leftLabel("Theme", 16, Ui.TEXT, true));
        appearance.addView(leftLabel(
                "8 royal themes \u00B7 3 free, rest Premium.",
                13, Ui.MUTED, false));
        int currentAccent = prefs.getInt("accentIndex", 0);
        LinearLayout accentRow = null;
        for (int i = 0; i < Ui.ACCENT_NAMES.length; i++) {
            if (i % 3 == 0) {
                accentRow = new LinearLayout(this);
                accentRow.setOrientation(LinearLayout.HORIZONTAL);
                appearance.addView(accentRow);
            }
            final int idx = i;
            boolean premiumTheme = Premium.isPremiumAccent(i);
            boolean locked = premiumTheme && !Premium.isUnlocked(prefs);
            Button b = button((i == currentAccent ? "\u2713\n" : "\n")
                    + Ui.ACCENT_NAMES[i]
                    + (premiumTheme ? "\nPremium" : "\nFree"));
            b.setTextSize(13f);
            b.setTextColor(Color.WHITE);
            b.setBackground(Ui.buttonBg(this, Ui.ACCENTS[i], Ui.darken(Ui.ACCENTS[i], 0.8f),
                    Ui.darken(Ui.ACCENTS[i], 0.65f)));
            if (locked) b.setAlpha(0.72f);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(76), 1f);
            lp.setMargins(dp(4), dp(8), dp(4), dp(4));
            b.setLayoutParams(lp);
            b.setOnClickListener(v -> {
                if (Premium.isPremiumAccent(idx) && !Premium.isUnlocked(prefs)) {
                    startActivity(new Intent(this, PremiumActivity.class));
                    return;
                }
                prefs.edit().putInt("accentIndex", idx).commit(); recreateKeepingTab();
            });
            accentRow.addView(b);
        }
        appearance.addView(prefRow("Tree type",
                Premium.normalizeTree(prefs.getString("treeStyle", "Oak")),
                () -> startActivity(new Intent(this, PremiumActivity.class))));
        appearance.addView(prefRow("Clock face", prefs.getString("clockFace", "Flip"),
                () -> startActivity(new Intent(this, ClockFacesActivity.class))));

        LinearLayout prefsCard = Ui.card(this);
        page.addView(prefsCard);
        prefsCard.addView(leftLabel("Performance", 18, Ui.TEXT, true));
        prefsCard.addView(prefRow("Premium",
                Premium.isUnlocked(prefs) ? "On" : Premium.PRICE,
                () -> startActivity(new Intent(this, PremiumActivity.class))));
        prefsCard.addView(prefRow("Your Progress", "View",
                () -> startActivity(new Intent(this, ProgressActivity.class))));
        prefsCard.addView(prefRow("Recent Sessions", "View",
                () -> startActivity(new Intent(this, RecentSessionsActivity.class))));
        String premVal = Premium.isUnlocked(prefs) ? "Premium" : "Premium \u00B7 locked";
        prefsCard.addView(prefRow("Insights", premVal,
                () -> startActivity(new Intent(this, InsightsActivity.class))));
        prefsCard.addView(prefRow("My Garden", premVal,
                () -> startActivity(new Intent(this, GardenActivity.class))));
        prefsCard.addView(prefRow("Saved ambient mixes", premVal,
                () -> startActivity(new Intent(this, AmbientMixesActivity.class))));
        prefsCard.addView(prefRow("Backup & export", premVal,
                () -> startActivity(new Intent(this, BackupActivity.class))));
        prefsCard.addView(prefRow("Exam Mode & schedules",
                Premium.isUnlocked(prefs) ? "Premium" : "1 schedule free",
                () -> startActivity(new Intent(this, ExamModeActivity.class))));
        prefsCard.addView(prefRow("Strict Mode",
                BlockStore.strictActive(this) ? "On" : "Off",
                () -> startActivity(new Intent(this, StrictActivity.class))));
        prefsCard.addView(prefRow("Notifications", "Reminders",
                () -> startActivity(new Intent(this, NotificationsActivity.class))));
        prefsCard.addView(prefRow("App access", "Manage",
                () -> startActivity(new Intent(this, AppAccessActivity.class))));
        prefsCard.addView(prefRow("Achievements", badgesEarned() + " / 18",
                () -> startActivity(new Intent(this, AchievementsActivity.class))));
        prefsCard.addView(prefRow("Forest calendar", "Automatic",
                () -> showTab(2)));

        LinearLayout goals = Ui.card(this);
        page.addView(goals);
        goals.addView(leftLabel("My Goals & Thoughts", 18, Ui.TEXT, true));
        goals.addView(leftLabel("Write your goals and thoughts. Saved only on your phone.",
                14, Ui.MUTED, false));
        Button goalsBtn = button("Open My Goals & Thoughts");
        Ui.stylePrimary(goalsBtn, this);
        LinearLayout.LayoutParams goalsLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(56));
        goalsLp.setMargins(0, dp(10), 0, 0);
        goalsBtn.setLayoutParams(goalsLp);
        goalsBtn.setOnClickListener(v -> showTab(3));
        goals.addView(goalsBtn);

        LinearLayout about = Ui.card(this);
        page.addView(about);
        about.addView(leftLabel("About Focus Grove", 18, Ui.TEXT, true));
        about.addView(leftLabel(
                "v46.0 \u00B7 Focus data stays on this phone, and syncs to your " 
                + "cloud account only if you sign in. "
                + "Free version shows Google ads; Premium has no ads.", 14, Ui.MUTED, false));
    }

    private LinearLayout prefRow(String title, String value, Runnable action) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(2), dp(13), dp(2), dp(13));
        TextView dot = label("\u25CF", 11, Ui.PRIMARY, true);
        dot.setBackground(Ui.rounded(Ui.CHIP_SEL, 20, this));
        dot.setLayoutParams(new LinearLayout.LayoutParams(dp(40), dp(40)));
        row.addView(dot);
        TextView t = leftLabel(title, 16, Ui.TEXT, false);
        t.setPadding(dp(14), 0, 0, 0);
        t.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(t);
        row.addView(label(value + "   \u203A", 15, Ui.MUTED, false));
        row.setClickable(true);
        pressEffect(row);
        row.setOnClickListener(v -> action.run());
        return row;
    }

    private void toast(String msg) {
        android.widget.Toast.makeText(this, msg, android.widget.Toast.LENGTH_SHORT).show();
    }


    // ---- Cloud account (v44, Firebase REST in Cloud.java) ----
    // Email + password is the real cloud account with sync.
    // "Continue with Google" still uses Android's account chooser
    // to fill the email from a Google account on the phone; it is
    // not OAuth by itself. Mobile is a profile field (phone OTP
    // needs SMS quota/billing, see Cloud.java).
    private boolean hasAccount() {
        String email = prefs.getString("accountEmail", "");
        String mobile = prefs.getString("accountMobile", "");
        return (email != null && !email.isEmpty())
                || (mobile != null && !mobile.isEmpty());
    }

    private void refreshAccountUi() {
        if (accountEmailText != null) {
            String email = prefs.getString("accountEmail", "");
            String mobile = prefs.getString("accountMobile", "");
            String line = email != null && !email.isEmpty() ? email
                    : mobile != null && !mobile.isEmpty() ? mobile : "";
            if (email != null && !email.isEmpty()
                    && mobile != null && !mobile.isEmpty())
                line = email + "  \u00B7  " + mobile;
            accountEmailText.setText(line);
            accountEmailText.setVisibility(line.isEmpty() ? View.GONE : View.VISIBLE);
        }
        if (accountButton != null)
            accountButton.setText(Cloud.signedIn(prefs)
                    ? "Cloud account \u00B7 synced" : "Create account");
        if (accountStatusText != null) {
            if (Cloud.signedIn(prefs)) {
                long last = prefs.getLong(Cloud.K_LASTSYNC, 0);
                accountStatusText.setText("Cloud account \u00B7 "
                        + Cloud.email(prefs)
                        + (last > 0 ? " \u00B7 last sync "
                            + new java.text.SimpleDateFormat("dd MMM, hh:mm a",
                                Locale.US).format(new java.util.Date(last))
                            : " \u00B7 not synced yet"));
            } else {
                accountStatusText.setText(
                        "Create a cloud account so your trees, sessions "
                        + "and settings are saved if you change phones.");
            }
        }
    }

    private void maybePromptAccount() {
        if (isFinishing() || hasAccount()) return;
        if (prefs.getBoolean("accountPromptDone", false)) return;
        showAccountSheet();
    }

    private EditText accountInput(String hint, int inputType) {
        EditText input = new EditText(this);
        input.setHint(hint);
        input.setSingleLine(true);
        input.setInputType(inputType);
        input.setTextColor(Ui.TEXT);
        input.setHintTextColor(Ui.MUTED);
        input.setBackground(Ui.rounded(Ui.CHIP_BG, 16, this));
        input.setPadding(dp(16), dp(14), dp(16), dp(14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(58));
        lp.setMargins(0, dp(8), 0, 0);
        input.setLayoutParams(lp);
        return input;
    }

    private void showAccountSheet() {
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.addView(leftLabel(
                "Create a cloud account with your email and a password. "
                + "Your sessions, trees, subjects and settings back up "
                + "to your account, so a new phone can restore them. "
                + "Premium stays on this phone.",
                14.5f, Ui.MUTED, false));

        Button google = button("Continue with Google");
        Ui.stylePrimary(google, this);
        LinearLayout.LayoutParams gLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(58));
        gLp.setMargins(0, dp(16), 0, 0);
        google.setLayoutParams(gLp);
        google.setOnClickListener(v -> chooseGoogleAccount());
        content.addView(google);

        content.addView(leftLabel("Or create it yourself", 15, Ui.TEXT, true));
        final EditText nameInput = accountInput("Your name",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        String existingName = prefs.getString("userName", "Your name");
        if (!"Your name".equals(existingName)) nameInput.setText(existingName);
        content.addView(nameInput);
        final EditText emailInput = accountInput("Google email (example@gmail.com)",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        emailInput.setText(prefs.getString("accountEmail", ""));
        content.addView(emailInput);
        final EditText mobileInput = accountInput("Mobile number",
                InputType.TYPE_CLASS_PHONE);
        mobileInput.setText(prefs.getString("accountMobile", ""));
        content.addView(mobileInput);
        final EditText passwordInput = accountInput("Password (6+ characters)",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        content.addView(passwordInput);
        content.addView(leftLabel(
                "Mobile is saved in your profile. Phone OTP needs SMS "
                + "billing/quota on the cloud project, so it is not on yet.",
                12.5f, Ui.MUTED, false));

        Button create = button("Create cloud account");
        Ui.stylePrimary(create, this);
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(58));
        cLp.setMargins(0, dp(16), 0, 0);
        create.setLayoutParams(cLp);
        create.setOnClickListener(v -> {
            String name = nameInput.getText().toString().trim();
            String email = emailInput.getText().toString().trim();
            String mobile = mobileInput.getText().toString().trim();
            if (!email.isEmpty() && !Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                toast("Enter a valid email"); return;
            }
            String digits = mobile.replaceAll("[^0-9]", "");
            if (!mobile.isEmpty() && (digits.length() < 7 || digits.length() > 15)) {
                toast("Enter a valid mobile number"); return;
            }
            if (email.isEmpty()) {
                toast("Add your email for the cloud account"); return;
            }
            String password = passwordInput.getText().toString();
            if (password.length() < 6) {
                toast("Password must be at least 6 characters"); return;
            }
            create.setEnabled(false);
            create.setText("Creating account...");
            Cloud.signUp(this, email, password, (ok, msg) -> {
                create.setEnabled(true);
                create.setText("Create cloud account");
                if (!ok) { toast(msg); return; }
                saveAccount(name, email, mobile, "cloud");
                afterCloudSignIn();
            });
        });
        content.addView(create);

        Button signInBtn = button("I already have an account \u00B7 Sign in");
        LinearLayout.LayoutParams siLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(54));
        siLp.setMargins(0, dp(10), 0, 0);
        signInBtn.setLayoutParams(siLp);
        signInBtn.setOnClickListener(v -> {
            String email = emailInput.getText().toString().trim();
            String password = passwordInput.getText().toString();
            if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                toast("Enter a valid email"); return;
            }
            if (password.isEmpty()) { toast("Enter your password"); return; }
            signInBtn.setEnabled(false);
            signInBtn.setText("Signing in...");
            Cloud.signIn(this, email, password, (ok, msg) -> {
                signInBtn.setEnabled(true);
                signInBtn.setText("I already have an account \u00B7 Sign in");
                if (!ok) { toast(msg); return; }
                saveAccount(nameInput.getText().toString().trim(), email,
                        mobileInput.getText().toString().trim(), "cloud");
                afterCloudSignIn();
            });
        });
        content.addView(signInBtn);

        Button resetBtn = button("Forgot password \u00B7 email me a reset link");
        LinearLayout.LayoutParams rsLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(54));
        rsLp.setMargins(0, dp(10), 0, 0);
        resetBtn.setLayoutParams(rsLp);
        resetBtn.setOnClickListener(v -> {
            String email = emailInput.getText().toString().trim();
            if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                toast("Enter your email first"); return;
            }
            Cloud.sendPasswordReset(email, (ok, msg) -> toast(msg));
        });
        content.addView(resetBtn);

        accountSheet = bottomSheet("Cloud account", content);
        // No "Skip for now" button (v45). Back / outside tap still
        // closes the sheet so the user is never trapped, and the
        // one-time prompt is not shown again after closing.
        accountSheet.setOnDismissListener(d ->
                prefs.edit().putBoolean("accountPromptDone", true).commit());
    }

    private void chooseGoogleAccount() {
        try {
            Intent intent = AccountManager.newChooseAccountIntent(
                    null, null, new String[]{"com.google"}, null, null, null, null);
            startActivityForResult(intent, REQ_CHOOSE_GOOGLE);
        } catch (Exception e) {
            toast("No Google account picker on this phone. Type your email below.");
        }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_CHOOSE_GOOGLE) return;
        if (resultCode != RESULT_OK || data == null) return; // user cancelled
        String email = data.getStringExtra(AccountManager.KEY_ACCOUNT_NAME);
        if (email == null || !Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()) {
            toast("Could not read that Google account");
            return;
        }
        String name = prefs.getString("userName", "Your name");
        saveAccount("Your name".equals(name) ? "" : name,
                email.trim(), prefs.getString("accountMobile", ""), "google");
    }

    private void saveAccount(String name, String email, String mobile, String source) {
        SharedPreferences.Editor e = prefs.edit()
                .putString("accountEmail", email == null ? "" : email)
                .putString("accountMobile", mobile == null ? "" : mobile)
                .putString("accountSource", source)
                .putBoolean("accountPromptDone", true);
        String finalName = name == null ? "" : name.trim();
        if (finalName.isEmpty() && email != null && email.contains("@")) {
            String prefix = email.substring(0, email.indexOf('@'))
                    .replaceAll("[._-]+", " ").trim();
            if (!prefix.isEmpty())
                finalName = Character.toUpperCase(prefix.charAt(0))
                        + (prefix.length() > 1 ? prefix.substring(1) : "");
        }
        if (!finalName.isEmpty()) {
            if (finalName.length() > 24) finalName = finalName.substring(0, 24).trim();
            e.putString("userName", finalName);
        }
        e.commit();
        if (accountSheet != null) { accountSheet.dismiss(); accountSheet = null; }
        refreshGreeting();
        refreshYou();
        toast(Cloud.signedIn(prefs) ? "Cloud account ready"
                : "Profile saved on this phone");
        Cloud.queueBackup(this);
    }

    /** After cloud sign-up/sign-in: restore on a fresh phone,
     *  ask before overwriting existing local data, else back up. */
    private void afterCloudSignIn() {
        Cloud.checkAndRestore(this, (ok, msg) -> {
            if (!ok) { toast(msg); refreshYou(); return; }
            if ("restored".equals(msg)) {
                toast("Cloud data restored");
                recreateKeepingTab();
            } else if (msg != null && msg.startsWith("exists:")) {
                new AlertDialog.Builder(this)
                        .setTitle("Cloud backup found")
                        .setMessage("Restore your cloud data onto this phone, "
                                + "or keep this phone's data and back it up?")
                        .setNegativeButton("Keep this phone", (d, w) ->
                                Cloud.backup(this, (ok2, m2) -> {
                                    toast(m2); refreshYou();
                                }))
                        .setPositiveButton("Restore cloud", (d, w) ->
                                Cloud.restoreForce(this, (ok2, m2) -> {
                                    toast(m2);
                                    if (ok2) recreateKeepingTab();
                                    else refreshYou();
                                }))
                        .show();
            } else {
                Cloud.backup(this, (ok2, m2) -> { toast(m2); refreshYou(); });
            }
            refreshYou();
        });
    }

    private void showCloudSheet() {
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        long last = prefs.getLong(Cloud.K_LASTSYNC, 0);
        content.addView(leftLabel(
                "Signed in as " + Cloud.email(prefs)
                + (last > 0 ? "\nLast sync: "
                    + new java.text.SimpleDateFormat("dd MMM yyyy, hh:mm a",
                        Locale.US).format(new java.util.Date(last))
                    : "\nNot synced yet")
                + "\nSessions, trees, subjects, garden and settings sync. "
                + "Premium stays on this phone.",
                14.5f, Ui.MUTED, false));
        Button backupBtn = button("Back up now");
        Ui.stylePrimary(backupBtn, this);
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(56));
        bLp.setMargins(0, dp(16), 0, 0);
        backupBtn.setLayoutParams(bLp);
        backupBtn.setOnClickListener(v -> {
            backupBtn.setEnabled(false);
            Cloud.backup(this, (ok, msg) -> {
                backupBtn.setEnabled(true); toast(msg); refreshYou();
            });
        });
        content.addView(backupBtn);
        Button restoreBtn = button("Restore from cloud");
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(54));
        rLp.setMargins(0, dp(10), 0, 0);
        restoreBtn.setLayoutParams(rLp);
        restoreBtn.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle("Restore cloud data?")
                .setMessage("This replaces app data on this phone with your "
                        + "cloud backup. Premium is not changed.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Restore", (d, w) ->
                        Cloud.restoreForce(this, (ok, msg) -> {
                            toast(msg);
                            if (ok) recreateKeepingTab();
                        }))
                .show());
        content.addView(restoreBtn);
        Button outBtn = button("Sign out");
        LinearLayout.LayoutParams oLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(54));
        oLp.setMargins(0, dp(10), 0, 0);
        outBtn.setLayoutParams(oLp);
        outBtn.setOnClickListener(v -> {
            if (accountSheet != null) accountSheet.dismiss();
            confirmSignOut();
        });
        content.addView(outBtn);
        accountSheet = bottomSheet("Cloud account", content);
    }

    private void confirmSignOut() {
        new AlertDialog.Builder(this)
                .setTitle("Sign out?")
                .setMessage("You will be signed out on this phone. "
                        + "Your cloud backup and focus data will stay.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Sign out", (d, w) -> {
                    Cloud.signOut(prefs);
                    prefs.edit().remove("accountEmail").remove("accountMobile")
                            .remove("accountSource")
                            .putBoolean("accountPromptDone", true).commit();
                    refreshYou();
                    toast("Signed out");
                }).show();
    }

    private void showNameDialog() {
        final EditText input = new EditText(this);
        input.setText(prefs.getString("userName", "Your name"));
        input.setSingleLine(true);
        new AlertDialog.Builder(this)
                .setTitle("Your name")
                .setView(input)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", (d, w) -> {
                    String name = input.getText().toString().trim();
                    if (name.isEmpty()) name = "Your name";
                    if (name.length() > 24) name = name.substring(0, 24).trim();
                    prefs.edit().putString("userName", name).apply();
                    refreshGreeting();
                    refreshYou();
                }).show();
    }

    private int dayStreak() {
        // Shared logic (v35): includes Premium streak-freeze days.
        return SessionStats.dayStreak(prefs);
    }

    private int badgesEarned() {
        int trees = prefs.getInt("treesGrown", 0);
        int minutes = prefs.getInt("totalMinutes", 0);
        int coins = prefs.getInt("coins", 0);
        int streak = dayStreak();
        int[] treeGoals = {1, 5, 10, 25, 50, 100};
        int[] minGoals = {25, 60, 300, 600, 1500, 3000};
        int[] streakGoals = {2, 3, 7, 14, 30};
        int n = 0;
        for (int g : treeGoals) if (trees >= g) n++;
        for (int g : minGoals) if (minutes >= g) n++;
        for (int g : streakGoals) if (streak >= g) n++;
        if (coins >= 500) n++;
        return Math.min(n, 18);
    }

    private void refreshYou() {
        if (profileNameText == null) return;
        String name = prefs.getString("userName", "Your name");
        profileNameText.setText(name);
        String[] parts = name.trim().split("\\s+");
        String initials = parts.length >= 2
                ? ("" + parts[0].charAt(0) + parts[1].charAt(0)).toUpperCase(Locale.US)
                : name.substring(0, Math.min(2, name.length())).toUpperCase(Locale.US);
        avatarText.setText(initials);
        int[] avatarColors = {0xFFF3E2B8, 0xFFBBDEFB, 0xFFC8E6C9, 0xFFF8BBD0, 0xFFE1BEE7};
        int ac = prefs.getInt("avatarColor", 0);
        if (ac < 0 || ac >= avatarColors.length) ac = 0;
        avatarText.setBackground(Ui.rounded(avatarColors[ac], 40, this));
        int coins = prefs.getInt("coins", 0);
        int level = 1 + coins / 100;
        int xp = coins % 100;
        profileLevelText.setText("Level " + level + "    " + xp + " / 100 XP");
        if (premiumBadgeText != null)
            premiumBadgeText.setVisibility(Premium.isUnlocked(prefs)
                    ? View.VISIBLE : View.GONE);
        refreshAccountUi();
        if (xpBarFill != null && xpBarFill.getParent() instanceof LinearLayout) {
            final LinearLayout track = (LinearLayout) xpBarFill.getParent();
            final float frac = Math.max(0.01f, xp / 100f);
            if (xpAnim != null) xpAnim.cancel();
            xpAnim = ValueAnimator.ofFloat(xpFracShown, frac);
            xpAnim.setDuration(750);
            xpAnim.setInterpolator(EASE_OUT);
            xpAnim.addUpdateListener(a -> {
                xpFracShown = (Float) a.getAnimatedValue();
                xpBarFill.setLayoutParams(
                        new LinearLayout.LayoutParams(0, dp(10), xpFracShown));
                Object rest = track.getTag();
                if (rest instanceof View) ((View) rest).setLayoutParams(
                        new LinearLayout.LayoutParams(0, dp(10), 1f - xpFracShown));
            });
            xpAnim.start();
        }
        int totalMin = prefs.getInt("totalMinutes", 0);
        String total = totalMin < 60 ? totalMin + "m"
                : String.format(Locale.US, "%.1fh", totalMin / 60f);
        if (profileStatsText != null) profileStatsText.setText(total
                + "  Total focus      " + dayStreak() + "  Day streak      "
                + badgesEarned() + "/18  Badges");
    }

    private String fmt(long ms) {
        long s = Math.max(0, (ms + 999) / 1000);
        if (s >= 3600) {
            return String.format(Locale.US, "%d:%02d:%02d", s / 3600, (s % 3600) / 60, s % 60);
        }
        return String.format(Locale.US, "%02d:%02d", s / 60, s % 60);
    }

    // ---- Subjects (v3) ----

    private List<String> allSubjects() {
        List<String> list = new ArrayList<String>();
        java.util.Set<String> hidden = new java.util.HashSet<String>(
                java.util.Arrays.asList(
                        prefs.getString("hiddenSubjects", "").split("\n")));
        for (String s : PRESET_SUBJECTS) if (!hidden.contains(s)) list.add(s);
        String custom = prefs.getString("customSubjects", "");
        if (!custom.isEmpty()) {
            for (String s : custom.split("\n")) {
                if (!s.trim().isEmpty() && !list.contains(s.trim())) list.add(s.trim());
            }
        }
        return list;
    }

    private boolean isCustomSubject(String name) {
        for (String s : PRESET_SUBJECTS) if (s.equals(name)) return false;
        return true;
    }

    private void saveCustomSubjects(List<String> subjects) {
        StringBuilder sb = new StringBuilder();
        for (String s : subjects) {
            if (isCustomSubject(s)) {
                if (sb.length() > 0) sb.append("\n");
                sb.append(s);
            }
        }
        prefs.edit().putString("customSubjects", sb.toString()).apply();
    }

    private Button chip(String text, boolean selected) {
        Button b = button(text);
        b.setTextSize(15);
        b.setPadding(dp(18), 0, dp(18), 0);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        if (selected) {           // filled accent pill
            b.setBackground(Ui.buttonBg(this, Ui.CHIP_SEL,
                    Ui.darken(Ui.CHIP_SEL, 0.94f), Ui.BORDER));
            b.setTextColor(Ui.TEXT);
            b.setElevation(dp(2));
        } else {
            Ui.styleChip(b, this, false);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(46));
        lp.setMargins(dp(4), dp(4), dp(4), dp(4));
        b.setLayoutParams(lp);
        return b;
    }

    private int subjectColor(String name) {
        String raw = prefs.getString("subjectColors", "");
        for (String part : raw.split("\n")) {
            int eq = part.lastIndexOf('=');
            if (eq > 0 && part.substring(0, eq).equals(name)) {
                try { return Integer.parseInt(part.substring(eq + 1)); }
                catch (Exception ignored) { }
            }
        }
        int idx = Math.abs(name.hashCode()) % SUBJECT_COLORS.length;
        return SUBJECT_COLORS[idx];
    }

    private void saveSubjectColor(String name, int color) {
        StringBuilder sb = new StringBuilder();
        String raw = prefs.getString("subjectColors", "");
        for (String part : raw.split("\n")) {
            int eq = part.lastIndexOf('=');
            if (eq > 0 && !part.substring(0, eq).equals(name) && part.length() > 0) {
                if (sb.length() > 0) sb.append("\n");
                sb.append(part);
            }
        }
        if (sb.length() > 0) sb.append("\n");
        sb.append(name).append("=").append(color);
        prefs.edit().putString("subjectColors", sb.toString()).apply();
    }

    private void refreshSubjectChips() {
        if (subjectLayout == null) return;
        subjectLayout.removeAllViews();
        List<String> subjects = allSubjects();
        if (!subjects.contains(selectedSubject)) selectedSubject = subjects.get(0);
        for (String name0 : subjects) {
            final String name = name0;
            boolean sel = name.equals(selectedSubject);
            Button b = chip("\u25CF  " + name, sel);
            // Colour only the dot, keep the name readable.
            android.text.SpannableString ss =
                    new android.text.SpannableString("\u25CF  " + name);
            ss.setSpan(new android.text.style.ForegroundColorSpan(subjectColor(name)),
                    0, 1, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            b.setText(ss);
            b.setOnClickListener(v -> {
                selectedSubject = name;
                prefs.edit().putString("selectedSubject", name).commit();
                refreshSubjectChips();
                refreshIdle();
            });
            b.setOnLongClickListener(v -> {
                confirmDeleteSubject(name);
                return true;
            });
            subjectLayout.addView(b);
        }
        Button add = chip("\u2699  Manage", false);
        add.setTextColor(Ui.PRIMARY);
        add.setOnClickListener(v -> showManageSubjects());
        subjectLayout.addView(add);
    }


    /** Manage subjects sheet: add at top, list with delete (photo layout). */
    private void showManageSubjects() {
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.addView(leftLabel("Add a subject or tidy your list.",
                14.5f, Ui.MUTED, false));
        final EditText input = new EditText(this);
        input.setHint("Subject name");
        input.setSingleLine(true);
        input.setTextColor(Ui.TEXT);
        input.setHintTextColor(Ui.MUTED);
        input.setBackground(Ui.rounded(Ui.CARD_ALT, 18, this));
        input.setPadding(dp(18), dp(14), dp(18), dp(14));
        LinearLayout.LayoutParams inLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(60));
        inLp.setMargins(0, dp(14), 0, dp(4));
        input.setLayoutParams(inLp);
        content.addView(input);
        final AlertDialog[] holder = new AlertDialog[1];
        Button addBtn = button("+  Add subject");
        Ui.stylePrimary(addBtn, this);
        LinearLayout.LayoutParams addLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(58));
        addLp.setMargins(0, dp(8), 0, dp(14));
        addBtn.setLayoutParams(addLp);
        addBtn.setOnClickListener(v -> {
            String name = input.getText().toString().trim()
                    .replace("|", " ").replace("\n", " ").replace("=", " ");
            if (name.isEmpty()) { toast("Type a subject name first"); return; }
            if (name.length() > 24) name = name.substring(0, 24).trim();
            // Un-hide if it was a removed preset.
            String hid = prefs.getString("hiddenSubjects", "");
            if (!hid.isEmpty()) {
                StringBuilder sb = new StringBuilder();
                for (String h : hid.split("\n"))
                    if (!h.equals(name) && !h.isEmpty()) {
                        if (sb.length() > 0) sb.append("\n");
                        sb.append(h);
                    }
                prefs.edit().putString("hiddenSubjects", sb.toString()).apply();
            }
            List<String> subjects = allSubjects();
            if (!subjects.contains(name)) {
                subjects.add(name);
                saveCustomSubjects(subjects);
            }
            saveSubjectColor(name,
                    SUBJECT_COLORS[Math.abs(name.hashCode()) % SUBJECT_COLORS.length]);
            selectedSubject = name;
            prefs.edit().putString("selectedSubject", name).commit();
            refreshSubjectChips(); refreshIdle();
            if (holder[0] != null) holder[0].dismiss();
            toast(name + " added");
        });
        content.addView(addBtn);
        for (String name0 : allSubjects()) {
            final String name = name0;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(Ui.rounded(Ui.CARD, 20, this));
            row.setPadding(dp(14), dp(12), dp(10), dp(12));
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            rowLp.setMargins(0, dp(5), 0, dp(5));
            row.setLayoutParams(rowLp);
            TextView icon = label(name.substring(0, 1).toUpperCase(Locale.US),
                    19, 0xFFFFFFFF, true);
            icon.setBackground(Ui.rounded(subjectColor(name), 16, this));
            icon.setLayoutParams(new LinearLayout.LayoutParams(dp(50), dp(50)));
            row.addView(icon);
            LinearLayout texts = new LinearLayout(this);
            texts.setOrientation(LinearLayout.VERTICAL);
            texts.setPadding(dp(14), 0, dp(8), 0);
            texts.setLayoutParams(new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            texts.addView(leftLabel(name, 17, Ui.TEXT, true));
            texts.addView(leftLabel(name.equals(selectedSubject)
                    ? "Selected \u00B7 tap another to switch"
                    : "Tap to select", 13, Ui.MUTED, false));
            row.addView(texts);
            TextView del = label("\u2296", 26, Ui.RED, false);
            del.setPadding(dp(10), dp(6), dp(10), dp(6));
            del.setClickable(true);
            pressEffect(del);
            del.setOnClickListener(v -> {
                if (holder[0] != null) holder[0].dismiss();
                confirmDeleteSubject(name);
            });
            row.addView(del);
            row.setClickable(true);
            pressEffect(row);
            row.setOnClickListener(v -> {
                selectedSubject = name;
                prefs.edit().putString("selectedSubject", name).commit();
                refreshSubjectChips(); refreshIdle();
                if (holder[0] != null) holder[0].dismiss();
            });
            content.addView(row);
        }
        holder[0] = bottomSheet("Manage subjects", content);
    }

        private void showAddSubjectDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(22), dp(18), dp(22), dp(8));
        box.addView(leftLabel("Add subject", 20, Ui.TEXT, true));
        TextView hint = leftLabel("Name it, pick a colour. It appears in your chips.",
                14, Ui.MUTED, false);
        hint.setPadding(0, dp(4), 0, dp(12));
        box.addView(hint);
        final EditText input = new EditText(this);
        input.setHint("Subject name, e.g. Biology");
        input.setSingleLine(true);
        input.setTextColor(Ui.TEXT);
        input.setHintTextColor(Ui.MUTED);
        input.setBackground(Ui.rounded(Ui.BG, 16, this));
        input.setPadding(dp(16), dp(12), dp(16), dp(12));
        input.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(56)));
        box.addView(input);
        box.addView(sectionTitle("Colour"));
        final int[] chosen = {SUBJECT_COLORS[0]};
        LinearLayout dots = new LinearLayout(this);
        dots.setOrientation(LinearLayout.HORIZONTAL);
        final TextView[] dotViews = new TextView[SUBJECT_COLORS.length];
        for (int i = 0; i < SUBJECT_COLORS.length; i++) {
            final int idx = i;
            TextView d = label(i == 0 ? "\u2713" : "", 16, 0xFFFFFFFF, true);
            d.setBackground(Ui.rounded(SUBJECT_COLORS[i], 24, this));
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(40), dp(40));
            dlp.setMargins(dp(4), dp(2), dp(4), dp(2));
            d.setLayoutParams(dlp);
            d.setClickable(true);
            pressEffect(d);
            d.setOnClickListener(v -> {
                chosen[0] = SUBJECT_COLORS[idx];
                for (int k = 0; k < dotViews.length; k++)
                    dotViews[k].setText(k == idx ? "\u2713" : "");
                pop(d);
            });
            dotViews[i] = d;
            dots.addView(d);
        }
        box.addView(dots);
        new AlertDialog.Builder(this)
                .setView(box)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Add subject", (d, w) -> {
                    String name = input.getText().toString().trim()
                            .replace("|", " ").replace("\n", " ").replace("=", " ");
                    if (name.isEmpty()) return;
                    if (name.length() > 24) name = name.substring(0, 24).trim();
                    List<String> subjects = allSubjects();
                    if (!subjects.contains(name)) {
                        subjects.add(name);
                        saveCustomSubjects(subjects);
                    }
                    saveSubjectColor(name, chosen[0]);
                    selectedSubject = name;
                    prefs.edit().putString("selectedSubject", name).commit();
                    refreshSubjectChips();
                    refreshIdle();
                })
                .show();
    }

        private void confirmDeleteSubject(final String name) {
        new AlertDialog.Builder(this)
                .setTitle("Delete subject?")
                .setMessage("Remove \"" + name + "\" from your subjects? "
                        + "Past sessions stay in your history.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete", (d, w) -> {
                    if (allSubjects().size() <= 1) {
                        toast("Keep at least one subject"); return;
                    }
                    if (isCustomSubject(name)) {
                        List<String> subjects = allSubjects();
                        subjects.remove(name);
                        saveCustomSubjects(subjects);
                    } else {
                        String hid = prefs.getString("hiddenSubjects", "");
                        prefs.edit().putString("hiddenSubjects",
                                hid.isEmpty() ? name : hid + "\n" + name).apply();
                    }
                    List<String> subjects = allSubjects();
                    if (name.equals(selectedSubject)) {
                        selectedSubject = subjects.get(0);
                        prefs.edit().putString("selectedSubject", selectedSubject).commit();
                    }
                    refreshSubjectChips();
                    refreshIdle();
                })
                .show();
    }

    // ---- Modes (v3) ----

    // ---- Custom modes (user-created, saved in prefs) ----
    // Stored as lines: name|focusMinutes|breakMinutes|rounds
    private java.util.List<String[]> customModes() {
        java.util.List<String[]> out = new java.util.ArrayList<>();
        String raw = prefs.getString("customModes", "");
        if (raw == null || raw.isEmpty()) return out;
        for (String line : raw.split("\n")) {
            String[] parts = line.split("\\|", -1);
            if (parts.length == 4 && !parts[0].trim().isEmpty()) out.add(parts);
        }
        return out;
    }

    private void saveCustomModes(java.util.List<String[]> list) {
        StringBuilder sb = new StringBuilder();
        for (String[] m : list) {
            if (sb.length() > 0) sb.append("\n");
            sb.append(m[0]).append("|").append(m[1]).append("|")
              .append(m[2]).append("|").append(m[3]);
        }
        prefs.edit().putString("customModes", sb.toString()).apply();
    }

    private String[] findCustomMode(String name) {
        for (String[] m : customModes()) if (m[0].equals(name)) return m;
        return null;
    }

    private boolean isCustomMode(String name) { return findCustomMode(name) != null; }

    private void selectMode(String mode) {
        selectedMode = mode;
        String[] custom = findCustomMode(mode);
        if (custom != null) {
            try {
                planFocus = Math.max(5, Integer.parseInt(custom[1]));
                planBreak = Math.max(0, Integer.parseInt(custom[2]));
                pomodoroRounds = Math.max(1, Integer.parseInt(custom[3]));
            } catch (Exception e) { planFocus = 25; planBreak = 5; pomodoroRounds = 1; }
            selectedMinutes = planFocus;
        } else if ("Deep Work".equals(mode)) { selectedMinutes = 90; planFocus = 90; pomodoroRounds = 1; }
        else if ("Sprint".equals(mode)) { selectedMinutes = 15; planFocus = 15; pomodoroRounds = 1; }
        else if ("Pomodoro".equals(mode)) { selectedMinutes = 25; planFocus = 25; planBreak = 5; pomodoroRounds = 4; }
        else { pomodoroRounds = 1; }
        boolean segmented = "Pomodoro".equals(mode)
                || (custom != null && pomodoroRounds > 1);
        prefs.edit().putBoolean("planSegmented", segmented)
                .putInt("planFocus", planFocus).putInt("planBreak", planBreak)
                .putInt("pomodoroRounds", pomodoroRounds)
                .putString("selectedMode", mode)
                .putInt("selectedMinutes", selectedMinutes).commit();
        refreshModeChips();
        refreshIdle();
    }

    private void refreshModeChips() {
        if (modeLayout == null) return;
        modeLayout.removeAllViews();
        java.util.List<String> all = new java.util.ArrayList<>(
                java.util.Arrays.asList(MODES));
        for (String[] m : customModes()) all.add(m[0]);
        // Two-column grid: every mode visible, nothing hidden off-screen.
        for (int i = 0; i < all.size(); i += 2) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int j = i; j < Math.min(i + 2, all.size()); j++) {
                final String mode = all.get(j);
                Button b = chip(mode, mode.equals(selectedMode));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        0, dp(50), 1f);
                lp.setMargins(dp(4), dp(4), dp(4), dp(4));
                b.setLayoutParams(lp);
                b.setOnClickListener(v -> selectMode(mode));
                if (isCustomMode(mode)) {
                    b.setOnLongClickListener(v -> {
                        confirmDeleteCustomMode(mode);
                        return true;
                    });
                }
                row.addView(b);
            }
            if (all.size() % 2 == 1 && i + 1 >= all.size()) {
                View spacer = new View(this);
                spacer.setLayoutParams(new LinearLayout.LayoutParams(0, dp(50), 1f));
                row.addView(spacer);
            }
            modeLayout.addView(row);
        }
    }

    private void confirmDeleteCustomMode(String name) {
        new AlertDialog.Builder(this)
                .setTitle("Delete \"" + name + "\"?")
                .setMessage("This custom mode will be removed.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete", (d, w) -> {
                    java.util.List<String[]> list = customModes();
                    list.removeIf(m -> m[0].equals(name));
                    saveCustomModes(list);
                    if (name.equals(selectedMode)) selectMode("Pomodoro");
                    else { refreshModeChips(); refreshIdle(); }
                    toast(name + " deleted");
                }).show();
    }

    /** Mode pill sheet: ALL modes + presets + Custom Plan, nothing hidden. */
    private void showModeSheet() {
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.addView(leftLabel("Tap a mode to use it. Long-press a custom mode to delete it.",
                14, Ui.MUTED, false));
        final AlertDialog[] holder = new AlertDialog[1];
        String[] icons = {"\uD83C\uDF45", "\uD83C\uDF0A", "\u26A1", "\uD83E\uDDD8"};
        for (int i = 0; i < MODES.length; i++) {
            final String mode = MODES[i];
            String check = mode.equals(selectedMode) ? "\u2713" : "\u203A";
            content.addView(sheetRow(icons[i],
                    mode + "\n" + modeDescription(mode), check, () -> {
                        selectMode(mode);
                        if (holder[0] != null) holder[0].dismiss();
                    }));
        }
        for (String[] m : customModes()) {
            final String name = m[0];
            String desc = m[1] + " min focus";
            if (!"0".equals(m[2])) desc += " \u00B7 " + m[2] + " min break";
            if (!"1".equals(m[3])) desc += " \u00B7 " + m[3] + " rounds";
            String check = name.equals(selectedMode) ? "\u2713" : "\u203A";
            View row = sheetRow("\u2B50", name + "\n" + desc, check, () -> {
                selectMode(name);
                if (holder[0] != null) holder[0].dismiss();
            });
            row.setOnLongClickListener(v -> {
                if (holder[0] != null) holder[0].dismiss();
                confirmDeleteCustomMode(name);
                return true;
            });
            content.addView(row);
        }
        content.addView(sheetRow("\u2795", "Custom Plan\nCreate your own mode",
                "\u203A", () -> {
                    if (holder[0] != null) holder[0].dismiss();
                    showCreateCustomMode();
                }));
        TextView presetsHead = leftLabel("Focus presets", 17, Ui.TEXT, true);
        presetsHead.setPadding(0, dp(16), 0, dp(2));
        content.addView(presetsHead);
        Object[][] presets = {
                {"\uD83C\uDF45", "Classic Pomodoro", "25 focus \u00B7 5 break \u00B7 4 rounds", "Pomodoro", 25, 5, 4},
                {"\uD83C\uDF0A", "Deep Work", "50 focus \u00B7 10 break \u00B7 3 rounds", "Deep Work", 50, 10, 3},
                {"\u26A1", "Sprint", "15 focus \u00B7 3 break \u00B7 6 rounds", "Sprint", 15, 3, 6},
                {"\uD83E\uDDD8", "Flow State", "90 focus \u00B7 20 break \u00B7 2 rounds", "Flow State", 90, 20, 2},
        };
        for (Object[] pr : presets) {
            final String name = (String) pr[1], mode = (String) pr[3];
            final int f = (Integer) pr[4], br = (Integer) pr[5], seg = (Integer) pr[6];
            content.addView(sheetRow((String) pr[0], name + "\n" + pr[2], "\u203A", () -> {
                applyPreset(name, mode, f, br, seg);
                if (holder[0] != null) holder[0].dismiss();
            }));
        }
        holder[0] = bottomSheet("Choose mode", content);
    }

    /** Create a user-defined mode: name, focus, break, rounds. */
    private void showCreateCustomMode() {
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.addView(leftLabel("Name your mode and set its rhythm. It will appear "
                + "in the mode list like the others.", 14, Ui.MUTED, false));
        final EditText nameInput = new EditText(this);
        nameInput.setHint("Mode name, e.g. Exam Revision");
        nameInput.setSingleLine(true);
        nameInput.setTextColor(Ui.TEXT);
        nameInput.setPadding(dp(14), dp(14), dp(14), dp(14));
        nameInput.setBackground(Ui.rounded(Ui.CARD, 18, this));
        LinearLayout.LayoutParams nameLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(58));
        nameLp.setMargins(0, dp(12), 0, dp(8));
        nameInput.setLayoutParams(nameLp);
        content.addView(nameInput);
        final int[] vals = {30, 5, 3};
        String[] names = {"Focus minutes", "Break minutes", "Rounds"};
        int[] mins = {5, 0, 1}, maxs = {180, 60, 12}, steps = {5, 1, 1};
        final TextView[] valueTexts = new TextView[3];
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            TextView head = leftLabel(names[i], 16, Ui.TEXT, true);
            head.setPadding(0, dp(12), 0, dp(2));
            content.addView(head);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            Button minus = button("\u2212");
            Button plus = button("+");
            valueTexts[i] = label(String.valueOf(vals[i]), 22, Ui.TEXT, true);
            valueTexts[i].setLayoutParams(new LinearLayout.LayoutParams(0, dp(52), 1f));
            minus.setLayoutParams(new LinearLayout.LayoutParams(dp(64), dp(52)));
            plus.setLayoutParams(new LinearLayout.LayoutParams(dp(64), dp(52)));
            minus.setOnClickListener(v -> {
                vals[idx] = Math.max(mins[idx], vals[idx] - steps[idx]);
                valueTexts[idx].setText(String.valueOf(vals[idx])); haptic(v);
            });
            plus.setOnClickListener(v -> {
                vals[idx] = Math.min(maxs[idx], vals[idx] + steps[idx]);
                valueTexts[idx].setText(String.valueOf(vals[idx])); haptic(v);
            });
            row.addView(minus); row.addView(valueTexts[i]); row.addView(plus);
            content.addView(row);
        }
        Button save = button("Save Custom Plan");
        Ui.stylePrimary(save, this);
        LinearLayout.LayoutParams saveLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(58));
        saveLp.setMargins(0, dp(18), 0, 0);
        save.setLayoutParams(saveLp);
        final AlertDialog[] holder = new AlertDialog[1];
        save.setOnClickListener(v -> {
            String name = nameInput.getText().toString().trim()
                    .replace("|", "").replace("\n", " ");
            if (name.isEmpty()) { toast("Give your mode a name first"); return; }
            if (name.length() > 24) name = name.substring(0, 24).trim();
            for (String m : MODES) {
                if (m.equalsIgnoreCase(name)) { toast("That mode already exists"); return; }
            }
            if (findCustomMode(name) != null) { toast("That mode already exists"); return; }
            java.util.List<String[]> list = customModes();
            list.add(new String[]{name, String.valueOf(vals[0]),
                    String.valueOf(vals[1]), String.valueOf(vals[2])});
            saveCustomModes(list);
            if (holder[0] != null) holder[0].dismiss();
            selectMode(name);
            toast(name + " ready");
        });
        content.addView(save);
        holder[0] = bottomSheet("Custom Plan", content);
    }

        private String modeDescription(String mode) {
        if ("Pomodoro".equals(mode))
            return "25 min focus + 5 min break, repeated. Blocking is on during focus, off during breaks.";
        if ("Deep Work".equals(mode))
            return "One long, deep session. Best for hard chapters and revision.";
        if ("Sprint".equals(mode))
            return "Short and intense. Perfect for quick revision or starting when you feel lazy.";
        String[] custom = findCustomMode(mode);
        if (custom != null) {
            String d = custom[1] + " min focus";
            if (!"0".equals(custom[2])) d += " + " + custom[2] + " min break";
            if (!"1".equals(custom[3])) d += ", " + custom[3] + " rounds";
            return d + ". Your own custom mode — blocking and tree work as usual.";
        }
        return "No fixed end. Timer counts up — tap Finish when you are done. Tree grows as you go.";
    }

    /** The one thing Session length changes: focus minutes, in
     *  5-minute steps, in every mode. Segmented plans read planFocus
     *  at start and plain modes read selectedMinutes, so both are
     *  kept equal here; rounds/break stay as the mode set them. */
    private void setSessionMinutes(int minutes) {
        selectedMinutes = Math.max(5, Math.min(180, minutes));
        planFocus = selectedMinutes;
        prefs.edit().putInt("selectedMinutes", selectedMinutes)
                .putInt("planFocus", planFocus).commit();
    }

    private void adjustSelection(int delta) {
        setSessionMinutes(sessionMinutes() + delta * 5);
        refreshIdle();
    }

    private int sessionMinutes() {
        return selectedSegmented() ? planFocus : selectedMinutes;
    }

    private void refreshPresetRow() {
        if (presetRow == null) return;
        presetRow.removeAllViews();
        int minutes = sessionMinutes();
        if (sessionLengthValue != null)
            sessionLengthValue.setText(minutes + " min");
        if (sessionLengthCaption != null) {
            if (selectedSegmented()) {
                sessionLengthCaption.setText("\u00D7 " + pomodoroRounds
                        + " rounds \u00B7 " + planBreak + " min break");
                sessionLengthCaption.setVisibility(View.VISIBLE);
            } else {
                sessionLengthCaption.setVisibility(View.GONE);
            }
        }
        for (final int v : new int[]{15, 25, 45, 60}) {
            Button b = chip(String.valueOf(v), minutes == v);
            b.setTextSize(16);
            b.setPadding(0, 0, 0, 0);
            b.setContentDescription(v + " minutes");
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(50), 1f);
            lp.setMargins(dp(3), 0, dp(3), 0);
            b.setLayoutParams(lp);
            b.setOnClickListener(view -> {
                setSessionMinutes(v);
                refreshIdle();
            });
            presetRow.addView(b);
        }
        // Flow State counts up: no fixed length, so no card at all.
        boolean flowCountUp = "Flow State".equals(selectedMode) && !selectedSegmented();
        // Undo setSetupVisible(false) hiding the inner rows while running.
        presetRow.setVisibility(View.VISIBLE);
        if (adjustRow != null) adjustRow.setVisibility(View.VISIBLE);
        if (sessionLengthCard != null)
            sessionLengthCard.setVisibility(flowCountUp ? View.GONE : View.VISIBLE);
        if (minusButton != null) minusButton.setEnabled(minutes > 5);
        if (plusButton != null) plusButton.setEnabled(minutes < 180);
    }

    private void setSetupVisible(boolean visible) {
        int vis = visible ? View.VISIBLE : View.GONE;
        if (subjectScroll != null) subjectScroll.setVisibility(vis);
        if (!visible) {
            presetRow.setVisibility(View.GONE);
            adjustRow.setVisibility(View.GONE);
            if (sessionLengthCard != null) sessionLengthCard.setVisibility(View.GONE);
        }
    }

    private void setStudying(String subject) {
        if (studyingText == null) return;
        android.text.SpannableString ss =
                new android.text.SpannableString("Studying   " + subject);
        ss.setSpan(new android.text.style.ForegroundColorSpan(subjectColor(subject)),
                11, ss.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        ss.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD),
                11, ss.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        studyingText.setText(ss);
    }

    private void updatePhaseLabel() {
        if (focusPhaseText == null) return;
        String t = state != RUNNING ? "Focus"
                : "break".equals(phase) ? "Break"
                : "longbreak".equals(phase) ? "Long break" : "Focus";
        focusPhaseText.setText(paused && state == RUNNING ? t + " \u00B7 Paused" : t);
        if (focusDotsText != null) focusDotsText.setText(
                "focus".equals(phase) || state != RUNNING
                        ? "\u25CF  \u25CB" : "\u25CB  \u25CF");
    }

    private void refreshIdle() {
        updatePhaseLabel();
        setStudying(selectedSubject);
        if (modePillText != null) modePillText.setText(selectedMode + "  \u25BE");
        if (state == RUNNING) return;
        setSetupVisible(true);
        modeDescText.setText(modeDescription(selectedMode));
        refreshPresetRow();
        durationText.setVisibility(landscape() ? View.GONE : View.VISIBLE);
        if (selectedSegmented()) {
            durationText.setText(selectedSubject + " • " + selectedMode + ": " + planFocus + " min focus + " + planBreak + " min break × "
                    + pomodoroRounds + " rounds");
            // Idle clock must show the chosen plan's focus length
            // (e.g. a 65-minute Custom Plan shows 1:05:00 before
            // starting, same as the running display) — this was
            // hardcoded to 25:00.
            timerText.setText(fmt(planFocus * 60000L));
        } else if ("Flow State".equals(selectedMode) && !selectedSegmented()) {
            durationText.setText(selectedSubject + " • Flow State: count up, finish when done");
            timerText.setText("00:00");
        } else {
            durationText.setText(selectedSubject + " • " + selectedMode + ": "
                    + selectedMinutes + " minutes");
            timerText.setText(fmt(selectedMinutes * 60000L));
        }
        if (state == IDLE) {
            statusText.setText("A seed is in the soil. Choose subject and mode, then start.");
            // Idle preview only when no saved session is about to be
            // restored; otherwise the tree would shrink to idle and
            // then visibly grow back to the restored size.
            if (prefs.getInt("state", IDLE) != RUNNING)
                tree.setProgress(TreeView.IDLE_GROWTH, false);
        }
        mainButton.setText(state == IDLE ? "Plant & Start Focus" : "Plant Another Tree");
        if (playPauseButton != null) playPauseButton.setText("Start");
        Ui.stylePrimary(mainButton, this);
        secondaryButton.setVisibility(View.GONE);
    }

    private void saveSessionState() {
        prefs.edit()
                .putInt("state", RUNNING)
                .putLong("endTimeMs", endTimeMs)
                .putLong("totalMs", totalMs)
                .putLong("startTimeMs", startTimeMs)
                .putString("currentSubject", currentSubject)
                .putString("currentMode", currentMode)
                .putString("phase", phase)
                .putInt("round", round)
                .putInt("roundsTotal", roundsTotal)
                .putInt("planFocus", planFocus).putInt("planBreak", planBreak)
                .putBoolean("paused", paused).putLong("pauseStartMs", pauseStartMs)
                .putFloat("pausedGrowth", paused ? pausedGrowth : -1f)
                .putString("selectedSubject", currentSubject)
                .putString("selectedMode", currentMode)
                // commit(), not apply(): if the user pauses at 14:00
                // and immediately swipes the app from recents, the
                // state must already be on disk.
                .commit();
        SessionService.sync(this);
    }

    private void setupRunningUi() {
        updatePhaseLabel();
        setStudying(currentSubject);
        if (modePillText != null) modePillText.setText(currentMode);
        setSetupVisible(false);
        durationText.setVisibility(landscape() ? View.GONE : View.VISIBLE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if ("break".equals(phase)) {
            mainButton.setText("Skip Break");
            Ui.stylePrimary(mainButton, this);
            secondaryButton.setText("End Session");
            secondaryButton.setVisibility(View.VISIBLE);
            durationText.setText(currentSubject + " • Pomodoro break after round "
                    + round + " of " + roundsTotal);
            statusText.setText("Break time — your tree is resting. Blocking is OFF.");
            tree.setProgress(TreeView.growthFor(roundsTotal > 0
                    ? (float) round / (float) roundsTotal : 0f), false);
        } else if ("longbreak".equals(phase)) {
            mainButton.setText("Finish");
            Ui.stylePrimary(mainButton, this);
            secondaryButton.setVisibility(View.GONE);
            durationText.setText(currentSubject + " • Pomodoro complete — long break");
            statusText.setText("All " + roundsTotal + " rounds done! Enjoy your long break. Blocking is OFF.");
            tree.setProgress(1f, false);
        } else if ("Flow State".equals(currentMode) && !isSegmented()) {
            mainButton.setText("Finish");
            Ui.stylePrimary(mainButton, this);
            secondaryButton.setText("Give Up");
            secondaryButton.setVisibility(View.VISIBLE);
            durationText.setText(currentSubject + " • Flow State");
            statusText.setText("In the flow. Finish whenever you are done.");
        } else {
            mainButton.setText("Give Up");
            Ui.styleDanger(mainButton, this);
            secondaryButton.setVisibility(View.GONE);
            durationText.setText(currentSubject + " • " + currentMode
                    + (isSegmented() ? " — round " + round + " of " + roundsTotal : ""));
            statusText.setText("Your tree is growing. Stay focused!");
        }
        // Paused (incl. restored after process death): show the clock
        // frozen at the pause moment, e.g. exactly 14:00, never the
        // idle 25:00 the UI was built with.
        if (playPauseButton != null)
            playPauseButton.setText(paused ? "Resume" : "Pause");
        if (paused) statusText.setText("Paused. Your tree is waiting for you.");
        updatePhaseLabel();
        renderSessionClock();
    }

    /** Overall session fraction: segmented rounds count together,
     *  so growth is continuous across rounds and breaks. */
    private float overallFrac(float focusFrac) {
        float f = Math.max(0f, Math.min(1f, focusFrac));
        if (isSegmented() && roundsTotal > 1)
            return Math.max(0f, Math.min(1f,
                    ((round - 1) + f) / (float) roundsTotal));
        return f;
    }

    /** Draw clock + tree for the current session at the effective
     *  moment (frozen at pauseStartMs while paused). */
    private void renderSessionClock() {
        if (timerText == null || state != RUNNING) return;
        long frozenAt = paused && pauseStartMs > 0 ? pauseStartMs
                : System.currentTimeMillis();
        if ("Flow State".equals(currentMode) && "focus".equals(phase)
                && !isSegmented()) {
            long elapsed = Math.max(0, frozenAt - startTimeMs);
            timerText.setText(fmtElapsed(elapsed));
            tree.setProgress(TreeView.growthFor(elapsed / 3600000f), false);
        } else if ("break".equals(phase)) {
            timerText.setText(fmt(Math.max(0, endTimeMs - frozenAt)));
            tree.setProgress(TreeView.growthFor(roundsTotal > 0
                    ? (float) round / (float) roundsTotal : 0f), false);
        } else if ("longbreak".equals(phase)) {
            timerText.setText(fmt(Math.max(0, endTimeMs - frozenAt)));
            tree.setProgress(1f, false);
        } else {
            long left = Math.max(0, endTimeMs - frozenAt);
            timerText.setText(fmt(left));
            if (totalMs > 0)
                tree.setProgress(TreeView.growthFor(overallFrac(
                        1f - (float) left / (float) totalMs)), false);
        }
        if (paused) {
            // Tree stays at exactly the size it had when paused --
            // no easing catch-up while paused, and the same size
            // after closing/reopening the app.
            if (pausedGrowth < 0f) {
                // Session paused by an older version: adopt the
                // frozen-moment size and persist it now.
                pausedGrowth = tree.freezeToTarget();
                prefs.edit().putFloat("pausedGrowth", pausedGrowth)
                        .commit();
            } else {
                tree.showFrozen(pausedGrowth);
            }
        }
    }

    private void saveAmbientMask() {
        prefs.edit().putInt("ambientMask", ambient.mask()).commit();
    }

    private boolean isSegmented() {
        return pomodoroRounds > 1
                && ("Pomodoro".equals(currentMode) || prefs.getBoolean("planSegmented", false));
    }
    private boolean selectedSegmented() {
        return pomodoroRounds > 1
                && ("Pomodoro".equals(selectedMode) || prefs.getBoolean("planSegmented", false));
    }

    private void startSession() {
        if (seedResetRunnable != null) handler.removeCallbacks(seedResetRunnable);
        if (tree != null) tree.plantSeed(); // new seed inserted, grows from zero
        state = RUNNING;
        currentSubject = selectedSubject;
        currentMode = selectedMode;
        phase = "focus";
        round = 1;
        roundsTotal = pomodoroRounds;
        startTimeMs = System.currentTimeMillis();
        int minutes = isSegmented() ? planFocus : selectedMinutes;
        totalMs = ("Flow State".equals(currentMode) && !isSegmented()) ? 0 : minutes * 60000L;
        endTimeMs = ("Flow State".equals(currentMode) && !isSegmented()) ? 0 : startTimeMs + totalMs;
        paused = false; pauseStartMs = 0; pausedGrowth = -1f;
        maybeRequestNotifPermission();
        prefs.edit().putBoolean("recorded", false).apply();
        saveSessionState();
        setupRunningUi();
        // No plant spring / shine / button pop: the tree simply
        // continues from its idle size and grows gradually.
        haptic(mainButton);
        if (playPauseButton != null) playPauseButton.setText("Pause");
        updateTimerNotification();
        handler.removeCallbacks(ticker);
        handler.post(ticker);
    }

    private void restoreSession() {
        int saved = prefs.getInt("state", IDLE);
        if (saved == RUNNING) {
            endTimeMs = prefs.getLong("endTimeMs", 0);
            totalMs = prefs.getLong("totalMs", selectedMinutes * 60000L);
            startTimeMs = prefs.getLong("startTimeMs", System.currentTimeMillis());
            currentSubject = prefs.getString("currentSubject", selectedSubject);
            currentMode = prefs.getString("currentMode", selectedMode);
            phase = prefs.getString("phase", "focus");
            round = prefs.getInt("round", 1);
            roundsTotal = prefs.getInt("roundsTotal", pomodoroRounds);
            paused = prefs.getBoolean("paused", false);
            pauseStartMs = prefs.getLong("pauseStartMs", 0);
            pausedGrowth = paused
                    ? prefs.getFloat("pausedGrowth", -1f) : -1f;
            state = RUNNING;
            // Chips/pill show the session's subject+mode, as left.
            selectedSubject = currentSubject;
            selectedMode = currentMode;
            refreshSubjectChips();
            refreshModeChips();
            setupRunningUi(); // renders frozen clock when paused
            if (!paused) handler.post(ticker);
        }
    }

    private String fmtElapsed(long ms) {
        long s = Math.max(0, ms / 1000);
        if (s >= 3600) {
            return String.format(Locale.US, "%d:%02d:%02d", s / 3600, (s % 3600) / 60, s % 60);
        }
        return String.format(Locale.US, "%02d:%02d", s / 60, s % 60);
    }

    private void tick() {
        String dayNow = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        if (!dayNow.equals(lastStatsDay)) {
            boolean first = lastStatsDay.isEmpty();
            lastStatsDay = dayNow;
            if (!first) refreshStats(); // midnight: Today/This Week roll over
        }
        if (state != RUNNING) return;
        if (paused) { renderSessionClock(); return; }
        updateTimerNotification();
        long now = System.currentTimeMillis();
        if ("Flow State".equals(currentMode) && "focus".equals(phase) && !isSegmented()) {
            long elapsed = now - startTimeMs;
            timerText.setText(fmtElapsed(elapsed));
            // Tree reaches full growth at about 60 minutes.
            tree.setProgress(TreeView.growthFor(elapsed / 3600000f), false);
            return;
        }
        // Handle phase transitions, cascading if the app was closed for a while.
        for (int guard = 0; guard < 50 && state == RUNNING; guard++) {
            long left = endTimeMs - now;
            if (left > 0) {
                timerText.setText(fmt(left));
                if ("focus".equals(phase)) {
                    float progress = totalMs > 0 ? 1f - (float) left / (float) totalMs : 0f;
                    tree.setProgress(TreeView.growthFor(overallFrac(progress)), false);
                }
                return;
            }
            long scheduledEnd = endTimeMs;
            if ("focus".equals(phase) && isSegmented()) {
                tree.celebrate();
                recordSession(planFocus, true, planFocus, currentSubject + " • " + currentMode + " round "
                        + round + "/" + roundsTotal + " - " + planFocus + " min focus - tree grown (+" + planFocus + " coins)",
                        scheduledEnd);
                refreshStats();
                if (round < roundsTotal) {
                    phase = "break";
                    totalMs = planBreak * 60000L;
                    endTimeMs = scheduledEnd + totalMs;
                    saveSessionState();
                    setupRunningUi();
                } else {
                    phase = "longbreak";
                    totalMs = 15 * 60000L;
                    endTimeMs = scheduledEnd + totalMs;
                    saveSessionState();
                    setupRunningUi();
                    statusText.setText("All " + roundsTotal
                            + " rounds done! Long break (15 min). Blocking is OFF.");
                }
            } else if ("break".equals(phase)) {
                startNextRound(scheduledEnd);
            } else if ("longbreak".equals(phase)) {
                finishLongBreak();
                return;
            } else {
                completeSession();
                return;
            }
        }
    }

    private void startNextRound(long fromMs) {
        round++;
        phase = "focus";
        startTimeMs = fromMs;
        totalMs = planFocus * 60000L;
        endTimeMs = fromMs + totalMs;
        saveSessionState();
        setupRunningUi();
    }

    private void skipBreak() {
        startNextRound(System.currentTimeMillis());
        handler.removeCallbacks(ticker);
        handler.post(ticker);
    }

    private void endPomodoroEarly() {
        endCommon(DONE);
        tree.setProgress(TreeView.growthFor(roundsTotal > 0
                ? (float) round / (float) roundsTotal : 0f), false);
        timerText.setText("00:00");
        statusText.setText("Pomodoro ended after round " + round + " of " + roundsTotal
                + ". Completed rounds are saved. Well done!");
        refreshIdleKeepMessage();
        refreshStats();
    }

    private void finishLongBreak() {
        endCommon(DONE);
        tree.setProgress(1f, false);
        timerText.setText("00:00");
        tree.celebrate();
        statusText.setText("Pomodoro complete — " + roundsTotal
                + " rounds of " + currentSubject + ". Your forest is growing!");
        refreshIdleKeepMessage();
        refreshStats();
    }

    /** Effective "now" for a running session: while paused, time is
     *  frozen at the pause moment, so paused minutes never count. */
    private long effectiveNowMs() {
        return paused && pauseStartMs > 0 ? pauseStartMs
                : System.currentTimeMillis();
    }

    private void finishFlow() {
        long endMs = effectiveNowMs();
        long elapsedMin = Math.max(0, endMs - startTimeMs) / 60000L;
        int minutes = (int) Math.max(1, elapsedMin);
        recordSession(minutes, true, minutes, currentSubject + " • Flow State - "
                + minutes + " min focus - tree grown (+" + minutes + " coins)",
                endMs);
        endCommon(DONE);
        tree.setProgress(TreeView.growthFor(minutes / 60f), false);
        tree.celebrate();
        timerText.setText(fmtElapsed(minutes * 60000L));
        countUpCoins("Flow complete! " + minutes + " min of " + currentSubject + ".",
                minutes);
        refreshIdleKeepMessage();
        refreshStats();
    }

    private void confirmGiveUp() {
        new AlertDialog.Builder(this)
                .setTitle("Give up?")
                .setMessage("Your tree will wither if you stop now.")
                .setNegativeButton("Keep Focusing", null)
                .setPositiveButton("Give Up", (d, w) -> failSession())
                .show();
    }

    private void endCommon(int newState) {
        state = newState;
        paused = false; pausedGrowth = -1f;
        if (tree != null) tree.unfreeze();
        if (playPauseButton != null) playPauseButton.setText("Start");
        Notify.cancel(this, 150);
        handler.removeCallbacks(ticker);
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        prefs.edit().putInt("state", IDLE).putString("phase", "focus")
                .putBoolean("paused", false).putLong("pauseStartMs", 0)
                .putFloat("pausedGrowth", -1f)
                .putBoolean("recorded", true).commit();
        SessionService.sync(this);
    }

    /**
     * Records one finished focus block: stats, history text and session
     * log. eventMs is when the block actually ended (its scheduled end),
     * NOT when this code happens to run: a session that ended at 23:55
     * but is only processed after midnight (app closed / phone off)
     * must still count for the day it finished, so This Week, Today,
     * streak and the calendar all agree.
     */
    private void recordSession(int minutes, boolean grown, int coins,
                               String historyLine, long eventMs) {
        String eventDay = new SimpleDateFormat("yyyy-MM-dd", Locale.US)
                .format(new Date(eventMs));
        SharedPreferences.Editor e = prefs.edit();
        if (grown) {
            e.putInt("totalMinutes", prefs.getInt("totalMinutes", 0) + minutes);
            e.putInt("treesGrown", prefs.getInt("treesGrown", 0) + 1);
            e.putInt("coins", prefs.getInt("coins", 0) + coins);
            String bucketDay = prefs.getString("todayDate", "");
            if (eventDay.equals(bucketDay)) {
                e.putInt("todaySessions", prefs.getInt("todaySessions", 0) + 1);
                e.putInt("todayMinutes", prefs.getInt("todayMinutes", 0) + minutes);
            } else if (bucketDay.compareTo(eventDay) < 0) {
                // Newer day than the stored bucket: start that day's
                // bucket (display code shows it only if it is today).
                e.putString("todayDate", eventDay);
                e.putInt("todaySessions", 1);
                e.putInt("todayMinutes", minutes);
            }
            // else: recording an older day while a newer bucket exists;
            // leave the newer bucket untouched (log still gets the entry).
        } else {
            e.putInt("treesWithered", prefs.getInt("treesWithered", 0) + 1);
        }
        e.putString("history", prependHistory(historyLine, eventMs));
        e.commit(); // synchronous: a recents-swipe kill cannot lose stats
        appendSessionLog(minutes, grown, coins, eventMs);
        Cloud.queueBackup(this); // auto cloud backup after a session
    }

    private void completeSession() {
        long now = effectiveNowMs();
        boolean expired = now >= endTimeMs;
        // Natural expiry credits the full planned block at its scheduled
        // end. Skip (early) credits only the minutes actually focused,
        // like segmented rounds already did — no free full credit.
        int minutes = expired ? (int) (totalMs / 60000L)
                : (int) Math.max(1,
                        (totalMs - Math.max(0, endTimeMs - now)) / 60000L);
        long eventMs = expired ? endTimeMs : now;
        recordSession(minutes, true, minutes, currentSubject + " • " + currentMode
                + " - " + minutes + " min focus - tree grown (+" + minutes + " coins)",
                eventMs);
        endCommon(DONE);
        tree.setProgress(1f, false);
        tree.celebrate();
        timerText.setText("00:00");
        countUpCoins("Well done! " + minutes + " min of " + currentSubject
                + " complete.", minutes);
        refreshIdleKeepMessage();
        refreshStats();
        // v43: free users may see one interstitial after a completed
        // session (max once / 30 min, never Premium). Delayed so the
        // grown tree + coins are seen first.
        handler.postDelayed(() -> {
            if (SessionService.activityForeground && !isFinishing())
                Ads.maybeShowInterstitial(this, prefs);
        }, 3000L);
    }

    private void failSession() {
        int minutes;
        float progress;
        long now = effectiveNowMs();
        if ("Flow State".equals(currentMode) && !isSegmented()) {
            long elapsed = Math.max(0, now - startTimeMs);
            minutes = (int) Math.max(1, elapsed / 60000L);
            progress = Math.min(1f, elapsed / 3600000f);
        } else {
            // Log the minutes actually focused before giving up, not
            // the full planned block (withered entries never count
            // toward week/today/streak/calendar-Present either way).
            long elapsed = Math.max(0,
                    totalMs - Math.max(0, endTimeMs - now));
            minutes = (int) Math.max(1, elapsed / 60000L);
            progress = totalMs > 0
                    ? 1f - (float) Math.max(0, endTimeMs - now) / (float) totalMs
                    : 0f;
        }
        recordSession(minutes, false, 0, currentSubject + " • " + currentMode
                + " - " + minutes + " min focus - gave up, tree withered",
                now);
        endCommon(WITHERED);
        tree.setProgress(TreeView.growthFor(overallFrac(progress)), true);
        timerText.setText("--:--");
        statusText.setText("Your tree withered. Try again - you can do it.");
        refreshIdleKeepMessage();
        refreshStats();
    }

    /** After withering (or admiring a finished tree) return to a
     *  fresh seed in the soil for the next session. */
    private void scheduleSeedReset() {
        if (seedResetRunnable != null) handler.removeCallbacks(seedResetRunnable);
        final int fromState = state;
        long delay = fromState == WITHERED ? 1600L : 7000L; // fast give-up
        seedResetRunnable = () -> {
            if (state != fromState) return;
            state = IDLE;
            if (tree != null) tree.plantSeed();
            refreshIdle();
            statusText.setText(fromState == WITHERED
                    ? "A new seed is planted. Try again - you can do it."
                    : "A new seed is planted for your next tree.");
        };
        handler.postDelayed(seedResetRunnable, delay);
    }

    private void refreshIdleKeepMessage() {
        if (state == WITHERED || state == DONE) scheduleSeedReset();
        String msg = statusText.getText().toString();
        String time = timerText.getText().toString();
        refreshIdle();
        statusText.setText(msg);
        timerText.setText(time);
    }

    private String prependHistory(String line, long eventMs) {
        String stamp = new SimpleDateFormat("dd MMM, hh:mm a", Locale.US)
                .format(new Date(eventMs));
        String old = prefs.getString("history", "");
        String[] lines = old.isEmpty() ? new String[0] : old.split("\n");
        StringBuilder sb = new StringBuilder(stamp + " - " + line);
        for (int i = 0; i < Math.min(lines.length, 9); i++) {
            sb.append("\n").append(lines[i]);
        }
        return sb.toString();
    }

    // ---- v10 helpers: sheets, presets, controls, haptics ----
    private void haptic(View v) {
        try { v.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP); }
        catch (Exception ignored) { }
    }

    /** Bottom sheet with scrim fade + spring slide-up. Returns dialog. */
    private AlertDialog bottomSheet(String title, LinearLayout content) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setBackground(Ui.rounded(Ui.BG, 28, this));
        wrap.setPadding(dp(20), dp(14), dp(20), dp(22));
        View handle = new View(this);
        handle.setBackground(Ui.rounded(Ui.BORDER, 4, this));
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(dp(48), dp(5));
        hLp.gravity = Gravity.CENTER_HORIZONTAL; hLp.setMargins(0, 0, 0, dp(12));
        wrap.addView(handle, hLp);
        wrap.addView(leftLabel(title, 23, Ui.TEXT, true));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(content);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (int) (getResources().getDisplayMetrics().heightPixels * 0.62f)));
        wrap.addView(scroll);
        AlertDialog dialog = new AlertDialog.Builder(this).setView(wrap).create();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(
                    new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
            dialog.getWindow().setGravity(Gravity.BOTTOM);
            dialog.getWindow().setLayout(WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.WRAP_CONTENT);
            dialog.getWindow().setDimAmount(0.45f);
        }
        dialog.setOnShowListener(d -> {
            wrap.setTranslationY(dp(90)); wrap.setAlpha(0f);
            wrap.animate().translationY(0f).alpha(1f).setDuration(460)
                    .setInterpolator(new OvershootInterpolator(0.9f)).start();
        });
        dialog.show();
        return dialog;
    }

    private LinearLayout sheetRow(String icon, String title, String value, Runnable action) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(6), dp(14), dp(6), dp(14));
        TextView ic = label(icon, 20, Ui.PRIMARY, false);
        ic.setBackground(Ui.rounded(Ui.CHIP_BG, 16, this));
        ic.setLayoutParams(new LinearLayout.LayoutParams(dp(48), dp(48)));
        r.addView(ic);
        TextView t = leftLabel(title, 17, Ui.TEXT, false);
        t.setPadding(dp(14), 0, dp(8), 0);
        t.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(t);
        r.addView(label(value, 15, Ui.MUTED, false));
        if (action != null) r.setOnClickListener(v -> { haptic(v); action.run(); });
        pressEffect(r);
        return r;
    }

    private void showShieldSheet() {
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int count = BlockStore.blockedApps(this).size();
        int a11y = BlockStore.a11yState(this);
        boolean on = a11y == BlockStore.A11Y_RUNNING;
        content.addView(leftLabel("Live state of your shield", 14, Ui.MUTED, false));
        content.addView(sheetRow("\uD83D\uDEE1", "App blocking",
                on ? "On \u2713" : a11y == BlockStore.A11Y_ENABLED_NOT_RUNNING
                        ? "Not running" : "Off",
                this::openAccessibilitySettings));
        content.addView(sheetRow("\uD83D\uDEAB", "Apps blocked",
                count + (count == 1 ? " app" : " apps"), null));
        content.addView(sheetRow("\u23F3", "Time budgets", "None", null));
        content.addView(sheetRow("\uD83D\uDD12", "Strict mode",
                BlockStore.strictActive(this) ? "On" : "Off",
                () -> startActivity(new Intent(this, StrictActivity.class))));
        content.addView(leftLabel(on
                ? (count == 0
                        ? "Blocking is on, but no apps are chosen yet. "
                                + "Turn on a switch below to choose apps."
                        : "Your shield is ready. Blocked apps pause during "
                                + "focus and Strict Mode.")
                : a11y == BlockStore.A11Y_ENABLED_NOT_RUNNING
                ? "Focus Grove is switched on in Accessibility, but your "
                        + "phone has stopped the service, so nothing is "
                        + "blocked right now. Turn it off and on again in "
                        + "Accessibility Settings. On Oppo/ColorOS also "
                        + "allow autostart and set battery to unrestricted "
                        + "for Focus Grove."
                : "App boundaries are off. Turn on Accessibility for pause screens, "
                + "then choose apps to block.", 14, Ui.MUTED, false));
        Button preview = button("Preview the pause screen");
        Ui.stylePrimary(preview, this);
        preview.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(56)));
        preview.setOnClickListener(v -> {
            Intent i = new Intent(this, BlockActivity.class);
            i.putExtra(BlockActivity.EXTRA_PREVIEW, true);
            startActivity(i);
        });
        content.addView(preview);
        bottomSheet("What is being protected", content);
    }

    private void applyPreset(String name, String mode, int focus, int brk, int segments) {
        selectedMode = mode; planFocus = focus; planBreak = brk;
        pomodoroRounds = segments; selectedMinutes = focus;
        prefs.edit().putString("selectedMode", mode)
                .putInt("selectedMinutes", focus)
                .putInt("planFocus", focus).putInt("planBreak", brk)
                .putInt("pomodoroRounds", segments)
                .putBoolean("planSegmented", segments > 1).apply();
        refreshModeChips(); refreshIdle();
        toast(name + " ready");
    }

    private void showPresetsSheet() {
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.addView(leftLabel("Pick a rhythm for this session.", 14, Ui.MUTED, false));
        final AlertDialog[] holder = new AlertDialog[1];
        Object[][] presets = {
                {"\uD83C\uDF45", "Classic Pomodoro", "25 focus \u00B7 5 break \u00B7 4 rounds", "Pomodoro", 25, 5, 4},
                {"\uD83C\uDF0A", "Deep Work", "50 focus \u00B7 10 break \u00B7 3 rounds", "Deep Work", 50, 10, 3},
                {"\u26A1", "Sprint", "15 focus \u00B7 3 break \u00B7 6 rounds", "Sprint", 15, 3, 6},
                {"\uD83E\uDDD8", "Flow State", "90 focus \u00B7 20 break \u00B7 2 rounds", "Flow State", 90, 20, 2},
        };
        for (Object[] pr : presets) {
            final String name = (String) pr[1], mode = (String) pr[3];
            final int f = (Integer) pr[4], br = (Integer) pr[5], seg = (Integer) pr[6];
            content.addView(sheetRow((String) pr[0], name + "\n" + pr[2], "\u203A", () -> {
                // Flow preset runs segmented countdown; keep mode label Flow State
                // but planSegmented makes rounds work. Count-up only when user
                // picks Flow State chip directly (segments reset there).
                applyPreset(name, mode, f, br, seg);
                if (holder[0] != null) holder[0].dismiss();
            }));
        }
        content.addView(sheetRow("\u2699", "Custom plan\nYour focus, break and rounds", "\u203A",
                () -> { if (holder[0] != null) holder[0].dismiss(); showCustomPlan(); }));
        holder[0] = bottomSheet("Focus presets", content);
    }

    private void showCustomPlan() {
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        final int[] vals = {planFocus, planBreak, pomodoroRounds};
        String[] names = {"Focus minutes", "Break minutes", "Rounds"};
        int[] mins = {5, 1, 1}, maxs = {180, 60, 12}, steps = {5, 1, 1};
        final TextView[] valueTexts = new TextView[3];
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            content.addView(leftLabel(names[i], 16, Ui.TEXT, true));
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            Button minus = button("\u2212");
            Button plus = button("+");
            valueTexts[i] = label(String.valueOf(vals[i]), 22, Ui.TEXT, true);
            valueTexts[i].setLayoutParams(new LinearLayout.LayoutParams(0, dp(52), 1f));
            minus.setLayoutParams(new LinearLayout.LayoutParams(dp(64), dp(52)));
            plus.setLayoutParams(new LinearLayout.LayoutParams(dp(64), dp(52)));
            minus.setOnClickListener(v -> {
                vals[idx] = Math.max(mins[idx], vals[idx] - steps[idx]);
                valueTexts[idx].setText(String.valueOf(vals[idx])); haptic(v);
            });
            plus.setOnClickListener(v -> {
                vals[idx] = Math.min(maxs[idx], vals[idx] + steps[idx]);
                valueTexts[idx].setText(String.valueOf(vals[idx])); haptic(v);
            });
            row.addView(minus); row.addView(valueTexts[i]); row.addView(plus);
            content.addView(row);
        }
        Button save = button("Save custom plan");
        Ui.stylePrimary(save, this);
        save.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(58)));
        final AlertDialog[] holder = new AlertDialog[1];
        save.setOnClickListener(v -> {
            applyPreset("Custom plan", "Pomodoro", vals[0], vals[1], vals[2]);
            if (holder[0] != null) holder[0].dismiss();
        });
        content.addView(save);
        holder[0] = bottomSheet("Custom plan", content);
    }

    private void showEditProfileSheet() {
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        final EditText input = new EditText(this);
        input.setText(prefs.getString("userName", "Your name"));
        input.setSingleLine(true);
        input.setTextColor(Ui.TEXT);
        input.setHint("Your name");
        content.addView(leftLabel("Name", 15, Ui.MUTED, true));
        content.addView(input);
        content.addView(leftLabel("Avatar color", 15, Ui.MUTED, true));
        int[] colors = {0xFFF3E2B8, 0xFFBBDEFB, 0xFFC8E6C9, 0xFFF8BBD0, 0xFFE1BEE7};
        String[] names = {"Cream", "Sky", "Mint", "Rose", "Lilac"};
        final int[] chosen = {prefs.getInt("avatarColor", 0)};
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        final Button[] btns = new Button[colors.length];
        for (int i = 0; i < colors.length; i++) {
            final int idx = i;
            Button b = button(i == chosen[0] ? "\u2713" : "");
            b.setBackground(Ui.rounded(colors[i], 28, this));
            b.setTextColor(Ui.TEXT);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(42), 1f);
            lp.setMargins(dp(4), dp(6), dp(4), dp(6));
            b.setLayoutParams(lp);
            b.setContentDescription(names[i]);
            b.setOnClickListener(v -> {
                chosen[0] = idx; haptic(v);
                for (int j = 0; j < btns.length; j++) btns[j].setText(j == idx ? "\u2713" : "");
            });
            btns[i] = b; row.addView(b);
        }
        content.addView(row);
        Button save = button("Save profile");
        Ui.stylePrimary(save, this);
        save.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(58)));
        final AlertDialog[] holder = new AlertDialog[1];
        save.setOnClickListener(v -> {
            String name = input.getText().toString().trim();
            if (name.isEmpty()) name = "Your name";
            if (name.length() > 24) name = name.substring(0, 24).trim();
            prefs.edit().putString("userName", name)
                    .putInt("avatarColor", chosen[0]).apply();
            refreshGreeting(); refreshYou();
            if (holder[0] != null) holder[0].dismiss();
            toast("Profile saved");
        });
        content.addView(save);
        holder[0] = bottomSheet("Edit profile", content);
    }

    private void togglePlayPause() {
        haptic(playPauseButton);
        if (state != RUNNING) { maybeStartSession(); return; }
        if (!paused) {
            paused = true; pauseStartMs = System.currentTimeMillis();
            // Freeze the tree at exactly its current on-screen size.
            pausedGrowth = tree != null ? tree.freeze() : -1f;
            handler.removeCallbacks(ticker);
            playPauseButton.setText("Start");
            statusText.setText("Paused. Your tree is waiting for you.");
            saveSessionState();
            updatePhaseLabel();
            renderSessionClock();
        } else {
            long shift = System.currentTimeMillis() - pauseStartMs;
            endTimeMs += shift; startTimeMs += shift;
            paused = false; pauseStartMs = 0; pausedGrowth = -1f;
            if (tree != null) tree.unfreeze(); // grow on from here
            playPauseButton.setText("Pause");
            saveSessionState(); setupRunningUi();
            handler.removeCallbacks(ticker); handler.post(ticker);
        }
    }

    private void adjustRunning(int deltaMin) {
        if (state != RUNNING) { adjustSelection(deltaMin > 0 ? 1 : -1); return; }
        long delta = deltaMin * 60000L;
        long base = paused && pauseStartMs > 0 ? pauseStartMs
                : System.currentTimeMillis();
        if ("Flow State".equals(currentMode) && "focus".equals(phase)
                && !isSegmented()) {
            startTimeMs = Math.min(base, startTimeMs - delta);
        } else {
            endTimeMs = Math.max(base + 1000, endTimeMs + delta);
            totalMs = Math.max(60000L, totalMs + delta);
        }
        if (paused) pausedGrowth = -1f; // size follows new length
        saveSessionState(); tick(); // render re-freezes + persists
        toast((deltaMin > 0 ? "+" : "") + deltaMin + " min");
    }

    private void resetSession() {
        if (state != RUNNING) { refreshIdle(); return; }
        new AlertDialog.Builder(this)
                .setTitle("Reset session?")
                .setMessage("This session will end without saving. Your tree will not wither.")
                .setNegativeButton("Keep going", null)
                .setPositiveButton("Reset", (d, w) -> {
                    endCommon(IDLE);
                    if (tree != null) tree.plantSeed();
                    refreshIdle();
                    statusText.setText("Session reset. Plant a new seed when ready.");
                }).show();
    }

    private void skipPhase() {
        if (state != RUNNING) return;
        haptic(playPauseButton);
        if ("break".equals(phase)) { skipBreak(); return; }
        if ("longbreak".equals(phase)) { finishLongBreak(); return; }
        if (isSegmented()) {
            // Skip to break/next round without recording partial round.
            if (round < roundsTotal) {
                phase = "break"; totalMs = planBreak * 60000L;
                endTimeMs = System.currentTimeMillis() + totalMs;
                saveSessionState(); setupRunningUi();
                handler.removeCallbacks(ticker); handler.post(ticker);
            } else {
                endPomodoroEarly();
            }
        } else if ("Flow State".equals(currentMode)) {
            finishFlow();
        } else {
            completeSession();
        }
    }

    private void updateTimerNotification() {
        // SessionService owns the ongoing notification (id 150) so it
        // stays correct in the background too.
        if (state == RUNNING && !SessionService.running)
            SessionService.sync(this);
    }

    private void refreshTodayRow() {
        if (todayStreakText == null) return;
        int[] ts = todayLogStats();
        int mins = ts[0], sess = ts[1];
        todayStreakText.setText("Day " + dayStreak());
        todayMinText.setText(mins + "m");
        todaySessText.setText(sess + " today");
    }

    private void refreshStats() {
        // Your Progress / Recent Sessions live on their own sub-pages
        // (opened from Performance) and read the same prefs/log.
        refreshCalendar();
        refreshHome();
        refreshYou();
        refreshTodayRow();
    }

    // ---- App blocking setup (v2) ----

    private void openAccessibilitySettings() {
        try {
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        } catch (Exception e) {
            startActivity(new Intent(Settings.ACTION_SETTINGS));
        }
    }

    private void refreshBlockSection() {
        int count = BlockStore.blockedApps(this).size();
        int a11y = BlockStore.a11yState(this);
        boolean running = a11y == BlockStore.A11Y_RUNNING;
        boolean strict = BlockStore.strictActive(this);
        if (shieldRulesText != null) {
            int n = count + (strict ? 1 : 0);
            shieldRulesText.setText("● " + n + (n == 1 ? " rule" : " rules"));
        }
        if (shieldStatusText != null) {
            shieldStatusText.setText(strict && running && count > 0
                    ? "Strict Mode is protecting your attention"
                    : strict
                    ? "Strict Mode is ON but NOT protecting you"
                    : running && count > 0
                    ? "Your shield is ready"
                    : running
                    ? "Blocking is on — choose apps to block"
                    : a11y == BlockStore.A11Y_ENABLED_NOT_RUNNING
                    ? "Blocking is not running"
                    : "App boundaries are paused");
        }
        // Settings button + guidance stay visible until the service
        // is really running (not merely switched on in Settings).
        if (shieldA11yButton != null)
            shieldA11yButton.setVisibility(running ? View.GONE : View.VISIBLE);
        if (shieldHintText != null) {
            shieldHintText.setVisibility(running ? View.GONE : View.VISIBLE);
            shieldHintText.setText(
                    a11y == BlockStore.A11Y_ENABLED_NOT_RUNNING
                    ? "Focus Grove is on in Accessibility, but your phone "
                            + "stopped the service, so apps are NOT blocked. "
                            + "Tap above, turn Focus Grove off and on again. "
                            + "On Oppo/ColorOS also allow autostart and set "
                            + "battery to unrestricted for Focus Grove."
                    : "In Settings: Accessibility > Installed apps > Focus Grove > turn On. "
                            + "Focus Grove only checks which app is open — it cannot read your "
                            + "screen or anything you type. Blocking works offline.");
        }
        if (blockStatusText == null) return;
        String apps = count + (count == 1 ? " app" : " apps") + " chosen to block";
        blockStatusText.setTextColor(running && count > 0 ? Ui.GREEN : Ui.MUTED);
        if (running && count > 0) {
            blockStatusText.setText("✓ Blocking is ON   •   " + apps
                    + (BlockStore.blockingActive(this)
                            ? "\nActive right now."
                            : "\nStarts with your focus session or Strict Mode."));
        } else if (running) {
            blockStatusText.setText("Blocking is ready, but no apps are chosen yet."
                    + "\nTurn on a switch below to block an app during focus.");
        } else if (a11y == BlockStore.A11Y_ENABLED_NOT_RUNNING) {
            blockStatusText.setText("⚠ Blocking: NOT RUNNING   •   " + apps
                    + "\nYour phone stopped the service. Turn Focus Grove "
                    + "off and on again in Accessibility Settings.");
        } else {
            blockStatusText.setText("Blocking: OFF   •   " + apps
                    + "\nTurn on Focus Grove in Accessibility Settings to block apps.");
        }
    }

    private void maybeStartSession() {
        int count = BlockStore.blockedApps(this).size();
        int a11y = BlockStore.a11yState(this);
        if (count > 0 && a11y != BlockStore.A11Y_RUNNING) {
            new AlertDialog.Builder(this)
                    .setTitle("App blocking is off")
                    .setMessage("You chose " + count + " app(s) to block, but "
                            + (a11y == BlockStore.A11Y_ENABLED_NOT_RUNNING
                                    ? "your phone has stopped the Focus Grove "
                                            + "accessibility service, so apps will "
                                            + "not be blocked in this session. Turn "
                                            + "Focus Grove off and on again in "
                                            + "Accessibility Settings."
                                    : "Focus Grove is not turned on in Accessibility "
                                            + "Settings, so apps will not be blocked "
                                            + "in this session."))
                    .setNegativeButton("Cancel", null)
                    .setNeutralButton("Open Settings", (d, w) -> openAccessibilitySettings())
                    .setPositiveButton("Start Without Blocking", (d, w) -> startSession())
                    .show();
        } else {
            startSession();
        }
    }


    // ---- Screen Time (v3) ----
    // Read on-device only via UsageStatsManager, shown in memory.
    // Nothing is stored or transmitted (no INTERNET permission).

    private boolean usageAccessGranted() {
        AppOpsManager ops = (AppOpsManager) getSystemService(Context.APP_OPS_SERVICE);
        if (ops == null) return false;
        int mode = ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                android.os.Process.myUid(), getPackageName());
        return mode == AppOpsManager.MODE_ALLOWED;
    }

    private String fmtDuration(long ms) {
        long minutes = ms / 60000L;
        if (minutes < 60) return minutes + " min";
        return (minutes / 60) + " h " + (minutes % 60) + " min";
    }

    private long lastScreenTimeMs = 0;
    private boolean screenTimeLoadedOnce = false;

    private void refreshScreenTime() {
        if (screenTimeText == null || screenTimeLayout == null) return;
        long nowMs = System.currentTimeMillis();
        // UsageStats query is the priciest call in the app: cache for 60 s.
        if (nowMs - lastScreenTimeMs < 60000L && screenTimeLayout.getChildCount() > 0) return;
        lastScreenTimeMs = nowMs;
        screenTimeLoadedOnce = true;
        screenTimeLayout.removeAllViews();
        if (!usageAccessGranted()) {
            screenTimeText.setText("Usage access is not allowed yet.");
            TextView empty = label(
                    "Tap the button below and allow Usage access for Focus Grove "
                    + "to see today's screen time here.",
                    14, Ui.MUTED, false);
            empty.setPadding(0, 0, 0, dp(8));
            screenTimeLayout.addView(empty);
            return;
        }
        UsageStatsManager usm =
                (UsageStatsManager) getSystemService(Context.USAGE_STATS_SERVICE);
        if (usm == null) {
            screenTimeText.setText("Screen time is not available on this phone.");
            return;
        }
        Calendar midnight = Calendar.getInstance();
        midnight.set(Calendar.HOUR_OF_DAY, 0);
        midnight.set(Calendar.MINUTE, 0);
        midnight.set(Calendar.SECOND, 0);
        midnight.set(Calendar.MILLISECOND, 0);
        long now = System.currentTimeMillis();
        List<UsageStats> stats = usm.queryUsageStats(
                UsageStatsManager.INTERVAL_DAILY, midnight.getTimeInMillis(), now);
        Map<String, Long> byPackage = new HashMap<String, Long>();
        if (stats != null) {
            for (UsageStats u : stats) {
                long fg = u.getTotalTimeInForeground();
                if (fg < 60000L) continue; // under a minute: skip noise
                String pkg = u.getPackageName();
                // Only real launchable apps, not system surfaces.
                if (getPackageManager().getLaunchIntentForPackage(pkg) == null) continue;
                Long cur = byPackage.get(pkg);
                byPackage.put(pkg, (cur == null ? 0 : cur) + fg);
            }
        }
        if (byPackage.isEmpty()) {
            screenTimeText.setText("No app usage recorded yet today.");
            return;
        }
        List<Map.Entry<String, Long>> sorted =
                new ArrayList<Map.Entry<String, Long>>(byPackage.entrySet());
        java.util.Collections.sort(sorted,
                (a, b) -> Long.compare(b.getValue(), a.getValue()));
        long total = 0;
        for (Map.Entry<String, Long> e : sorted) total += e.getValue();
        screenTimeText.setText("Total today: " + fmtDuration(total));

        long max = sorted.get(0).getValue();
        int shown = 0;
        for (Map.Entry<String, Long> e : sorted) {
            if (shown++ >= 8) break;
            String appLabel = e.getKey();
            try {
                appLabel = getPackageManager().getApplicationLabel(
                        getPackageManager().getApplicationInfo(e.getKey(), 0)).toString();
            } catch (Exception ignored) {
                // Fall back to package name.
            }
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView name = label(appLabel, 15, Ui.TEXT, false);
            name.setGravity(Gravity.START);
            name.setSingleLine(true);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            name.setLayoutParams(new LinearLayout.LayoutParams(0, dp(30), 1.4f));
            TextView time = label(fmtDuration(e.getValue()), 15,
                    Ui.MUTED, true);
            time.setGravity(Gravity.END);
            time.setLayoutParams(new LinearLayout.LayoutParams(0, dp(30), 1f));
            row.addView(name);
            row.addView(time);
            screenTimeLayout.addView(row);

            // Simple bar proportional to the most-used app.
            LinearLayout barRow = new LinearLayout(this);
            barRow.setOrientation(LinearLayout.HORIZONTAL);
            View bar = new View(this);
            Ui.roundView(bar, this, Ui.GREEN, 6);
            float frac = max > 0 ? (float) e.getValue() / (float) max : 0f;
            bar.setLayoutParams(new LinearLayout.LayoutParams(0, dp(10), Math.max(0.02f, frac)));
            View spacer = new View(this);
            spacer.setLayoutParams(new LinearLayout.LayoutParams(0, dp(10), 1f - frac));
            barRow.addView(bar);
            barRow.addView(spacer);
            LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(10));
            barLp.setMargins(0, dp(2), 0, dp(8));
            barRow.setLayoutParams(barLp);
            screenTimeLayout.addView(barRow);
        }
    }

    // ---- Session log + calendar + attendance (v2) ----
    // Log line: epochMs|minutes|grown-or-withered|coins|subject|mode
    // (v2 lines have only the first 4 fields; newest last, cap 1000)

    private void appendSessionLog(int minutes, boolean grown, int coins,
                                  long eventMs) {
        String subject = currentSubject.replace("|", " ").replace("\n", " ");
        String line = eventMs + "|" + minutes + "|"
                + (grown ? "grown" : "withered") + "|" + coins
                + "|" + subject + "|" + currentMode
                + "|" + Premium.normalizeTree(prefs.getString("treeStyle", "Oak"));
        String old = prefs.getString("sessionLog", "");
        List<String> lines = new ArrayList<String>();
        if (!old.isEmpty()) {
            for (String l : old.split("\n")) if (!l.trim().isEmpty()) lines.add(l);
        }
        lines.add(line);
        while (lines.size() > 1000) lines.remove(0);
        StringBuilder sb = new StringBuilder();
        for (String l : lines) {
            if (sb.length() > 0) sb.append("\n");
            sb.append(l);
        }
        prefs.edit().putString("sessionLog", sb.toString()).commit();
    }

    private static class LogEntry {
        long epoch; int minutes; boolean grown; int coins;
        String subject = "General"; String mode = "Focus";
    }

    private Map<String, List<LogEntry>> logByDay() {
        Map<String, List<LogEntry>> map = new HashMap<String, List<LogEntry>>();
        String log = prefs.getString("sessionLog", "");
        if (log.isEmpty()) return map;
        SimpleDateFormat keyFmt = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        for (String l : log.split("\n")) {
            String[] p = l.split("\\|");
            if (p.length < 4) continue;
            try {
                LogEntry e = new LogEntry();
                e.epoch = Long.parseLong(p[0]);
                e.minutes = Integer.parseInt(p[1]);
                e.grown = "grown".equals(p[2]);
                e.coins = Integer.parseInt(p[3]);
                if (p.length > 4 && !p[4].trim().isEmpty()) e.subject = p[4].trim();
                if (p.length > 5 && !p[5].trim().isEmpty()) e.mode = p[5].trim();
                String key = keyFmt.format(new Date(e.epoch));
                List<LogEntry> list = map.get(key);
                if (list == null) { list = new ArrayList<LogEntry>(); map.put(key, list); }
                list.add(e);
            } catch (NumberFormatException ignored) {
                // Skip malformed lines; never crash the calendar.
            }
        }
        return map;
    }

    private Map<String, String> attendanceOverrides() {
        Map<String, String> map = new HashMap<String, String>();
        java.util.Set<String> set = prefs.getStringSet("attendanceOverrides", null);
        if (set != null) {
            for (String s : set) {
                int i = s.indexOf('=');
                if (i > 0) map.put(s.substring(0, i), s.substring(i + 1));
            }
        }
        return map;
    }

    private void setAttendance(String value) {
        if (selectedDayKey == null) return;
        Map<String, String> map = attendanceOverrides();
        if (value == null) map.remove(selectedDayKey); // back to automatic
        else map.put(selectedDayKey, value);
        java.util.Set<String> set = new java.util.HashSet<String>();
        for (Map.Entry<String, String> e : map.entrySet()) {
            set.add(e.getKey() + "=" + e.getValue());
        }
        prefs.edit().putStringSet("attendanceOverrides", set).apply();
        refreshCalendar();
    }

    /**
     * Effective attendance for a day: manual override wins; otherwise a day
     * with a completed session is Present, a past day (since the first logged
     * session) with none is Absent, today/future without one is pending.
     * Returns "P", "A", or null for pending/none.
     */
    private String effectiveAttendance(String dayKey, int grownCount,
                                       Map<String, String> overrides,
                                       String todayKey, String firstLogDayKey) {
        // Fully automatic: a completed session marks the day, nothing manual.
        if (grownCount > 0) return "P";
        if (dayKey.compareTo(todayKey) < 0
                && firstLogDayKey != null
                && dayKey.compareTo(firstLogDayKey) >= 0) {
            return "A";
        }
        return null;
    }

    private void refreshCalendar() {
        if (calGrid == null || calMonth == null) return;
        SimpleDateFormat keyFmt = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        String todayKey = keyFmt.format(new Date());
        if (selectedDayKey == null) selectedDayKey = todayKey;

        Map<String, List<LogEntry>> byDay = logByDay();
        Map<String, String> overrides = attendanceOverrides();
        String firstLogDayKey = null;
        for (String k : byDay.keySet()) {
            if (firstLogDayKey == null || k.compareTo(firstLogDayKey) < 0) firstLogDayKey = k;
        }

        calTitle.setText(new SimpleDateFormat("MMMM yyyy", Locale.US)
                .format(calMonth.getTime()));
        calGrid.removeAllViews();

        // Weekday header, Sunday first.
        String[] weekdays = {"Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"};
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        for (String wd : weekdays) {
            TextView t = label(wd, 11, Ui.MUTED, true);
            t.setLayoutParams(new LinearLayout.LayoutParams(0, dp(22), 1f));
            header.addView(t);
        }
        calGrid.addView(header);

        Calendar first = (Calendar) calMonth.clone();
        first.set(Calendar.DAY_OF_MONTH, 1);
        int leadingBlanks = first.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY;
        int daysInMonth = first.getActualMaximum(Calendar.DAY_OF_MONTH);

        int presentDays = 0, absentDays = 0, monthMinutes = 0, monthTrees = 0;
        LinearLayout row = null;
        int cellIndex = 0;
        for (int i = 0; i < leadingBlanks + daysInMonth; i++) {
            if (cellIndex % 7 == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                calGrid.addView(row);
            }
            cellIndex++;
            TextView cell = new TextView(this);
            cell.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams cellLp =
                    new LinearLayout.LayoutParams(0, dp(42), 1f);
            cellLp.setMargins(dp(1), dp(1), dp(1), dp(1));
            cell.setLayoutParams(cellLp);
            if (i < leadingBlanks) {
                cell.setText("");
                row.addView(cell);
                continue;
            }
            final int day = i - leadingBlanks + 1;
            Calendar dayCal = (Calendar) first.clone();
            dayCal.set(Calendar.DAY_OF_MONTH, day);
            final String dayKey = keyFmt.format(dayCal.getTime());
            List<LogEntry> entries = byDay.get(dayKey);
            int grown = 0, minutes = 0;
            if (entries != null) {
                for (LogEntry e : entries) {
                    if (e.grown) { grown++; minutes += e.minutes; }
                }
            }
            monthTrees += grown;
            monthMinutes += minutes;
            String att = effectiveAttendance(dayKey, grown, overrides, todayKey, firstLogDayKey);
            if ("P".equals(att)) presentDays++;
            else if ("A".equals(att)) absentDays++;

            StringBuilder txt = new StringBuilder(String.valueOf(day));
            if (grown > 0) txt.append("\n\u25CF");
            else if ("A".equals(att)) txt.append("\n\u00B7");
            else if (dayKey.equals(todayKey)) txt.append("\n\u25CF");
            cell.setText(txt.toString());
            cell.setTextSize(12.5f);
            cell.setLineSpacing(0f, 0.95f);
            boolean isToday = dayKey.equals(todayKey);
            boolean isSelected = dayKey.equals(selectedDayKey);
            cell.setTypeface(cell.getTypeface(),
                    (isToday || isSelected) ? android.graphics.Typeface.BOLD
                            : android.graphics.Typeface.NORMAL);
            cell.setTextColor("A".equals(att) ? Ui.RED : Ui.TEXT);
            int bg = Color.TRANSPARENT;
            if ("P".equals(att)) bg = Ui.CHIP_SEL;
            else if ("A".equals(att)) bg = Ui.dark ? 0xFF5A2A2A : 0xFFFFCDD2;
            else if (isToday) bg = Ui.CHIP_SEL;
            if (isSelected) bg = Ui.CHIP_SEL;
            if (bg != Color.TRANSPARENT) Ui.roundView(cell, this, bg, 14);
            else if (isToday) Ui.roundView(cell, this, Ui.CHIP_SEL, 14);
            cell.setOnClickListener(v -> {
                selectedDayKey = dayKey;
                refreshCalendar();
            });
            row.addView(cell);
        }
        // Pad the last row so cells keep equal width.
        while (row != null && row.getChildCount() < 7) {
            TextView blank = new TextView(this);
            blank.setLayoutParams(new LinearLayout.LayoutParams(0, dp(42), 1f));
            row.addView(blank);
        }

        calSummary.setText("Present: " + presentDays + " days   \u2022   Absent: "
                + absentDays + " days\nFocus: " + monthMinutes
                + " min   \u2022   Trees grown: " + monthTrees);

        // Selected-day detail.
        List<LogEntry> sel = byDay.get(selectedDayKey);
        int selGrown = 0, selMinutes = 0;
        if (sel != null) for (LogEntry e : sel) if (e.grown) {
            selGrown++; selMinutes += e.minutes;
        }
        String selAtt = effectiveAttendance(selectedDayKey, selGrown,
                overrides, todayKey, firstLogDayKey);
        StringBuilder detail = new StringBuilder();
        try {
            Date selDate = keyFmt.parse(selectedDayKey);
            detail.append(new SimpleDateFormat("EEE, dd MMM yyyy", Locale.US).format(selDate));
        } catch (Exception e) {
            detail.append(selectedDayKey);
        }
        detail.append("\n").append("P".equals(selAtt) ? "Present"
                : "A".equals(selAtt) ? "Absent" : "No record yet")
                .append("  \u2022  ").append(selMinutes).append(" min  \u2022  ")
                .append(selGrown).append(selGrown == 1 ? " tree" : " trees");
        if (sel == null || sel.isEmpty()) {
            detail.append("\nNo focus sessions this day.");
        } else {
            SimpleDateFormat timeFmt = new SimpleDateFormat("hh:mm a", Locale.US);
            for (LogEntry e : sel) {
                detail.append("\n").append(timeFmt.format(new Date(e.epoch)))
                        .append(" — ").append(e.subject).append(" • ").append(e.mode)
                        .append(" — ").append(e.minutes).append(" min — ")
                        .append(e.grown ? "completed, tree grown (+" + e.coins + " coins)"
                                : "gave up, tree withered");
            }
        }
        calDetail.setText(detail.toString());
    }


    /**
     * Split-flap flip clock (original Canvas drawing, no libraries).
     * Each digit sits on its own card split across the middle; when a
     * digit changes, the top flap folds down to reveal the new digit.
     * Lightweight: only animates for ~350 ms after a digit changes.
     */
    static class FlipClockView extends View {
        private String text = "00:00";
        private String prevText = "00:00";
        private String face = "Flip";
        void setFace(String f) { face = f == null ? "Flip" : f; invalidate(); }
        private long animStartMs = 0;
        private static final long ANIM_MS = 520;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint.FontMetrics fm = new Paint.FontMetrics();
        private static final String[] DIGITS =
                {"0", "1", "2", "3", "4", "5", "6", "7", "8", "9", "-", ":"};
        private static final android.graphics.Typeface BOLD =
                android.graphics.Typeface.create(
                        android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        private static int cardDark() { return Ui.darken(Ui.CARD_ALT, Ui.dark ? 0.92f : 0.94f); }
        private static int cardTop() { return Ui.CARD_ALT; }
        private static int cardFlap() { return Ui.CARD; }
        private static int splitColor() { return Ui.BORDER; }
        private boolean framePosted = false;
        private final Choreographer.FrameCallback frameCb =
                new Choreographer.FrameCallback() {
            @Override public void doFrame(long frameTimeNanos) {
                framePosted = false;
                invalidate();
                if (SystemClock.uptimeMillis() - animStartMs < ANIM_MS + 160) {
                    postFrame();
                }
            }
        };
        private void postFrame() {
            if (framePosted) return;
            framePosted = true;
            Choreographer.getInstance().postFrameCallback(frameCb);
        }
        private static float easeInOutCubic(float t) {
            t = Math.max(0f, Math.min(1f, t));
            return t < 0.5f ? 4f * t * t * t
                    : 1f - (float) Math.pow(-2f * t + 2f, 3) / 2f;
        }

        FlipClockView(Context c) { super(c); setLayerType(View.LAYER_TYPE_HARDWARE, null); }

        void setText(String newText) {
            if (newText == null || newText.equals(text)) return;
            // Only animate when the shape is the same (same length/colons);
            // a shape change (e.g. 59:59 -> 1:00:00) just swaps instantly.
            boolean sameShape = newText.length() == text.length();
            prevText = sameShape ? text : newText;
            text = newText;
            if (sameShape) {
                animStartMs = SystemClock.uptimeMillis();
                postFrame();
            }
            invalidate();
        }

        String getText() { return text; }

        private static String digitString(char ch) {
            if (ch >= '0' && ch <= '9') return DIGITS[ch - '0'];
            return ch == '-' ? DIGITS[10] : DIGITS[11];
        }

        @Override
        protected void onDetachedFromWindow() {
            Choreographer.getInstance().removeFrameCallback(frameCb);
            framePosted = false;
            super.onDetachedFromWindow();
        }

        private void drawDigit(Canvas canvas, String digit, float cx, float cy,
                               float cardW, float cardH, float textSize) {
            paint.setColor(Ui.TEXT);
            paint.setTextSize(textSize);
            paint.setTypeface(BOLD);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.getFontMetrics(fm);
            float baseline = cy - (fm.ascent + fm.descent) / 2f;
            canvas.drawText(digit, cx, baseline, paint);
        }


        private int parseSeconds() {
            try {
                String[] parts = text.replace("-", "0").split(":");
                int sec = 0;
                for (String part : parts) sec = sec * 60 + Integer.parseInt(part.trim());
                return sec;
            } catch (Exception e) { return 0; }
        }

        private void drawAltFace(Canvas canvas, float w, float h) {
            float density = getResources().getDisplayMetrics().density;
            float cx = w / 2f, cy = h / 2f;
            int secs = parseSeconds();
            paint.setStyle(Paint.Style.FILL);
            if ("Minimal".equals(face) || "Serif".equals(face)) {
                paint.setColor(Ui.TEXT);
                paint.setTextAlign(Paint.Align.CENTER);
                paint.setTypeface("Serif".equals(face)
                        ? android.graphics.Typeface.create(android.graphics.Typeface.SERIF,
                                android.graphics.Typeface.BOLD)
                        : android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT,
                                android.graphics.Typeface.NORMAL));
                paint.setTextSize(Math.min(h * 0.52f, w * 0.20f));
                paint.getFontMetrics(fm);
                canvas.drawText(text, cx, cy - (fm.ascent + fm.descent) / 2f, paint);
                if ("Minimal".equals(face)) {
                    paint.setColor(Ui.PRIMARY);
                    canvas.drawRoundRect(cx - 26 * density, cy + h * 0.30f,
                            cx + 26 * density, cy + h * 0.30f + 4 * density,
                            2 * density, 2 * density, paint);
                }
                return;
            }
            if ("Segments".equals(face)) {
                // 7-segment style digits drawn from segment bars.
                String t = text;
                float segW = Math.min(w / (t.length() * 1.25f), h * 0.34f);
                float segH = segW * 1.8f, gap = segW * 0.28f, th = Math.max(3f, segW * 0.16f);
                float totalW = 0;
                for (int i = 0; i < t.length(); i++)
                    totalW += (t.charAt(i) == ':' ? segW * 0.45f : segW) + gap;
                float x = cx - totalW / 2f, top = cy - segH / 2f;
                int[][] segs = {{1,1,1,1,1,1,0},{0,1,1,0,0,0,0},{1,1,0,1,1,0,1},
                        {1,1,1,1,0,0,1},{0,1,1,0,0,1,1},{1,0,1,1,0,1,1},
                        {1,0,1,1,1,1,1},{1,1,1,0,0,0,0},{1,1,1,1,1,1,1},
                        {1,1,1,1,0,1,1}};
                for (int i = 0; i < t.length(); i++) {
                    char ch = t.charAt(i);
                    if (ch == ':') {
                        paint.setColor(Ui.PRIMARY);
                        canvas.drawCircle(x + segW * 0.22f, cy - segH * 0.22f, th * 0.7f, paint);
                        canvas.drawCircle(x + segW * 0.22f, cy + segH * 0.22f, th * 0.7f, paint);
                        x += segW * 0.45f + gap; continue;
                    }
                    int d = ch >= '0' && ch <= '9' ? ch - '0' : -1;
                    float[][] rects = {
                        {x, top, x + segW, top + th},
                        {x + segW - th, top, x + segW, top + segH / 2f},
                        {x + segW - th, cy, x + segW, top + segH},
                        {x, top + segH - th, x + segW, top + segH},
                        {x, cy, x + th, top + segH},
                        {x, top, x + th, top + segH / 2f},
                        {x, cy - th / 2f, x + segW, cy + th / 2f}};
                    for (int sg = 0; sg < 7; sg++) {
                        boolean lit = d >= 0 && segs[d][sg] == 1;
                        paint.setColor(lit ? Ui.PRIMARY : Ui.BORDER);
                        paint.setAlpha(lit ? 255 : 90);
                        canvas.drawRoundRect(rects[sg][0], rects[sg][1], rects[sg][2],
                                rects[sg][3], th / 2f, th / 2f, paint);
                    }
                    paint.setAlpha(255);
                    x += segW + gap;
                }
                return;
            }
            // Retro dial / Analog hands
            float r = Math.min(w, h) * 0.46f;
            paint.setColor(Ui.CARD);
            canvas.drawCircle(cx, cy, r, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(3f * density);
            paint.setColor(Ui.BORDER);
            canvas.drawCircle(cx, cy, r, paint);
            for (int i = 0; i < 60; i++) {
                double a = i * Math.PI / 30.0;
                float inner = r * (i % 5 == 0 ? 0.84f : 0.92f);
                paint.setStrokeWidth((i % 5 == 0 ? 3f : 1.5f) * density);
                paint.setColor(i % 5 == 0 ? Ui.MUTED : Ui.BORDER);
                canvas.drawLine(cx + (float) Math.sin(a) * inner,
                        cy - (float) Math.cos(a) * inner,
                        cx + (float) Math.sin(a) * r * 0.96f,
                        cy - (float) Math.cos(a) * r * 0.96f, paint);
            }
            if ("Retro".equals(face)) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(7f * density);
                paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setColor(Ui.PRIMARY);
                float sweep = (secs % 3600) / 3600f * 360f;
                canvas.drawArc(cx - r * 0.72f, cy - r * 0.72f, cx + r * 0.72f,
                        cy + r * 0.72f, -90f, sweep, false, paint);
                paint.setStrokeCap(Paint.Cap.BUTT);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(Ui.TEXT);
                paint.setTextAlign(Paint.Align.CENTER);
                paint.setTypeface(BOLD);
                paint.setTextSize(r * 0.42f);
                paint.getFontMetrics(fm);
                canvas.drawText(text, cx, cy - (fm.ascent + fm.descent) / 2f, paint);
            } else { // Analog
                double minA = (secs % 3600) / 3600.0 * 2 * Math.PI;
                double secA = (secs % 60) / 60.0 * 2 * Math.PI;
                paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setColor(Ui.TEXT); paint.setStrokeWidth(6f * density);
                canvas.drawLine(cx, cy, cx + (float) Math.sin(minA) * r * 0.58f,
                        cy - (float) Math.cos(minA) * r * 0.58f, paint);
                paint.setColor(Ui.PRIMARY); paint.setStrokeWidth(3f * density);
                canvas.drawLine(cx, cy, cx + (float) Math.sin(secA) * r * 0.80f,
                        cy - (float) Math.cos(secA) * r * 0.80f, paint);
                paint.setStrokeCap(Paint.Cap.BUTT);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(Ui.PRIMARY);
                canvas.drawCircle(cx, cy, 6f * density, paint);
                paint.setColor(Ui.MUTED);
                paint.setTextAlign(Paint.Align.CENTER);
                paint.setTypeface(BOLD);
                paint.setTextSize(r * 0.26f);
                canvas.drawText(text, cx, cy + r * 0.52f, paint);
            }
            paint.setStyle(Paint.Style.FILL);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            if (!"Flip".equals(face)) { drawAltFace(canvas, w, h); return; }
            int n = text.length();
            float density = getResources().getDisplayMetrics().density;
            float gap = 6f * density;
            float colonW = 16f * density;
            int digits = 0, colons = 0;
            for (int i = 0; i < n; i++) {
                if (text.charAt(i) == ':') colons++; else digits++;
            }
            float cardH = Math.min(h - 8f * density, 175f * density);
            float cardW = Math.min(cardH * 0.72f,
                    (w - colons * colonW - (n - 1) * gap) / Math.max(1, digits));
            float totalW = digits * cardW + colons * colonW + (n - 1) * gap;
            float x = (w - totalW) / 2f;
            float top = (h - cardH) / 2f;
            float cy = top + cardH / 2f;
            float radius = 16f * density;
            float textSize = cardH * 0.66f;
            long elapsed = SystemClock.uptimeMillis() - animStartMs;

            for (int i = 0; i < n; i++) {
                char ch = text.charAt(i);
                if (ch == ':') {
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(Ui.PRIMARY);
                    paint.setAlpha(200 + (int) (55f * (0.5f + 0.5f *
                            Math.sin(SystemClock.uptimeMillis() / 500.0))));
                    float cx = x + colonW / 2f;
                    float r = Math.max(3f, cardH * 0.045f);
                    canvas.drawCircle(cx, cy - cardH * 0.16f, r, paint);
                    canvas.drawCircle(cx, cy + cardH * 0.16f, r, paint);
                    paint.setAlpha(255);
                    x += colonW + gap;
                    continue;
                }
                String digit = digitString(ch);
                String prevDigit = i < prevText.length()
                        ? digitString(prevText.charAt(i)) : digit;
                // Rightmost digit flips first, tiny stagger leftwards.
                float rawPhase = (elapsed - (n - 1 - i) * 28L) / (float) ANIM_MS;
                float phase = easeInOutCubic(rawPhase);
                boolean changed = rawPhase < 1f && !digit.equals(prevDigit);
                float cx = x + cardW / 2f;

                // Card body with a slightly lighter top half.
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(cardDark());
                canvas.drawRoundRect(x, top, x + cardW, top + cardH, radius, radius, paint);
                paint.setColor(cardTop());
                canvas.save();
                canvas.clipRect(x, top, x + cardW, cy);
                canvas.drawRoundRect(x, top, x + cardW, top + cardH, radius, radius, paint);
                canvas.restore();

                if (!changed) {
                    drawDigit(canvas, digit, cx, cy, cardW, cardH, textSize);
                } else if (phase < 0.5f) {
                    // Top flap (old digit) folds down around the hinge:
                    // foreshortening = cos(angle), shading deepens as it
                    // turns away from the light, slight width pinch sells
                    // the perspective.
                    float f = phase * 2f; // 0..1
                    double ang = f * Math.PI / 2.0;
                    float squash = Math.max(0.015f, (float) Math.cos(ang));
                    float pinch = 1f - 0.05f * (float) Math.sin(ang);
                    canvas.save();
                    canvas.clipRect(x, cy, x + cardW, top + cardH);
                    drawDigit(canvas, prevDigit, cx, cy, cardW, cardH, textSize);
                    canvas.restore();
                    // Shadow the falling flap casts on the bottom half.
                    paint.setColor(0xFF000000);
                    paint.setAlpha((int) (70f * Math.sin(ang)));
                    canvas.drawRect(x, cy, x + cardW,
                            cy + cardH * 0.30f * (float) Math.sin(ang), paint);
                    paint.setAlpha(255);
                    canvas.save();
                    canvas.clipRect(x - cardW * 0.06f, top, x + cardW * 1.06f, cy);
                    canvas.scale(pinch, squash, cx, cy);
                    paint.setColor(cardFlap());
                    canvas.drawRect(x, top, x + cardW, cy, paint);
                    drawDigit(canvas, prevDigit, cx, cy, cardW, cardH, textSize);
                    paint.setColor(0xFF000000);
                    paint.setAlpha((int) (95f * Math.sin(ang)));
                    canvas.drawRect(x, top, x + cardW, cy, paint);
                    paint.setAlpha(255);
                    canvas.restore();
                } else {
                    // Bottom flap (new digit) unfolds toward the viewer:
                    // starts edge-on and dark, opens flat and bright.
                    float f = (phase - 0.5f) * 2f; // 0..1
                    double ang = (1f - f) * Math.PI / 2.0;
                    float squash = Math.max(0.015f, (float) Math.cos(ang));
                    float pinch = 1f - 0.05f * (float) Math.sin(ang);
                    canvas.save();
                    canvas.clipRect(x, top, x + cardW, cy);
                    drawDigit(canvas, digit, cx, cy, cardW, cardH, textSize);
                    canvas.restore();
                    canvas.save();
                    canvas.clipRect(x - cardW * 0.06f, cy, x + cardW * 1.06f, top + cardH);
                    canvas.scale(pinch, squash, cx, cy);
                    paint.setColor(cardDark());
                    canvas.drawRect(x, cy, x + cardW, top + cardH, paint);
                    drawDigit(canvas, digit, cx, cy, cardW, cardH, textSize);
                    paint.setColor(0xFF000000);
                    paint.setAlpha((int) (95f * Math.sin(ang)));
                    canvas.drawRect(x, cy, x + cardW, top + cardH, paint);
                    paint.setAlpha(255);
                    // Bright leading edge as the flap lands.
                    paint.setColor(0xFFFFFFFF);
                    paint.setAlpha((int) (60f * f * (1f - f) * 4f));
                    canvas.drawRect(x, top + cardH - 3f * density,
                            x + cardW, top + cardH, paint);
                    paint.setAlpha(255);
                    canvas.restore();
                }

                // Split line across the middle + hinge dots.
                paint.setColor(splitColor());
                canvas.drawRect(x, cy - 1.2f * density, x + cardW, cy + 1.2f * density, paint);
                paint.setColor(splitColor());
                float hr = 2.2f * density;
                canvas.drawCircle(x + 3f * density, cy, hr, paint);
                canvas.drawCircle(x + cardW - 3f * density, cy, hr, paint);

                x += cardW + gap;
            }
        }
    }

    // ---- Tree drawing (v5: rich scene, cached static layer) ----
    /**
     * Original Canvas scene: time-of-day sky, sun/moon, drifting clouds,
     * layered hills, grass, a layered-canopy tree with gentle sway and
     * falling leaves. Performance: the static sky/hills/ground are rendered
     * once into an offscreen bitmap (rebuilt only on resize or when the
     * time-of-day period changes); onDraw allocates nothing, particles are
     * capped at 14 leaves, and the 20 fps animation loop runs only while
     * the view is attached and visible.
     */
    static class TreeView extends View {
        // One growth scale everywhere: idle preview and the start of
        // a session are the same size; growth then rises gradually
        // to full size. Main and full-screen use identical values.
        // Lifecycle: idle = seed in soil (0), start = sprout that
        // grows second-by-second, completion = full tree (1),
        // give-up = wither, then back to a fresh seed.
        static final float IDLE_GROWTH = 0f;
        static float growthFor(float sessionFrac) {
            float f = Math.max(0f, Math.min(1f, sessionFrac));
            // Early growth is visible within seconds (seed cracks,
            // sprout rises), then growth settles to a calm pace.
            return (float) Math.pow(f, 0.65);
        }
        // Displayed growth is shared across TreeView instances, so
        // entering/leaving full screen (a new TreeView) shows the
        // tree at exactly the size it had a moment ago.
        private static float sharedProgress = 0f;
        private static float sharedWither = 0f;
        private static boolean sharedInit = false;
        private boolean instanceSynced = false;
        private float progress = 0f; // displayed (interpolated)
        private float targetProgress = 0f;
        private boolean withered = false;
        private static long witherStartMs = 0;
        private static float witherFromProgress = 0f;
        private static boolean sharedWithering = false;
        private static boolean sharedFrozen = false; // paused: size locked
        private static long frozenAnimMs = 0; // pause moment for sway
        private float witherAmt = 0f;         // 0 healthy .. 1 withered
        private long celebrateStartMs = 0;    // leaf burst on completion
        private long lastFrameMs = 0;
        private long lastSetMs = 0;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final android.graphics.RectF rect = new android.graphics.RectF();
        private final Handler animHandler = new Handler(Looper.getMainLooper());
        private boolean animRunning = false;

        // Cached static layer (sky, sun/moon, stars, hills, ground, grass)
        private android.graphics.Bitmap staticLayer = null;
        private int cachedPeriod = -1;
        private long lastPeriodCheckMs = 0;

        // Preallocated particle / decoration arrays (filled on size change)
        private static final int LEAVES = 14;
        private final float[] leafSeed = new float[LEAVES * 4]; // x, speed, phase, size
        private final float[] grass = new float[56 * 3];        // x, height, lean
        private final float[] stars = new float[42 * 3];        // x, y, radius
        private float density = 1f;

        // Palette as precomputed ints — no Color.parseColor in onDraw.
        private static final int C_TRUNK = 0xFF6D4C41, C_TRUNK_D = 0xFF4E342E,
                C_TRUNK_W = 0xFF8D6E63, C_SOIL = 0xFF795548, C_SEED = 0xFF5D4037,
                C_FRUIT = 0xFFFFB300, C_FLOWER = 0xFFF8BBD0, C_WHITE = 0xFFFFFFFF;
        // Muted, mature palette: deep forest, moss, sage with warm light.
        private static final int[] GREENS_BACK = {0xFF173F2C, 0xFF1C4A33, 0xFF214F38};
        private static final int[] GREENS_MID = {0xFF2A5D3E, 0xFF336B47, 0xFF3C7550};
        private static final int[] GREENS_FRONT = {0xFF5C8A5E, 0xFF6E9A6B, 0xFF7FA873};
        private static final int[] BROWNS = {0xFF8D6E63, 0xFF6D4C41, 0xFFA67C52, 0xFF5D4037};
        // Canopy blobs: x, y, radius (relative to canopy radius)
        // Many smaller, irregular masses read as foliage, not cartoon circles.
        private static final float[][] BLOBS = {
                {0f, -0.10f, 0.78f}, {-0.52f, 0.10f, 0.60f}, {0.52f, 0.10f, 0.60f},
                {-0.30f, -0.44f, 0.54f}, {0.30f, -0.44f, 0.54f}, {0f, 0.34f, 0.64f},
                {-0.74f, -0.08f, 0.42f}, {0.74f, -0.08f, 0.42f},
                {-0.18f, -0.66f, 0.40f}, {0.20f, -0.62f, 0.38f},
                {-0.62f, 0.36f, 0.40f}, {0.62f, 0.36f, 0.40f},
                {-0.36f, 0.52f, 0.38f}, {0.36f, 0.52f, 0.38f},
                {0f, -0.34f, 0.52f}, {-0.88f, 0.20f, 0.30f}, {0.88f, 0.20f, 0.30f},
                {-0.44f, -0.30f, 0.34f}, {0.46f, -0.26f, 0.32f},
                {-0.70f, -0.34f, 0.26f}, {0.72f, -0.36f, 0.25f},
                {-0.14f, 0.62f, 0.30f}, {0.18f, 0.60f, 0.28f},
                {-0.92f, 0.44f, 0.22f}, {0.94f, 0.42f, 0.21f}};
        private static final float[][] FRUIT = {
                {-0.42f, -0.12f}, {0.30f, -0.50f}, {0.58f, 0.22f}, {-0.16f, 0.38f},
                {0.06f, -0.06f}, {-0.62f, 0.30f}, {0.72f, -0.28f}, {0.18f, 0.52f}};
        private static final float[][] FLOWERS = {
                {-0.30f, -0.55f}, {0.48f, -0.18f}, {-0.58f, 0.08f},
                {0.10f, 0.22f}, {0.66f, 0.42f}, {-0.08f, -0.30f}};

        private final android.graphics.Rect visibleRect = new android.graphics.Rect();
        private boolean framePosted = false;
        // Vsync-driven (Choreographer): buttery 60 fps while visible,
        // zero cost when scrolled away or detached.
        private final Choreographer.FrameCallback frameCb =
                new Choreographer.FrameCallback() {
            @Override public void doFrame(long frameTimeNanos) {
                framePosted = false;
                if (!animRunning) return;
                if (isShown() && getGlobalVisibleRect(visibleRect)) {
                    stepInterpolation();
                    invalidate();
                    postFrame();
                } else {
                    animHandler.postDelayed(() -> { if (animRunning) postFrame(); }, 300);
                }
            }
        };
        private void postFrame() {
            if (framePosted) return;
            framePosted = true;
            Choreographer.getInstance().postFrameCallback(frameCb);
        }
        /** Frame-rate-independent easing of displayed growth/wither toward
         *  their targets, so stage changes never jump. */
        private void stepInterpolation() {
            long now = SystemClock.uptimeMillis();
            float dt = lastFrameMs == 0 ? 16f : Math.min(64f, now - lastFrameMs);
            lastFrameMs = now;
            // Very slow, rate-capped easing: even a discontinuous
            // target (skip/reset) changes size only gradually,
            // like a real tree; normal session growth is far slower.
            if (sharedFrozen && !withered) {
                // Paused: displayed size must not move at all --
                // no easing catch-up toward the target.
                targetProgress = progress;
                sharedProgress = progress;
                sharedInit = true;
                return;
            }
            float k = 1f - (float) Math.exp(-dt / 1200.0);
            float delta = (targetProgress - progress) * k;
            float maxDelta = dt * 0.00005f; // <=0.05 progress/second
            if (delta > maxDelta) delta = maxDelta;
            if (delta < -maxDelta) delta = -maxDelta;
            progress += delta;
            if (Math.abs(targetProgress - progress) < 0.0004f) progress = targetProgress;
            if (withered) {
                // Fast wither timeline (~1.5 s total): 0-0.9 s the
                // tree dries (brown, droops, leaves fall), 0.9-1.5 s
                // it shrinks away and a fresh seed is left in the soil.
                float t = (now - witherStartMs) / 1000f;
                if (t < 0.9f) {
                    float u = t / 0.9f;
                    witherAmt = u * u * (3f - 2f * u);
                    progress = witherFromProgress;
                } else if (t < 1.5f) {
                    float u = (t - 0.9f) / 0.6f;
                    float e = u * u * (3f - 2f * u);
                    witherAmt = 1f;
                    progress = witherFromProgress * (1f - e);
                } else {
                    withered = false;
                    sharedWithering = false;
                    witherAmt = 0f;
                    progress = 0f;
                    targetProgress = 0f;
                }
            } else {
                witherAmt = Math.max(0f, witherAmt - dt * 0.001f);
            }
            sharedProgress = progress;
            sharedWither = witherAmt;
            sharedInit = true;
        }
        void plantSpring() {
            // Kept as a no-op for callers: planting must not shrink
            // or spring the tree; growth is gradual only.
            startAnim();
        }
        void celebrate() {
            celebrateStartMs = SystemClock.uptimeMillis();
            startAnim();
        }
        private static float smoothstep(float a, float b, float x) {
            float t = Math.max(0f, Math.min(1f, (x - a) / (b - a)));
            return t * t * (3f - 2f * t);
        }
        private static int lerpColor(int c1, int c2, float t) {
            int a = (int) (((c1 >> 24) & 0xFF) + (((c2 >> 24) & 0xFF) - ((c1 >> 24) & 0xFF)) * t);
            int r = (int) (((c1 >> 16) & 0xFF) + (((c2 >> 16) & 0xFF) - ((c1 >> 16) & 0xFF)) * t);
            int g = (int) (((c1 >> 8) & 0xFF) + (((c2 >> 8) & 0xFF) - ((c1 >> 8) & 0xFF)) * t);
            int b = (int) ((c1 & 0xFF) + ((c2 & 0xFF) - (c1 & 0xFF)) * t);
            return (a << 24) | (r << 16) | (g << 8) | b;
        }

        TreeView(Context c) {
            super(c);
            density = c.getResources().getDisplayMetrics().density;
            setWillNotDraw(false);
            setLayerType(View.LAYER_TYPE_NONE, null);
            // Sky backdrop even before first onDraw, so the scene can
            // never read as a blank beige card.
            android.graphics.drawable.GradientDrawable sky =
                    new android.graphics.drawable.GradientDrawable(
                            android.graphics.drawable.GradientDrawable
                                    .Orientation.TOP_BOTTOM,
                            new int[]{0xFF9FDCFF, 0xFFE8F9E3, 0xFF8FB996});
            sky.setCornerRadius(26f * density);
            setBackground(sky);
            if (sharedInit) {
                progress = sharedProgress;
                targetProgress = sharedProgress;
                witherAmt = sharedWither;
                withered = sharedWithering;
            }
        }

        /** Insert a fresh seed: instantly back to seed-in-soil. */
        boolean isWithering() { return sharedWithering; }
        void plantSeed() {
            withered = false;
            sharedWithering = false;
            sharedFrozen = false;
            frozenAnimMs = 0;
            witherAmt = 0f;
            progress = 0f;
            targetProgress = 0f;
            sharedProgress = 0f;
            sharedWither = 0f;
            sharedInit = true;
            instanceSynced = true;
            lastSetMs = SystemClock.uptimeMillis();
            startAnim();
            invalidate();
        }

        /** Lock displayed size exactly as on screen (pause). */
        float freeze() {
            if (!sharedFrozen) frozenAnimMs = SystemClock.uptimeMillis();
            sharedFrozen = true;
            targetProgress = progress;
            sharedProgress = progress;
            sharedInit = true;
            instanceSynced = true;
            invalidate();
            return progress;
        }
        /** Lock at the current target size (adopting a frozen
         *  moment computed from timestamps). */
        float freezeToTarget() {
            progress = targetProgress;
            return freeze();
        }
        /** Show exactly this size, locked (paused restore). */
        void showFrozen(float p) {
            progress = Math.max(0f, Math.min(1f, p));
            targetProgress = progress;
            if (!sharedFrozen) frozenAnimMs = SystemClock.uptimeMillis();
            sharedFrozen = true;
            sharedProgress = progress;
            sharedInit = true;
            instanceSynced = true;
            lastSetMs = SystemClock.uptimeMillis();
            startAnim();
            invalidate();
        }
        void unfreeze() { sharedFrozen = false; frozenAnimMs = 0; }
        static void freezeShared() { sharedFrozen = true; }
        static void unfreezeShared() { sharedFrozen = false; frozenAnimMs = 0; }
        /** Displayed growth if a tree is alive in this process. */
        static float displayedGrowth() {
            return sharedInit ? sharedProgress : -1f;
        }

        void setProgress(float p, boolean w) {
            float np = Math.max(0f, Math.min(1f, p));
            if (w && !withered) {
                // Begin withering from exactly the size on screen.
                witherStartMs = SystemClock.uptimeMillis();
                witherFromProgress = Math.max(progress, np);
                progress = witherFromProgress;
                targetProgress = np;
                withered = true;
                sharedWithering = true;
                sharedFrozen = false;
                instanceSynced = true;
                lastSetMs = witherStartMs;
                startAnim();
                invalidate();
                return;
            }
            if (withered && w) { startAnim(); return; }
            if (sharedFrozen && !w) {
                // Paused: keep exactly the frozen size. Callers
                // re-assert it via showFrozen(pausedGrowth).
                targetProgress = progress;
                instanceSynced = true;
                startAnim();
                invalidate();
                return;
            }
            targetProgress = np;
            withered = w;
            long nowMs = SystemClock.uptimeMillis();
            // Snap (no visible growth animation) whenever the user
            // was not watching this exact view continuously: cold
            // start/restore, new instance (full screen, rotation,
            // theme recreate), updates while on another tab or
            // scrolled away, or returning after >3s in background.
            // The tree is simply already the correct size.
            boolean snap = !sharedInit
                    || Math.abs(np - progress) > 0.30f
                    || (instanceSynced && (!isShown()
                        || (lastSetMs > 0 && nowMs - lastSetMs > 3000L)));
            if (snap) {
                progress = np;
                witherAmt = w ? 1f : 0f;
                sharedProgress = progress;
                sharedWither = witherAmt;
                sharedInit = true;
            }
            lastSetMs = nowMs;
            instanceSynced = true;
            startAnim();
            invalidate();
        }

        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            startAnim();
        }

        @Override protected void onDetachedFromWindow() {
            stopAnim();
            super.onDetachedFromWindow();
        }

        @Override protected void onVisibilityChanged(View changed, int visibility) {
            super.onVisibilityChanged(changed, visibility);
            if (visibility == View.VISIBLE) startAnim(); else stopAnim();
        }

        @Override protected void onWindowVisibilityChanged(int visibility) {
            super.onWindowVisibilityChanged(visibility);
            if (visibility == View.VISIBLE) startAnim(); else stopAnim();
        }

        private void startAnim() {
            if (animRunning) { postFrame(); return; }
            animRunning = true;
            lastFrameMs = 0;
            postFrame();
        }

        private void stopAnim() {
            animRunning = false;
            Choreographer.getInstance().removeFrameCallback(frameCb);
            framePosted = false;
        }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            super.onSizeChanged(w, h, ow, oh);
            if (staticLayer != null) { staticLayer.recycle(); staticLayer = null; }
            cachedPeriod = -1;
            // Deterministic pseudo-random decoration (stable between frames).
            long seed = 1234567L;
            for (int i = 0; i < leafSeed.length; i++) {
                seed = (seed * 1103515245L + 12345L) & 0x7fffffffL;
                leafSeed[i] = (seed % 10000) / 10000f;
            }
            for (int i = 0; i < grass.length; i++) {
                seed = (seed * 1103515245L + 12345L) & 0x7fffffffL;
                grass[i] = (seed % 10000) / 10000f;
            }
            for (int i = 0; i < stars.length; i++) {
                seed = (seed * 1103515245L + 12345L) & 0x7fffffffL;
                stars[i] = (seed % 10000) / 10000f;
            }
        }

        /** 0 morning, 1 afternoon, 2 evening, 3 night. */
        private int periodOfDay() {
            int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
            if (hour >= 5 && hour < 12) return 0;
            if (hour >= 12 && hour < 17) return 1;
            if (hour >= 17 && hour < 21) return 2;
            return 3;
        }

        private void buildStaticLayer(int w, int h, int period) {
            if (staticLayer != null) staticLayer.recycle();
            staticLayer = android.graphics.Bitmap.createBitmap(
                    w, h, android.graphics.Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(staticLayer);
            float cx = w / 2f;
            // Ground anchored to the top at the normal hero height,
            // so taller scenes (full screen) add foreground meadow
            // below instead of moving/enlarging the tree.
            float groundY = Math.min(h * 0.88f, 218f * density);
            float radius = 26f * density;

            // Rounded scene clip
            path.reset();
            rect.set(0, 0, w, h);
            path.addRoundRect(rect, radius, radius, Path.Direction.CW);
            c.clipPath(path);

            // Sky gradient by time of day
            int skyTop, skyBottom;
            switch (period) {
                case 0: skyTop = 0xFFBFE8FF; skyBottom = 0xFFFFF3D6; break;
                case 1: skyTop = 0xFF9FDCFF; skyBottom = 0xFFE8F9E3; break;
                case 2: skyTop = 0xFFB39DDB; skyBottom = 0xFFFFD9A0; break;
                default: skyTop = 0xFF0B1D3A; skyBottom = 0xFF1D3A2A; break;
            }
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new android.graphics.LinearGradient(
                    0, 0, 0, h,
                    new int[]{lerpColor(skyTop, 0xFF1B3A5C, period == 3 ? 0f : 0.18f),
                            skyTop, lerpColor(skyTop, skyBottom, 0.45f),
                            lerpColor(skyTop, skyBottom, 0.78f), skyBottom},
                    new float[]{0f, 0.28f, 0.58f, 0.84f, 1f},
                    android.graphics.Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, paint);
            paint.setShader(null);
            // Warm atmospheric glow pooling at the horizon.
            paint.setShader(new android.graphics.RadialGradient(
                    cx, groundY, w * 0.75f,
                    new int[]{(period == 3 ? 0x14 : 0x30) << 24 | 0xFFE8B0,
                            0x00FFE8B0},
                    new float[]{0f, 1f},
                    android.graphics.Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, paint);
            paint.setShader(null);

            // Stars (evening / night)
            if (period >= 2) {
                paint.setColor(C_WHITE);
                for (int i = 0; i < stars.length; i += 3) {
                    paint.setAlpha(period == 3 ? 200 : 110);
                    c.drawCircle(stars[i] * w, stars[i + 1] * h * 0.55f,
                            (0.8f + stars[i + 2] * 1.6f) * density, paint);
                }
                paint.setAlpha(255);
            }

            // Sun / moon with soft glow
            float orbX = period == 0 ? w * 0.20f : period == 1 ? w * 0.82f
                    : period == 2 ? w * 0.16f : w * 0.80f;
            float orbY = period == 2 ? h * 0.34f : h * 0.16f;
            float orbR = Math.min(w, h) * 0.055f;
            int orbColor = period == 3 ? 0xFFF5F0DC : period == 2 ? 0xFFFF8A50 : 0xFFFFD54F;
            paint.setShader(new android.graphics.RadialGradient(orbX, orbY,
                    orbR * 4.2f,
                    new int[]{(0x66 << 24) | (orbColor & 0xFFFFFF),
                            (0x22 << 24) | (orbColor & 0xFFFFFF),
                            orbColor & 0x00FFFFFF},
                    new float[]{0f, 0.45f, 1f},
                    android.graphics.Shader.TileMode.CLAMP));
            c.drawCircle(orbX, orbY, orbR * 4.2f, paint);
            paint.setShader(null);
            paint.setAlpha(255);
            paint.setColor(orbColor);
            c.drawCircle(orbX, orbY, orbR, paint);
            if (period == 3) { // crescent shadow
                paint.setColor(skyTop);
                c.drawCircle(orbX + orbR * 0.45f, orbY - orbR * 0.25f, orbR * 0.82f, paint);
            }

            // God-rays: soft light shafts slanting from the sun
            // through the morning/afternoon air (static, cached).
            if (period < 2) {
                paint.setColor(0xFFFFF3C4);
                for (int i = 0; i < 4; i++) {
                    paint.setAlpha(13 + i * 4);
                    float rx = orbX + (i - 1.5f) * w * 0.13f;
                    path.reset();
                    path.moveTo(rx, orbY);
                    path.lineTo(rx + w * 0.055f, orbY);
                    path.lineTo(rx + w * 0.30f, groundY);
                    path.lineTo(rx + w * 0.10f, groundY);
                    path.close();
                    c.drawPath(path, paint);
                }
                paint.setAlpha(255);
            }
            // Far mountain ridge with atmospheric haze
            paint.setColor(period == 3 ? 0xFF12283D : period == 2 ? 0xFF8E7FA8 : 0xFF9DB8C4);
            paint.setAlpha(period == 3 ? 160 : 120);
            path.reset();
            path.moveTo(0, groundY - h * 0.16f);
            path.lineTo(w * 0.16f, groundY - h * 0.38f);
            path.lineTo(w * 0.30f, groundY - h * 0.24f);
            path.lineTo(w * 0.46f, groundY - h * 0.44f);
            path.lineTo(w * 0.62f, groundY - h * 0.26f);
            path.lineTo(w * 0.80f, groundY - h * 0.40f);
            path.lineTo(w, groundY - h * 0.20f);
            path.lineTo(w, groundY);
            path.lineTo(0, groundY);
            path.close();
            c.drawPath(path, paint);
            paint.setAlpha(255);
            // Nearer ridge, darker and lower, for real depth.
            paint.setColor(period == 3 ? 0xFF16301F : period == 2 ? 0xFF7A6E96 : 0xFF7FA8A0);
            paint.setAlpha(period == 3 ? 170 : 105);
            path.reset();
            path.moveTo(0, groundY - h * 0.05f);
            path.lineTo(w * 0.20f, groundY - h * 0.24f);
            path.lineTo(w * 0.38f, groundY - h * 0.12f);
            path.lineTo(w * 0.58f, groundY - h * 0.28f);
            path.lineTo(w * 0.76f, groundY - h * 0.14f);
            path.lineTo(w, groundY - h * 0.22f);
            path.lineTo(w, groundY);
            path.lineTo(0, groundY);
            path.close();
            c.drawPath(path, paint);
            paint.setAlpha(255);

            // Pine-forest silhouette ridge: dozens of tiny conifers
            // in two depth rows, hazed by distance (aerial depth).
            for (int row = 0; row < 2; row++) {
                paint.setColor(period == 3 ? 0xFF10241A
                        : row == 0 ? 0xFF6E9A8C : 0xFF4E7D63);
                paint.setAlpha(period == 3 ? 200 : row == 0 ? 110 : 165);
                float baseY = groundY - h * (row == 0 ? 0.145f : 0.095f);
                for (int i = 0; i < 34; i++) {
                    float tx = (i + (row == 0 ? 0.25f : 0.75f)) * w / 34f;
                    float th = (10f + grass[(i * 11 + row * 5) % grass.length] * 15f)
                            * density * (row == 0 ? 0.8f : 1.15f);
                    float ty = baseY + (float) Math.sin(i * 1.7 + row) * h * 0.012f;
                    path.reset();
                    path.moveTo(tx, ty - th);
                    path.lineTo(tx - th * 0.34f, ty);
                    path.lineTo(tx + th * 0.34f, ty);
                    path.close();
                    c.drawPath(path, paint);
                    c.drawRect(tx - th * 0.05f, ty, tx + th * 0.05f,
                            ty + th * 0.18f, paint);
                }
            }
            paint.setAlpha(255);
            // Soft cloud shadows drifting on the far hills.
            paint.setColor(0xFF173F2C);
            for (int i = 0; i < 3; i++) {
                paint.setAlpha(period == 3 ? 26 : 34);
                float shx = w * (0.16f + i * 0.34f);
                c.drawOval(shx - w * 0.17f, groundY - h * 0.17f,
                        shx + w * 0.17f, groundY - h * 0.045f, paint);
            }
            paint.setAlpha(255);

            // Distant hills (two layers)
            int hillBack = period == 3 ? 0xFF173D28 : period == 2 ? 0xFF6E927C : 0xFF8FB996;
            int hillFront = period == 3 ? 0xFF1E4D32 : period == 2 ? 0xFF527D63 : 0xFF6FA377;
            paint.setShader(new android.graphics.LinearGradient(0, groundY - h * 0.34f,
                    0, groundY + h * 0.10f,
                    new int[]{lerpColor(hillBack, C_WHITE, 0.16f), hillBack},
                    null, android.graphics.Shader.TileMode.CLAMP));
            c.drawOval(-w * 0.35f, groundY - h * 0.30f, w * 0.55f, groundY + h * 0.10f, paint);
            c.drawOval(w * 0.45f, groundY - h * 0.34f, w * 1.35f, groundY + h * 0.10f, paint);
            paint.setShader(new android.graphics.LinearGradient(0, groundY - h * 0.16f,
                    0, groundY + h * 0.12f,
                    new int[]{lerpColor(hillFront, 0xFFFFF3C4, 0.20f), hillFront},
                    null, android.graphics.Shader.TileMode.CLAMP));
            c.drawOval(-w * 0.25f, groundY - h * 0.16f, w * 0.70f, groundY + h * 0.12f, paint);
            c.drawOval(w * 0.32f, groundY - h * 0.13f, w * 1.25f, groundY + h * 0.12f, paint);
            paint.setShader(null);
            // Hill texture: soft light/shade speckles, deterministic.
            for (int i = 0; i < grass.length; i += 3) {
                float hx = grass[i] * w;
                float hy = groundY - h * 0.02f - grass[i + 1] * h * 0.16f;
                paint.setColor(i % 6 == 0 ? 0xFFFFF3C4 : 0xFF173F2C);
                paint.setAlpha(i % 6 == 0 ? 34 : 30);
                c.drawOval(hx, hy, hx + (10f + grass[i + 2] * 22f) * density,
                        hy + 4f * density, paint);
            }
            paint.setAlpha(255);
            // Distant treeline silhouettes along the hills.
            paint.setColor(period == 3 ? 0xFF122A1C : 0xFF3E6B4F);
            paint.setAlpha(period == 3 ? 220 : 150);
            for (int i = 0; i < 22; i++) {
                float tx = (i + 0.5f) * w / 22f
                        + (grass[(i * 7) % grass.length] - 0.5f) * w * 0.02f;
                if (Math.abs(tx - cx) < w * 0.16f) continue;
                float ty = groundY - h * (0.055f + grass[(i * 5 + 1) % grass.length] * 0.05f);
                float ts = (7f + grass[(i * 3 + 2) % grass.length] * 9f) * density;
                c.drawCircle(tx, ty - ts * 0.7f, ts * 0.55f, paint);
                c.drawCircle(tx - ts * 0.4f, ty - ts * 0.35f, ts * 0.38f, paint);
                c.drawCircle(tx + ts * 0.4f, ty - ts * 0.35f, ts * 0.38f, paint);
                c.drawRect(tx - ts * 0.07f, ty - ts * 0.3f, tx + ts * 0.07f, ty, paint);
            }
            paint.setAlpha(255);

            // Valley mist: soft horizontal veils drifting over the
            // hills, thicker near the ground (aerial perspective).
            paint.setColor(period == 3 ? 0xFFBFD8E8 : 0xFFFFFFFF);
            for (int i = 0; i < 5; i++) {
                float my2 = groundY - h * (0.20f - i * 0.038f);
                paint.setAlpha(period == 3 ? 14 : 26 - i * 3);
                c.drawOval(-w * 0.15f + (i % 2) * w * 0.22f, my2,
                        w * 0.85f + (i % 2) * w * 0.25f,
                        my2 + h * 0.045f, paint);
            }
            paint.setAlpha(255);
            // Foreground meadow filling everything below the ground
            // line (taller scenes get depth, not empty sky), with a
            // painterly gradient darkening toward the viewer.
            int meadowBase = period == 3 ? 0xFF24543A : period == 2 ? 0xFF527D63 : 0xFF5C8A5E;
            paint.setShader(new android.graphics.LinearGradient(0, groundY - h * 0.02f,
                    0, h,
                    new int[]{lerpColor(meadowBase, 0xFFDCE8A8, 0.22f), meadowBase,
                            lerpColor(meadowBase, 0xFF0E2A1A, 0.42f)},
                    new float[]{0f, 0.35f, 1f},
                    android.graphics.Shader.TileMode.CLAMP));
            c.drawRect(0, groundY - h * 0.015f, w, h, paint);
            paint.setShader(null);
            // Meadow brushwork: hundreds of tiny deterministic
            // strokes in varied greens/yellows, denser near viewer.
            for (int i = 0; i < 340; i++) {
                float gx2 = grass[(i * 7) % grass.length] * w;
                float gy2 = groundY + grass[(i * 11 + 1) % grass.length]
                        * Math.max(1f, h - groundY);
                float gl = (3f + grass[(i * 5 + 2) % grass.length] * 9f) * density
                        * (0.5f + (gy2 - groundY) / Math.max(1f, h - groundY));
                paint.setColor(i % 5 == 0 ? 0xFFDCE8A8 : i % 5 == 1 ? 0xFF7FA873
                        : i % 5 == 2 ? 0xFF2A5D3E : i % 5 == 3 ? 0xFF47784F : 0xFF173F2C);
                paint.setAlpha(52 + (i % 4) * 16);
                c.drawOval(gx2, gy2, gx2 + gl, gy2 + gl * 0.28f, paint);
            }
            paint.setAlpha(255);
            // Side bushes framing the scene (dark, soft, layered).
            for (int side = 0; side < 2; side++) {
                float bx2 = side == 0 ? w * 0.015f : w * 0.985f;
                for (int i = 0; i < 9; i++) {
                    float br = (13f + grass[(i * 13 + side * 7) % grass.length] * 20f) * density;
                    float bxx = bx2 + (side == 0 ? 1f : -1f)
                            * grass[(i * 17 + 3) % grass.length] * w * 0.075f;
                    float byy2 = groundY + h * 0.012f
                            - grass[(i * 19 + 5) % grass.length] * h * 0.045f;
                    paint.setColor(i % 3 == 0 ? 0xFF2A5D3E : i % 3 == 1 ? 0xFF3C7550 : 0xFF5C8A5E);
                    if (period == 3) paint.setColor(0xFF1E4D32);
                    paint.setAlpha(215);
                    c.drawCircle(bxx, byy2, br, paint);
                    paint.setColor(0xFFFFF3C4);
                    paint.setAlpha(period == 3 ? 14 : 42);
                    c.drawCircle(bxx - br * 0.3f, byy2 - br * 0.35f, br * 0.5f, paint);
                }
            }
            paint.setAlpha(255);
            // Ground + soil mound
            int meadow = period == 3 ? 0xFF2E6B45 : 0xFF5C8A5E;
            paint.setShader(new android.graphics.RadialGradient(
                    cx, groundY - h * 0.03f, w * 0.48f,
                    new int[]{lerpColor(meadow, 0xFFDCE8A8, 0.34f), meadow,
                            lerpColor(meadow, 0xFF173F2C, 0.30f)},
                    new float[]{0f, 0.55f, 1f},
                    android.graphics.Shader.TileMode.CLAMP));
            c.drawOval(cx - w * 0.46f, groundY - h * 0.060f,
                    cx + w * 0.46f, groundY + h * 0.085f, paint);
            paint.setShader(null);
            // Dappled light patches on the grass.
            for (int i = 0; i < grass.length; i += 6) {
                float px = cx + (grass[i] - 0.5f) * w * 0.80f;
                float py = groundY + (grass[i + 1] - 0.35f) * h * 0.055f;
                paint.setColor(0xFFFFF3C4);
                paint.setAlpha(26);
                c.drawOval(px, py, px + (18f + grass[i + 2] * 30f) * density,
                        py + 5f * density, paint);
            }
            paint.setAlpha(255);
            // Worn sunlit clearing around the tree base.
            paint.setShader(new android.graphics.RadialGradient(
                    cx, groundY + h * 0.02f, w * 0.30f,
                    new int[]{0x2EFFE9B0, 0x00FFE9B0},
                    new float[]{0f, 1f},
                    android.graphics.Shader.TileMode.CLAMP));
            c.drawOval(cx - w * 0.30f, groundY - h * 0.035f,
                    cx + w * 0.30f, groundY + h * 0.075f, paint);
            paint.setShader(null);
            paint.setShader(new android.graphics.RadialGradient(
                    cx, groundY, w * 0.15f,
                    new int[]{lerpColor(C_SOIL, C_WHITE, 0.18f), C_SOIL,
                            lerpColor(C_SOIL, 0xFF2E1B12, 0.35f)},
                    new float[]{0f, 0.6f, 1f},
                    android.graphics.Shader.TileMode.CLAMP));
            c.drawOval(cx - w * 0.14f, groundY - h * 0.022f,
                    cx + w * 0.14f, groundY + h * 0.034f, paint);
            paint.setShader(null);
            // Soil grains and small stones.
            for (int i = 0; i < grass.length; i += 9) {
                float sx = cx + (grass[i] - 0.5f) * w * 0.24f;
                float sy = groundY + (grass[i + 1] - 0.4f) * h * 0.032f;
                paint.setColor(i % 18 == 0 ? 0xFFB0A49A : 0xFF4E342E);
                paint.setAlpha(150);
                c.drawOval(sx, sy, sx + 4.5f * density, sy + 2.6f * density, paint);
            }
            paint.setAlpha(255);

            // Grass blades (precomputed positions)
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            for (int layer = 0; layer < 2; layer++) {
                paint.setStrokeWidth((layer == 0 ? 1.7f : 2.4f) * density);
                for (int i = layer * 3; i < grass.length; i += 6) {
                    float gx = cx + (grass[i] - 0.5f) * w * 0.82f;
                    float gh = (6f + grass[i + 1] * (layer == 0 ? 10f : 16f)) * density;
                    float lean = (grass[i + 2] - 0.5f) * 9f * density;
                    float gy = groundY + h * 0.030f
                            - Math.abs(grass[i] - 0.5f) * h * 0.03f;
                    paint.setColor(period == 3 ? 0xFF3E8E5A
                            : i % 12 == 0 ? 0xFF7FA873
                            : i % 12 == 6 ? 0xFF2A5D3E : 0xFF388E3C);
                    paint.setAlpha(layer == 0 ? 170 : 255);
                    // Curved blade, not a straight stick.
                    path.reset();
                    path.moveTo(gx, gy);
                    path.quadTo(gx + lean * 0.3f, gy - gh * 0.6f,
                            gx + lean, gy - gh);
                    c.drawPath(path, paint);
                }
            }
            paint.setAlpha(255);
            paint.setStyle(Paint.Style.FILL);

            // Distant mini trees on the hills for depth
            int miniTree = period == 3 ? 0xFF1E4D32 : period == 2 ? 0xFF5E9271 : 0xFF43A047;
            float[][] minis = {{0.10f, 0.80f, 0.55f}, {0.22f, 0.83f, 0.40f},
                    {0.80f, 0.79f, 0.62f}, {0.91f, 0.83f, 0.42f}, {0.68f, 0.84f, 0.34f}};
            for (float[] m : minis) {
                float mx = w * m[0], my = h * m[1], ms = m[2] * h * 0.09f;
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(2.4f * density);
                paint.setColor(C_TRUNK);
                c.drawLine(mx, my, mx, my - ms * 0.55f, paint);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(0xFF173F2C);
                paint.setAlpha(70);
                c.drawOval(mx - ms * 0.5f, my - ms * 0.06f,
                        mx + ms * 0.5f, my + ms * 0.10f, paint);
                paint.setAlpha(255);
                paint.setColor(miniTree);
                c.drawCircle(mx, my - ms * 0.78f, ms * 0.42f, paint);
                c.drawCircle(mx - ms * 0.30f, my - ms * 0.58f, ms * 0.30f, paint);
                c.drawCircle(mx + ms * 0.30f, my - ms * 0.58f, ms * 0.30f, paint);
                c.drawCircle(mx - ms * 0.14f, my - ms * 0.96f, ms * 0.26f, paint);
                c.drawCircle(mx + ms * 0.18f, my - ms * 0.92f, ms * 0.24f, paint);
                paint.setColor(0xFFFFF3C4);
                paint.setAlpha(70);
                c.drawCircle(mx - ms * 0.16f, my - ms * 0.88f, ms * 0.22f, paint);
                paint.setAlpha(255);
            }
            // Birds in daytime sky
            if (period < 2) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(1.8f * density);
                paint.setColor(0xFF546E7A);
                float[][] birds = {{0.62f, 0.14f}, {0.70f, 0.10f}, {0.34f, 0.20f}};
                for (float[] b : birds) {
                    float bx = w * b[0], byy = h * b[1], bw = 7f * density;
                    path.reset();
                    path.moveTo(bx - bw, byy);
                    path.quadTo(bx - bw * 0.4f, byy - bw * 0.55f, bx, byy);
                    path.quadTo(bx + bw * 0.4f, byy - bw * 0.55f, bx + bw, byy);
                    c.drawPath(path, paint);
                }
                paint.setStyle(Paint.Style.FILL);
            }

            // Tiny flowers on the grass (daytime)
            if (period < 2) {
                for (int i = 0; i < grass.length; i += 9) {
                    float fx = cx + (grass[i] - 0.5f) * w * 0.72f;
                    float fy = groundY + h * 0.01f - Math.abs(grass[i] - 0.5f) * h * 0.02f;
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(1.4f * density);
                    paint.setColor(0xFF2A5D3E);
                    c.drawLine(fx, fy + 7f * density, fx, fy, paint);
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor((i % 18 == 0) ? 0xFFFFF59D : 0xFFF8BBD0);
                    for (int pt = 0; pt < 5; pt++) {
                        double ang = pt * 1.2566;
                        c.drawCircle(fx + (float) Math.cos(ang) * 2.8f * density,
                                fy + (float) Math.sin(ang) * 2.8f * density,
                                2.2f * density, paint);
                    }
                    paint.setColor(0xFFFFB300);
                    c.drawCircle(fx, fy, 1.9f * density, paint);
                }
            }
            // Foreground grass at the bottom corners (depth of field).
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            for (int i = 0; i < 26; i++) {
                float side = i < 13 ? 0f : 1f;
                float fx = side * w + (side == 0 ? 1f : -1f)
                        * grass[(i * 5) % grass.length] * w * 0.20f;
                float fh = (22f + grass[(i * 7 + 1) % grass.length] * 34f) * density;
                float lean = (grass[(i * 3 + 2) % grass.length] - 0.5f) * 16f * density
                        + (side == 0 ? 5f : -5f) * density;
                paint.setStrokeWidth(3.4f * density);
                paint.setColor(period == 3 ? 0xFF1E4D32 : 0xFF2A5D3E);
                paint.setAlpha(105);
                path.reset();
                path.moveTo(fx, h + 4f * density);
                path.quadTo(fx + lean * 0.3f, h - fh * 0.55f, fx + lean, h - fh);
                c.drawPath(path, paint);
            }
            paint.setAlpha(255);
            paint.setStyle(Paint.Style.FILL);
            // Soft vignette for a finished, photographic feel
            paint.setShader(new android.graphics.RadialGradient(cx, h * 0.46f,
                    Math.max(w, h) * 0.72f,
                    new int[]{0x00000000, 0x1A10240F},
                    new float[]{0.62f, 1f},
                    android.graphics.Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, paint);
            paint.setShader(null);
            cachedPeriod = period;
        }

        private void drawCloud(Canvas canvas, float x, float y, float s, int alpha) {
            paint.setStyle(Paint.Style.FILL);
            // Shaded underside first, then bright lobes, then a
            // sunlit top — a cloud with volume, not flat ovals.
            paint.setColor(0xFF9FB6C4);
            paint.setAlpha((int) (alpha * 0.50f));
            canvas.drawOval(x + 2f * s, y + 8f * s, x + 78f * s, y + 28f * s, paint);
            canvas.drawOval(x + 16f * s, y + 2f * s, x + 60f * s, y + 26f * s, paint);
            paint.setColor(C_WHITE);
            paint.setAlpha(alpha);
            canvas.drawOval(x, y + 2f * s, x + 76f * s, y + 25f * s, paint);
            canvas.drawOval(x + 8f * s, y - 6f * s, x + 44f * s, y + 20f * s, paint);
            canvas.drawOval(x + 24f * s, y - 14f * s, x + 60f * s, y + 18f * s, paint);
            canvas.drawOval(x + 44f * s, y - 8f * s, x + 76f * s, y + 20f * s, paint);
            canvas.drawOval(x + 16f * s, y - 10f * s, x + 40f * s, y + 12f * s, paint);
            paint.setColor(0xFFFFF8E1);
            paint.setAlpha((int) (alpha * 0.75f));
            canvas.drawOval(x + 22f * s, y - 15f * s, x + 52f * s, y + 2f * s, paint);
            paint.setAlpha(255);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            long now = SystemClock.uptimeMillis();
            long animNow = (sharedFrozen && frozenAnimMs > 0)
                    ? frozenAnimMs : now;

            paint.setShader(null);
            paint.setAlpha(255);
            paint.setStyle(Paint.Style.FILL);
            // Solid sky first: tree scene is visible no matter what.
            paint.setColor(0xFFBFE8FF);
            canvas.drawRect(0, 0, w, h, paint);
            try {
                if (staticLayer == null || staticLayer.getWidth() != (int) w
                        || staticLayer.getHeight() != (int) h) {
                    buildStaticLayer((int) w, (int) h, periodOfDay());
                    lastPeriodCheckMs = now;
                } else if (now - lastPeriodCheckMs > 60000L) {
                    lastPeriodCheckMs = now;
                    int p = periodOfDay();
                    if (p != cachedPeriod) buildStaticLayer((int) w, (int) h, p);
                }
                if (staticLayer != null && !staticLayer.isRecycled())
                    canvas.drawBitmap(staticLayer, 0, 0, null);
            } catch (Exception ignored) { staticLayer = null; }
            // Soft inner edge so the scene card feels finished
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.4f * density);
            paint.setColor(0xFF000000);
            paint.setAlpha(18);
            rect.set(density, density, w - density, h - density);
            canvas.drawRoundRect(rect, 26f * density, 26f * density, paint);
            paint.setAlpha(255);
            paint.setStyle(Paint.Style.FILL);

            float cx = w / 2f;
            float groundY = Math.min(h * 0.88f, 218f * density);
            int period = cachedPeriod;

            // Drifting clouds: three parallax layers, different speeds,
            // wrapping seamlessly (dim at night).
            int cloudAlpha = period == 3 ? 36 : period == 2 ? 150 : 215;
            float span = w + 260f * density;
            drawCloud(canvas, ((now * 0.011f) % span) - 200f * density,
                    h * 0.09f + (float) Math.sin(now / 2600.0) * 3f * density,
                    density * 0.62f, (int) (cloudAlpha * 0.65f));
            drawCloud(canvas, ((now * 0.019f + w * 0.55f) % span) - 200f * density,
                    h * 0.16f + (float) Math.sin(now / 2100.0 + 2.0) * 4f * density,
                    density * 0.85f, (int) (cloudAlpha * 0.85f));
            drawCloud(canvas, ((now * 0.030f + w * 0.25f) % span) - 200f * density,
                    h * 0.24f + (float) Math.sin(now / 1700.0 + 4.0) * 5f * density,
                    density * 1.08f, cloudAlpha);

            // No scale/spring effects: size changes only through
            // gradual growth with session progress.
            canvas.save();

            // Soft shadow under the tree
            float grow = 0.04f + 0.96f * (float) Math.pow(progress, 0.8);
            float refHShadow = 248f * density * Math.min(1f,
                    Math.min(w / (300f * density), h / (248f * density)));
            paint.setStyle(Paint.Style.FILL);
            float swd = refHShadow * 0.38f * grow;
            paint.setShader(new android.graphics.RadialGradient(
                    cx + refHShadow * 0.03f * grow, groundY + h * 0.012f,
                    Math.max(1f, swd),
                    new int[]{0x5C0E2A1A, 0x2E0E2A1A, 0x000E2A1A},
                    new float[]{0f, 0.55f, 1f},
                    android.graphics.Shader.TileMode.CLAMP));
            canvas.drawOval(cx - swd + refHShadow * 0.03f * grow,
                    groundY - h * 0.022f,
                    cx + swd + refHShadow * 0.03f * grow,
                    groundY + h * 0.046f, paint);
            paint.setShader(null);
            paint.setAlpha(255);

            if (progress < 0.045f && witherAmt < 0.5f) {
                // Seed with a gentle glow ring
                float pulse = 1f + 0.06f * (float) Math.sin(now / 900.0);
                paint.setColor(0xFF66BB6A);
                paint.setAlpha(56);
                canvas.drawCircle(cx, groundY - 12f * density, 36f * density * pulse, paint);
                // Expanding ripple ring, fading as it grows.
                float ring = (now % 2400L) / 2400f;
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(2.4f * density);
                paint.setAlpha((int) (110f * (1f - ring)));
                canvas.drawCircle(cx, groundY - 10f * density,
                        (16f + ring * 30f) * density, paint);
                paint.setStyle(Paint.Style.FILL);
                paint.setAlpha(255);
                // Soil mound the seed sits in
                paint.setColor(C_SOIL);
                canvas.drawOval(cx - 46f * density, groundY - 14f * density,
                        cx + 46f * density, groundY + 16f * density, paint);
                paint.setColor(0xFF8D6E63);
                canvas.drawOval(cx - 34f * density, groundY - 15f * density,
                        cx + 30f * density, groundY + 4f * density, paint);
                // The seed itself, half-buried and clearly visible
                paint.setColor(C_SEED);
                canvas.drawOval(cx - 15f * density, groundY - 30f * density,
                        cx + 15f * density, groundY + 2f * density, paint);
                paint.setColor(0xFFA1887F);
                canvas.drawOval(cx - 7f * density, groundY - 22f * density,
                        cx + 2f * density, groundY - 11f * density, paint);
                // Crack + sprout tip rising as growth begins
                float tip = progress / 0.045f;
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(2.2f * density);
                paint.setColor(0xFF3E2723);
                canvas.drawLine(cx - 2f * density, groundY - 29f * density,
                        cx + 3f * density, groundY - 14f * density, paint);
                paint.setStyle(Paint.Style.FILL);
                if (tip > 0.08f) {
                    paint.setColor(0xFF66BB6A);
                    float th = (6f + 18f * tip) * density;
                    canvas.drawOval(cx - 3f * density, groundY - 28f * density - th,
                            cx + 13f * density, groundY - 24f * density, paint);
                    canvas.drawOval(cx - 14f * density, groundY - 26f * density - th * 0.8f,
                            cx + 2f * density, groundY - 22f * density, paint);
                }
                drawLeaves(canvas, w, h, animNow, cx, groundY, period);
                canvas.restore();
                drawCelebration(canvas, w, h, now, cx, groundY);
                return;
            }

            // Reference height capped at the normal hero height, so
            // the taller full-screen scene does not make the tree
            // itself suddenly bigger; proportions stay the same.
            // Absolute size in dp, identical on small/normal/full/
            // landscape screens; only shrinks if the view itself is
            // too small to contain it.
            float fit = Math.min(1f, Math.min(w / (300f * density),
                    h / (248f * density)));
            float refH = 248f * density * fit;
            // Species proportions (original code-drawn trees, v42):
            // 0 Oak (free), 1 Cherry Blossom, 2 Banyan, 3 Palm,
            // 4 Maple, 5 Peepal, 6 Mango, 7 Gulmohar, 8 Jacaranda,
            // 9 Redwood, 10 Willow, 11 Bonsai. Rest Premium.
            int species = Premium.treeStyle;
            // {trunkH, canopy, trunkW} scale per species.
            final float[][] SP = {
                {1f,1f,1f}, {0.94f,1.10f,0.9f}, {0.84f,1.20f,1.55f},
                {1.38f,0.92f,0.52f}, {1f,1.05f,0.95f}, {0.92f,1.16f,1.25f},
                {0.86f,1.12f,1.3f}, {0.95f,1.28f,0.8f}, {1.05f,1.12f,0.75f},
                {1.45f,0.58f,1.15f}, {0.95f,1.05f,0.9f}, {0.55f,0.85f,1.1f}};
            float trunkScale = SP[species][0];
            float canopyScale = SP[species][1];
            float trunkWScale = SP[species][2];
            float trunkH = refH * 0.42f * grow * trunkScale;
            float trunkW = Math.max(7f * density,
                    refH * 0.069f * grow * trunkWScale);
            float canopyR = refH * 0.42f * grow * canopyScale;
            float canopyY = groundY - trunkH - canopyR * 0.52f;
            float breeze = (float) (Math.sin(animNow / 1350.0) * 0.65
                    + Math.sin(animNow / 620.0 + 1.3) * 0.25
                    + Math.sin(animNow / 290.0 + 4.1) * 0.10);
            float sway = breeze * canopyR * 0.034f * (0.3f + progress)
                    * (1f - witherAmt);
            float droop = canopyR * 0.34f * witherAmt;
            float topX = cx + sway * 0.5f + refH * 0.04f * witherAmt
                    + (species == 3 ? refH * 0.10f * grow : 0f);

            // Roots
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setColor(lerpColor(C_TRUNK, C_TRUNK_W, witherAmt));
            paint.setStrokeWidth(Math.max(3f * density, trunkW * 0.22f));
            canvas.drawLine(cx - trunkW * 0.3f, groundY, cx - trunkW * 1.5f, groundY + h * 0.018f, paint);
            canvas.drawLine(cx + trunkW * 0.3f, groundY, cx + trunkW * 1.5f, groundY + h * 0.018f, paint);

            // Branches (behind canopy)
            paint.setStrokeWidth(Math.max(3.5f * density, trunkW * 0.30f));
            float by = groundY - trunkH * 0.70f;
            canvas.drawLine(cx, by, cx - refH * 0.218f * grow + sway, by - refH * 0.11f * grow + droop, paint);
            canvas.drawLine(cx, by, cx + refH * 0.218f * grow + sway, by - refH * 0.11f * grow + droop, paint);
            float by2 = groundY - trunkH * 0.86f;
            canvas.drawLine(topX, by2, cx - refH * 0.131f * grow + sway, by2 - refH * 0.09f * grow + droop, paint);
            canvas.drawLine(topX, by2, cx + refH * 0.131f * grow + sway, by2 - refH * 0.09f * grow + droop, paint);
            paint.setStrokeWidth(Math.max(2f * density, trunkW * 0.16f));
            canvas.drawLine(cx - refH * 0.131f * grow + sway, by - refH * 0.07f * grow + droop,
                    cx - refH * 0.246f * grow + sway, by - refH * 0.15f * grow + droop, paint);
            canvas.drawLine(cx + refH * 0.131f * grow + sway, by - refH * 0.07f * grow + droop,
                    cx + refH * 0.246f * grow + sway, by - refH * 0.15f * grow + droop, paint);
            paint.setStyle(Paint.Style.FILL);

            // Trunk: gently curved, tapered, with bark shading
            path.reset();
            path.moveTo(cx - trunkW / 2f, groundY);
            path.quadTo(cx - trunkW * 0.42f, groundY - trunkH * 0.55f,
                    topX - trunkW * 0.26f, groundY - trunkH);
            path.lineTo(topX + trunkW * 0.26f, groundY - trunkH);
            path.quadTo(cx + trunkW * 0.42f, groundY - trunkH * 0.55f,
                    cx + trunkW / 2f, groundY);
            path.close();
            int trunkCol = species == 9 ? 0xFF7A4A36 : C_TRUNK;
            int trunkBody = lerpColor(trunkCol, C_TRUNK_W, witherAmt);
            // Cylindrical shading: dark edges, warm lit centre-left.
            paint.setShader(new android.graphics.LinearGradient(
                    cx - trunkW * 0.55f, 0, cx + trunkW * 0.55f, 0,
                    new int[]{lerpColor(trunkBody, 0xFF241209, 0.55f),
                            lerpColor(trunkBody, 0xFFE8C39A, 0.34f),
                            trunkBody,
                            lerpColor(trunkBody, 0xFF241209, 0.62f)},
                    new float[]{0f, 0.34f, 0.62f, 1f},
                    android.graphics.Shader.TileMode.CLAMP));
            canvas.drawPath(path, paint);
            paint.setShader(null);
            if (species == 11) {
                // Bonsai pot at the base.
                paint.setStyle(Paint.Style.FILL);
                float pw = refH * 0.34f * grow, ph = refH * 0.10f * grow;
                paint.setColor(0xFF8A4B34);
                path.reset();
                path.moveTo(cx - pw / 2, groundY - ph);
                path.lineTo(cx + pw / 2, groundY - ph);
                path.lineTo(cx + pw * 0.38f, groundY);
                path.lineTo(cx - pw * 0.38f, groundY);
                path.close();
                canvas.drawPath(path, paint);
                paint.setColor(0xFFA85F42);
                canvas.drawRect(cx - pw / 2, groundY - ph,
                        cx + pw / 2, groundY - ph * 0.78f, paint);
            }
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.8f * density);
            paint.setColor(C_TRUNK_D);
            paint.setAlpha(120);
            canvas.drawLine(cx - trunkW * 0.16f, groundY - trunkH * 0.08f,
                    topX - trunkW * 0.08f, groundY - trunkH * 0.82f, paint);
            canvas.drawLine(cx + trunkW * 0.18f, groundY - trunkH * 0.05f,
                    topX + trunkW * 0.10f, groundY - trunkH * 0.66f, paint);
            paint.setAlpha(255);
            // Sunlit edge down the trunk
            paint.setStrokeWidth(Math.max(2f * density, trunkW * 0.14f));
            paint.setColor(0xFFC9A227);
            paint.setAlpha(70);
            canvas.drawLine(cx - trunkW * 0.30f, groundY - trunkH * 0.06f,
                    topX - trunkW * 0.16f, groundY - trunkH * 0.9f, paint);
            paint.setAlpha(255);
            // Bark furrows: wavy vertical grooves catching shadow.
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            for (int i = 0; i < 4; i++) {
                float fx0 = cx + (i - 1.5f) * trunkW * 0.20f;
                paint.setStrokeWidth(Math.max(1.1f * density, trunkW * 0.045f));
                paint.setColor(i % 2 == 0 ? C_TRUNK_D : 0xFFA1887F);
                paint.setAlpha(i % 2 == 0 ? 105 : 80);
                path.reset();
                path.moveTo(fx0, groundY - trunkH * 0.03f);
                path.quadTo(fx0 + trunkW * 0.07f, groundY - trunkH * 0.38f,
                        topX + (i - 1.5f) * trunkW * 0.11f, groundY - trunkH * 0.78f);
                canvas.drawPath(path, paint);
            }
            paint.setAlpha(255);
            // Bark detail: a knot, moss at the base, fine twigs.
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(C_TRUNK_D);
            paint.setAlpha(150);
            canvas.drawOval(cx + trunkW * 0.05f, groundY - trunkH * 0.34f,
                    cx + trunkW * 0.30f, groundY - trunkH * 0.26f, paint);
            paint.setColor(0xFF8D6E63);
            canvas.drawOval(cx + trunkW * 0.11f, groundY - trunkH * 0.325f,
                    cx + trunkW * 0.24f, groundY - trunkH * 0.285f, paint);
            paint.setColor(0xFF47784F);
            paint.setAlpha((int) (110f * (1f - witherAmt)));
            canvas.drawOval(cx - trunkW * 0.52f, groundY - trunkH * 0.10f,
                    cx - trunkW * 0.05f, groundY + h * 0.004f, paint);
            canvas.drawOval(cx + trunkW * 0.10f, groundY - trunkH * 0.055f,
                    cx + trunkW * 0.48f, groundY + h * 0.004f, paint);
            paint.setAlpha(255);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setColor(lerpColor(C_TRUNK_D, C_TRUNK_W, witherAmt));
            paint.setStrokeWidth(Math.max(1.4f * density, trunkW * 0.07f));
            canvas.drawLine(cx - refH * 0.218f * grow + sway, by - refH * 0.11f * grow + droop,
                    cx - refH * 0.290f * grow + sway, by - refH * 0.17f * grow + droop, paint);
            canvas.drawLine(cx + refH * 0.218f * grow + sway, by - refH * 0.11f * grow + droop,
                    cx + refH * 0.304f * grow + sway, by - refH * 0.16f * grow + droop, paint);
            canvas.drawLine(topX, groundY - trunkH,
                    cx - refH * 0.072f * grow + sway, groundY - trunkH - refH * 0.07f * grow + droop, paint);
            canvas.drawLine(topX, groundY - trunkH,
                    cx + refH * 0.087f * grow + sway, groundY - trunkH - refH * 0.06f * grow + droop, paint);
            paint.setStyle(Paint.Style.FILL);

            // Deep canopy core shadow offset toward lower-right:
            // gives the foliage real volume against the sky.
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFF0E2A1A);
            paint.setAlpha(120);
            canvas.drawCircle(cx + canopyR * 0.10f + sway * 0.4f,
                    canopyY + droop + canopyR * 0.16f, canopyR * 0.94f, paint);
            paint.setAlpha(255);
            if (species == 9) {
                drawPine(canvas, cx, canopyY + droop, canopyR, sway, animNow);
            } else if (species == 3) {
                drawPalm(canvas, topX, groundY - trunkH + droop, canopyR,
                        sway, animNow);
            } else {
                // Canopy in three depth layers (back dark -> front light),
                // each swaying a touch more than the one behind it.
                drawCanopyLayer(canvas, cx, canopyY + droop, canopyR,
                        sway * 0.55f, 1.06f, GREENS_BACK, animNow, 0.6f);
                drawCanopyLayer(canvas, cx, canopyY + droop, canopyR,
                        sway * 0.85f, 0.94f, GREENS_MID, animNow, 1.0f);
                drawCanopyLayer(canvas, cx, canopyY + droop, canopyR,
                        sway * 1.15f, 0.80f, GREENS_FRONT, animNow, 1.45f);
                if (species == 2) drawBanyanRoots(canvas, cx, canopyY + droop,
                        canopyR, sway, animNow, groundY);
                if (species == 10) drawWillowStrands(canvas, cx,
                        canopyY + droop, canopyR, sway, animNow);
            }

            // Sunlit highlights on the front layer
            if (!withered && period != 3) {
                paint.setColor(C_WHITE);
                paint.setAlpha(46);
                canvas.drawCircle(cx - canopyR * 0.34f + sway, canopyY - canopyR * 0.52f,
                        canopyR * 0.34f, paint);
                canvas.drawCircle(cx + canopyR * 0.30f + sway, canopyY - canopyR * 0.30f,
                        canopyR * 0.24f, paint);
                paint.setAlpha(255);
            }

            // Leaf speckle texture on the canopy (deterministic seeds)
            if (witherAmt < 0.85f && species != 3 && species != 9) {
                for (int i = 0; i < 380; i++) {
                    float a = leafSeed[(i * 3) % leafSeed.length] * 6.283f;
                    float rr = (0.25f + leafSeed[(i * 3 + 1) % leafSeed.length] * 0.72f)
                            * canopyR * 0.92f * (0.35f + 0.65f * progress);
                    float lx2 = cx + sway + (float) Math.cos(a) * rr;
                    float ly2 = canopyY + droop + (float) Math.sin(a) * rr * 0.82f;
                    boolean litSide = Math.sin(a) < -0.15f || Math.cos(a) < -0.35f;
                    paint.setColor(litSide
                            ? (i % 3 == 0 ? 0xFFDCE8A8 : i % 3 == 1 ? 0xFFC4D69A : 0xFF8FB573)
                            : (i % 3 == 0 ? 0xFF173F2C : i % 3 == 1 ? 0xFF2A5D3E : 0xFF47784F));
                    paint.setAlpha((int) ((litSide ? 120 : 105) * (1f - witherAmt)));
                    float lr2 = (2.0f + leafSeed[(i * 3 + 2) % leafSeed.length] * 3.0f)
                            * density * grow;
                    canvas.save();
                    canvas.translate(lx2, ly2);
                    canvas.rotate(leafSeed[(i * 5 + 1) % leafSeed.length] * 360f);
                    canvas.drawOval(-lr2, -lr2 * 0.42f, lr2, lr2 * 0.42f, paint);
                    // Centre vein so each speck reads as a leaf.
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(Math.max(0.8f, lr2 * 0.16f));
                    paint.setAlpha((int) (90f * (1f - witherAmt)));
                    canvas.drawLine(-lr2 * 0.8f, 0, lr2 * 0.8f, 0, paint);
                    paint.setStyle(Paint.Style.FILL);
                    canvas.restore();
                }
                paint.setAlpha(255);
            }

            // Flowers first, then fruit as the tree matures
            float flowerIn = smoothstep(0.68f, 0.80f, progress) * (1f - witherAmt)
                    * (species == 1 || species == 7 || species == 8 ? 1f
                    : species == 0 || species == 2 || species == 5
                    ? 0.7f : 0f);
            if (flowerIn > 0.01f) {
                paint.setColor(species == 7 ? 0xFFE64A2E
                        : species == 8 ? 0xFFB39DDB : C_FLOWER);
                paint.setAlpha((int) (255f * flowerIn));
                for (float[] f : FLOWERS) {
                    canvas.drawCircle(cx + f[0] * canopyR + sway,
                            canopyY + f[1] * canopyR,
                            Math.max(3.5f * density, canopyR * 0.045f) * flowerIn, paint);
                }
                paint.setAlpha(255);
            }
            float fruitIn = smoothstep(0.85f, 0.97f, progress) * (1f - witherAmt)
                    * (species == 0 || species == 2 || species == 6
                    || species == 5 ? 1f : 0f);
            if (fruitIn > 0.01f) {
                for (float[] f : FRUIT) {
                    float fx = cx + f[0] * canopyR + sway;
                    float fy = canopyY + f[1] * canopyR;
                    float fr = Math.max(5f * density, canopyR * 0.062f) * fruitIn;
                    paint.setColor(species == 6 ? 0xFFF2A03D
                            : species == 5 ? 0xFF7B4B94 : C_FRUIT);
                    canvas.drawCircle(fx, fy, species == 6 ? fr * 1.25f : fr, paint);
                    paint.setColor(C_WHITE);
                    paint.setAlpha(150);
                    canvas.drawCircle(fx - fr * 0.32f, fy - fr * 0.32f, fr * 0.30f, paint);
                    paint.setAlpha(255);
                }
            }

            // Sprout leaves while young
            float sproutIn = (1f - smoothstep(0.16f, 0.30f, progress)) * (1f - witherAmt);
            if (sproutIn > 0.01f) {
                paint.setColor(0xFF66BB6A);
                paint.setAlpha((int) (255f * sproutIn));
                canvas.save();
                canvas.rotate(-24f, cx, groundY - trunkH);
                canvas.drawOval(cx - refH * 0.123f * grow, groundY - trunkH - refH * 0.038f * grow,
                        cx + refH * 0.014f, groundY - trunkH + refH * 0.006f, paint);
                canvas.restore();
                canvas.save();
                canvas.rotate(24f, cx, groundY - trunkH);
                canvas.drawOval(cx - refH * 0.014f, groundY - trunkH - refH * 0.038f,
                        cx + refH * 0.123f * grow, groundY - trunkH + refH * 0.006f, paint);
                canvas.restore();
                paint.setAlpha(255);
            }

            drawLeaves(canvas, w, h, animNow, cx, groundY, period);
            canvas.restore();
            drawCelebration(canvas, w, h, now, cx, groundY);
        }

        /** Completion leaf-burst: 36 particles, gravity, flutter, fade.
         *  Deterministic seeds, zero allocation. */
        private void drawCelebration(Canvas canvas, float w, float h, long now,
                                     float cx, float groundY) {
            if (celebrateStartMs == 0) return;
            float t = (now - celebrateStartMs) / 1600f;
            if (t >= 1f) { celebrateStartMs = 0; return; }
            float ox = cx, oy = groundY - h * 0.52f;
            for (int i = 0; i < 36; i++) {
                float a = leafSeed[(i * 4) % leafSeed.length] * 6.283f;
                float sp = (0.35f + leafSeed[(i * 4 + 1) % leafSeed.length] * 0.75f);
                float vx = (float) Math.cos(a) * sp * w * 0.30f;
                float vy = -(0.55f + leafSeed[(i * 4 + 2) % leafSeed.length] * 0.6f) * h * 0.42f;
                float tt = t * 1.6f;
                float px = ox + vx * tt + (float) Math.sin(now / 300.0 + i) * 6f * density;
                float py = oy + vy * tt + 0.5f * h * 0.55f * tt * tt;
                float r = (4f + leafSeed[(i * 4 + 3) % leafSeed.length] * 5f) * density;
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(i % 4 == 0 ? 0xFFFFB300 : i % 4 == 1 ? 0xFF66BB6A
                        : i % 4 == 2 ? 0xFFF8BBD0 : 0xFFAED581);
                paint.setAlpha((int) (235f * (1f - t)));
                canvas.save();
                canvas.rotate((float) Math.sin(now / 260.0 + i * 1.3) * 70f, px, py);
                canvas.drawOval(px - r, py - r * 0.55f, px + r, py + r * 0.55f, paint);
                canvas.restore();
            }
            paint.setAlpha(255);
        }


        /** Pine: tiered conifer, tiers sway more toward the top. */
        private void drawPine(Canvas canvas, float cx, float canopyY,
                              float canopyR, float sway, long now) {
            int tiers = 6;
            for (int t = tiers - 1; t >= 0; t--) {
                float f = t / (float) (tiers - 1); // 0 top .. 1 bottom
                float tierY = canopyY - canopyR * 1.05f + f * canopyR * 1.55f;
                float halfW = canopyR * (0.22f + 0.78f * f)
                        * (0.35f + 0.65f * progress);
                float tierH = canopyR * 0.42f;
                float tierSway = sway * (1.25f - 0.75f * f)
                        + (float) Math.sin(now / 900.0 + t * 0.8)
                        * canopyR * 0.012f * (1f - witherAmt);
                int green = lerpColor(GREENS_BACK[t % 3], GREENS_FRONT[t % 3], f);
                int body = lerpColor(green, BROWNS[t % BROWNS.length], witherAmt);
                path.reset();
                path.moveTo(cx + tierSway, tierY - tierH);
                path.quadTo(cx + halfW * 0.55f + tierSway, tierY - tierH * 0.25f,
                        cx + halfW + tierSway, tierY + tierH * 0.55f);
                path.quadTo(cx + tierSway, tierY + tierH * 0.30f,
                        cx - halfW + tierSway, tierY + tierH * 0.55f);
                path.quadTo(cx - halfW * 0.55f + tierSway, tierY - tierH * 0.25f,
                        cx + tierSway, tierY - tierH);
                path.close();
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(lerpColor(body, 0xFF0E2A1A, 0.35f));
                canvas.save(); canvas.translate(0, tierH * 0.10f);
                canvas.drawPath(path, paint); canvas.restore();
                paint.setColor(body);
                canvas.drawPath(path, paint);
                // Needle strokes catching light on each tier.
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setStrokeWidth(Math.max(1.1f * density, canopyR * 0.012f));
                paint.setColor(lerpColor(body, 0xFFDCE8A8, 0.45f));
                paint.setAlpha(130);
                for (int n = -3; n <= 3; n++) {
                    float nx = cx + tierSway + n * halfW * 0.24f;
                    canvas.drawLine(nx, tierY - tierH * 0.35f,
                            nx + n * canopyR * 0.03f, tierY + tierH * 0.38f, paint);
                }
                paint.setAlpha(255);
            }
            paint.setStyle(Paint.Style.FILL);
        }

        /** Palm: arcing fronds with leaflets, each waving on its own phase. */
        private void drawPalm(Canvas canvas, float topX, float topY,
                              float canopyR, float sway, long now) {
            int fronds = 9;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            for (int i = 0; i < fronds; i++) {
                float ang = (float) Math.toRadians(-168 + i * 21);
                float len = canopyR * (1.05f + 0.18f * (i % 3))
                        * (0.35f + 0.65f * progress);
                float wave = (float) Math.sin(now / 780.0 + i * 1.15)
                        * canopyR * 0.045f * (1f - witherAmt);
                float ex = topX + (float) Math.cos(ang) * len + sway;
                float ey = topY + (float) Math.sin(ang) * len * 0.62f
                        + canopyR * 0.34f + wave;
                float mx = topX + (float) Math.cos(ang) * len * 0.55f + sway * 0.6f;
                float my = topY + (float) Math.sin(ang) * len * 0.55f
                        - canopyR * 0.16f + wave * 0.5f;
                int green = lerpColor(0xFF2E7D32, 0xFF7FA873, (i % 3) / 2f);
                int body = lerpColor(green, 0xFFA67C52, witherAmt);
                paint.setColor(body);
                paint.setStrokeWidth(Math.max(2.2f * density, canopyR * 0.028f));
                path.reset(); path.moveTo(topX, topY);
                path.quadTo(mx, my, ex, ey);
                canvas.drawPath(path, paint);
                // Leaflets along the frond.
                paint.setStrokeWidth(Math.max(1.1f * density, canopyR * 0.013f));
                paint.setAlpha(190);
                for (int k = 2; k <= 7; k++) {
                    float t = k / 8f;
                    float px = (1 - t) * (1 - t) * topX + 2 * (1 - t) * t * mx + t * t * ex;
                    float py = (1 - t) * (1 - t) * topY + 2 * (1 - t) * t * my + t * t * ey;
                    float ll = canopyR * 0.16f * (1f - t * 0.45f);
                    canvas.drawLine(px, py, px - ll * 0.55f, py + ll, paint);
                    canvas.drawLine(px, py, px + ll * 0.55f, py + ll, paint);
                }
                paint.setAlpha(255);
            }
            // Coconuts at the crown.
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(lerpColor(0xFF6D4C41, 0xFFA1887F, witherAmt));
            float cr = Math.max(4f * density, canopyR * 0.055f) * progress;
            canvas.drawCircle(topX - cr, topY + cr * 0.6f, cr, paint);
            canvas.drawCircle(topX + cr * 0.9f, topY + cr * 0.8f, cr * 0.9f, paint);
            canvas.drawCircle(topX, topY + cr * 1.3f, cr * 0.85f, paint);
        }

        /** Banyan: aerial roots hanging from the wide canopy to the soil. */
        private void drawBanyanRoots(Canvas canvas, float cx, float canopyY,
                                     float canopyR, float sway, long now,
                                     float groundY) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            for (int i = -3; i <= 3; i++) {
                if (i == 0) continue;
                float rx = cx + i * canopyR * 0.34f + sway;
                float top = canopyY + canopyR * (0.28f + 0.08f * Math.abs(i));
                float swayRoot = (float) Math.sin(now / 1300.0 + i * 1.4)
                        * canopyR * 0.02f * (1f - witherAmt);
                paint.setColor(lerpColor(C_TRUNK, C_TRUNK_W, witherAmt));
                paint.setAlpha(200);
                paint.setStrokeWidth(Math.max(2f * density,
                        canopyR * (0.030f - Math.abs(i) * 0.004f)));
                path.reset(); path.moveTo(rx, top);
                path.quadTo(rx + swayRoot, (top + groundY) / 2f,
                        rx + swayRoot * 0.4f, groundY);
                canvas.drawPath(path, paint);
            }
            paint.setAlpha(255);
            paint.setStyle(Paint.Style.FILL);
        }

        /** Willow: long drooping strands from the canopy rim. */
        private void drawWillowStrands(Canvas canvas, float cx,
                                       float canopyY, float canopyR,
                                       float sway, long now) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            for (int i = -6; i <= 6; i++) {
                float sx = cx + i * canopyR * 0.16f + sway;
                float top = canopyY - canopyR * (0.55f - Math.abs(i) * 0.06f);
                float len = canopyR * (1.25f - Math.abs(i) * 0.07f)
                        * (0.35f + 0.65f * progress);
                float wave = (float) Math.sin(now / 1100.0 + i * 0.9)
                        * canopyR * 0.05f * (1f - witherAmt);
                paint.setColor(lerpColor(i % 2 == 0 ? 0xFF7FA86B : 0xFF9DBE8C,
                        0xFFA67C52, witherAmt));
                paint.setAlpha(215);
                paint.setStrokeWidth(Math.max(1.6f * density, canopyR * 0.020f));
                path.reset(); path.moveTo(sx, top);
                path.quadTo(sx + i * canopyR * 0.05f + wave, top + len * 0.55f,
                        sx + i * canopyR * 0.09f + wave * 1.4f, top + len);
                canvas.drawPath(path, paint);
            }
            paint.setAlpha(255);
            paint.setStyle(Paint.Style.FILL);
        }

        private void drawCanopyLayer(Canvas canvas, float cx, float canopyY,
                                     float canopyR, float sway, float scale,
                                     int[] palette, long now, float parallax) {
            for (int i = 0; i < BLOBS.length; i++) {
                int green = palette[i % palette.length];
                // Deterministic per-mass variation: no two masses
                // share exactly the same green, like real foliage.
                green = lerpColor(green, i % 4 == 0 ? 0xFFDCE8A8
                        : i % 4 == 2 ? 0xFF0E2A1A : green,
                        i % 4 == 0 ? 0.14f : i % 4 == 2 ? 0.18f : 0f);
                int brown = BROWNS[i % BROWNS.length];
                int sp = Premium.treeStyle;
                if (sp == 1) // Cherry Blossom
                    green = lerpColor(green, i % 3 == 0 ? 0xFFF7C8D8
                            : 0xFFF2A8C4, 0.62f);
                else if (sp == 4) // Maple, autumn
                    green = lerpColor(green, i % 3 == 0 ? 0xFFE67E22
                            : i % 3 == 1 ? 0xFFD3542E : 0xFFE8B93C, 0.58f);
                else if (sp == 2 || sp == 6) // Banyan/Mango deep green
                    green = lerpColor(green, 0xFF14532D, 0.30f);
                else if (sp == 5) // Peepal, fresh light green
                    green = lerpColor(green, 0xFF7FB069, 0.30f);
                else if (sp == 7) // Gulmohar, flame red-orange bloom
                    green = lerpColor(green, i % 3 == 0 ? 0xFFE64A2E
                            : i % 3 == 1 ? 0xFFF07D3A : 0xFF3E7C3A, 0.55f);
                else if (sp == 8) // Jacaranda, violet bloom
                    green = lerpColor(green, i % 3 == 0 ? 0xFF9B7ED9
                            : i % 3 == 1 ? 0xFFB39DDB : 0xFF5E8C61, 0.58f);
                else if (sp == 10) // Willow, pale drooping green
                    green = lerpColor(green, 0xFF9DBE8C, 0.36f);
                else if (sp == 11) // Bonsai, deep sculpted green
                    green = lerpColor(green, 0xFF1F5C3D, 0.32f);
                int body = lerpColor(green, brown, witherAmt);
                // Fill from the middle: centre masses appear first,
                // outer masses grow in gradually as progress rises.
                float dist = (float) Math.sqrt(BLOBS[i][0] * BLOBS[i][0]
                        + BLOBS[i][1] * BLOBS[i][1]);
                float fillStart = 0.06f + 0.60f * Math.min(1f, dist);
                float fill = smoothstep(fillStart, fillStart + 0.30f,
                        Math.max(progress, witherAmt));
                if (fill <= 0.01f) continue;
                float r = canopyR * BLOBS[i][2] * scale * (1f - 0.48f * witherAmt)
                        * (0.25f + 0.75f * fill);
                float bobX = (float) Math.sin(now / 1100.0 + i * 1.37)
                        * canopyR * 0.012f * parallax * (1f - witherAmt);
                float bobY = (float) Math.cos(now / 900.0 + i * 2.11)
                        * canopyR * 0.010f * parallax * (1f - witherAmt);
                float spread = 0.35f + 0.65f * fill;
                float shapeX = sp == 2 || sp == 7 ? 1.30f
                        : sp == 1 || sp == 5 || sp == 8 ? 1.14f
                        : sp == 11 ? 1.10f : 1f;
                float shapeY = sp == 2 || sp == 7 ? 0.68f
                        : sp == 1 || sp == 8 ? 0.86f
                        : sp == 10 ? 1.12f : sp == 11 ? 0.72f : 1f;
                float bx = cx + BLOBS[i][0] * canopyR * scale * spread * shapeX
                        + sway + bobX;
                float by = canopyY + BLOBS[i][1] * canopyR * scale * spread * shapeY
                        + bobY;
                paint.setStyle(Paint.Style.FILL);
                // Underside shadow gives each foliage mass real depth.
                paint.setColor(lerpColor(body, 0xFF0E2A1A, 0.45f));
                paint.setAlpha(165);
                canvas.drawCircle(bx, by + r * 0.16f, r * 0.97f, paint);
                paint.setAlpha(255);
                paint.setColor(body);
                canvas.drawCircle(bx, by, r, paint);
                // Warm light catching the upper-left of the mass.
                paint.setColor(lerpColor(body, 0xFFF2E3B3, 0.38f));
                paint.setAlpha(120);
                canvas.drawCircle(bx - r * 0.30f, by - r * 0.34f, r * 0.58f, paint);
                paint.setAlpha(255);
                // Fine rim light along the top edge.
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(Math.max(1.2f * density, r * 0.045f));
                paint.setColor(lerpColor(body, 0xFFFFF3C4, 0.55f));
                paint.setAlpha(130);
                rect.set(bx - r, by - r, bx + r, by + r);
                canvas.drawArc(rect, 185f, 105f, false, paint);
                paint.setAlpha(255);
                paint.setStyle(Paint.Style.FILL);
                // Leaf-cluster texture: small deterministic tufts in
                // light and shade break the flat circle into foliage.
                for (int k = 0; k < 5; k++) {
                    float seed = leafSeed[(i * 7 + k * 3) % leafSeed.length];
                    float seed2 = leafSeed[(i * 5 + k * 11 + 1) % leafSeed.length];
                    float ang = seed * 6.283f;
                    float dist2 = r * (0.25f + seed2 * 0.58f);
                    float tx2 = bx + (float) Math.cos(ang) * dist2;
                    float ty2 = by + (float) Math.sin(ang) * dist2 * 0.86f;
                    float tr2 = r * (0.13f + seed * 0.13f);
                    boolean lit = Math.sin(ang) < -0.1f;
                    paint.setColor(lerpColor(body,
                            lit ? 0xFFFFF3C4 : 0xFF0E2A1A, lit ? 0.34f : 0.30f));
                    paint.setAlpha(lit ? 105 : 95);
                    canvas.drawOval(tx2 - tr2, ty2 - tr2 * 0.72f,
                            tx2 + tr2, ty2 + tr2 * 0.72f, paint);
                }
                paint.setAlpha(255);
            }
        }

        /** Falling leaves (capped) + night fireflies; zero allocation. */
        private void drawLeaves(Canvas canvas, float w, float h, long now,
                                float cx, float groundY, int period) {
            // Golden pollen motes drifting in the light (daytime):
            // calm, slow, barely-there sparkle around the tree.
            if (period < 2 && progress > 0.2f) {
                paint.setStyle(Paint.Style.FILL);
                for (int i = 0; i < 18; i++) {
                    float px2 = cx + (leafSeed[(i * 3) % leafSeed.length] - 0.5f) * w * 0.72f
                            + (float) Math.sin(now / 2400.0 + i * 1.7) * 14f * density;
                    float py2 = groundY - (0.15f + leafSeed[(i * 3 + 1) % leafSeed.length] * 0.55f)
                            * 218f * density
                            + (float) Math.cos(now / 3100.0 + i * 2.3) * 9f * density;
                    float tw = 0.5f + 0.5f * (float) Math.sin(now / 900.0 + i * 2.9);
                    paint.setColor(0xFFFFF3C4);
                    paint.setAlpha((int) (26f + 64f * tw));
                    canvas.drawCircle(px2, py2,
                            (1.1f + leafSeed[(i * 3 + 2) % leafSeed.length] * 1.7f) * density,
                            paint);
                }
                paint.setAlpha(255);
            }
            if (progress > 0.22f || witherAmt > 0.12f) {
                float fallSpan = h * 0.62f;
                for (int i = 0; i < LEAVES; i++) {
                    float sx = leafSeed[i * 4], speed = 0.5f + leafSeed[i * 4 + 1];
                    float phase = leafSeed[i * 4 + 2], size = leafSeed[i * 4 + 3];
                    float t = ((now * 0.000045f * speed) + phase) % 1f;
                    float lx = cx + (sx - 0.5f) * w * 0.62f
                            + (float) Math.sin(now / 700.0 + phase * 6.28) * 16f * density
                            + (float) Math.sin(now / 310.0 + phase * 12.0) * 5f * density;
                    float ly = h * 0.20f + t * fallSpan;
                    float lr = (4.5f + size * 4.5f) * density
                            * (Premium.treeStyle == 1 || Premium.treeStyle == 7
                            || Premium.treeStyle == 8 ? 1.35f : 1f);
                    paint.setStyle(Paint.Style.FILL);
                    int sp2 = Premium.treeStyle;
                    int leafGreen = sp2 == 1
                            ? (i % 3 == 0 ? 0xFFF7C8D8 : 0xFFF2A8C4)
                            : sp2 == 4 || sp2 == 7
                            ? (i % 3 == 0 ? 0xFFE67E22 : 0xFFD3542E)
                            : sp2 == 8
                            ? (i % 3 == 0 ? 0xFFB39DDB : 0xFF9B7ED9)
                            : i % 3 == 0 ? 0xFF81C784
                            : i % 3 == 1 ? 0xFF66BB6A : 0xFFAED581;
                    paint.setColor(lerpColor(leafGreen, 0xFFA1887F, witherAmt));
                    float fade = Math.min(1f, t / 0.08f)
                            * Math.min(1f, (1f - t) / 0.14f);
                    paint.setAlpha((int) (205f * fade));
                    canvas.save();
                    canvas.translate(lx, ly);
                    canvas.rotate((float) Math.sin(now / 560.0 + phase * 6.28) * 60f);
                    // Flutter: leaf flips edge-on and back as it falls.
                    float flip = 0.25f + 0.75f * Math.abs(
                            (float) Math.cos(now / 430.0 + phase * 9.0));
                    canvas.scale(flip, 1f);
                    canvas.drawOval(-lr, -lr * 0.55f, lr, lr * 0.55f, paint);
                    canvas.restore();
                }
                paint.setAlpha(255);
            }
            if (witherAmt > 0.05f) { // dry leaves piling under the tree
                paint.setStyle(Paint.Style.FILL);
                for (int i = 0; i < 26; i++) {
                    float px = cx + (leafSeed[(i * 3) % leafSeed.length] - 0.5f)
                            * 150f * density;
                    float py = groundY + (2f + leafSeed[(i * 3 + 1) % leafSeed.length]
                            * 12f) * density;
                    float lr = (4f + leafSeed[(i * 3 + 2) % leafSeed.length] * 5f)
                            * density;
                    paint.setColor(i % 3 == 0 ? 0xFF8D6E63
                            : i % 3 == 1 ? 0xFFA67C52 : 0xFF6D4C41);
                    paint.setAlpha((int) (220f * witherAmt));
                    canvas.drawOval(px - lr, py - lr * 0.4f, px + lr,
                            py + lr * 0.4f, paint);
                }
                paint.setAlpha(255);
            }
            if (period == 3) { // fireflies
                paint.setStyle(Paint.Style.FILL);
                for (int i = 0; i < 10; i++) {
                    float fx = cx + (leafSeed[i * 4] - 0.5f) * w * 0.8f
                            + (float) Math.sin(now / 800.0 + i * 1.7) * 12f * density;
                    float fy = groundY - h * (0.08f + leafSeed[i * 4 + 2] * 0.30f)
                            + (float) Math.cos(now / 650.0 + i * 2.3) * 8f * density;
                    int alpha = 90 + (int) (80 * (0.5 + 0.5 * Math.sin(now / 500.0 + i * 2.1)));
                    paint.setColor(0xFFFFF59D);
                    paint.setAlpha(alpha / 3);
                    canvas.drawCircle(fx, fy, 7f * density, paint);
                    paint.setAlpha(alpha);
                    canvas.drawCircle(fx, fy, 2.6f * density, paint);
                }
                paint.setAlpha(255);
            }
        }
    }

    /** Clean line icons for the bottom nav, drawn in code (no emoji). */

    /** Soft diagonal shine sweep over tree hero + flip clock. */
    private void playFocusGloss() {
        // No shine sweep over the tree (calm, no pause/start animation).
        if (timerGloss != null) timerGloss.sweep(150);
    }

    /** Glassy overlay: faint top highlight always, one soft diagonal
     *  light band sweeping across on demand. Never intercepts touches. */
    static class GlossView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path clip = new Path();
        private final RectF rect = new RectF();
        private final float radiusPx;
        private final int bandAlpha;
        private float progress = -1f; // -1 idle
        private ValueAnimator anim;

        GlossView(Context c, int radiusDp, boolean dark) {
            super(c);
            radiusPx = radiusDp * c.getResources().getDisplayMetrics().density;
            bandAlpha = dark ? 42 : 74;
            setClickable(false);
            setFocusable(false);
        }

        void sweep(long delayMs) {
            if (anim != null) anim.cancel();
            anim = ValueAnimator.ofFloat(0f, 1f);
            anim.setStartDelay(delayMs);
            anim.setDuration(1150);
            anim.setInterpolator(new PathInterpolator(0.45f, 0f, 0.25f, 1f));
            anim.addUpdateListener(a -> {
                progress = (Float) a.getAnimatedValue();
                invalidate();
            });
            anim.addListener(new android.animation.AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(android.animation.Animator a) {
                    progress = -1f; invalidate();
                }
            });
            anim.start();
        }

        @Override protected void onDetachedFromWindow() {
            if (anim != null) anim.cancel();
            super.onDetachedFromWindow();
        }

        @Override protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            rect.set(0, 0, w, h);
            clip.reset();
            clip.addRoundRect(rect, radiusPx, radiusPx, Path.Direction.CW);
            canvas.save();
            canvas.clipPath(clip);
            // Static glassy top highlight.
            paint.setShader(new LinearGradient(0, 0, 0, h * 0.55f,
                    Color.argb(bandAlpha / 3, 255, 255, 255),
                    Color.TRANSPARENT, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, w, h * 0.55f, paint);
            // Diagonal shine band, once per sweep.
            if (progress >= 0f) {
                float band = w * 0.42f;
                float cx = -band + progress * (w + band * 2f);
                float fade = (float) Math.sin(progress * Math.PI);
                int a = (int) (bandAlpha * fade);
                paint.setShader(new LinearGradient(
                        cx - band, h, cx + band, 0,
                        new int[]{Color.TRANSPARENT,
                                Color.argb(a / 2, 255, 255, 255),
                                Color.argb(a, 255, 252, 240),
                                Color.argb(a / 2, 255, 255, 255),
                                Color.TRANSPARENT},
                        new float[]{0f, 0.35f, 0.5f, 0.65f, 1f},
                        Shader.TileMode.CLAMP));
                canvas.drawRect(0, 0, w, h, paint);
            }
            paint.setShader(null);
            canvas.restore();
        }
    }

    static class NavIconView extends View {
        private final int kind; // 0 focus clock, 1 shield, 2 home, 3 goals target, 4 person
        private int color = 0xFF7A6F5C;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();

        NavIconView(Context c, int kind) {
            super(c);
            this.kind = kind;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
        }

        void setColor(int c) {
            if (color != c) { color = c; invalidate(); }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight();
            float u = Math.min(w, h) / 24f;
            paint.setColor(color);
            paint.setStrokeWidth(1.9f * u);
            path.reset();
            switch (kind) {
                case 2: // home
                    path.moveTo(4 * u, 11 * u);
                    path.lineTo(12 * u, 4 * u);
                    path.lineTo(20 * u, 11 * u);
                    path.moveTo(6.5f * u, 9.5f * u);
                    path.lineTo(6.5f * u, 20 * u);
                    path.lineTo(17.5f * u, 20 * u);
                    path.lineTo(17.5f * u, 9.5f * u);
                    canvas.drawPath(path, paint);
                    break;
                case 1: // shield
                    path.moveTo(12 * u, 3.5f * u);
                    path.lineTo(19 * u, 6 * u);
                    path.lineTo(19 * u, 11.5f * u);
                    path.cubicTo(19 * u, 16.5f * u, 16 * u, 19.5f * u, 12 * u, 21 * u);
                    path.cubicTo(8 * u, 19.5f * u, 5 * u, 16.5f * u, 5 * u, 11.5f * u);
                    path.lineTo(5 * u, 6 * u);
                    path.close();
                    canvas.drawPath(path, paint);
                    path.reset();
                    path.moveTo(9 * u, 12 * u);
                    path.lineTo(11.2f * u, 14.2f * u);
                    path.lineTo(15.2f * u, 9.8f * u);
                    canvas.drawPath(path, paint);
                    break;
                case 0: // stopwatch / focus
                    canvas.drawCircle(12 * u, 13.5f * u, 7.5f * u, paint);
                    path.moveTo(12 * u, 13.5f * u);
                    path.lineTo(12 * u, 9.5f * u);
                    path.moveTo(12 * u, 13.5f * u);
                    path.lineTo(15 * u, 15 * u);
                    path.moveTo(9.5f * u, 3.5f * u);
                    path.lineTo(14.5f * u, 3.5f * u);
                    path.moveTo(12 * u, 3.5f * u);
                    path.lineTo(12 * u, 6 * u);
                    canvas.drawPath(path, paint);
                    break;
                case 3: // target / goals
                    canvas.drawCircle(12 * u, 12 * u, 8.5f * u, paint);
                    canvas.drawCircle(12 * u, 12 * u, 4.8f * u, paint);
                    paint.setStyle(Paint.Style.FILL);
                    canvas.drawCircle(12 * u, 12 * u, 1.8f * u, paint);
                    paint.setStyle(Paint.Style.STROKE);
                    break;
                case 4: // person
                    canvas.drawCircle(12 * u, 8.5f * u, 4 * u, paint);
                    path.moveTo(4.5f * u, 20.5f * u);
                    path.cubicTo(5.5f * u, 15.5f * u, 8.5f * u, 14 * u, 12 * u, 14 * u);
                    path.cubicTo(15.5f * u, 14 * u, 18.5f * u, 15.5f * u, 19.5f * u, 20.5f * u);
                    canvas.drawPath(path, paint);
                    break;
            }
        }
    }
}
