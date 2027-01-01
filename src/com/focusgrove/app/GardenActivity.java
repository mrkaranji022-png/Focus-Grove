package com.focusgrove.app;

import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Premium My Garden (v42, 12 species): every grown tree collected as a tile,
 *  newest first, with species counts. Mini trees are drawn in code,
 *  originally, per species. Old sessions (before species was stored
 *  in the log) show as Oak. */
public class GardenActivity extends PageActivity {
    // v45 garden types: Meadow free, rest Premium, high-quality scenes.
    static final String[] GARDEN_STYLES = {"Meadow", "Royal Rose",
            "Zen Garden", "Aurora Night", "Golden Autumn", "Crystal Pond"};
    // sky, groundLight, groundDark, deco per style
    static final int[][] GARDEN_COLORS = {
            {0xFFEAF6E3, 0xFFB9D97E, 0xFF7FA85C, 0xFFFF8FB1},
            {0xFFFFEEF4, 0xFFF7C8D8, 0xFFC96F92, 0xFFE91E63},
            {0xFFF2EFE6, 0xFFE8DFC8, 0xFFB8A888, 0xFF5D8A66},
            {0xFF101A3A, 0xFF3A5A8C, 0xFF1E3A5F, 0xFF7FFFD4},
            {0xFFFFF3E0, 0xFFF2C879, 0xFFC97B2D, 0xFFE65100},
            {0xFFE0F7FA, 0xFFB2EBF2, 0xFF4FB3BF, 0xFF00ACC1}};
    private int gardenStyle() {
        int i = prefs.getInt("gardenStyle", 0);
        if (i < 0 || i >= GARDEN_STYLES.length) i = 0;
        if (i > 0 && !Premium.isUnlocked(prefs)) i = 0;
        return i;
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setup("My Garden", "Every tree you have grown.");
        render();
    }

    private Boolean shownUnlocked = null;

    /** Re-check Premium every time the page is shown, so unlocking
     *  on the Premium page and coming back opens this page at once
     *  (and relocking / expiry locks it again) with no restart. */
    @Override protected void onResume() {
        super.onResume();
        if (prefs != null) render();
    }

    private void render() {
        Premium.enforceExpiry(prefs);
        boolean unlocked = Premium.isUnlocked(prefs);
        shownUnlocked = unlocked; // v45: always rebuild, never stale/empty
        page.removeViews(2, page.getChildCount() - 2);
        build(); // free basic garden; premium styles locked in build()
    }

