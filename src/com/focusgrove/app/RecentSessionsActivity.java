package com.focusgrove.app;

import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Recent Sessions sub-page, opened from Performance on the You tab. */
public class RecentSessionsActivity extends PageActivity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setup("Recent Sessions", "Your latest focus sessions, saved only on your phone.");

        LinearLayout card = Ui.card(this);
        page.addView(card);
        String history = prefs.getString("history", "");
        TextView historyText = label(
                history.isEmpty() ? "No sessions yet. Plant your first tree!"
                        : history,
                14, Ui.MUTED, false);
        historyText.setLineSpacing(dp(4), 1f);
        historyText.setPadding(0, dp(2), 0, dp(2));
        card.addView(historyText);
    }
}
