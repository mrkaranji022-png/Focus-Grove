package com.focusgrove.app;

import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** Premium Saved ambient mixes (v35): name the current ambient
 *  selection + volume and re-apply it in one tap. Mixes are stored
 *  on the phone as name|mask|volume lines (max 8). When Premium is
 *  locked, saved mixes are kept but cannot be saved/applied. */
public class AmbientMixesActivity extends PageActivity {
    private static final int MAX_MIXES = 8;

    static class Mix {
        String name; int mask; int volume;
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setup("Saved ambient mixes", "Your favourite sound combinations.");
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
        TextView t = center("Save named ambient mixes (sounds + volume) "
                + "and apply them in one tap. The ambient sounds "
                + "themselves stay as they are.",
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

    private List<Mix> loadMixes() {
        List<Mix> out = new ArrayList<Mix>();
        String s = prefs.getString("ambientMixes", "");
        if (s.isEmpty()) return out;
        for (String line : s.split("\n")) {
            String[] p = line.split("\\|");
            if (p.length < 3) continue;
            try {
                Mix m = new Mix();
                m.name = p[0];
                m.mask = Integer.parseInt(p[1]);
                m.volume = Integer.parseInt(p[2]);
                out.add(m);
            } catch (NumberFormatException ignored) { }
        }
        return out;
    }

    private void saveMixes(List<Mix> mixes) {
        StringBuilder sb = new StringBuilder();
        for (Mix m : mixes) {
            if (sb.length() > 0) sb.append("\n");
            sb.append(m.name).append('|').append(m.mask)
              .append('|').append(m.volume);
        }
        prefs.edit().putString("ambientMixes", sb.toString()).commit();
    }

    private String describe(int mask, int volume) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 6; i++) {
            if ((mask & (1 << i)) != 0) {
                if (sb.length() > 0) sb.append(" + ");
                sb.append(AmbientPlayer.NAMES[i]);
            }
        }
        if (sb.length() == 0) sb.append("No sounds");
        sb.append("  ·  Volume ").append(volume).append('%');
        return sb.toString();
    }

    private void build() {
        page.removeViews(2, page.getChildCount() - 2);
        int curMask = SessionService.ambient().mask();
        if (curMask == 0) curMask = prefs.getInt("ambientMask", 0);
        final int currentMask = curMask;
        final int currentVolume = prefs.getInt("ambientVolume", 60);

        LinearLayout card = Ui.card(this);
        page.addView(card);
        card.addView(label("Current mix", 18, Ui.TEXT, true));
        TextView cur = label(describe(currentMask, currentVolume),
                15, Ui.MUTED, false);
        cur.setPadding(0, dp(6), 0, dp(10));
        card.addView(cur);
        final EditText nameInput = new EditText(this);
        nameInput.setHint("Mix name, e.g. Rainy study");
        nameInput.setSingleLine(true);
        nameInput.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        nameInput.setTextColor(Ui.TEXT);
        nameInput.setHintTextColor(Ui.MUTED);
        nameInput.setBackground(Ui.rounded(Ui.BG, 14, this));
        nameInput.setPadding(dp(14), dp(8), dp(14), dp(8));
        nameInput.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(56)));
        card.addView(nameInput);
        Button save = primary("Save current mix");
        LinearLayout.LayoutParams saveLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(56));
        saveLp.setMargins(0, dp(10), 0, 0);
        save.setLayoutParams(saveLp);
        save.setOnClickListener(v -> {
            if (currentMask == 0) {
                toast("Turn on at least one ambient sound first.");
                return;
            }
            String name = nameInput.getText().toString().trim()
                    .replace("|", " ").replace("\n", " ");
            if (name.isEmpty()) name = "My mix";
            if (name.length() > 28) name = name.substring(0, 28).trim();
            List<Mix> mixes = loadMixes();
            for (Mix m : mixes) {
                if (m.name.equalsIgnoreCase(name)) {
                    m.mask = currentMask;
                    m.volume = currentVolume;
                    saveMixes(mixes);
                    toast("Mix updated: " + name);
                    build();
                    return;
                }
            }
            if (mixes.size() >= MAX_MIXES) {
                toast("You can save up to " + MAX_MIXES + " mixes. "
                        + "Delete one first.");
                return;
            }
            Mix m = new Mix();
            m.name = name; m.mask = currentMask; m.volume = currentVolume;
            mixes.add(m);
            saveMixes(mixes);
            toast("Mix saved: " + name);
            build();
        });
        card.addView(save);

        LinearLayout list = Ui.card(this);
        page.addView(list);
        list.addView(label("Your mixes", 18, Ui.TEXT, true));
        final List<Mix> mixes = loadMixes();
        if (mixes.isEmpty()) {
            TextView t = label("No saved mixes yet.", 15, Ui.MUTED, false);
            t.setPadding(0, dp(8), 0, dp(2));
            list.addView(t);
        }
        for (int i = 0; i < mixes.size(); i++) {
            final int idx = i;
            final Mix m = mixes.get(i);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(12), 0, dp(4));
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setLayoutParams(new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            col.addView(label(m.name, 16, Ui.TEXT, true));
            col.addView(label(describe(m.mask, m.volume), 13.5f, Ui.MUTED, false));
            row.addView(col);
            Button apply = button("Apply");
            apply.setTextSize(14);
            apply.setLayoutParams(new LinearLayout.LayoutParams(dp(84), dp(50)));
            apply.setOnClickListener(v -> {
                int mask = m.mask;
                if (!Premium.isUnlocked(prefs)) mask &= Premium.freeSoundMask();
                prefs.edit().putInt("ambientMask", mask)
                        .putInt("ambientVolume", m.volume).commit();
                AmbientPlayer player = SessionService.ambient();
                player.setVolume(m.volume / 100f);
                player.restore(mask);
                SessionService.sync(this);
                toast("Mix applied: " + m.name);
            });
            row.addView(apply);
            Button del = button("Delete");
            del.setTextSize(14);
            LinearLayout.LayoutParams delLp = new LinearLayout.LayoutParams(dp(84), dp(50));
            delLp.setMargins(dp(8), 0, 0, 0);
            del.setLayoutParams(delLp);
            del.setOnClickListener(v -> {
                List<Mix> cur2 = loadMixes();
                if (idx < cur2.size()) cur2.remove(idx);
                saveMixes(cur2);
                toast("Mix deleted.");
                build();
            });
            row.addView(del);
            list.addView(row);
        }
    }
}
