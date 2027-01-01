package com.focusgrove.app;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Focus Grove Premium (v42).
 *
 * Honest scope: there is no Play Billing / Play developer account
 * connected yet, so no real payment can be taken in this build.
 * The unlock state is a local flag on this phone only, used to
 * test the Premium experience. Real payment needs Google Play
 * Billing plus the owner's Play developer account; the Premium
 * page says this plainly and never fakes a payment success.
 *
 * Core stays free: timer, the Oak tree, Shield, Strict Mode,
 * stats, Rain/Forest/Waves sounds, the Parchment theme and the
 * Flip/Minimal clock faces. Premium gates only extras.
 */
final class Premium {
    static final String KEY = "premiumUnlocked";
    static final String EXPIRY_KEY = "premiumExpiryMs";
    static final String SOURCE_KEY = "premiumSource";
    static final String SOURCE_UPI = "upi";
    static final String SOURCE_TRIAL = "trial";
    static final boolean OWNER_BUILD = false; // owner APK flips this at build time only
    /** Plan lengths in calendar months, matching PLAN_NAMES. */
    static final int[] PLAN_MONTHS = {1, 6, 12};
    static final String PRICE = "\u20B9100/month";
    /** Subscription plans: 1 month, 6 months, 1 year. */
    static final String[] PLAN_NAMES = {"1 month", "6 months", "1 year"};
    static final String[] PLAN_PRICES = {"\u20B9100", "\u20B9499", "\u20B9899"};
    static final String[] PLAN_NOTES = {"\u20B9100/month",
            "\u2248\u20B983/month \u00B7 save \u20B9101",
            "\u2248\u20B975/month \u00B7 save \u20B9301 \u00B7 Best value"};

    static int selectedPlan(SharedPreferences prefs) {
        int i = prefs == null ? 0 : prefs.getInt("premiumPlan", 0);
        return (i < 0 || i >= PLAN_NAMES.length) ? 0 : i;
    }
    /** Tree species, drawn originally in code (no image assets).
     *  v42 curated set: only Oak is free; 11 famous Premium trees.
     *  Weak/old species (Pine, Neem, Baobab, Birch) were removed;
     *  a saved removed species falls back to Oak in normalizeTree. */
    static final String[] TREE_TYPES = {"Oak", "Cherry Blossom",
            "Banyan", "Palm", "Maple", "Peepal", "Mango",
            "Gulmohar", "Jacaranda", "Redwood", "Willow", "Bonsai"};
    /** Cached species for TreeView, index into TREE_TYPES. */
    static volatile int treeStyle = 0;

    private Premium() { }

    static long expiryMs(SharedPreferences prefs) {
        return prefs == null ? 0L : prefs.getLong(EXPIRY_KEY, 0L);
    }

    /**
     * Instant, restart-free check used by every gated feature.
     * Expiry 0 means a legacy unlock from before expiry existed;
     * it stays unlocked rather than expiring under the user.
     */
    static boolean isUnlocked(SharedPreferences prefs) {
        if (OWNER_BUILD) return true;
        if (prefs == null || !prefs.getBoolean(KEY, false)) return false;
        String src = prefs.getString(SOURCE_KEY, "");
        if (!SOURCE_UPI.equals(src) && !SOURCE_TRIAL.equals(src)) return false;
        long expiry = expiryMs(prefs);
        return expiry == 0L || System.currentTimeMillis() < expiry;
    }

    /**
     * The single activation path. When Play Billing is connected,
     * its purchase-success callback must call exactly this, so
     * Premium turns on in the same moment payment succeeds: one
     * synchronous commit of flag + plan + expiry, then every gate
     * (which reads isUnlocked live) opens with no app restart.
     * Renewing early extends from the current expiry, never
     * shortens what was already paid for.
     */
    static long activate(SharedPreferences prefs, int plan) {
        if (plan < 0 || plan >= PLAN_NAMES.length) plan = 0;
        long now = System.currentTimeMillis();
        long base = isUnlocked(prefs) ? Math.max(now, expiryMs(prefs)) : now;
        java.util.Calendar cal = java.util.Calendar.getInstance();
        cal.setTimeInMillis(base);
        cal.add(java.util.Calendar.MONTH, PLAN_MONTHS[plan]);
        long expiry = cal.getTimeInMillis();
        prefs.edit()
                .putBoolean(KEY, true)
                .putInt("premiumPlan", plan)
                .putLong(EXPIRY_KEY, expiry)
                .putString(SOURCE_KEY, SOURCE_UPI)
                .commit();
        refreshTreeStyle(prefs);
        return expiry;
    }

