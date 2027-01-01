package com.focusgrove.app;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.text.SimpleDateFormat;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
/** Recent Sessions. v45: reads session log directly (same source as
 *  Garden/Calendar/Today); history text only as fallback. */
public class RecentSessionsActivity extends PageActivity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setup("Recent Sessions", "Your latest focus sessions, saved only on your phone.");
        LinearLayout card = Ui.card(this);
        page.addView(card);
        List<SessionStats.Entry> entries = SessionStats.entries(prefs);
        Collections.reverse(entries);
        StringBuilder sb = new StringBuilder();
        SimpleDateFormat fmt = new SimpleDateFormat("dd MMM, hh:mm a", Locale.US);
        int shown = Math.min(entries.size(), 20);
        for (int i = 0; i < shown; i++) {
            SessionStats.Entry e = entries.get(i);
            if (sb.length() > 0) sb.append("\n\n");
            sb.append(fmt.format(new Date(e.epoch))).append(" - ")
              .append(e.subject).append(" \u2022 ").append(e.mode)
              .append(" - ").append(e.minutes).append(" min - ")
              .append(e.grown ? "tree grown (+" + e.coins + " coins)"
                      : "gave up, tree withered");
        }
        String text = sb.toString();
        if (text.isEmpty()) text = prefs.getString("history", "");
        TextView t = label(text.isEmpty()
                ? "No sessions yet. Plant your first tree!" : text, 14, Ui.MUTED, false);
        t.setLineSpacing(dp(4), 1f);
        t.setPadding(0, dp(2), 0, dp(2));
        card.addView(t);
    }
}
