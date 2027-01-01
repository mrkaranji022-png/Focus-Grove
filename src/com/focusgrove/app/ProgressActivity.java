package com.focusgrove.app;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Your Progress sub-page, opened from Performance on the You tab. */
public class ProgressActivity extends PageActivity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setup("Your Progress", "Your focus journey, saved only on your phone.");

        LinearLayout card = Ui.card(this);
        page.addView(card);

        int totalMin = prefs.getInt("totalMinutes", 0);
        String total = totalMin < 60 ? totalMin + "m"
                : String.format(Locale.US, "%.1fh", totalMin / 60f);
        TextView summary = center(total + "  Total focus      "
                + SessionStats.dayStreak(prefs) + "  Day streak      "
                + SessionStats.badgesEarned(prefs) + "/18  Badges",
                16, Ui.TEXT, true);
        summary.setBackground(Ui.rounded(Ui.CHIP_BG, 18, this));
        summary.setPadding(dp(12), dp(14), dp(12), dp(14));
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        sLp.setMargins(0, dp(4), 0, dp(6));
        summary.setLayoutParams(sLp);
        summary.setOnClickListener(v -> startActivity(
                new Intent(this, AchievementsActivity.class)));
        card.addView(summary);

        card.addView(label("Overview", 16, Ui.TEXT, true));
        int[] ts = SessionStats.today(prefs);
        TextView overview = label("Coins: " + prefs.getInt("coins", 0)
                + "\nTrees grown: " + prefs.getInt("treesGrown", 0)
                + "    Withered: " + prefs.getInt("treesWithered", 0)
                + "\nTotal focus: " + totalMin + " min"
                + "\nToday: " + ts[1] + " sessions, " + ts[0] + " min",
                14, Ui.MUTED, false);
        overview.setLineSpacing(dp(4), 1f);
        overview.setPadding(0, dp(4), 0, dp(10));
        card.addView(overview);

        View div = new View(this);
        div.setBackgroundColor(Ui.BORDER);
        div.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(1))));
        card.addView(div);

        TextView subjHead = label("Focus by subject", 16, Ui.TEXT, true);
        subjHead.setPadding(0, dp(12), 0, 0);
        card.addView(subjHead);
        Map<String, Integer> bySubject = SessionStats.bySubject(prefs);
        String subjectText;
        if (bySubject.isEmpty()) {
            subjectText = "No subject focus yet.";
        } else {
            List<Map.Entry<String, Integer>> sorted =
                    new ArrayList<Map.Entry<String, Integer>>(bySubject.entrySet());
            java.util.Collections.sort(sorted, (a, c) -> c.getValue() - a.getValue());
            StringBuilder sb = new StringBuilder();
            for (Map.Entry<String, Integer> en : sorted) {
                if (sb.length() > 0) sb.append("\n");
                sb.append(en.getKey()).append(": ")
                        .append(en.getValue()).append(" min");
            }
            subjectText = sb.toString();
        }
        TextView subjects = label(subjectText, 14, Ui.MUTED, false);
        subjects.setLineSpacing(dp(4), 1f);
        subjects.setPadding(0, dp(4), 0, dp(10));
        card.addView(subjects);
    }
}
