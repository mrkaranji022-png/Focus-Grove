package com.focusgrove.app;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.accessibility.AccessibilityManager;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Shared state for app blocking. Everything lives in app-private
 * SharedPreferences on the phone. Nothing is logged, stored elsewhere,
 * or transmitted (the app has no INTERNET permission at all).
 */
final class BlockStore {

    static final String PREFS = "focus_grove";
    static final String KEY_BLOCKED = "blockedApps";
    static final int STATE_RUNNING = 1;

    private BlockStore() {}

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static Set<String> blockedApps(Context c) {
        Set<String> s = prefs(c).getStringSet(KEY_BLOCKED, null);
        return s == null ? new HashSet<String>() : new HashSet<String>(s);
    }

    static void setBlocked(Context c, String pkg, boolean blocked) {
        Set<String> s = blockedApps(c);
        if (blocked) s.add(pkg); else s.remove(pkg);
        prefs(c).edit().putStringSet(KEY_BLOCKED, s).commit();
    }

    /**
     * True only while a focus phase is actually running: not during a
     * Pomodoro break/long break (blocking OFF then), and Flow State counts
     * as active until the user taps Finish/Give Up (it has no end time).
     */
    static boolean strictActive(Context c) {
        return prefs(c).getLong("strictUntil", 0) > System.currentTimeMillis();
    }

    static boolean blockingActive(Context c) {
        return sessionActive(c) || strictActive(c) || scheduleActive(c);
    }

    static boolean sessionActive(Context c) {
        SharedPreferences p = prefs(c);
        if (p.getInt("state", 0) != STATE_RUNNING) return false;
        if (!"focus".equals(p.getString("phase", "focus"))) return false;
        // Pausing must not become a way around the shield: a paused
        // focus session still blocks (its end time slides on resume,
        // so it may already be in the past while paused).
        if (p.getBoolean("paused", false)) return true;
        if ("Flow State".equals(p.getString("currentMode", ""))
                && !(p.getBoolean("planSegmented", false)
                     && p.getInt("roundsTotal", 1) > 1)) return true;
        return System.currentTimeMillis() < p.getLong("endTimeMs", 0);
    }

    static boolean scheduleActive(Context c){
        java.util.Set<String> set=prefs(c).getStringSet("shieldSchedules",null);
        if(set==null||set.isEmpty())return false;
        int h=java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
        for(String t:set){try{String[]a=t.split("-");int st=Integer.parseInt(a[0]),en=Integer.parseInt(a[1]);
            if(h>=st&&h<en)return true;}catch(Exception ignored){}}
        return false;
    }
    static long strictUntil(Context c) {
        return prefs(c).getLong("strictUntil", 0);
    }

    static boolean flowActive(Context c) {
        SharedPreferences p = prefs(c);
        return sessionActive(c) && "Flow State".equals(p.getString("currentMode", ""))
                && !(p.getBoolean("planSegmented", false)
                     && p.getInt("roundsTotal", 1) > 1);
    }

    static long sessionStartMs(Context c) {
        return prefs(c).getLong("startTimeMs", 0);
    }

    static String sessionSubject(Context c) {
        return prefs(c).getString("currentSubject", "");
    }

    static String sessionMode(Context c) {
        return prefs(c).getString("currentMode", "");
    }

    static long sessionEndMs(Context c) {
        return prefs(c).getLong("endTimeMs", 0);
    }

    static long sessionTotalMs(Context c) {
        return prefs(c).getLong("totalMs", 0);
    }

    /** Parse ENABLED_ACCESSIBILITY_SERVICES value. Handles colon list,
     *  relative class names (pkg/.Service), full names, case differences. */
    static boolean parseEnabled(String enabled, String pkg, String cls) {
        if (enabled == null || enabled.trim().isEmpty()) return false;
        String shortCls = cls.startsWith(pkg) ? cls.substring(pkg.length()) : cls;
        for (String part : enabled.split(":")) {
            String e = part.trim();
            if (e.isEmpty()) continue;
            int slash = e.indexOf('/');
            if (slash < 0) continue;
            String ePkg = e.substring(0, slash).trim();
            String eCls = e.substring(slash + 1).trim();
            if (!ePkg.equalsIgnoreCase(pkg)) continue;
            if (eCls.equalsIgnoreCase(cls) || eCls.equalsIgnoreCase(shortCls)
                    || eCls.equalsIgnoreCase("." + cls.substring(cls.lastIndexOf('.') + 1))) {
                return true;
            }
        }
        return false;
    }

