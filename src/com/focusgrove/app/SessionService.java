package com.focusgrove.app;

import android.app.Notification;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Foreground service that keeps an active focus session and/or the
 * ambient mix alive while the app is minimized, the screen is off, or
 * another app is in front. The timer is driven by the saved end
 * timestamp, so it stays correct; when a phase ends in the background
 * this service records it and posts a completion notification.
 * Everything is local: no network, no account.
 */
public class SessionService extends Service {
    static final String ACTION_PAUSE_TOGGLE = "com.focusgrove.app.PAUSE_TOGGLE";
    static final String ACTION_STOP_AMBIENT = "com.focusgrove.app.STOP_AMBIENT";
    private static final int NOTIF_ID = 150;
    private static final int DONE_NOTIF_ID = 151;

    /** One shared ambient player for the whole process, so rotating or
     *  leaving the app never cuts the sound. */
    private static final AmbientPlayer AMBIENT = new AmbientPlayer();
    static AmbientPlayer ambient() { return AMBIENT; }

    static volatile boolean running = false;
    /** True while MainActivity is in front (its own ticker then owns
     *  phase transitions; this service handles them otherwise). */
    static volatile boolean activityForeground = false;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private PowerManager.WakeLock wakeLock;
    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            tick();
            if (running) handler.postDelayed(this, 1000L);
        }
    };

    /** Start the service when a session or ambient sound needs it,
     *  stop it when neither does. Call from the foreground UI. */
    static void sync(Context c) {
        SharedPreferences p = BlockStore.prefs(c);
        boolean needed = p.getInt("state", 0) == 1 || AMBIENT.anyOn()
                || BlockStore.strictActive(c);
        try {
            if (needed) {
                Intent i = new Intent(c, SessionService.class);
                if (running) c.startService(i);
                else c.startForegroundService(i);
            } else if (running) {
                c.stopService(new Intent(c, SessionService.class));
            }
        } catch (Exception ignored) { }
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public void onCreate() {
        super.onCreate();
        running = true;
        Notify.ensureChannel(this);
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        if (pm != null) {
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,
                    "FocusGrove:session");
            wakeLock.setReferenceCounted(false);
        }
        startForeground(NOTIF_ID, buildNotification(),
                Build.VERSION.SDK_INT >= 29
                        ? ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK : 0);
        handler.post(ticker);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null ? intent.getAction() : null;
        if (ACTION_PAUSE_TOGGLE.equals(action)) togglePause();
        else if (ACTION_STOP_AMBIENT.equals(action)) {
            AMBIENT.stop();
            BlockStore.prefs(this).edit().putInt("ambientMask", 0).commit();
        }
        refresh();
        return START_STICKY;
    }

    @Override public void onDestroy() {
        running = false;
        handler.removeCallbacks(ticker);
        releaseWakeLock();
        super.onDestroy();
    }

    private void togglePause() {
        SharedPreferences p = BlockStore.prefs(this);
        if (p.getInt("state", 0) != 1) return;
        long now = System.currentTimeMillis();
        SharedPreferences.Editor e = p.edit();
        if (!p.getBoolean("paused", false)) {
            // Exact on-screen size if a tree is alive in-process;
            // otherwise the frozen-moment size from timestamps.
            float g = MainActivity.TreeView.displayedGrowth();
            if (g < 0f) g = growthAt(p, now);
            MainActivity.TreeView.freezeShared();
            e.putBoolean("paused", true).putLong("pauseStartMs", now)
             .putFloat("pausedGrowth", g);
        } else {
            long shift = now - p.getLong("pauseStartMs", now);
            MainActivity.TreeView.unfreezeShared();
            e.putBoolean("paused", false).putLong("pauseStartMs", 0)
             .putFloat("pausedGrowth", -1f)
             .putLong("endTimeMs", p.getLong("endTimeMs", 0) + shift)
             .putLong("startTimeMs", p.getLong("startTimeMs", now) + shift);
        }
        e.commit();
    }

    /** Tree growth for the session at a given moment (mirrors
     *  MainActivity.renderSessionClock). */
    private float growthAt(SharedPreferences p, long atMs) {
        String mode = p.getString("currentMode", "");
        String phase = p.getString("phase", "focus");
        int rounds = p.getInt("roundsTotal", 1);
        boolean segmented = rounds > 1 && ("Pomodoro".equals(mode)
                || p.getBoolean("planSegmented", false));
        if ("longbreak".equals(phase)) return 1f;
        if ("break".equals(phase))
            return MainActivity.TreeView.growthFor(
                    rounds > 0 ? (float) p.getInt("round", 1) / rounds : 0f);
        if ("Flow State".equals(mode) && !segmented) {
            long el = Math.max(0, atMs - p.getLong("startTimeMs", atMs));
            return MainActivity.TreeView.growthFor(el / 3600000f);
        }
        long total = p.getLong("totalMs", 0);
        long left = Math.max(0, p.getLong("endTimeMs", atMs) - atMs);
        float frac = total > 0 ? 1f - (float) left / (float) total : 0f;
        if (segmented && rounds > 1)
            frac = ((p.getInt("round", 1) - 1)
                    + Math.max(0f, Math.min(1f, frac))) / (float) rounds;
        return MainActivity.TreeView.growthFor(frac);
    }

    private void tick() {
        SharedPreferences p = BlockStore.prefs(this);
        boolean session = p.getInt("state", 0) == 1;
        if (session && !activityForeground) handleExpiry(p);
        refresh();
    }

    /** After handling an action or a transition: update the ongoing
     *  notification, wake lock, and stop if nothing needs us. */
    private void refresh() {
        SharedPreferences p = BlockStore.prefs(this);
        boolean session = p.getInt("state", 0) == 1;
        boolean ambient = AMBIENT.anyOn();
        boolean strict = BlockStore.strictActive(this);
        if (!session && !ambient && !strict) {
            releaseWakeLock();
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
            return;
        }
        boolean awake = ambient || (session && !p.getBoolean("paused", false));
        if (awake) acquireWakeLock(); else releaseWakeLock();
        android.app.NotificationManager nm = (android.app.NotificationManager)
                getSystemService(NOTIFICATION_SERVICE);
        if (nm != null) {
            try { nm.notify(NOTIF_ID, buildNotification()); }
            catch (Exception ignored) { }
        }
    }

    private void acquireWakeLock() {
        try {
            if (wakeLock != null && !wakeLock.isHeld())
                wakeLock.acquire(2L * 60 * 60 * 1000);
        } catch (Exception ignored) { }
    }

    private void releaseWakeLock() {
        try {
            if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        } catch (Exception ignored) { }
    }

    private Notification buildNotification() {
        SharedPreferences p = BlockStore.prefs(this);
        boolean session = p.getInt("state", 0) == 1;
        boolean paused = p.getBoolean("paused", false);
        String subject = p.getString("currentSubject", "");
        String mode = p.getString("currentMode", "Focus");
        String phase = p.getString("phase", "focus");
        long end = p.getLong("endTimeMs", 0);
        long start = p.getLong("startTimeMs", 0);
        boolean flow = "Flow State".equals(mode) && "focus".equals(phase)
                && !segmented(p);

        String title;
        String text;
        if (session) {
            title = "Focus Grove · " + mode;
            if (paused) {
                text = subject + " · Paused";
            } else if (flow) {
                text = subject + " · " + fmtElapsed(
                        System.currentTimeMillis() - start) + " in flow";
            } else {
                String phaseName = "break".equals(phase) ? "Break"
                        : "longbreak".equals(phase) ? "Long break" : "Focus";
                text = subject + " · " + phaseName + " · "
                        + fmt(Math.max(0, end - System.currentTimeMillis()))
                        + " left";
            }
            if (AMBIENT.anyOn()) text += " · " + ambientNames();
        } else if (BlockStore.strictActive(this)) {
            // Strict Mode keep-alive: this foreground service also
            // stops ColorOS from killing the app (and with it the
            // accessibility blocking) while Strict Mode runs.
            title = "Focus Grove · Strict Mode";
            text = "Blocked apps stay blocked · "
                    + fmt(BlockStore.strictUntil(this)
                            - System.currentTimeMillis()) + " left";
            if (AMBIENT.anyOn()) text += " · " + ambientNames();
        } else {
            title = "Focus Grove · Ambient mix";
            text = ambientNames() + " playing";
        }

        Intent open = new Intent(this, MainActivity.class);
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent openPi = PendingIntent.getActivity(this, NOTIF_ID, open,
                PendingIntent.FLAG_UPDATE_CURRENT
                        | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = new Notification.Builder(this, Notify.CHANNEL);
        b.setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle(title).setContentText(text)
                .setContentIntent(openPi).setOngoing(true)
                .setOnlyAlertOnce(true).setShowWhen(false);
        if (session && !paused && !flow && end > 0) {
            b.setWhen(end).setShowWhen(true)
                    .setUsesChronometer(true).setChronometerCountDown(true);
        } else if (session && !paused && flow && start > 0) {
            b.setWhen(start).setShowWhen(true).setUsesChronometer(true);
        } else if (!session && BlockStore.strictActive(this)) {
            b.setWhen(BlockStore.strictUntil(this)).setShowWhen(true)
                    .setUsesChronometer(true).setChronometerCountDown(true);
        }
        if (session) {
            b.addAction(new Notification.Action.Builder(null,
                    paused ? "Resume" : "Pause",
                    actionIntent(ACTION_PAUSE_TOGGLE, 1)).build());
        }
        if (AMBIENT.anyOn()) {
            b.addAction(new Notification.Action.Builder(null, "Stop sound",
                    actionIntent(ACTION_STOP_AMBIENT, 2)).build());
        }
        return b.build();
    }

    private PendingIntent actionIntent(String action, int code) {
        Intent i = new Intent(this, SessionService.class).setAction(action);
        return PendingIntent.getService(this, code, i,
                PendingIntent.FLAG_UPDATE_CURRENT
                        | PendingIntent.FLAG_IMMUTABLE);
    }

    private String ambientNames() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 6; i++) {
            if (!AMBIENT.isOn(i)) continue;
            if (sb.length() > 0) sb.append(" + ");
            sb.append(AmbientPlayer.NAMES[i]);
        }
        return sb.length() == 0 ? "Ambient" : sb.toString();
    }

    private boolean segmented(SharedPreferences p) {
        return p.getInt("roundsTotal", 1) > 1
                && ("Pomodoro".equals(p.getString("currentMode", ""))
                    || p.getBoolean("planSegmented", false));
    }

    /** Phase transitions when the activity is not in front. Mirrors
     *  MainActivity.tick(); both run on the main thread, and the
     *  activityForeground flag decides who owns a transition. */
    private void handleExpiry(SharedPreferences p) {
        if (p.getBoolean("paused", false)) return;
        long now = System.currentTimeMillis();
        for (int guard = 0; guard < 50; guard++) {
            if (p.getInt("state", 0) != 1) return;
            String phase = p.getString("phase", "focus");
            String mode = p.getString("currentMode", "");
            long end = p.getLong("endTimeMs", 0);
            if (end <= 0 || now < end) return; // flow or still running
            int planFocus = p.getInt("planFocus", 25);
            int planBreak = p.getInt("planBreak", 5);
            int round = p.getInt("round", 1);
            int roundsTotal = p.getInt("roundsTotal", 1);
            String subject = p.getString("currentSubject", "");
            if ("focus".equals(phase) && segmented(p)) {
                record(p, planFocus, planFocus, subject + " • " + mode
                        + " round " + round + "/" + roundsTotal + " - "
                        + planFocus + " min focus - tree grown (+"
                        + planFocus + " coins)", end);
                if (round < roundsTotal) {
                    p.edit().putString("phase", "break")
                            .putLong("totalMs", planBreak * 60000L)
                            .putLong("endTimeMs", end + planBreak * 60000L)
                            .commit();
                    Notify.show(this, DONE_NOTIF_ID, "Round complete 🌳",
                            subject + " round " + round + " done. Break time!",
                            false);
                } else {
                    p.edit().putString("phase", "longbreak")
                            .putLong("totalMs", 15 * 60000L)
                            .putLong("endTimeMs", end + 15 * 60000L)
                            .commit();
                    Notify.show(this, DONE_NOTIF_ID, "Pomodoro complete 🌳",
                            "All " + roundsTotal + " rounds of " + subject
                                    + " done. Long break!", false);
                }
            } else if ("break".equals(phase)) {
                p.edit().putInt("round", round + 1)
                        .putString("phase", "focus")
                        .putLong("startTimeMs", end)
                        .putLong("totalMs", planFocus * 60000L)
                        .putLong("endTimeMs", end + planFocus * 60000L)
                        .commit();
                Notify.show(this, DONE_NOTIF_ID, "Break over",
                        "Round " + (round + 1) + " of " + subject
                                + " — back to focus!", false);
            } else if ("longbreak".equals(phase)) {
                finish(p);
                Notify.show(this, DONE_NOTIF_ID, "Long break over",
                        "Your forest is growing. Plant another tree?", false);
                return;
            } else {
                int minutes = (int) (p.getLong("totalMs", 0) / 60000L);
                record(p, minutes, minutes, subject + " • " + mode + " - "
                        + minutes + " min focus - tree grown (+"
                        + minutes + " coins)", end);
                finish(p);
                Notify.show(this, DONE_NOTIF_ID, "Session complete 🌳",
                        minutes + " min of " + subject + " complete. +"
                                + minutes + " coins", false);
                return;
            }
        }
    }

    private void finish(SharedPreferences p) {
        p.edit().putInt("state", 0).putString("phase", "focus")
                .putBoolean("paused", false).putFloat("pausedGrowth", -1f)
                .putBoolean("recorded", true)
                .commit();
    }

    /** Same stats/history/log writes as MainActivity.recordSession.
     *  eventMs = scheduled end, so a block ending before midnight
     *  still counts for that day even if processed after it. */
    private void record(SharedPreferences p, int minutes, int coins,
                        String historyLine, long eventMs) {
        String eventDay = new SimpleDateFormat("yyyy-MM-dd", Locale.US)
                .format(new Date(eventMs));
        SharedPreferences.Editor e = p.edit();
        e.putInt("totalMinutes", p.getInt("totalMinutes", 0) + minutes);
        e.putInt("treesGrown", p.getInt("treesGrown", 0) + 1);
        e.putInt("coins", p.getInt("coins", 0) + coins);
        String bucketDay = p.getString("todayDate", "");
        if (eventDay.equals(bucketDay)) {
            e.putInt("todaySessions", p.getInt("todaySessions", 0) + 1);
            e.putInt("todayMinutes", p.getInt("todayMinutes", 0) + minutes);
        } else if (bucketDay.compareTo(eventDay) < 0) {
            e.putString("todayDate", eventDay);
            e.putInt("todaySessions", 1);
            e.putInt("todayMinutes", minutes);
        }
        String stamp = new SimpleDateFormat("dd MMM, hh:mm a", Locale.US)
                .format(new Date(eventMs));
        String old = p.getString("history", "");
        String[] lines = old.isEmpty() ? new String[0] : old.split("\n");
        StringBuilder sb = new StringBuilder(stamp + " - " + historyLine);
        for (int i = 0; i < Math.min(lines.length, 9); i++)
            sb.append("\n").append(lines[i]);
        e.putString("history", sb.toString());
        e.commit();

        String subject = p.getString("currentSubject", "")
                .replace("|", " ").replace("\n", " ");
        String line = eventMs + "|" + minutes
                + "|grown|" + coins + "|" + subject + "|"
                + p.getString("currentMode", "")
                + "|" + Premium.normalizeTree(p.getString("treeStyle", "Oak"));
        List<String> log = new ArrayList<String>();
        String oldLog = p.getString("sessionLog", "");
        if (!oldLog.isEmpty()) {
            for (String l : oldLog.split("\n"))
                if (!l.trim().isEmpty()) log.add(l);
        }
        log.add(line);
        while (log.size() > 1000) log.remove(0);
        StringBuilder lb = new StringBuilder();
        for (String l : log) {
            if (lb.length() > 0) lb.append("\n");
            lb.append(l);
        }
        p.edit().putString("sessionLog", lb.toString()).commit();
    }

    private String fmt(long ms) {
        long s = Math.max(0, (ms + 999) / 1000);
        return s >= 3600
                ? String.format(Locale.US, "%d:%02d:%02d",
                        s / 3600, (s % 3600) / 60, s % 60)
                : String.format(Locale.US, "%02d:%02d", s / 60, s % 60);
    }

    private String fmtElapsed(long ms) {
        long s = Math.max(0, ms / 1000);
        return s >= 3600
                ? String.format(Locale.US, "%d:%02d:%02d",
                        s / 3600, (s % 3600) / 60, s % 60)
                : String.format(Locale.US, "%02d:%02d", s / 60, s % 60);
    }
}
