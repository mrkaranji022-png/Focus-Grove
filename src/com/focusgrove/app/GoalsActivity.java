package com.focusgrove.app;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * "My Goals & Thoughts" — goals with tick-done, and dated thought/journal
 * notes. Everything is stored only in app-private SharedPreferences on
 * the phone; the app has no INTERNET permission, so nothing can leave.
 * Labels are English; the user can type in Hindi or English.
 */
public class GoalsActivity extends Activity {

    private SharedPreferences prefs;
    private LinearLayout goalsLayout, thoughtsLayout;
    private EditText goalInput, thoughtInput;

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private TextView label(String text, float size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
        return t;
    }

    private Button button(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(16);
        b.setTypeface(b.getTypeface(), android.graphics.Typeface.BOLD);
        Ui.styleSecondary(b, this);
        return b;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("focus_grove", Context.MODE_PRIVATE);
        Ui.apply(prefs);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackground(Ui.pageBackground());
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(24), dp(20), dp(24));
        scroll.addView(root);

        TextView title = label("My Goals & Thoughts", 28, Ui.TEXT, true);
        title.setGravity(Gravity.CENTER);
        root.addView(title);
        TextView sub = label("Saved only on your phone. Nothing leaves this app.",
                13, Ui.MUTED, false);
        sub.setGravity(Gravity.CENTER);
        sub.setPadding(0, dp(4), 0, dp(14));
        root.addView(sub);

        // ---- Goals ----
        root.addView(label("My Goals", 20, Ui.TEXT, true));
        LinearLayout goalRow = new LinearLayout(this);
        goalRow.setOrientation(LinearLayout.HORIZONTAL);
        goalRow.setGravity(Gravity.CENTER_VERTICAL);
        goalInput = new EditText(this);
        goalInput.setHint("Write a goal, e.g. Finish Physics chapter 3");
        goalInput.setSingleLine(true);
        goalInput.setBackground(Ui.rounded(Ui.BG, 14, this));
        goalInput.setPadding(dp(14), dp(8), dp(14), dp(8));
        goalInput.setLayoutParams(new LinearLayout.LayoutParams(0, dp(54), 1f));
        Button addGoal = button("Add");
        Ui.stylePrimary(addGoal, this);
        addGoal.setLayoutParams(new LinearLayout.LayoutParams(dp(84), dp(54)));
        addGoal.setOnClickListener(v -> {
            String text = clean(goalInput.getText().toString());
            if (text.isEmpty()) return;
            List<String> goals = loadLines("goals");
            goals.add("0\t" + text);
            saveLines("goals", goals);
            goalInput.setText("");
            refreshGoals();
        });
        goalRow.addView(goalInput);
        goalRow.addView(addGoal);
        root.addView(goalRow);

        goalsLayout = new LinearLayout(this);
        goalsLayout.setOrientation(LinearLayout.VERTICAL);
        root.addView(goalsLayout);

