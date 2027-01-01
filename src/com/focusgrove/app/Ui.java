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

    // Indices 0-3 are the original themes (kept first so saved
    // accentIndex values from older versions still mean the same
    // theme); 4-11 were added in v34.
    static final int[] ACCENTS = {0xFF9A7200, 0xFF1473B8, 0xFF2E7D32, 0xFFC2185B,
            0xFFC63D12, 0xFF0077A8, 0xFF673AB7, 0xFF00796B,
            0xFF9C4221, 0xFF283593, 0xFFB83A62, 0xFF8A641F};
    static final String[] ACCENT_NAMES = {"Parchment", "Tide", "Grove", "Rose",
            "Sunset", "Ocean", "Lavender", "Mint",
            "Autumn", "Midnight", "Sakura", "Sand"};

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
        // Tide: ocean blue
        {0xFFEAF7FF, 0xFFDCEFF7, 0xFFBFE0F2, 0xFFF4FBFF, 0xFFD2E9F6, 0xFF0B2A3F,
         0xFF4E7186, 0xFF1473B8, 0xFF0D558A, 0xFFCDE8F7, 0xFF8FCBF0, 0xFF9CC8E4, 0xFF1E88C7},
        // Grove: forest green
        {0xFFEFF9E8, 0xFFE0F0DC, 0xFFC6E4BC, 0xFFF7FFF2, 0xFFD8EDCE, 0xFF14301A,
         0xFF55705A, 0xFF2E7D32, 0xFF1F5C24, 0xFFD2EAC8, 0xFF9BD18A, 0xFFA9CCA0, 0xFF43A047},
        // Rose: pink
        {0xFFFFF0F5, 0xFFFBE3EC, 0xFFF6C9D9, 0xFFFFF7FA, 0xFFF8D7E3, 0xFF3D1224,
         0xFF8A5A6E, 0xFFC2185B, 0xFF8E0E42, 0xFFF7D3E0, 0xFFF2A8C3, 0xFFE8AEC5, 0xFFD81B60},
        // Sunset: peach/orange glow (free)
        {0xFFFFF6E8, 0xFFFFE8CF, 0xFFFFD2A6, 0xFFFFFAF3, 0xFFFFE0BE, 0xFF3B1E0A,
         0xFF8A5A38, 0xFFC63D12, 0xFFA62B08, 0xFFFFE0BE, 0xFFFFB37A, 0xFFE9AC7D, 0xFFE65100},
        // Ocean: deep teal water (Premium)
        {0xFFE6FBFF, 0xFFD6F0F5, 0xFFB7E2EC, 0xFFF2FCFE, 0xFFCEEAF0, 0xFF062F3A,
         0xFF41707C, 0xFF0077A8, 0xFF005A7D, 0xFFCDEAF2, 0xFF8FD0E8, 0xFF93C6D6, 0xFF0091B5},
        // Lavender: soft violet (Premium)
        {0xFFF5F0FF, 0xFFE9E0FA, 0xFFD5C6F2, 0xFFFBF8FF, 0xFFE2D6F7, 0xFF2B1B4D,
         0xFF6B5A8F, 0xFF673AB7, 0xFF4A278A, 0xFFE0D2F7, 0xFFBFA3EC, 0xFFBBA3E0, 0xFF7E57C2},
        // Mint: fresh green-teal (free)
        {0xFFEEFFF7, 0xFFDCF7E9, 0xFFBDEED6, 0xFFF5FFFB, 0xFFD2F1E0, 0xFF0B3325,
         0xFF4E7A68, 0xFF00796B, 0xFF00695C, 0xFFCDF0DF, 0xFF93DFC0, 0xFF9ED8BE, 0xFF00A184},
        // Autumn: burnt orange / fallen leaves (Premium)
        {0xFFFFF4E5, 0xFFFBE3C8, 0xFFF3C99B, 0xFFFFFAF1, 0xFFF6D8B0, 0xFF3A220D,
         0xFF86603F, 0xFF9C4221, 0xFF75300F, 0xFFF6D8B0, 0xFFEDB27A, 0xFFDCA878, 0xFFB3541E},
        // Midnight: indigo night sky, light Day variant (Premium)
        {0xFFEEF0FF, 0xFFDDE2FA, 0xFFBFC8F2, 0xFFF7F8FF, 0xFFD5DBF7, 0xFF171C45,
         0xFF555D8F, 0xFF283593, 0xFF1A237E, 0xFFD3D9F7, 0xFFA3AEEB, 0xFFA8B2E0, 0xFF3949AB},
        // Sakura: cherry-blossom pink (Premium)
        {0xFFFFF5F8, 0xFFFFE3EC, 0xFFFFC9DA, 0xFFFFF9FB, 0xFFFFD6E2, 0xFF421626,
         0xFF8F5A6D, 0xFFB83A62, 0xFF8E2749, 0xFFFFD3E0, 0xFFF7A8C0, 0xFFEBA9BE, 0xFFD14D72},
        // Sand: warm desert beige (free)
        {0xFFFDF8EC, 0xFFF6ECD4, 0xFFEAD9B2, 0xFFFFFDF5, 0xFFF0E2C0, 0xFF352A12,
         0xFF7D6C48, 0xFF8A641F, 0xFF6B4B12, 0xFFEFE0BC, 0xFFDEC07E, 0xFFD5BE8A, 0xFFA67C2E},
    };
    private static final int[][] DARK_PALETTES = {
        // Parchment dark: deep amber/brown
        {0xFF2A2112, 0xFF1E180E, 0xFF171208, 0xFF2E2515, 0xFF3B2F1A, 0xFFF7ECD2,
         0xFFC2AB7D, 0xFFC99700, 0xFF9A7200, 0xFF3B2F1A, 0xFF6B5416, 0xFF55431F, 0xFFD9A821},
        // Tide dark: deep navy
        {0xFF10293D, 0xFF0A1B29, 0xFF07131E, 0xFF132E42, 0xFF1B3D56, 0xFFE3F2FB,
         0xFF9ABDD3, 0xFF4FB3F5, 0xFF1D6FB8, 0xFF1B3D56, 0xFF1D6FB8, 0xFF2A5878, 0xFF4FC3F7},
        // Grove dark: deep forest
        {0xFF17301D, 0xFF0E2113, 0xFF09160D, 0xFF18301E, 0xFF214028, 0xFFE6F5E2,
         0xFFA3C4A6, 0xFF6FCF73, 0xFF2E7D32, 0xFF214028, 0xFF2E7D32, 0xFF356544, 0xFF81C784},
        // Rose dark: deep plum
        {0xFF381827, 0xFF27111C, 0xFF1B0B13, 0xFF371A29, 0xFF472335, 0xFFFCE8F1,
         0xFFD3A3B8, 0xFFEC407A, 0xFFAD1457, 0xFF472335, 0xFFAD1457, 0xFF6B3550, 0xFFF48FB1},
        // Sunset dark: ember dusk
        {0xFF3A2110, 0xFF2A170B, 0xFF1D0F06, 0xFF3D2412, 0xFF4E2F18, 0xFFFFEEDD,
         0xFFD9B08C, 0xFFFF9E57, 0xFFD84315, 0xFF4E2F18, 0xFF8A3A12, 0xFF6B4423, 0xFFFFA726},
        // Ocean dark: deep sea
        {0xFF0A3038, 0xFF062229, 0xFF04161B, 0xFF0C333D, 0xFF12434F, 0xFFE0F7FA,
         0xFF9CCBD4, 0xFF4DD0E1, 0xFF00838F, 0xFF12434F, 0xFF006978, 0xFF245E6B, 0xFF26C6DA},
        // Lavender dark: violet night
        {0xFF2A2145, 0xFF1E1834, 0xFF140F26, 0xFF2C2448, 0xFF3A3060, 0xFFF0EAFF,
         0xFFBEB0DE, 0xFFB39DDB, 0xFF673AB7, 0xFF3A3060, 0xFF54388F, 0xFF53457E, 0xFFCE93D8},
        // Mint dark: deep mint forest
        {0xFF0E3328, 0xFF09251C, 0xFF061A13, 0xFF10382B, 0xFF184A38, 0xFFE2FFF2,
         0xFFA3D4BF, 0xFF4FE3B1, 0xFF009E7E, 0xFF184A38, 0xFF0B6B52, 0xFF2A6B52, 0xFF69F0AE},
        // Autumn dark: fireside brown
        {0xFF36200F, 0xFF281708, 0xFF1B0F04, 0xFF3A2511, 0xFF4C3319, 0xFFFFEEDB,
         0xFFD8B48E, 0xFFFFA14F, 0xFFA64B12, 0xFF4C3319, 0xFF7A3E12, 0xFF6E4E26, 0xFFFFB74D},
        // Midnight dark: true midnight indigo
        {0xFF141B3D, 0xFF0C1129, 0xFF070B1C, 0xFF161E42, 0xFF202A58, 0xFFE8EAFF,
         0xFFAAB3E0, 0xFF8C9EFF, 0xFF3949AB, 0xFF202A58, 0xFF2E3A8F, 0xFF38457E, 0xFF9FA8DA},
        // Sakura dark: plum blossom night
        {0xFF3A1B28, 0xFF2A121D, 0xFF1D0B13, 0xFF3D1E2C, 0xFF50283A, 0xFFFFEAF1,
         0xFFDEA9BB, 0xFFF78FB3, 0xFFC94F7C, 0xFF50283A, 0xFF8E3556, 0xFF6E3D50, 0xFFF48FB1},
        // Sand dark: warm desert night
        {0xFF332A16, 0xFF26200F, 0xFF1A1508, 0xFF362E18, 0xFF473C20, 0xFFFAF2D8,
         0xFFCFC096, 0xFFE3C878, 0xFF99702F, 0xFF473C20, 0xFF6E581E, 0xFF60522C, 0xFFDCC26A},
    };

    static void apply(SharedPreferences prefs) {
        dark = prefs.getBoolean("darkTheme", false);
        int ai = prefs.getInt("accentIndex", 0);
        if (ai < 0 || ai >= ACCENTS.length) ai = 0;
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
