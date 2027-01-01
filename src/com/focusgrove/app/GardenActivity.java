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

/** Premium My Garden (v35): every grown tree collected as a tile,
 *  newest first, with species counts. Mini trees are drawn in code,
 *  originally, per species. Old sessions (before species was stored
 *  in the log) show as Oak. */
public class GardenActivity extends PageActivity {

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
        if (shownUnlocked != null && shownUnlocked == unlocked
                && page.getChildCount() > 2) return;
        shownUnlocked = unlocked;
        page.removeViews(2, page.getChildCount() - 2);
        if (!unlocked) { locked(); return; }
        build();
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
        List<SessionStats.Entry> grown = new ArrayList<SessionStats.Entry>();
        for (SessionStats.Entry e : SessionStats.entries(prefs))
            if (e.grown) grown.add(e);
        Collections.reverse(grown); // newest first

        LinearLayout head = Ui.card(this);
        page.addView(head);
        head.addView(center(grown.size() + (grown.size() == 1 ? " tree" : " trees")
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
                ? "Grow a tree in a focus session and it will appear here."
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
            tile.setBackground(Ui.rounded(Ui.CARD, 20, this));
            tile.setPadding(dp(6), dp(10), dp(6), dp(10));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(dp(4), dp(4), dp(4), dp(4));
            tile.setLayoutParams(lp);
            MiniTree tree = new MiniTree(this, e.tree);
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
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        MiniTree(Context c, String species) {
            super(c);
            this.species = species;
        }

        @Override protected void onDraw(Canvas cv) {
            float w = getWidth(), h = getHeight();
            float cx = w / 2f, ground = h * 0.92f;
            // ground
            p.setColor(0xFF9CCC65);
            cv.drawOval(cx - w * 0.38f, ground - h * 0.05f,
                    cx + w * 0.38f, ground + h * 0.05f, p);
            // trunk
            p.setColor(0xFF6D4C41);
            float trunkW = "Banyan".equals(species) ? w * 0.10f : w * 0.055f;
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
            cv.drawRect(cx - trunkW / 2, h * 0.52f, cx + trunkW / 2, ground, p);
            if ("Pine".equals(species)) {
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
                    : "Banyan".equals(species) ? 0xFF2E7D32 : 0xFF43A047;
            int light = "Cherry Blossom".equals(species) ? 0xFFF8BBD0
                    : "Maple".equals(species) ? 0xFFFFA726 : 0xFF66BB6A;
            float cy = h * 0.36f;
            float rx = "Banyan".equals(species) ? w * 0.42f : w * 0.34f;
            float ry = "Banyan".equals(species) ? h * 0.20f : h * 0.27f;
            p.setColor(canopy);
            cv.drawOval(cx - rx, cy - ry, cx + rx, cy + ry, p);
            cv.drawCircle(cx - rx * 0.55f, cy + ry * 0.35f, rx * 0.55f, p);
            cv.drawCircle(cx + rx * 0.55f, cy + ry * 0.35f, rx * 0.55f, p);
            p.setColor(light);
            cv.drawOval(cx - rx * 0.62f, cy - ry * 0.85f,
                    cx + rx * 0.35f, cy + ry * 0.15f, p);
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
        }
    }
}
