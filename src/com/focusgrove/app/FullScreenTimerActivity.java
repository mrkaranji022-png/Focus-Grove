package com.focusgrove.app;

import android.app.Activity;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Locale;

/**
 * Full-screen focus: the tree scene fills the screen with the timer
 * running inside it as an overlay. Tap the tree to pause/resume,
 * tap Exit (or Back) to return. Pause state is written to prefs so
 * MainActivity picks it up on resume.
 */
public class FullScreenTimerActivity extends PageActivity {
    private MainActivity.FlipClockView clock;
    private MainActivity.TreeView tree;
    private TextView info, hint;
    private Button playPause;
    private final Handler h = new Handler(Looper.getMainLooper());
    private Runnable tick;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = BlockStore.prefs(this);
        Ui.apply(prefs);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);

        // Photo layout: cream page, tree scene on top, big flip clock
        // centred, "Focus \u00B7 Subject" under it, hint at the bottom,
        // exit icon top-right. Tree is unmistakable above the clock.
        FrameLayout root = new FrameLayout(this);
        root.setBackground(Ui.pageBackground());

        tree = new MainActivity.TreeView(this);
        int screenH = getResources().getDisplayMetrics().heightPixels;
        int screenW = getResources().getDisplayMetrics().widthPixels;
        boolean land = getResources().getConfiguration().orientation
                == Configuration.ORIENTATION_LANDSCAPE;
        // Landscape: tree scene on the left, clock on the right.
        FrameLayout.LayoutParams treeLp = land
                ? new FrameLayout.LayoutParams((int) (screenW * 0.42f),
                        FrameLayout.LayoutParams.MATCH_PARENT)
                : new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        (int) (screenH * 0.50f));
        treeLp.gravity = land ? Gravity.START | Gravity.CENTER_VERTICAL
                : Gravity.TOP;
        treeLp.setMargins(dp(14), dp(14), land ? 0 : dp(14), land ? dp(14) : 0);
        root.addView(tree, treeLp);

        // Exit icon, top-right (like the photo).
        Button exitBtn = primary("Exit");
        exitBtn.setTextSize(15);
        exitBtn.setBackground(Ui.rounded(Ui.CARD, 26, this));
        exitBtn.setTextColor(Ui.TEXT);
        FrameLayout.LayoutParams exitLp = new FrameLayout.LayoutParams(dp(64), dp(52));
        exitLp.gravity = Gravity.TOP | Gravity.END;
        exitLp.setMargins(0, dp(18), dp(18), 0);
        exitBtn.setLayoutParams(exitLp);
        exitBtn.setOnClickListener(v -> finish());
        root.addView(exitBtn);

        // No sticker/glyph overlay: tap toggles pause plainly.

        // Flip clock centred + info under it.
        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.VERTICAL);
        bottom.setGravity(Gravity.CENTER_HORIZONTAL);
        bottom.setPadding(dp(16), 0, dp(16), 0);
        clock = new MainActivity.FlipClockView(this);
        Premium.refreshTreeStyle(prefs);
        String face = prefs.getString("clockFace", "Flip");
        if (Premium.isPremiumFace(face) && !Premium.isUnlocked(prefs)) face = "Flip";
        clock.setFace(face);
        clock.setText("00:00");
        bottom.addView(clock, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(land ? 150 : 178)));
        info = center("", 17, Ui.PRIMARY_DARK, true);
        info.setPadding(0, dp(14), 0, 0);
        bottom.addView(info);
        FrameLayout.LayoutParams bottomLp = land
                ? new FrameLayout.LayoutParams((int) (screenW * 0.54f),
                        FrameLayout.LayoutParams.WRAP_CONTENT)
                : new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.WRAP_CONTENT);
        bottomLp.gravity = land ? Gravity.END | Gravity.CENTER_VERTICAL
                : Gravity.CENTER;
        if (!land) bottomLp.topMargin = (int) (screenH * 0.20f);
        else bottomLp.setMargins(0, 0, dp(18), 0);
        root.addView(bottom, bottomLp);

        hint = center("Tap anywhere to pause", 14, Ui.MUTED, false);
        FrameLayout.LayoutParams hintLp = land
                ? new FrameLayout.LayoutParams((int) (screenW * 0.54f),
                        FrameLayout.LayoutParams.WRAP_CONTENT)
                : new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.WRAP_CONTENT);
        hintLp.gravity = land ? Gravity.BOTTOM | Gravity.END : Gravity.BOTTOM;
        hintLp.setMargins(dp(20), 0, dp(20), dp(land ? 16 : 26));
        root.addView(hint, hintLp);

        // Kept for state text; not shown (tap anywhere pauses, like photo).
        playPause = primary("Pause");
        playPause.setVisibility(View.GONE);
        playPause.setOnClickListener(v -> togglePause());
        root.addView(playPause, new FrameLayout.LayoutParams(dp(1), dp(1)));

        root.setClickable(true);
        root.setOnClickListener(v -> togglePause());
        setContentView(root);

        // No entrance scale/fade: same tree, same size, calmly.

        tick = () -> {
            refresh();
            h.postDelayed(tick, 400);
        };
        refresh();
    }

    private boolean running() {
        return BlockStore.sessionActive(this) || prefs.getInt("state", 0) == 1;
    }

    private void togglePause() {
        if (!running()) return;
        tree.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        boolean paused = prefs.getBoolean("paused", false);
        long now = System.currentTimeMillis();
        SharedPreferences.Editor e = prefs.edit();
        if (!paused) {
            // Freeze tree at exactly its current on-screen size.
            e.putBoolean("paused", true).putLong("pauseStartMs", now)
             .putFloat("pausedGrowth", tree.freeze());
        } else {
            long shift = now - prefs.getLong("pauseStartMs", now);
            tree.unfreeze(); // grow on from exactly there
            e.putBoolean("paused", false).putLong("pauseStartMs", 0)
             .putFloat("pausedGrowth", -1f)
             .putLong("endTimeMs", prefs.getLong("endTimeMs", 0) + shift)
             .putLong("startTimeMs", prefs.getLong("startTimeMs", now) + shift);
        }
        e.commit(); // survive an immediate recents-swipe kill
        SessionService.sync(this);
        // Instant, calm state change: no animation at all.
        refresh();
    }

    private void refresh() {
        String subj = prefs.getString("currentSubject", "");
        String mode = prefs.getString("currentMode", "");
        info.setText( (subj.isEmpty() ? "Focus Grove" : "Focus \u00B7 " + subj));
        boolean paused = prefs.getBoolean("paused", false);
        playPause.setText(prefs.getBoolean("paused", false) ? "Resume" : "Pause");
        playPause.setVisibility(View.GONE);
        hint.setText(running()
                ? (prefs.getBoolean("paused", false) ? "Tap anywhere to resume" : "Tap anywhere to pause")
                : "Start a session from the Focus tab");
        long frozenAt = paused ? prefs.getLong("pauseStartMs",
                System.currentTimeMillis()) : System.currentTimeMillis();
        if (BlockStore.flowActive(this)) {
            long el = Math.max(0, frozenAt - BlockStore.sessionStartMs(this));
            clock.setText(fmt(el / 1000));
            tree.setProgress(MainActivity.TreeView.growthFor(el / 3600000f), false);
        } else if (running()) {
            long left = Math.max(0, BlockStore.sessionEndMs(this) - frozenAt);
            clock.setText(fmt((left + 999) / 1000));
            long total = BlockStore.sessionTotalMs(this);
            float frac = total > 0 ? 1f - (float) left / total : 0f;
            String phase = prefs.getString("phase", "focus");
            int round = prefs.getInt("round", 1);
            int rounds = prefs.getInt("roundsTotal", 1);
            boolean segmented = rounds > 1 && ("Pomodoro".equals(mode)
                    || prefs.getBoolean("planSegmented", false));
            if ("longbreak".equals(phase)) frac = 1f;
            else if ("break".equals(phase) && rounds > 0)
                frac = (float) round / (float) rounds;
            else if (segmented)
                frac = ((round - 1) + Math.max(0f, Math.min(1f, frac)))
                        / (float) rounds;
            tree.setProgress(MainActivity.TreeView.growthFor(frac), false);
        } else {
            clock.setText(fmt((prefs.getBoolean("planSegmented", false)
                    ? prefs.getInt("planFocus", 25)
                    : prefs.getInt("selectedMinutes", 25)) * 60L));
            // Idle = seed in soil; but never cut a wither short.
            if (!tree.isWithering())
                tree.setProgress(MainActivity.TreeView.IDLE_GROWTH, false);
        }
        if (paused && running()) {
            float g = prefs.getFloat("pausedGrowth", -1f);
            if (g >= 0f) tree.showFrozen(g); // exact paused size
            else {
                // Paused by an older version: adopt + persist.
                g = tree.freezeToTarget();
                prefs.edit().putFloat("pausedGrowth", g).commit();
            }
        }
    }

    String fmt(long s) {
        return s >= 3600
                ? String.format(Locale.US, "%d:%02d:%02d", s / 3600, (s % 3600) / 60, s % 60)
                : String.format(Locale.US, "%02d:%02d", s / 60, s % 60);
    }

    @Override protected void onResume() {
        super.onResume();
        h.removeCallbacks(tick);
        h.post(tick);
    }

    @Override protected void onPause() {
        super.onPause();
        h.removeCallbacks(tick);
    }

    @Override public void finish() {
        super.finish();
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
    }
}
