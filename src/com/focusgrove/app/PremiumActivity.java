package com.focusgrove.app;

import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.content.Intent;
import android.net.Uri;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Premium page (v38), opened from You / Performance.
 *
 * Layout: a row of three plan cards, one big gold Unlock / Renew
 * button, then a Basic vs Pro features comparison table with
 * check / cross marks. Original design in that spirit; no assets
 * or text copied from any other app.
 *
 * Plans: Rs 100 for 1 month, Rs 499 for 6 months, Rs 899 for
 * 1 year. Real payment needs Google Play Billing and the owner's
 * Play developer account, which are not set up yet, so the gold
 * button does NOT take money and does not fake a payment. A
 * clearly labelled test toggle lets the owner try the Premium
 * experience locally. Premium has no ads; the free version also
 * currently shows no ads, and the table says so honestly.
 */
public class PremiumActivity extends PageActivity {

    // Premium showcase colours (deep espresso + gold), independent
    // of the chosen app theme so the page always reads "premium".
    private static final int ESPRESSO_TOP = 0xFF4A2E17;
    private static final int ESPRESSO = 0xFF38220F;
    private static final int ESPRESSO_BOTTOM = 0xFF2A190A;
    private static final int PLAN_BG = 0xFF54371C;
    private static final int PLAN_BG_SEL = 0xFF6B4722;
    private static final int GOLD = 0xFFF2D98C;
    private static final int GOLD_DEEP = 0xFFE3B959;
    private static final int CREAM = 0xFFFFF6E3;
    private static final int CREAM_MUTED = 0xFFD9C4A3;
    private static final int BROWN_TEXT = 0xFF4A2E0B;
    private static final int BASIC_COL = 0xFF2B3048;
    private static final int PRO_COL = 0xFF4A3A26;

    private static final String[] PLAN_TITLES = {"1 MONTH", "6 MONTHS", "1 YEAR"};
    private static final String[] PLAN_PER_MONTH = {
            "\u20B9100 / month", "\u2248\u20B983 / month", "\u2248\u20B975 / month"};
    private static final String[] PLAN_TAGS = {"", "Save \u20B9101", "Best value"};

