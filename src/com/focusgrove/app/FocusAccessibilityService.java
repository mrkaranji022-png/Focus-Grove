package com.focusgrove.app;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.view.accessibility.AccessibilityEvent;

import java.util.HashSet;
import java.util.Set;

/**
 * Watches only which app comes to the foreground (package name from
 * window events). canRetrieveWindowContent=false in the service config,
 * so it cannot read screen content, text, or anything typed.
 * Package names are compared in memory against the user's blocked list
 * and then discarded — nothing is logged, stored, or sent anywhere.
 *
 * v20 hardening (Shield/Strict were not blocking reliably):
 *  - Heartbeat every 20s while connected, so the UI can tell
 *    "switched on" apart from "actually running" when ColorOS/Oppo
 *    silently kills the service.
 *  - Also listens to window-content changes, not only window-state
 *    changes: some apps/recents switches never fire a state change,
 *    so the blocked app used to slip through.
 *  - If the breathing pause screen does not actually appear (some
 *    OEM builds block background activity launches), falls back to
 *    sending the user Home, so the blocked app is still closed.
 *  - Blocked/exempt lists are cached briefly instead of resolving
 *    the launcher/dialer through PackageManager on every event.
 */
public class FocusAccessibilityService extends AccessibilityService {

    private final Handler handler = new Handler(Looper.getMainLooper());
    private String lastBlockedPkg = null;
    private long lastBlockAtMs = 0;
    private Set<String> cachedBlocked = new HashSet<String>();
    private Set<String> cachedExempt = new HashSet<String>();
    private long cacheAtMs = 0;

    private final Runnable heartbeat = new Runnable() {
        @Override public void run() {
            BlockStore.setA11yConnected(FocusAccessibilityService.this, true);
            handler.postDelayed(this, 20000L);
        }
    };

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null) return;
        int type = event.getEventType();
        if (type != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                && type != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {
            return;
        }
        CharSequence pkgCs = event.getPackageName();
        if (pkgCs == null) return;
        String pkg = pkgCs.toString();
        if (pkg.equals(getPackageName())) return;

        // Only act during a live focus session or Strict Mode.
        if (!BlockStore.blockingActive(this)) return;

        long now = System.currentTimeMillis();
        if (now - cacheAtMs > 2000L) {
            cachedBlocked = BlockStore.blockedApps(this);
            cachedExempt = BlockStore.exemptPackages(this);
            cacheAtMs = now;
        }
        boolean reelsApp = pkg.equals("com.google.android.youtube")
            || pkg.equals("com.instagram.android") || pkg.equals("com.facebook.katana");
        boolean reelsBlock = reelsApp && Premium.isUnlocked(this)
            && BlockStore.prefs(this).getBoolean("reelsBlock", false);
        if (!reelsBlock && (cachedBlocked.isEmpty() || !cachedBlocked.contains(pkg))) return;

        // Never block ourselves, launcher, Settings, phone/dialer, emergency.
        if (cachedExempt.contains(pkg)) return;

        // Throttle: don't relaunch the block screen in a tight loop,
        // but do retry if the user is still sitting in the app.
        if (pkg.equals(lastBlockedPkg) && now - lastBlockAtMs < 2500L) return;
        lastBlockedPkg = pkg;
        lastBlockAtMs = now;
        launchBlockScreen(pkg, now);
    }

    private void launchBlockScreen(final String pkg, final long launchedAtMs) {
        boolean launched = false;
        try {
            Intent i = new Intent(this, BlockActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_CLEAR_TOP
                    | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            i.putExtra(BlockActivity.EXTRA_BLOCKED_PKG, pkg);
            startActivity(i);
            launched = true;
        } catch (Exception ignored) { }
        if (!launched) {
            performGlobalAction(GLOBAL_ACTION_HOME);
            return;
        }
        // Some OEM builds (ColorOS popup/background restrictions)
        // silently swallow the launch. BlockActivity stamps
        // "blockShownAt" when it really reaches the screen; if that
        // stamp is missing shortly after, send the user Home so the
        // blocked app does not stay open.
        handler.postDelayed(new Runnable() {
            @Override public void run() {
                long shownAt = BlockStore.prefs(FocusAccessibilityService.this)
                        .getLong("blockShownAt", 0);
                if (shownAt < launchedAtMs
                        && BlockStore.blockingActive(
                                FocusAccessibilityService.this)) {
                    performGlobalAction(GLOBAL_ACTION_HOME);
                }
            }
        }, 900L);
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        // Make sure both event types are really registered, even if
        // the system cached an older service config across updates.
        try {
            AccessibilityServiceInfo info = getServiceInfo();
            if (info != null) {
                info.eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                        | AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED;
                info.notificationTimeout = 100;
                setServiceInfo(info);
            }
        } catch (Exception ignored) { }
        cacheAtMs = 0;
        handler.removeCallbacks(heartbeat);
        handler.post(heartbeat);
    }

    @Override
    public boolean onUnbind(Intent intent) {
        handler.removeCallbacks(heartbeat);
        BlockStore.setA11yConnected(this, false);
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacks(heartbeat);
        BlockStore.setA11yConnected(this, false);
        super.onDestroy();
    }

    @Override
    public void onInterrupt() {
        // Nothing to interrupt; we hold no state beyond the throttle fields.
    }
}