    /** If a subscription has run out, lock cleanly (free fallbacks). */
    static boolean enforceExpiry(SharedPreferences prefs) {
        if (prefs == null || !prefs.getBoolean(KEY, false)) return false;
        long expiry = expiryMs(prefs);
        String src=prefs.getString(SOURCE_KEY,""); boolean paid = SOURCE_UPI.equals(src)||SOURCE_TRIAL.equals(src);
        if (paid && (expiry == 0L || System.currentTimeMillis() < expiry))
            return false;
        // Expired, or a legacy/test unlock: lock cleanly.
        setUnlocked(prefs, false);
        return true;
    }

    static boolean trialUsed(SharedPreferences prefs){ return prefs!=null && prefs.getBoolean("trialUsed",false); }
    static boolean startTrial(SharedPreferences prefs){
        if(prefs==null||trialUsed(prefs)||isUnlocked(prefs)) return false;
        long expiry=System.currentTimeMillis()+3L*24*3600*1000;
        prefs.edit().putBoolean(KEY,true).putBoolean("trialUsed",true)
          .putLong(EXPIRY_KEY,expiry).putString(SOURCE_KEY,SOURCE_TRIAL).commit();
        refreshTreeStyle(prefs); return true;
    }
    static boolean isTrial(SharedPreferences prefs){ return prefs!=null && SOURCE_TRIAL.equals(prefs.getString(SOURCE_KEY,"")) && isUnlocked(prefs); }
    static boolean isUnlocked(Context c) {
        return isUnlocked(BlockStore.prefs(c));
    }

    static void setUnlocked(SharedPreferences prefs, boolean on) {
        if (on) {
            // Same instant path a real purchase will use.
            activate(prefs, selectedPlan(prefs));
            return;
        }
        // Locked again: one synchronous commit, falling back to
        // free choices so nothing premium stays silently active.
        // (Tree goes to Oak, the one free tree.)
        SharedPreferences.Editor e = prefs.edit();
        e.putBoolean(KEY, false);
        e.putLong(EXPIRY_KEY, 0L);
        e.remove(SOURCE_KEY);
        String face = prefs.getString("clockFace", "Flip");
        if (isPremiumFace(face)) e.putString("clockFace", "Flip");
        int accent = prefs.getInt("accentIndex", 0);
        if (isPremiumAccent(accent)) e.putInt("accentIndex", 0);
        e.putString("treeStyle", "Oak");
        e.putInt("gardenStyle", 0); // Premium garden types lock again
        int mask = prefs.getInt("ambientMask", 0);
        e.putInt("ambientMask", mask & freeSoundMask());
        e.commit();
        treeStyle = 0;
    }

    /** Themes (v42 curated): only Parchment (index 0) is free;
     *  the other seven royal themes are Premium.
     *  Indices match Ui.ACCENT_NAMES. */
    static boolean isPremiumAccent(int idx) { return idx!=0 && idx!=2 && idx!=4; } // Parchment, Emerald, Midnight(dark) free

    /** Sounds: Rain/Forest/Waves free, Cafe/Fireplace/Brown Premium. */
    static boolean isPremiumSound(int idx) { return idx == 2 || idx == 4 || idx == 5; }

    static int freeSoundMask() {
        int m = 0;
        for (int i = 0; i < 6; i++) if (!isPremiumSound(i)) m |= (1 << i);
        return m;
    }

    /** Clock faces: Flip + Minimal free, the rest Premium. */
    static boolean isPremiumFace(String face) {
        return face != null && !"Flip".equals(face) && !"Minimal".equals(face);
    }

    static boolean isPremiumTreeStyle(String style) {
        if(style==null) return false;
        String[] free={"Oak","Cherry Blossom","Banyan","Palm","Maple","Classic"};
        for(String t:free) if(t.equals(style)) return false;
        return true;
    }

    static String normalizeTree(String style) {
        if (style == null || "Classic".equals(style)) return "Oak";
        if ("Blossom".equals(style)) return "Cherry Blossom";
        if ("Golden".equals(style)) return "Maple";
        for (String t : TREE_TYPES) if (t.equals(style)) return style;
        return "Oak";
    }

    static void refreshTreeStyle(SharedPreferences prefs) {
        String s = normalizeTree(prefs.getString("treeStyle", "Oak"));
        if (isPremiumTreeStyle(s) && !isUnlocked(prefs)) s = "Oak";
        treeStyle = 0;
        for (int i = 0; i < TREE_TYPES.length; i++)
            if (TREE_TYPES[i].equals(s)) treeStyle = i;
    }
}
