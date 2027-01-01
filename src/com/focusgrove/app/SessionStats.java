package com.focusgrove.app;

import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Shared read-only stats from the session log, used by the
 *  Your Progress and Recent Sessions sub-pages. Same source of
 *  truth as MainActivity: prefs "sessionLog" lines
 *  epochMs|minutes|grown-or-withered|coins|subject|mode. */
final class SessionStats {
    static class Entry {
        long epoch; int minutes; boolean grown; int coins;
        String subject = "General"; String mode = "Focus"; String tree = "Oak";
    }

    static List<Entry> entries(SharedPreferences prefs) {
        List<Entry> out = new ArrayList<Entry>();
        String log = prefs.getString("sessionLog", "");
        if (log.isEmpty()) return out;
        for (String l : log.split("\n")) {
            String[] p = l.split("\\|");
            if (p.length < 4) continue;
            try {
                Entry e = new Entry();
                e.epoch = Long.parseLong(p[0]);
                e.minutes = Integer.parseInt(p[1]);
                e.grown = "grown".equals(p[2]);
                e.coins = Integer.parseInt(p[3]);
                if (p.length > 4 && !p[4].trim().isEmpty()) e.subject = p[4].trim();
                if (p.length > 5 && !p[5].trim().isEmpty()) e.mode = p[5].trim();
                if (p.length > 6 && !p[6].trim().isEmpty())
                    e.tree = Premium.normalizeTree(p[6].trim());
                out.add(e);
            } catch (NumberFormatException ignored) {
                // Skip malformed lines; never crash a stats page.
            }
        }
        return out;
    }

    /** Premium streak freeze (v35): up to 2 frozen days per calendar
     *  month. Frozen days are stored as yyyy-MM-dd lines and only
     *  count while Premium is unlocked. */
    static final int FREEZES_PER_MONTH = 2;

    static java.util.Set<String> frozenDays(SharedPreferences prefs) {
        java.util.Set<String> out = new java.util.HashSet<String>();
        String s = prefs.getString("streakFrozenDays", "");
        if (!s.isEmpty()) for (String l : s.split("\n"))
            if (!l.trim().isEmpty()) out.add(l.trim());
        return out;
    }

    static int freezesLeftThisMonth(SharedPreferences prefs) {
        String month = new SimpleDateFormat("yyyy-MM", Locale.US)
                .format(new Date());
        int used = 0;
        for (String d : frozenDays(prefs)) if (d.startsWith(month)) used++;
        return Math.max(0, FREEZES_PER_MONTH - used);
    }

    static boolean grewOn(SharedPreferences prefs, String dayKey) {
        SimpleDateFormat keyFmt = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        for (Entry e : entries(prefs))
            if (e.grown && dayKey.equals(keyFmt.format(new Date(e.epoch))))
                return true;
        return false;
    }

    /** Freeze yesterday. Returns null on success, else the reason. */
    static String freezeYesterday(SharedPreferences prefs) {
        if (!Premium.isUnlocked(prefs)) return "Streak freeze is a Premium feature.";
        Calendar y = Calendar.getInstance();
        y.add(Calendar.DAY_OF_YEAR, -1);
        String key = new SimpleDateFormat("yyyy-MM-dd", Locale.US)
                .format(y.getTime());
        if (grewOn(prefs, key)) return "You already grew a tree yesterday.";
        java.util.Set<String> frozen = frozenDays(prefs);
        if (frozen.contains(key)) return "Yesterday is already frozen.";
        // The freeze counts against yesterday's month.
        String month = key.substring(0, 7);
        int used = 0;
        for (String d : frozen) if (d.startsWith(month)) used++;
        if (used >= FREEZES_PER_MONTH)
            return "No streak freezes left for that month (2 per month).";
        frozen.add(key);
        StringBuilder sb = new StringBuilder();
        for (String d : frozen) {
            if (sb.length() > 0) sb.append("\n");
            sb.append(d);
        }
        prefs.edit().putString("streakFrozenDays", sb.toString()).commit();
        return null;
    }

    static int dayStreak(SharedPreferences prefs) {
        Map<String, Boolean> grewByDay = new HashMap<String, Boolean>();
        SimpleDateFormat keyFmt = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        for (Entry e : entries(prefs))
            if (e.grown) grewByDay.put(keyFmt.format(new Date(e.epoch)), Boolean.TRUE);
        java.util.Set<String> frozen = Premium.isUnlocked(prefs)
                ? frozenDays(prefs) : java.util.Collections.<String>emptySet();
        Calendar day = Calendar.getInstance();
        int streak = 0;
        for (int i = 0; i < 365; i++) {
            String key = keyFmt.format(day.getTime());
            if (grewByDay.containsKey(key) || frozen.contains(key)) streak++;
            else if (i > 0) break; // today not done yet doesn't break streak
            day.add(Calendar.DAY_OF_YEAR, -1);
        }
        return streak;
    }

    static int badgesEarned(SharedPreferences prefs) {
        int trees = prefs.getInt("treesGrown", 0);
        int minutes = prefs.getInt("totalMinutes", 0);
        int coins = prefs.getInt("coins", 0);
        int streak = dayStreak(prefs);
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

    /** [todayMinutes, todaySessions] from grown log entries today. */
    static int[] today(SharedPreferences prefs) {
        SimpleDateFormat keyFmt = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        String today = keyFmt.format(new Date());
        int mins = 0, sess = 0;
        for (Entry e : entries(prefs)) {
            if (e.grown && today.equals(keyFmt.format(new Date(e.epoch)))) {
                mins += e.minutes; sess++;
            }
        }
        return new int[]{mins, sess};
    }

    static Map<String, Integer> bySubject(SharedPreferences prefs) {
        Map<String, Integer> map = new HashMap<String, Integer>();
        for (Entry e : entries(prefs)) {
            if (e.grown) {
                Integer cur = map.get(e.subject);
                map.put(e.subject, (cur == null ? 0 : cur) + e.minutes);
            }
        }
        return map;
    }
}