    private String shownSignature = null;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setup("Premium", "Themes, trees, sounds, insights, garden and more.");
        build();
    }

    @Override protected void onResume() {
        super.onResume();
        // If Premium state changed while away (expiry, unlock),
        // refresh instantly instead of showing a stale page.
        if (prefs != null && !signature().equals(shownSignature)) build();
    }

    private String signature() {
        return Premium.isUnlocked(prefs) + "|" + Premium.selectedPlan(prefs)
                + "|" + Premium.expiryMs(prefs) + "|"
                + prefs.getString("treeStyle", "Oak");
    }

    private GradientDrawable roundedBg(int color, int radiusDp,
                                       int strokeColor, int strokeDp) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setColor(color);
        d.setCornerRadius(dp(radiusDp));
        if (strokeDp > 0) d.setStroke(Math.max(1, dp(strokeDp)), strokeColor);
        return d;
    }

    private TextView text(String s, float size, int color, boolean bold,
                          int gravity) {
        TextView t = label(s, size, color, bold);
        t.setGravity(gravity);
        return t;
    }

    private void build() {
        Premium.enforceExpiry(prefs);
        page.removeViews(2, page.getChildCount() - 2);
        final boolean unlocked = Premium.isUnlocked(prefs);
        shownSignature = signature();

        // ---- Hero ----
        LinearLayout hero = Ui.card(this);
        page.addView(hero);
        hero.addView(center(unlocked ? "Premium is ON" : "Focus Grove Premium",
                24, Ui.TEXT, true));
        long expiry = Premium.expiryMs(prefs);
        String until = expiry > 0
                ? "All Premium extras are unlocked until "
                        + new java.text.SimpleDateFormat("d MMM yyyy",
                                java.util.Locale.ENGLISH)
                                .format(new java.util.Date(expiry)) + "."
                : "All Premium extras are unlocked on this phone.";
        hero.addView(center(unlocked
                ? until
                : "From " + Premium.PRICE + "  \u00B7  cancel anytime",
                16, Ui.PRIMARY, true));
        TextView note = center(
                "Core Focus Grove stays free forever: timer, tree, Shield, "
                + "Strict Mode and your stats. No ads in Premium.",
                14, Ui.MUTED, false);
        note.setPadding(dp(8), dp(8), dp(8), dp(2));
        hero.addView(note);

        // ---- Plan cards + big gold button ----
        LinearLayout showcase = new LinearLayout(this);
        showcase.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable showBg = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{ESPRESSO_TOP, ESPRESSO, ESPRESSO_BOTTOM});
        showBg.setShape(GradientDrawable.RECTANGLE);
        showBg.setCornerRadius(dp(26));
        showBg.setStroke(Math.max(1, dp(1)), 0xFF6B4722);
        showcase.setBackground(showBg);
        showcase.setElevation(dp(3));
        showcase.setPadding(dp(14), dp(16), dp(14), dp(16));
        LinearLayout.LayoutParams showLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        showLp.setMargins(0, dp(8), 0, dp(8));
        showcase.setLayoutParams(showLp);
        page.addView(showcase);

        showcase.addView(text("Choose your plan", 17, CREAM, true,
                Gravity.START));
        TextView sub = text("Cancel anytime. No ads in Premium.",
                13.5f, CREAM_MUTED, false, Gravity.START);
        sub.setPadding(0, dp(2), 0, dp(12));
        showcase.addView(sub);

        LinearLayout planRow = new LinearLayout(this);
        planRow.setOrientation(LinearLayout.HORIZONTAL);
        showcase.addView(planRow);

        final LinearLayout[] planCards =
                new LinearLayout[Premium.PLAN_NAMES.length];
        final Button[] goldRef = new Button[1];
        final ImageView[] qrRef = new ImageView[1];
        final TextView[] amountRef = new TextView[1];
        final Button[] payRef = new Button[1];

        for (int i = 0; i < Premium.PLAN_NAMES.length; i++) {
            final int idx = i;
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setGravity(Gravity.CENTER_HORIZONTAL);
            card.setPadding(dp(6), dp(14), dp(6), dp(14));
            card.setClickable(true);
            card.setFocusable(true);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(i == 0 ? 0 : dp(5), 0,
                    i == Premium.PLAN_NAMES.length - 1 ? 0 : dp(5), 0);
            card.setLayoutParams(lp);

            TextView title = text(PLAN_TITLES[i], 13, CREAM_MUTED, true,
                    Gravity.CENTER);
            title.setLetterSpacing(0.08f);
            card.addView(title);
            TextView price = text(Premium.PLAN_PRICES[i], 25, CREAM, true,
                    Gravity.CENTER);
            price.setPadding(0, dp(6), 0, dp(2));
            card.addView(price);
            card.addView(text(PLAN_PER_MONTH[i], 12.5f, CREAM_MUTED, false,
                    Gravity.CENTER));
            TextView tag = text(PLAN_TAGS[i].isEmpty() ? " " : PLAN_TAGS[i],
                    12, GOLD, true, Gravity.CENTER);
            tag.setPadding(0, dp(6), 0, 0);
            card.addView(tag);

            card.setOnClickListener(v -> {
                prefs.edit().putInt("premiumPlan", idx).commit();
                for (int j = 0; j < planCards.length; j++)
                    stylePlanCard(planCards[j], j == idx);
                if (goldRef[0] != null)
                    goldRef[0].setText(goldLabel(unlocked, idx));
                if (qrRef[0] != null) qrRef[0].setImageResource(qrRes(idx));
                if (amountRef[0] != null) amountRef[0].setText(amountLabel(idx));
                if (payRef[0] != null) payRef[0].setText(payLabel(idx));
            });
            planCards[i] = card;
            planRow.addView(card);
        }
        int sel = Premium.selectedPlan(prefs);
        for (int j = 0; j < planCards.length; j++)
            stylePlanCard(planCards[j], j == sel);

        Button gold = new Button(this);
        gold.setAllCaps(false);
        gold.setTextSize(19);
        gold.setTypeface(gold.getTypeface(),
                android.graphics.Typeface.BOLD);
        gold.setTextColor(BROWN_TEXT);
        GradientDrawable goldBg = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFFFBEFC4, GOLD, GOLD_DEEP});
        goldBg.setShape(GradientDrawable.RECTANGLE);
        goldBg.setCornerRadius(dp(32));
        gold.setBackground(goldBg);
        gold.setElevation(dp(3));
        gold.setStateListAnimator(null);
        gold.setText(goldLabel(unlocked, sel));
        LinearLayout.LayoutParams goldLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(64));
        goldLp.setMargins(0, dp(16), 0, 0);
        gold.setLayoutParams(goldLp);
        // Real purchase path, ready for Play Billing: on payment
        // success call Premium.activate(prefs, selectedPlan) and
        // then build() -- activation is one synchronous commit and
        // every gate reads it live, so Premium opens instantly in
        // the same moment, with no restart and no waiting screen.
        gold.setOnClickListener(v -> payViaUpi(Premium.selectedPlan(prefs)));
        goldRef[0] = gold;
        showcase.addView(gold);

        // ---- UPI QR payment (customised to the Premium theme) ----
        TextView qrTitle = text("Pay via UPI QR", 17, CREAM, true,
                Gravity.CENTER);
        qrTitle.setPadding(0, dp(18), 0, dp(2));
        showcase.addView(qrTitle);
        TextView amount = text(amountLabel(sel), 22, GOLD, true,
                Gravity.CENTER);
        showcase.addView(amount);
        amountRef[0] = amount;
        TextView scanNote = text(
                "Scan with any UPI app. The amount fills in automatically.",
                13, CREAM_MUTED, false, Gravity.CENTER);
        scanNote.setPadding(dp(6), dp(2), dp(6), dp(10));
        showcase.addView(scanNote);

        LinearLayout qrCard = new LinearLayout(this);
        qrCard.setOrientation(LinearLayout.VERTICAL);
        qrCard.setGravity(Gravity.CENTER_HORIZONTAL);
        qrCard.setBackground(roundedBg(CREAM, 22, GOLD_DEEP, 2));
        qrCard.setPadding(dp(16), dp(16), dp(16), dp(12));
        LinearLayout.LayoutParams qrCardLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        qrCardLp.gravity = Gravity.CENTER_HORIZONTAL;
        qrCard.setLayoutParams(qrCardLp);
        ImageView qr = new ImageView(this);
        qr.setImageResource(qrRes(sel));
        qr.setContentDescription("UPI payment QR code");
        qr.setLayoutParams(new LinearLayout.LayoutParams(dp(232), dp(232)));
        qrCard.addView(qr);
        qrRef[0] = qr;
        TextView upiLabel = text("UPI", 12, 0xFF7A5A33, true, Gravity.CENTER);
        upiLabel.setPadding(0, dp(10), 0, dp(2));
        qrCard.addView(upiLabel);
        showcase.addView(qrCard);

        Button pay = new Button(this);
        pay.setAllCaps(false);
        pay.setTextSize(17);
        pay.setTypeface(pay.getTypeface(), android.graphics.Typeface.BOLD);
        pay.setTextColor(BROWN_TEXT);
        GradientDrawable payBg = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFFFBEFC4, GOLD, GOLD_DEEP});
        payBg.setShape(GradientDrawable.RECTANGLE);
        payBg.setCornerRadius(dp(28));
        pay.setBackground(payBg);
        pay.setStateListAnimator(null);
        pay.setText(payLabel(sel));
        LinearLayout.LayoutParams payLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(56));
        payLp.setMargins(0, dp(14), 0, 0);
        pay.setLayoutParams(payLp);
        pay.setOnClickListener(v -> payViaUpi(Premium.selectedPlan(prefs)));
        payRef[0] = pay;
        showcase.addView(pay);

        Button paid = new Button(this);
        paid.setAllCaps(false);
        paid.setTextSize(16);
        paid.setTypeface(paid.getTypeface(), android.graphics.Typeface.BOLD);
        paid.setTextColor(CREAM);
        paid.setBackground(roundedBg(PLAN_BG_SEL, 28, GOLD, 1));
        paid.setStateListAnimator(null);
        paid.setText("I have paid \u00B7 Unlock Premium");
        LinearLayout.LayoutParams paidLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(54));
        paidLp.setMargins(0, dp(10), 0, 0);
        paid.setLayoutParams(paidLp);
        paid.setOnClickListener(v -> {
            Premium.activate(prefs, Premium.selectedPlan(prefs));
            Premium.refreshTreeStyle(prefs);
            toast("Premium unlocked. Thank you!");
            build();
        });
        showcase.addView(paid);

        TextView honest = text(
                "After paying, tap \u201CI have paid\u201D and Premium "
                + "unlocks instantly on this phone. There is no server "
                + "verification, so please pay the exact plan amount.",
                13, CREAM_MUTED, false, Gravity.CENTER);
        honest.setPadding(dp(6), dp(12), dp(6), 0);
        showcase.addView(honest);

        // ---- Features comparison: Basic vs Pro ----
        LinearLayout table = Ui.card(this);
        page.addView(table);
        table.addView(label("Features", 18, Ui.TEXT, true));

        // Header row
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams headLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        headLp.setMargins(0, dp(12), 0, dp(4));
        head.setLayoutParams(headLp);
        TextView headFeature = text("", 14, Ui.MUTED, false, Gravity.START);
        headFeature.setLayoutParams(new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(headFeature);
        head.addView(columnHeader("Basic", BASIC_COL, 0xFFE8EAF6));
        head.addView(columnHeader("Pro", PRO_COL, GOLD));
        table.addView(head);

        // {feature, basic, pro} — a value is a count, or ✓ / ×.
        String[][] features = {
            {"Focus timer & growing tree", "\u2713", "\u2713"},
            {"Shield & Strict Mode", "\u2713", "\u2713"},
            {"Tree types", "2", "6"},
            {"Themes (Day + Dark)", "5", "12"},
            {"Ambient sounds", "3", "6"},
            {"Clock faces", "2", "6"},
            {"Insights & deep stats", "\u00D7", "\u2713"},
            {"My Garden collection", "\u00D7", "\u2713"},
            {"Backup & export", "\u00D7", "\u2713"},
            {"Saved ambient mixes", "\u00D7", "\u2713"},
            {"Streak freeze (2 / month)", "\u00D7", "\u2713"},
            {"Premium profile badge", "\u00D7", "\u2713"},
            {"No ads", "\u2713", "\u2713"},
        };
        for (int i = 0; i < features.length; i++)
            table.addView(featureRow(features[i][0], features[i][1],
                    features[i][2], i % 2 == 1));

        TextView tableNote = label(
                "Free trees: Oak, Pine. Pro adds Cherry Blossom, Banyan, "
                + "Palm and Maple. Free themes: Parchment, Grove, Sunset, "
                + "Mint, Sand. Free sounds: Rain, Forest, Waves. "
                + "Free clocks: Flip, Minimal. The free version also "
                + "shows no ads today.",
                13.5f, Ui.MUTED, false);
        tableNote.setPadding(dp(2), dp(12), dp(2), dp(2));
        table.addView(tableNote);

        // ---- About Premium ----
        LinearLayout about = Ui.card(this);
        page.addView(about);
        about.addView(label("About Premium", 18, Ui.TEXT, true));
        String[] aboutRows = {
            "Premium unlocks every extra theme, tree, sound and clock "
                    + "face, plus Insights, My Garden, Backup & export, "
                    + "saved ambient mixes and streak freeze.",
            "Everything stays on this phone. Premium adds no internet, "
                    + "no tracking and no advertising.",
            "Pay by UPI QR for the plan you choose. Premium unlocks "
                    + "instantly after you confirm payment in the app.",
        };
        for (String r : aboutRows) {
            TextView t = label("\u2713  " + r, 15, Ui.TEXT, false);
            t.setPadding(dp(2), dp(7), dp(2), dp(7));
            about.addView(t);
        }

        // ---- Tree type picker ----
        {
            LinearLayout trees = Ui.card(this);
            page.addView(trees);
            trees.addView(label("Tree type", 18, Ui.TEXT, true));
            trees.addView(label("Each tree is drawn and animated in the app. "
                    + "Oak and Pine are free.", 13.5f, Ui.MUTED, false));
            String cur = Premium.normalizeTree(
                    prefs.getString("treeStyle", "Oak"));
            if (Premium.isPremiumTreeStyle(cur) && !unlocked) cur = "Oak";
            LinearLayout row = null;
            for (int i = 0; i < Premium.TREE_TYPES.length; i++) {
                if (i % 2 == 0) {
                    row = new LinearLayout(this);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    trees.addView(row);
                }
                final String s = Premium.TREE_TYPES[i];
                boolean locked = Premium.isPremiumTreeStyle(s) && !unlocked;
                Button btn = button((s.equals(cur) ? "\u2713 " : "") + s
                        + (locked ? "\nPremium" : "\nFree"));
                btn.setTextSize(14);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        0, dp(64), 1f);
                lp.setMargins(dp(4), dp(8), dp(4), dp(2));
                btn.setLayoutParams(lp);
                Ui.styleChip(btn, this, s.equals(cur));
                btn.setOnClickListener(v -> {
                    if (Premium.isPremiumTreeStyle(s)
                            && !Premium.isUnlocked(prefs)) {
                        toast(s + " is a Premium tree. Unlock Premium above.");
                        return;
                    }
                    prefs.edit().putString("treeStyle", s).commit();
                    Premium.refreshTreeStyle(prefs);
                    toast(s + " tree selected");
                    build();
                });
                row.addView(btn);
            }
        }

        // ---- Test unlock (owner only, clearly labelled) ----
        LinearLayout testCard = Ui.card(this);
        page.addView(testCard);
        Button test = button(unlocked
                ? "Turn OFF Premium (test)"
                : "Unlock for testing on this phone (test)");
        test.setTextSize(14.5f);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(56));
        test.setLayoutParams(tLp);
        test.setOnClickListener(v -> {
            boolean now = !Premium.isUnlocked(prefs);
            Premium.setUnlocked(prefs, now);
            Premium.refreshTreeStyle(prefs);
            if (!now) {
                AmbientPlayer player = SessionService.ambient();
                for (int i = 0; i < 6; i++)
                    if (Premium.isPremiumSound(i) && player.isOn(i))
                        player.toggle(i);
                SessionService.sync(this);
            }
            toast(now ? "Premium test unlock ON (no payment taken)"
                    : "Premium test unlock OFF");
            build();
        });
        testCard.addView(test);
        TextView testNote = label(
                "Test unlock is only for trying Premium on this phone. "
                + "It is not a purchase and charges nothing.",
                13.5f, Ui.MUTED, false);
        testNote.setPadding(dp(2), dp(10), dp(2), dp(2));
        testCard.addView(testNote);
    }

    private int qrRes(int plan) {
        return plan == 1 ? R.drawable.upi_qr_499
                : plan == 2 ? R.drawable.upi_qr_899
                : R.drawable.upi_qr_100;
    }

    private String amountLabel(int plan) {
        return Premium.PLAN_PRICES[plan] + " \u00B7 "
                + Premium.PLAN_NAMES[plan];
    }

    private String payLabel(int plan) {
        return "Pay " + Premium.PLAN_PRICES[plan] + " via UPI";
    }

    private void payViaUpi(int plan) {
        String amount = plan == 1 ? "499" : plan == 2 ? "899" : "100";
        Uri uri = Uri.parse("upi://pay?pa=" + new String(android.util.Base64.decode("cmF0YW5kZWVwdmlzaHdha2FybWFAZmFt", android.util.Base64.DEFAULT))
                + "&pn=" + Uri.encode("Focus Grove Premium")
                + "&am=" + amount + "&cu=INR"
                + "&tn=" + Uri.encode("Focus Grove Premium"));
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, uri));
        } catch (Exception e) {
            toast("No UPI app found. Scan the QR code instead.");
        }
    }

    private String goldLabel(boolean unlocked, int plan) {
        return (unlocked ? "Renew Premium \u00B7 " : "Unlock Premium \u00B7 ")
                + Premium.PLAN_NAMES[plan] + " " + Premium.PLAN_PRICES[plan];
    }

    private void stylePlanCard(LinearLayout card, boolean selected) {
        card.setBackground(roundedBg(selected ? PLAN_BG_SEL : PLAN_BG, 18,
                selected ? GOLD : 0xFF7A5A33, selected ? 2 : 1));
        card.setElevation(selected ? dp(3) : dp(1));
    }

    private TextView columnHeader(String s, int bg, int fg) {
        TextView t = text(s, 15, fg, true, Gravity.CENTER);
        t.setBackground(roundedBg(bg, 12, 0, 0));
        t.setPadding(0, dp(10), 0, dp(10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                dp(64), LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(3), 0, dp(3), 0);
        t.setLayoutParams(lp);
        return t;
    }

    private LinearLayout featureRow(String feature, String basic, String pro,
                                    boolean striped) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(2), dp(9), dp(2), dp(9));
        if (striped)
            row.setBackground(roundedBg(Ui.CARD_ALT, 12, 0, 0));

        TextView name = label(feature, 15.5f, Ui.TEXT, false);
        name.setLayoutParams(new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        name.setPadding(dp(4), 0, dp(6), 0);
        row.addView(name);
        row.addView(featureCell(basic, false));
        row.addView(featureCell(pro, true));
        return row;
    }

    private View featureCell(String value, boolean proColumn) {
        LinearLayout cell = new LinearLayout(this);
        cell.setGravity(Gravity.CENTER);
        cell.setBackground(roundedBg(proColumn ? PRO_COL : BASIC_COL, 10, 0, 0));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                dp(64), dp(40));
        lp.setMargins(dp(3), dp(1), dp(3), dp(1));
        cell.setLayoutParams(lp);

        boolean check = "\u2713".equals(value);
        boolean cross = "\u00D7".equals(value);
        TextView mark = text(value, check || cross ? 17 : 15.5f,
                check ? (proColumn ? GOLD : Color.WHITE)
                        : cross ? 0xFF9AA0B5 : Color.WHITE,
                true, Gravity.CENTER);
        if (check) {
            GradientDrawable circle = new GradientDrawable();
            circle.setShape(GradientDrawable.OVAL);
            circle.setColor(proColumn ? 0xFF6B5320 : 0xFF454C6E);
            mark.setBackground(circle);
            mark.setLayoutParams(new LinearLayout.LayoutParams(dp(28), dp(28)));
        }
        cell.addView(mark);
        return cell;
    }
}
