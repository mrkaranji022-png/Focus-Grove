package com.focusgrove.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;

/**
 * Shared visual theme (v6): warm cream/parchment, olive-brown primary,
 * soft beige cards, large rounded corners. Supports Day/Dark palettes
 * and accent colors, chosen in the You tab and stored in prefs.
 * Original design; drawables are created once per view setup.
 */
final class Ui {

    // v42 curated royal set: Parchment free, seven Premium themes.
    // Old accentIndex values are migrated in apply() (see OLD_TO_NEW).
    static final int[] ACCENTS = {0xFF9A7200, 0xFFB8860B, 0xFF0B6E4F, 0xFF00838F, 0xFF283593, 0xFFB83A62, 0xFF6A1B5E, 0xFF0077A8};
    static final String[] ACCENT_NAMES = {"Parchment", "Royal Gold", "Emerald", "Aurora", "Midnight", "Sakura", "Velvet Plum", "Ocean"};

    static boolean dark = false;
    static int accent = ACCENTS[0];

    static int BG, BG_TOP, BG_BOTTOM, CARD, CARD_ALT, TEXT, MUTED, PRIMARY, PRIMARY_DARK, ON_PRIMARY,
            CHIP_BG, CHIP_SEL, BORDER, GREEN;

    static final int RED = Color.parseColor("#C62828");
    static final int BROWN = Color.parseColor("#8D6E63");

    static int DEEP, DARK, MID, LEAF, SOFT, MINT, MINT_DARK, CREAM;

    private Ui() { }

    // Full palette per accent: {BG_TOP, BG, BG_BOTTOM, CARD, CARD_ALT, TEXT,
    // MUTED, PRIMARY, PRIMARY_DARK, CHIP_BG, CHIP_SEL, BORDER, GREEN}.
    // Changing accent recolours the whole app, not just text.
    private static final int[][] DAY_PALETTES = {
        // Parchment: warm gold/cream
        {0xFFFBF0D3, 0xFFF5E6C4, 0xFFEDD9AC, 0xFFFFFBEE, 0xFFF0DFB8, 0xFF2A1E08,
         0xFF7A6535, 0xFF9A7200, 0xFF755400, 0xFFEEDDB2, 0xFFE8C86A, 0xFFD9BE7E, 0xFFB8860B},
        // Royal Gold: rich gold on ivory (Premium v41)
        {0xFFFFF8E1, 0xFFF7EBC8, 0xFFEDD69A, 0xFFFFFDF4, 0xFFF3E2B3, 0xFF33270A,
         0xFF7A6528, 0xFFB8860B, 0xFF8A6208, 0xFFF0DFA8, 0xFFE3BC55, 0xFFD9BE7E, 0xFFC99700},
        // Emerald: jewel green luxe (Premium v41)
        {0xFFE9F7EF, 0xFFD3EEDD, 0xFFA9DDBE, 0xFFF4FBF6, 0xFFCDEED9, 0xFF07301F,
         0xFF3E6B55, 0xFF0B6E4F, 0xFF074A35, 0xFFC9EBD6, 0xFF7CC79B, 0xFF93C9A8, 0xFF12A150},
        // Aurora: teal-violet northern lights (Premium v41)
        {0xFFE6FBF5, 0xFFD2F2E8, 0xFFB3E6D8, 0xFFF2FCF8, 0xFFC4EBDD, 0xFF07332E,
         0xFF3F6F68, 0xFF00838F, 0xFF005F6B, 0xFFC2EBE4, 0xFF7ED3C0, 0xFF8FD0C2, 0xFF00A896},
        // Midnight: indigo night sky, light Day variant (Premium)
        {0xFFEEF0FF, 0xFFDDE2FA, 0xFFBFC8F2, 0xFFF7F8FF, 0xFFD5DBF7, 0xFF171C45,
         0xFF555D8F, 0xFF283593, 0xFF1A237E, 0xFFD3D9F7, 0xFFA3AEEB, 0xFFA8B2E0, 0xFF3949AB},
        // Sakura: cherry-blossom pink (Premium)
        {0xFFFFF5F8, 0xFFFFE3EC, 0xFFFFC9DA, 0xFFFFF9FB, 0xFFFFD6E2, 0xFF421626,
         0xFF8F5A6D, 0xFFB83A62, 0xFF8E2749, 0xFFFFD3E0, 0xFFF7A8C0, 0xFFEBA9BE, 0xFFD14D72},
        // Velvet Plum: deep plum elegance (Premium v41)
        {0xFFF9EFF7, 0xFFF2DDF0, 0xFFE4BEE0, 0xFFFDF7FC, 0xFFEDD0E9, 0xFF33102E,
         0xFF7A4E72, 0xFF6A1B5E, 0xFF4A1142, 0xFFEBCFE6, 0xFFD69ACB, 0xFFD9A8D0, 0xFF9C2B8A},
        // Ocean: deep teal water (Premium)
        {0xFFE6FBFF, 0xFFD6F0F5, 0xFFB7E2EC, 0xFFF2FCFE, 0xFFCEEAF0, 0xFF062F3A,
         0xFF41707C, 0xFF0077A8, 0xFF005A7D, 0xFFCDEAF2, 0xFF8FD0E8, 0xFF93C6D6, 0xFF0091B5},
    };
    private static final int[][] DARK_PALETTES = {
        // Parchment dark: deep amber/brown
        {0xFF2A2112, 0xFF1E180E, 0xFF171208, 0xFF2E2515, 0xFF3B2F1A, 0xFFF7ECD2,
         0xFFC2AB7D, 0xFFC99700, 0xFF9A7200, 0xFF3B2F1A, 0xFF6B5416, 0xFF55431F, 0xFFD9A821},
        // Royal Gold dark: black-gold luxury
        {0xFF2E2410, 0xFF201809, 0xFF150F05, 0xFF332812, 0xFF45361A, 0xFFFFF3D6,
         0xFFD9C08A, 0xFFFFC94D, 0xFFB8860B, 0xFF45361A, 0xFF7A5C14, 0xFF6B551F, 0xFFFFD97A},
        // Emerald dark: deep jewel forest
        {0xFF0B2E20, 0xFF071F15, 0xFF04140D, 0xFF0D3524, 0xFF14452F, 0xFFE4F7EC,
         0xFF9CC9AE, 0xFF3ED598, 0xFF0B6E4F, 0xFF14452F, 0xFF116B47, 0xFF256B4A, 0xFF5FE3A1},
        // Aurora dark: night sky teal-violet
        {0xFF0A2E33, 0xFF062026, 0xFF031418, 0xFF0C353B, 0xFF12464D, 0xFFE2FBF4,
         0xFF9CD3C9, 0xFF4DE3C2, 0xFF00838F, 0xFF12464D, 0xFF0E6B5E, 0xFF256B63, 0xFF7DF0D4},
        // Midnight dark: true midnight indigo
        {0xFF141B3D, 0xFF0C1129, 0xFF070B1C, 0xFF161E42, 0xFF202A58, 0xFFE8EAFF,
         0xFFAAB3E0, 0xFF8C9EFF, 0xFF3949AB, 0xFF202A58, 0xFF2E3A8F, 0xFF38457E, 0xFF9FA8DA},
        // Sakura dark: plum blossom night
        {0xFF3A1B28, 0xFF2A121D, 0xFF1D0B13, 0xFF3D1E2C, 0xFF50283A, 0xFFFFEAF1,
         0xFFDEA9BB, 0xFFF78FB3, 0xFFC94F7C, 0xFF50283A, 0xFF8E3556, 0xFF6E3D50, 0xFFF48FB1},
        // Velvet Plum dark: royal plum night
        {0xFF33142E, 0xFF240D20, 0xFF170816, 0xFF381831, 0xFF4A2242, 0xFFFBEFF8,
         0xFFD9A8CC, 0xFFF08BD8, 0xFF6A1B5E, 0xFF4A2242, 0xFF6E2B60, 0xFF63355A, 0xFFF5A8E2},
        // Ocean dark: deep sea
        {0xFF0A3038, 0xFF062229, 0xFF04161B, 0xFF0C333D, 0xFF12434F, 0xFFE0F7FA,
         0xFF9CCBD4, 0xFF4DD0E1, 0xFF00838F, 0xFF12434F, 0xFF006978, 0xFF245E6B, 0xFF26C6DA},
    };