    // Accessibility state: OFF = not switched on in Settings;
    // ENABLED_NOT_RUNNING = switched on but the service is not alive
    // (some OEM builds, e.g. ColorOS, kill it silently — the old code
    // trusted a stale "connected" flag forever and kept showing ON
    // while nothing was actually blocked);
    // RUNNING = switched on AND heartbeating, so blocking really works.
    static final int A11Y_OFF = 0;
    static final int A11Y_ENABLED_NOT_RUNNING = 1;
    static final int A11Y_RUNNING = 2;

    /** The service writes a heartbeat every ~20s while connected. */
    static boolean a11yAlive(Context c) {
        SharedPreferences p = prefs(c);
        return p.getBoolean("a11yConnected", false)
                && System.currentTimeMillis()
                        - p.getLong("a11yConnectedAt", 0) < 75000L;
    }

    static int a11yState(Context c) {
        if (a11yAlive(c)) return A11Y_RUNNING;
        return accessibilityEnabled(c)
                ? A11Y_ENABLED_NOT_RUNNING : A11Y_OFF;
    }

    /** Is our AccessibilityService switched on in system settings?
     *  Two signals: secure setting and AccessibilityManager. The
     *  service's own connected flag is NOT trusted here any more:
     *  if the system kills the service, onUnbind/onDestroy may never
     *  run, so that flag can stay true while blocking is dead.
     *  Use a11yState()/a11yAlive() for "is it actually working". */
    static boolean accessibilityEnabled(Context c) {
        ComponentName expected = new ComponentName(c, FocusAccessibilityService.class);
        String enabled = null;
        try {
            enabled = Settings.Secure.getString(c.getContentResolver(),
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        } catch (Exception ignored) { }
        if (parseEnabled(enabled, expected.getPackageName(), expected.getClassName())) {
            return true;
        }
        try {
            AccessibilityManager am = (AccessibilityManager)
                    c.getSystemService(Context.ACCESSIBILITY_SERVICE);
            if (am != null) {
                List<AccessibilityServiceInfo> list = am
                        .getEnabledAccessibilityServiceList(
                                AccessibilityServiceInfo.FEEDBACK_ALL_MASK);
                if (list != null) for (AccessibilityServiceInfo info : list) {
                    if (info.getResolveInfo() != null
                            && info.getResolveInfo().serviceInfo != null
                            && expected.getPackageName().equalsIgnoreCase(
                                    info.getResolveInfo().serviceInfo.packageName)
                            && expected.getClassName().equalsIgnoreCase(
                                    info.getResolveInfo().serviceInfo.name)) {
                        return true;
                    }
                }
            }
        } catch (Exception ignored) { }
        // Fallback: service is alive right now (some OEM builds are
        // slow/stale writing the secure setting). Heartbeat-checked,
        // so a killed service cannot keep this true.
        return a11yAlive(c);
    }

    static void setA11yConnected(Context c, boolean connected) {
        prefs(c).edit().putBoolean("a11yConnected", connected)
                .putLong("a11yConnectedAt", System.currentTimeMillis()).apply();
    }

    /**
     * Packages that must never be blocked, so the user can always get out:
     * Focus Grove itself, the home launcher, Settings, phone/dialer and
     * emergency/system surfaces.
     */
    static Set<String> exemptPackages(Context c) {
        Set<String> exempt = new HashSet<String>();
        exempt.add(c.getPackageName());
        exempt.add("com.android.settings");
        exempt.add("com.android.systemui");
        exempt.add("com.android.phone");
        exempt.add("com.android.server.telecom");
        exempt.add("com.android.emergency");
        exempt.add("com.google.android.packageinstaller");
        exempt.add("com.android.packageinstaller");
        exempt.add("com.google.android.permissioncontroller");
        exempt.add("com.android.permissioncontroller");
        PackageManager pm = c.getPackageManager();
        // Default home launcher.
        ResolveInfo home = pm.resolveActivity(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
                PackageManager.MATCH_DEFAULT_ONLY);
        if (home != null && home.activityInfo != null) {
            exempt.add(home.activityInfo.packageName);
        }
        // Default dialer (ACTION_DIAL) and call app.
        ResolveInfo dial = pm.resolveActivity(
                new Intent(Intent.ACTION_DIAL), PackageManager.MATCH_DEFAULT_ONLY);
        if (dial != null && dial.activityInfo != null) {
            exempt.add(dial.activityInfo.packageName);
        }
        return exempt;
    }
}