        // ---- Thoughts ----
        TextView thoughtsTitle = label("My Thoughts", 20, Ui.TEXT, true);
        thoughtsTitle.setPadding(0, dp(24), 0, dp(4));
        root.addView(thoughtsTitle);
        thoughtInput = new EditText(this);
        thoughtInput.setHint("Write your thought here…");
        thoughtInput.setMinLines(2);
        thoughtInput.setGravity(Gravity.TOP);
        thoughtInput.setBackground(Ui.rounded(Ui.BG, 14, this));
        thoughtInput.setPadding(dp(14), dp(10), dp(14), dp(10));
        thoughtInput.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(84)));
        root.addView(thoughtInput);
        Button addThought = button("Add Thought");
        Ui.stylePrimary(addThought, this);
        addThought.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(54)));
        addThought.setOnClickListener(v -> {
            String text = clean(thoughtInput.getText().toString());
            if (text.isEmpty()) return;
            List<String> thoughts = loadLines("thoughts");
            thoughts.add(0, System.currentTimeMillis() + "\t" + text);
            saveLines("thoughts", thoughts);
            thoughtInput.setText("");
            refreshThoughts();
        });
        root.addView(addThought);

        thoughtsLayout = new LinearLayout(this);
        thoughtsLayout.setOrientation(LinearLayout.VERTICAL);
        root.addView(thoughtsLayout);

        setContentView(scroll);
        refreshGoals();
        refreshThoughts();
    }

    private String clean(String s) {
        return s.trim().replace("\n", " ").replace("\t", " ");
    }

    private List<String> loadLines(String key) {
        List<String> list = new ArrayList<String>();
        String raw = prefs.getString(key, "");
        if (!raw.isEmpty()) {
            for (String l : raw.split("\n")) if (!l.trim().isEmpty()) list.add(l);
        }
        return list;
    }

    private void saveLines(String key, List<String> lines) {
        StringBuilder sb = new StringBuilder();
        for (String l : lines) {
            if (sb.length() > 0) sb.append("\n");
            sb.append(l);
        }
        prefs.edit().putString(key, sb.toString()).apply();
    }

    private void refreshGoals() {
        goalsLayout.removeAllViews();
        final List<String> goals = loadLines("goals");
        if (goals.isEmpty()) {
            TextView empty = label("No goals yet. Add your first goal above.",
                    15, Ui.MUTED, false);
            empty.setPadding(0, dp(10), 0, dp(6));
            goalsLayout.addView(empty);
            return;
        }
        int done = 0;
        for (String g : goals) if (g.startsWith("1\t")) done++;
        TextView summary = label(done + " of " + goals.size() + " goals done",
                14, Ui.MUTED, true);
        summary.setPadding(0, dp(8), 0, dp(4));
        goalsLayout.addView(summary);

        for (int i = 0; i < goals.size(); i++) {
            final int index = i;
            String entry = goals.get(i);
            boolean isDone = entry.startsWith("1\t");
            String text = entry.length() > 2 ? entry.substring(2) : entry;

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(4), 0, dp(4));

            CheckBox check = new CheckBox(this);
            check.setChecked(isDone);
            check.setOnCheckedChangeListener((buttonView, isChecked) -> {
                List<String> current = loadLines("goals");
                if (index < current.size()) {
                    String e = current.get(index);
                    String t = e.length() > 2 ? e.substring(2) : e;
                    current.set(index, (isChecked ? "1\t" : "0\t") + t);
                    saveLines("goals", current);
                }
                refreshGoals();
            });
            row.addView(check);

            TextView tv = label(text, 16,
                    isDone ? Ui.MUTED : Ui.PRIMARY, false);
            if (isDone) {
                tv.setPaintFlags(tv.getPaintFlags()
                        | android.graphics.Paint.STRIKE_THRU_TEXT_FLAG);
            }
            tv.setLayoutParams(new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(tv);

            Button del = button("Delete");
            del.setTextSize(13);
            del.setLayoutParams(new LinearLayout.LayoutParams(dp(84), dp(46)));
            del.setOnClickListener(v -> {
                List<String> current = loadLines("goals");
                if (index < current.size()) current.remove(index);
                saveLines("goals", current);
                refreshGoals();
            });
            row.addView(del);
            goalsLayout.addView(row);
        }
    }

    private void refreshThoughts() {
        thoughtsLayout.removeAllViews();
        List<String> thoughts = loadLines("thoughts");
        if (thoughts.isEmpty()) {
            TextView empty = label("No thoughts yet. Write your first one above.",
                    15, Ui.MUTED, false);
            empty.setPadding(0, dp(10), 0, dp(6));
            thoughtsLayout.addView(empty);
            return;
        }
        SimpleDateFormat fmt = new SimpleDateFormat("EEE, dd MMM yyyy, hh:mm a", Locale.US);
        for (int i = 0; i < thoughts.size(); i++) {
            final int index = i;
            String entry = thoughts.get(i);
            int tab = entry.indexOf('\t');
            String dateText = "";
            String text = entry;
            if (tab > 0) {
                try {
                    dateText = fmt.format(new Date(Long.parseLong(entry.substring(0, tab))));
                } catch (NumberFormatException ignored) {
                    dateText = "";
                }
                text = entry.substring(tab + 1);
            }
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackground(Ui.rounded(Ui.BG, 18, this));
            card.setElevation(dp(3));
            card.setPadding(dp(14), dp(10), dp(14), dp(10));
            LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            cardLp.setMargins(0, dp(6), 0, dp(6));
            card.setLayoutParams(cardLp);

            if (!dateText.isEmpty()) {
                card.addView(label(dateText, 12, Ui.MUTED, true));
            }
            TextView body = label(text, 16, Ui.TEXT, false);
            body.setPadding(0, dp(4), 0, dp(6));
            card.addView(body);

            Button del = button("Delete");
            del.setTextSize(13);
            LinearLayout.LayoutParams delLp = new LinearLayout.LayoutParams(dp(84), dp(44));
            delLp.gravity = Gravity.END;
            del.setLayoutParams(delLp);
            del.setOnClickListener(v -> {
                List<String> current = loadLines("thoughts");
                if (index < current.size()) current.remove(index);
                saveLines("thoughts", current);
                refreshThoughts();
            });
            card.addView(del);
            thoughtsLayout.addView(card);
        }
    }
}