    // v41 accentIndex -> v42 index (removed themes map to the
    // nearest kept royal theme; free removed ones to Parchment).
    private static final int[] OLD_TO_NEW = {0, 7, 2, 5, 1, 7, 6, 2,
            1, 4, 5, 0, 2, 1, 3, 5, 7, 6};

    static void apply(SharedPreferences prefs) {
        dark = prefs.getBoolean("darkTheme", false);
        if (!prefs.getBoolean("themeV42", false)) {
            int old = prefs.getInt("accentIndex", 0);
            int mapped = (old >= 0 && old < OLD_TO_NEW.length)
                    ? OLD_TO_NEW[old] : 0;
            prefs.edit().putInt("accentIndex", mapped)
                    .putBoolean("themeV42", true).commit();
        }
        int ai = prefs.getInt("accentIndex", 0);
        if (ai < 0 || ai >= ACCENTS.length) ai = 0;
        // A saved Premium theme must never apply while locked.
        if (Premium.isPremiumAccent(ai) && !Premium.isUnlocked(prefs)) ai = 0;
        accent = ACCENTS[ai];
        int[] pal = (dark ? DARK_PALETTES : DAY_PALETTES)[ai];
        BG_TOP = pal[0]; BG = pal[1]; BG_BOTTOM = pal[2];
        CARD = pal[3]; CARD_ALT = pal[4]; TEXT = pal[5]; MUTED = pal[6];
        PRIMARY = pal[7]; PRIMARY_DARK = pal[8];
        CHIP_BG = pal[9]; CHIP_SEL = pal[10]; BORDER = pal[11]; GREEN = pal[12];
        // Bright dark-mode primaries need dark text; day primaries take white.
        ON_PRIMARY = dark ? BG : 0xFFFFFFFF;
        DEEP = PRIMARY_DARK; DARK = TEXT; MID = PRIMARY; LEAF = GREEN;
        SOFT = MUTED; MINT = CHIP_BG; MINT_DARK = BORDER; CREAM = CARD;
    }