    private void locked() {
        LinearLayout card = Ui.card(this);
        page.addView(card);
        card.addView(center("Premium feature", 20, Ui.TEXT, true));
        TextView t = center("My Garden collects every tree you grow, "
                + "by species, with the date and subject of each session.",
                15, Ui.MUTED, false);
        t.setPadding(dp(6), dp(10), dp(6), dp(10));
        card.addView(t);
        Button b = primary("See Premium");
        b.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(56)));
        b.setOnClickListener(v -> startActivity(
                new Intent(this, PremiumActivity.class)));
        card.addView(b);
    }

    private void build() {
        final int style = gardenStyle();
        LinearLayout styleCard = Ui.card(this);
        styleCard.setBackground(Ui.rounded(GARDEN_COLORS[style][0], 24, this));
        page.addView(styleCard);
        styleCard.addView(center("Garden type \u00B7 " + GARDEN_STYLES[style],
                18, style == 3 ? 0xFFFFFFFF : Ui.TEXT, true));
        android.widget.HorizontalScrollView hsv =
                new android.widget.HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < GARDEN_STYLES.length; i++) {
            final int idx = i;
            boolean lockedStyle = idx > 0 && !Premium.isUnlocked(prefs);
            Button chip = button(GARDEN_STYLES[idx]
                    + (lockedStyle ? " \uD83D\uDD12 Premium" : idx == 0 ? " \u00B7 Free" : ""));
            chip.setTextSize(14);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, dp(48));
            clp.setMargins(dp(4), dp(10), dp(4), dp(4));
            chip.setLayoutParams(clp);
            if (idx == style) Ui.stylePrimary(chip, this);
            chip.setOnClickListener(v -> {
                if (lockedStyle) {
                    startActivity(new Intent(this, PremiumActivity.class));
                } else {
                    prefs.edit().putInt("gardenStyle", idx).commit();
                    shownUnlocked = null; render();
                }
            });
            chips.addView(chip);
        }
        hsv.addView(chips);
        styleCard.addView(hsv);
        styleCard.addView(center(style == 0
                ? "Meadow is free. Royal Rose, Zen, Aurora Night, Golden Autumn and Crystal Pond are Premium garden types."
                : "Premium garden type active \u2014 decorations and rare effects on every tree tile.",
                13, style == 3 ? 0xFFDCE8FF : Ui.MUTED, false));
        List<SessionStats.Entry> grown = new ArrayList<SessionStats.Entry>();
        for (SessionStats.Entry e : SessionStats.entries(prefs))
            if (e.grown) grown.add(e);
        Collections.reverse(grown); // newest first

        LinearLayout head = Ui.card(this);
        page.addView(head);
        int totalTrees = Math.max(grown.size(), prefs.getInt("treesGrown", 0));
        head.addView(center(totalTrees + (totalTrees == 1 ? " tree" : " trees")
                + " in your garden", 20, Ui.TEXT, true));
        Map<String, Integer> bySpecies = new HashMap<String, Integer>();
        for (SessionStats.Entry e : grown) {
            Integer cur = bySpecies.get(e.tree);
            bySpecies.put(e.tree, (cur == null ? 0 : cur) + 1);
        }
        StringBuilder sb = new StringBuilder();
        for (String s : Premium.TREE_TYPES) {
            Integer n = bySpecies.get(s);
            if (n != null && n > 0) {
                if (sb.length() > 0) sb.append("   ·   ");
                sb.append(s).append(" ").append(n);
            }
        }
        TextView counts = center(sb.length() == 0
                ? (totalTrees > 0
                    ? "Your grown trees are counted above. New sessions will appear here with date and subject."
                    : "Grow a tree in a focus session and it will appear here.")
                : sb.toString(), 14, Ui.MUTED, false);
        counts.setPadding(dp(4), dp(8), dp(4), dp(2));
        head.addView(counts);

        SimpleDateFormat fmt = new SimpleDateFormat("d MMM yyyy", Locale.US);
        int shown = Math.min(grown.size(), 60);
        LinearLayout row = null;
        for (int i = 0; i < shown; i++) {
            if (i % 3 == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                page.addView(row);
            }
            SessionStats.Entry e = grown.get(i);
            LinearLayout tile = new LinearLayout(this);
            tile.setOrientation(LinearLayout.VERTICAL);
            tile.setBackground(Ui.rounded(GARDEN_COLORS[style][0], 20, this));
            tile.setPadding(dp(6), dp(10), dp(6), dp(10));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(dp(4), dp(4), dp(4), dp(4));
            tile.setLayoutParams(lp);
            MiniTree tree = new MiniTree(this, e.tree, style);
            tree.setLayoutParams(new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(84)));
            tile.addView(tree);
            TextView name = center(e.tree, 13, Ui.TEXT, true);
            name.setSingleLine(true);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            tile.addView(name);
            tile.addView(center(e.minutes + " min · " + e.subject,
                    11.5f, Ui.MUTED, false));
            tile.addView(center(fmt.format(new Date(e.epoch)),
                    11.5f, Ui.MUTED, false));
            row.addView(tile);
        }
        if (grown.size() > shown) {
            TextView more = center("Showing the latest " + shown + " of "
                    + grown.size() + " trees.", 13, Ui.MUTED, false);
            more.setPadding(0, dp(10), 0, 0);
            page.addView(more);
        }
    }

    /** Small original species drawing for garden tiles. */
    static class MiniTree extends View {
        private final String species;
        private final int style;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        MiniTree(Context c, String species) { this(c, species, 0); }
        MiniTree(Context c, String species, int style) {
            super(c);
            this.species = species;
            this.style = style;
        }

        @Override protected void onDraw(Canvas cv) {
            float w = getWidth(), h = getHeight();
            float cx = w / 2f, ground = h * 0.92f;
            // ground: soft radial clearing + tree shadow
            p.setShader(new android.graphics.RadialGradient(cx, ground,
                    w * 0.42f, new int[]{GARDEN_COLORS[style][1], GARDEN_COLORS[style][2], GARDEN_COLORS[style][2] & 0x00FFFFFF},
                    new float[]{0f, 0.7f, 1f},
                    android.graphics.Shader.TileMode.CLAMP));
            cv.drawOval(cx - w * 0.42f, ground - h * 0.07f,
                    cx + w * 0.42f, ground + h * 0.07f, p);
            p.setShader(null);
            // Premium decorations / rare effects per garden type.
            p.setColor(GARDEN_COLORS[style][3]);
            for (int i = 0; i < 14; i++) {
                float fx = w * (0.08f + 0.84f * ((i * 37 % 13) / 12f));
                float fy = h * (0.80f + 0.14f * ((i * 53 % 7) / 6f));
                if (style == 3) { // aurora stars/sparkles
                    p.setAlpha(160 + (i % 3) * 40);
                    cv.drawCircle(fx, h * (0.08f + 0.3f * ((i * 29 % 9) / 8f)),
                            w * 0.012f, p);
                } else if (style == 2) { // zen stones
                    p.setColor(0xFF9E968A); p.setAlpha(255);
                    cv.drawOval(fx - w*0.05f, fy - h*0.02f, fx + w*0.05f, fy + h*0.02f, p);
                    p.setColor(GARDEN_COLORS[style][3]);
                } else if (style == 5) { // crystal pond ripples
                    p.setAlpha(110); p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(2f);
                    cv.drawOval(fx - w*0.09f, fy - h*0.025f, fx + w*0.09f, fy + h*0.025f, p);
                    p.setStyle(Paint.Style.FILL);
                } else { // flowers / petals / leaves
                    p.setAlpha(220);
                    for (int k = 0; k < 5; k++) {
                        double a = k * Math.PI * 2 / 5;
                        cv.drawCircle(fx + (float)Math.cos(a)*w*0.018f,
                                fy + (float)Math.sin(a)*h*0.018f, w*0.014f, p);
                    }
                    p.setColor(0xFFFFF59D);
                    cv.drawCircle(fx, fy, w*0.011f, p);
                    p.setColor(GARDEN_COLORS[style][3]);
                }
            }
            p.setAlpha(255);
            if (style == 3) { // aurora ribbon
                p.setColor(0xFF64FFDA); p.setAlpha(70);
                Path aur = new Path();
                aur.moveTo(0, h*0.22f);
                aur.quadTo(w*0.5f, h*0.02f, w, h*0.20f);
                aur.lineTo(w, h*0.30f);
                aur.quadTo(w*0.5f, h*0.12f, 0, h*0.32f);
                aur.close(); cv.drawPath(aur, p); p.setAlpha(255);
            }
            p.setColor(0xFF14532D); p.setAlpha(70);
            cv.drawOval(cx - w * 0.20f, ground - h * 0.025f,
                    cx + w * 0.24f, ground + h * 0.035f, p);
            p.setAlpha(255);
            // trunk
            p.setColor(0xFF6D4C41);
            float trunkW = "Banyan".equals(species) ? w * 0.10f
                    : "Baobab".equals(species) ? w * 0.24f
                    : "Birch".equals(species) ? w * 0.040f : w * 0.055f;
            if ("Palm".equals(species)) {
                p.setStrokeWidth(w * 0.05f);
                p.setStrokeCap(Paint.Cap.ROUND);
                Path path = new Path();
                path.moveTo(cx, ground);
                path.quadTo(cx + w * 0.10f, h * 0.55f, cx + w * 0.16f, h * 0.30f);
                p.setStyle(Paint.Style.STROKE);
                cv.drawPath(path, p);
                p.setStyle(Paint.Style.FILL);
                // fronds
                p.setColor(0xFF2E9E5B);
                p.setStrokeWidth(w * 0.035f);
                float tx = cx + w * 0.16f, ty = h * 0.30f;
                for (int i = 0; i < 7; i++) {
                    double a = Math.PI * (0.05 + i * 0.15);
                    float ex = tx + (float) Math.cos(a) * w * 0.34f
                            * (i < 3 ? -1 : 1) * (i == 3 ? 0.2f : 1f);
                    float ey = ty - (float) Math.sin(a) * h * 0.16f + h * 0.10f;
                    Path f = new Path();
                    f.moveTo(tx, ty);
                    f.quadTo((tx + ex) / 2, ty - h * 0.14f, ex, ey);
                    p.setStyle(Paint.Style.STROKE);
                    cv.drawPath(f, p);
                }
                p.setStyle(Paint.Style.FILL);
                p.setColor(0xFF8D6E63);
                cv.drawCircle(tx - w * 0.04f, ty + h * 0.04f, w * 0.045f, p);
                cv.drawCircle(tx + w * 0.05f, ty + h * 0.05f, w * 0.045f, p);
                return;
            }
            if ("Birch".equals(species)) p.setColor(0xFFE8E3D5);
            if ("Baobab".equals(species)) p.setColor(0xFF9A7B68);
            float trunkTop = "Baobab".equals(species) ? h * 0.42f
                    : "Bonsai".equals(species) ? h * 0.62f : h * 0.52f;
            cv.drawRect(cx - trunkW / 2, trunkTop, cx + trunkW / 2, ground, p);
            if ("Birch".equals(species)) {
                p.setColor(0xFF3A352C);
                for (int i = 0; i < 4; i++)
                    cv.drawRect(cx - trunkW * 0.4f, h * (0.58f + i * 0.09f),
                            cx + trunkW * 0.4f, h * (0.58f + i * 0.09f) + 2f, p);
            }
            if ("Bonsai".equals(species)) {
                p.setColor(0xFF8A4B34);
                Path pot = new Path();
                pot.moveTo(cx - w * 0.22f, ground - h * 0.10f);
                pot.lineTo(cx + w * 0.22f, ground - h * 0.10f);
                pot.lineTo(cx + w * 0.16f, ground);
                pot.lineTo(cx - w * 0.16f, ground);
                pot.close();
                cv.drawPath(pot, p);
            }
            if ("Pine".equals(species) || "Redwood".equals(species)) {
                if ("Redwood".equals(species)) p.setColor(0xFF7A4A36);
                p.setColor(0xFF1B5E20);
                for (int i = 0; i < 3; i++) {
                    float top = h * (0.08f + i * 0.16f);
                    float half = w * (0.16f + i * 0.09f);
                    Path tri = new Path();
                    tri.moveTo(cx, top);
                    tri.lineTo(cx - half, top + h * 0.30f);
                    tri.lineTo(cx + half, top + h * 0.30f);
                    tri.close();
                    cv.drawPath(tri, p);
                }
                return;
            }
            int canopy = "Cherry Blossom".equals(species) ? 0xFFF48FB1
                    : "Maple".equals(species) ? 0xFFEF6C00
                    : "Gulmohar".equals(species) ? 0xFFE64A2E
                    : "Jacaranda".equals(species) ? 0xFF9B7ED9
                    : "Neem".equals(species) || "Mango".equals(species)
                    || "Bonsai".equals(species) ? 0xFF1E5B34
                    : "Peepal".equals(species) ? 0xFF7FB069
                    : "Willow".equals(species) ? 0xFF9DBE8C
                    : "Birch".equals(species) ? 0xFFA8C686
                    : "Baobab".equals(species) ? 0xFF8FA98F
                    : "Banyan".equals(species) ? 0xFF2E7D32 : 0xFF43A047;
            int light = "Cherry Blossom".equals(species) ? 0xFFF8BBD0
                    : "Maple".equals(species) || "Gulmohar".equals(species)
                    ? 0xFFFFA726
                    : "Jacaranda".equals(species) ? 0xFFB39DDB : 0xFF66BB6A;
            float cy = h * 0.36f;
            float rx = "Banyan".equals(species) || "Gulmohar".equals(species)
                    ? w * 0.44f : "Birch".equals(species) ? w * 0.26f
                    : "Bonsai".equals(species) ? w * 0.30f : w * 0.34f;
            float ry = "Banyan".equals(species) || "Gulmohar".equals(species)
                    ? h * 0.17f : "Baobab".equals(species) ? h * 0.13f
                    : "Bonsai".equals(species) ? h * 0.18f : h * 0.27f;
            // Layered canopy: dark back masses, body, lit front,
            // then deterministic leaf speckle for texture.
            p.setColor(canopy); p.setAlpha(255);
            cv.drawOval(cx - rx, cy - ry * 0.92f, cx + rx, cy + ry * 1.05f, p);
            cv.drawCircle(cx - rx * 0.58f, cy + ry * 0.38f, rx * 0.56f, p);
            cv.drawCircle(cx + rx * 0.58f, cy + ry * 0.38f, rx * 0.56f, p);
            cv.drawCircle(cx - rx * 0.30f, cy - ry * 0.55f, rx * 0.52f, p);
            cv.drawCircle(cx + rx * 0.34f, cy - ry * 0.48f, rx * 0.48f, p);
            p.setColor(light); p.setAlpha(150);
            cv.drawOval(cx - rx * 0.66f, cy - ry * 0.92f,
                    cx + rx * 0.30f, cy + ry * 0.10f, p);
            p.setAlpha(255);
            for (int i = 0; i < 46; i++) {
                float a = i * 2.39996f; // golden-angle scatter
                float rr = (float) Math.sqrt((i + 0.5f) / 46f);
                float lx = cx + (float) Math.cos(a) * rr * rx * 0.92f;
                float ly = cy + (float) Math.sin(a) * rr * ry * 0.92f;
                p.setColor(Math.sin(a) < 0 ? light : canopy);
                p.setAlpha(Math.sin(a) < 0 ? 170 : 120);
                float lr = w * (0.016f + (i % 3) * 0.007f);
                cv.drawOval(lx - lr, ly - lr * 0.6f, lx + lr, ly + lr * 0.6f, p);
            }
            p.setAlpha(255);
            if ("Banyan".equals(species)) {
                p.setColor(0xFF6D4C41);
                p.setStrokeWidth(Math.max(1.5f, w * 0.018f));
                for (int i = -2; i <= 2; i++) {
                    if (i == 0) continue;
                    float x = cx + i * rx * 0.36f;
                    cv.drawLine(x, cy + ry * 0.55f, x, ground, p);
                }
            }
            if ("Oak".equals(species)) {
                p.setColor(0xFF8D6E63);
                cv.drawCircle(cx - rx * 0.4f, cy + ry * 0.5f, w * 0.035f, p);
                cv.drawCircle(cx + rx * 0.35f, cy + ry * 0.65f, w * 0.035f, p);
            }
            if ("Mango".equals(species)) {
                p.setColor(0xFFF2A03D);
                cv.drawCircle(cx - rx * 0.45f, cy + ry * 0.55f, w * 0.05f, p);
                cv.drawCircle(cx + rx * 0.30f, cy + ry * 0.75f, w * 0.05f, p);
                cv.drawCircle(cx + rx * 0.05f, cy + ry * 0.35f, w * 0.045f, p);
            }
            if ("Willow".equals(species)) {
                p.setColor(0xFF7FA86B);
                p.setStrokeWidth(Math.max(1.5f, w * 0.016f));
                p.setStyle(Paint.Style.STROKE);
                for (int i = -3; i <= 3; i++) {
                    float x = cx + i * rx * 0.28f;
                    Path strand = new Path();
                    strand.moveTo(x, cy - ry * 0.4f);
                    strand.quadTo(x + i * 2f, cy + ry * 0.8f,
                            x + i * 3f, ground - h * 0.06f);
                    cv.drawPath(strand, p);
                }
                p.setStyle(Paint.Style.FILL);
            }
        }
    }
}