    /** CARD colour at the given alpha, for overlays on the tree scene. */
    static int cardAlpha(int alpha) {
        return (alpha << 24) | (CARD & 0x00FFFFFF);
    }

    static int lighten(int color, float f) {
        return Color.rgb(
                (int) (Color.red(color) + (255 - Color.red(color)) * f),
                (int) (Color.green(color) + (255 - Color.green(color)) * f),
                (int) (Color.blue(color) + (255 - Color.blue(color)) * f));
    }

    static int darken(int color, float f) {
        return Color.rgb((int) (Color.red(color) * f),
                (int) (Color.green(color) * f), (int) (Color.blue(color) * f));
    }

    static int dp(Context c, int v) {
        return (int) (v * c.getResources().getDisplayMetrics().density + 0.5f);
    }

    static GradientDrawable pageBackground() {
        return new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{BG_TOP, BG, BG_BOTTOM});
    }

    static GradientDrawable rounded(int color, float radiusDp, Context c) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setColor(color);
        d.setCornerRadius(dp(c, (int) radiusDp));
        return d;
    }

    static GradientDrawable gradient(int top, int bottom, float radiusDp, Context c) {
        GradientDrawable d = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM, new int[]{top, bottom});
        d.setShape(GradientDrawable.RECTANGLE);
        d.setCornerRadius(dp(c, (int) radiusDp));
        return d;
    }

    static LinearLayout card(Context c) {
        LinearLayout card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{lighten(CARD, dark ? 0.05f : 0.35f), CARD,
                        darken(CARD, dark ? 0.92f : 0.985f)});
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(dp(c, 26));
        bg.setStroke(Math.max(1, dp(c, 1)), BORDER);
        card.setBackground(bg);
        card.setElevation(dp(c, 2));
        card.setPadding(dp(c, 20), dp(c, 18), dp(c, 20), dp(c, 18));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(c, 8), 0, dp(c, 8));
        card.setLayoutParams(lp);
        return card;
    }

    static android.graphics.drawable.Drawable buttonBg(Context c, int top, int bottom, int pressed) {
        // Smooth ripple over a soft gradient, masked to rounded corners.
        GradientDrawable content = gradient(lighten(top, 0.13f), bottom, 18, c);
        GradientDrawable mask = rounded(0xFFFFFFFF, 18, c);
        int ripple = (pressed & 0x00FFFFFF) | 0x55000000;
        return new RippleDrawable(ColorStateList.valueOf(ripple), content, mask);
    }

    static void styleNav(View v, Context c, boolean selected) {
        if (selected) {
            v.setBackground(buttonBg(c, PRIMARY, PRIMARY_DARK, darken(PRIMARY, 0.65f)));
            v.setElevation(dp(c, 2));
        } else {
            v.setBackground(buttonBg(c, CARD, CARD, CHIP_BG));
            v.setElevation(0);
        }
    }

    static void stylePrimary(Button b, Context c) {
        b.setBackground(buttonBg(c, PRIMARY, PRIMARY_DARK, darken(PRIMARY, 0.65f)));
        b.setTextColor(ON_PRIMARY);
        b.setElevation(dp(c, 2));
        b.setStateListAnimator(null);
    }

    static void styleSecondary(Button b, Context c) {
        b.setBackground(buttonBg(c, CARD, CARD_ALT, BORDER));
        b.setTextColor(TEXT);
        b.setElevation(dp(c, 1));
        b.setStateListAnimator(null);
    }

    static void styleDanger(Button b, Context c) {
        b.setBackground(buttonBg(c, 0xFF8D6E63, 0xFF6D4C41, 0xFF4E342E));
        b.setTextColor(Color.WHITE);
        b.setElevation(dp(c, 2));
        b.setStateListAnimator(null);
    }

    static void styleRed(Button b, Context c) {
        b.setBackground(buttonBg(c, 0xFFE53935, 0xFFB71C1C, 0xFF7F0000));
        b.setTextColor(Color.WHITE);
        b.setElevation(dp(c, 1));
        b.setStateListAnimator(null);
    }

    static void styleChip(Button b, Context c, boolean selected) {
        if (selected) {
            b.setBackground(buttonBg(c, CHIP_SEL, darken(CHIP_SEL, 0.92f), BORDER));
            b.setTextColor(TEXT);
            b.setElevation(dp(c, 2));
        } else {
            b.setBackground(buttonBg(c, CARD, CHIP_BG, BORDER));
            b.setTextColor(MUTED);
            b.setElevation(dp(c, 1));
        }
        b.setStateListAnimator(null);
    }

    static void roundView(View v, Context c, int color, float radiusDp) {
        v.setBackground(rounded(color, radiusDp, c));
    }
}
