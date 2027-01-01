package com.focusgrove.app;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Premium Insights (v35): detailed stats from the real session log.
 *  Core stats (Today / This Week / Your Progress) stay free; this
 *  deeper breakdown is Premium. */
public class InsightsActivity extends PageActivity {

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setup("Insights", "Your focus patterns, in detail.");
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
        TextView t = center("Insights shows your best day, average session, "
                + "subject breakdown, best time of day and more. "
                + "Your basic Today / This Week stats stay free.",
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

    private void shareWeekly(int mins7,int trees7){
        try{Intent i=new Intent(Intent.ACTION_SEND);i.setType("text/plain");
        i.putExtra(Intent.EXTRA_TEXT,"My Focus Grove week: "+mins7+" focus minutes and "+trees7+" trees grown. Grow a tree while you focus!");
        startActivity(Intent.createChooser(i,"Share weekly report"));}catch(Exception ignored){}
    }
    private void stat(LinearLayout card, String title, String value) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(dp(2), dp(9), dp(2), dp(9));
        TextView a = label(title, 15.5f, Ui.MUTED, false);
        a.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(a);
        row.addView(label(value, 15.5f, Ui.TEXT, true));
        card.addView(row);
    }

    private void build() {
        List<SessionStats.Entry> all = SessionStats.entries(prefs);
        List<SessionStats.Entry> grown = new ArrayList<SessionStats.Entry>();
        for (SessionStats.Entry e : all) if (e.grown) grown.add(e);

        LinearLayout card = Ui.card(this);
        page.addView(card);
        card.addView(label("Overview", 18, Ui.TEXT, true));
        if (grown.isEmpty()) {
            TextView t = label("No completed sessions yet. Grow your first "
                    + "tree and your insights will appear here.",
                    15, Ui.MUTED, false);
            t.setPadding(0, dp(8), 0, dp(4));
            card.addView(t);
        } else {
            int total = 0, longest = 0;
            Map<String, Integer> byDay = new HashMap<String, Integer>();
            Map<String, Integer> byWeekday = new HashMap<String, Integer>();
            int[] byHour = new int[24];
            SimpleDateFormat dayFmt = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            SimpleDateFormat wdFmt = new SimpleDateFormat("EEEE", Locale.US);
            long cutoff30 = System.currentTimeMillis() - 30L * 24 * 3600 * 1000;
            int last30 = 0, last7 = 0;
            long cutoff7 = System.currentTimeMillis() - 7L * 24 * 3600 * 1000;
            for (SessionStats.Entry e : grown) {
                total += e.minutes;
                longest = Math.max(longest, e.minutes);
                String d = dayFmt.format(new Date(e.epoch));
                Integer cur = byDay.get(d);
                byDay.put(d, (cur == null ? 0 : cur) + e.minutes);
                String wd = wdFmt.format(new Date(e.epoch));
                Integer w = byWeekday.get(wd);
                byWeekday.put(wd, (w == null ? 0 : w) + e.minutes);
                Calendar c = Calendar.getInstance();
                c.setTimeInMillis(e.epoch);
                byHour[c.get(Calendar.HOUR_OF_DAY)] += e.minutes;
                if (e.epoch >= cutoff30) last30 += e.minutes;
                if (e.epoch >= cutoff7) last7 += e.minutes;
            }
            String bestDay = ""; int bestDayMin = 0;
            for (Map.Entry<String, Integer> en : byDay.entrySet())
                if (en.getValue() > bestDayMin) {
                    bestDayMin = en.getValue(); bestDay = en.getKey();
                }
            String bestDayNice = bestDay;
            try {
                Date d = dayFmt.parse(bestDay);
                bestDayNice = new SimpleDateFormat("EEE, d MMM yyyy", Locale.US)
                        .format(d);
            } catch (Exception ignored) { }
            String bestWd = ""; int bestWdMin = 0;
            for (Map.Entry<String, Integer> en : byWeekday.entrySet())
                if (en.getValue() > bestWdMin) {
                    bestWdMin = en.getValue(); bestWd = en.getKey();
                }
            int bestHour = 0;
            for (int h = 1; h < 24; h++) if (byHour[h] > byHour[bestHour]) bestHour = h;
            String hourLabel = String.format(Locale.US, "%d %s",
                    bestHour % 12 == 0 ? 12 : bestHour % 12,
                    bestHour < 12 ? "AM" : "PM");
            int withered = all.size() - grown.size();
            int rate = all.isEmpty() ? 0
                    : Math.round(100f * grown.size() / all.size());

            stat(card, "Total focus", total + " min");
            stat(card, "Sessions grown", String.valueOf(grown.size()));
            stat(card, "Average session",
                    String.format(Locale.US, "%.1f min", (float) total / grown.size()));
            stat(card, "Longest session", longest + " min");
            stat(card, "Best day", bestDayNice + " · " + bestDayMin + " min");
            stat(card, "Best weekday", bestWd + " · " + bestWdMin + " min");
            stat(card, "Best time of day", "around " + hourLabel);
            stat(card, "Last 7 days", last7 + " min");
            stat(card, "Last 30 days", last30 + " min");
            stat(card, "Active days", String.valueOf(byDay.size()));
            stat(card, "Day streak", SessionStats.dayStreak(prefs) + " days");
            stat(card, "Completion rate", rate + "% (" + grown.size()
                    + " grown, " + withered + " withered)");
        }

        // Subject breakdown with bars.
        LinearLayout subj = Ui.card(this);
        page.addView(subj);
        subj.addView(label("Focus by subject", 18, Ui.TEXT, true));
        Map<String, Integer> bySubject = SessionStats.bySubject(prefs);
        if (bySubject.isEmpty()) {
            subj.addView(label("No subject focus yet.", 15, Ui.MUTED, false));
        } else {
            List<Map.Entry<String, Integer>> sorted =
                    new ArrayList<Map.Entry<String, Integer>>(bySubject.entrySet());
            Collections.sort(sorted, (a, c) -> c.getValue() - a.getValue());
            int totalSubj = 0, max = 1;
            for (Map.Entry<String, Integer> en : sorted) {
                totalSubj += en.getValue();
                max = Math.max(max, en.getValue());
            }
            int[] colors = {0xFF2E7D32, 0xFF1473B8, 0xFFC2185B, 0xFFEF6C00,
                    0xFF673AB7, 0xFF00838F, 0xFF9C4221, 0xFF558B2F};
            int i = 0;
            for (Map.Entry<String, Integer> en : sorted) {
                int pct = totalSubj > 0
                        ? Math.round(100f * en.getValue() / totalSubj) : 0;
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setPadding(0, dp(10), 0, dp(2));
                TextView name = label(en.getKey(), 15, Ui.TEXT, true);
                name.setSingleLine(true);
                name.setEllipsize(android.text.TextUtils.TruncateAt.END);
                name.setLayoutParams(new LinearLayout.LayoutParams(0,
                        LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                row.addView(name);
                row.addView(label(en.getValue() + " min · " + pct + "%",
                        14, Ui.MUTED, false));
                subj.addView(row);
                LinearLayout barRow = new LinearLayout(this);
                barRow.setOrientation(LinearLayout.HORIZONTAL);
                View bar = new View(this);
                Ui.roundView(bar, this, colors[i % colors.length], 6);
                float frac = Math.max(0.02f, (float) en.getValue() / max);
                bar.setLayoutParams(new LinearLayout.LayoutParams(
                        0, dp(12), frac));
                View spacer = new View(this);
                spacer.setLayoutParams(new LinearLayout.LayoutParams(
                        0, dp(12), 1f - frac));
                barRow.addView(bar);
                barRow.addView(spacer);
                subj.addView(barRow);
                i++;
            }
        }

        // Streak freeze.
        LinearLayout freeze = Ui.card(this);
        page.addView(freeze);
        freeze.addView(label("Streak freeze", 18, Ui.TEXT, true));
        TextView ft = label("Missed a day? Freeze yesterday to protect your "
                + "streak. Premium includes 2 freezes per month. "
                + "Freezes left this month: "
                + SessionStats.freezesLeftThisMonth(prefs) + ".",
                15, Ui.MUTED, false);
        ft.setPadding(0, dp(6), 0, dp(10));
        freeze.addView(ft);
        Button fb = primary("Freeze yesterday");
        fb.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(56)));
        fb.setOnClickListener(v -> {
            String err = SessionStats.freezeYesterday(prefs);
            toast(err == null
                    ? "Yesterday frozen. Streak is now "
                            + SessionStats.dayStreak(prefs) + " days."
                    : err);
            if (err == null) recreate();
        });
        freeze.addView(fb);
        LinearLayout rep=Ui.card(this);page.addView(rep);
        rep.addView(label("Weekly report",18,Ui.TEXT,true));
        rep.addView(label("Share your last 7 days of focus with friends.",14,Ui.MUTED,false));
        Button rb=primary("Share weekly report");
        rb.setLayoutParams(new LinearLayout.LayoutParams(-1,dp(54)));
        rb.setOnClickListener(v->{int m=0,t=0;long cut=System.currentTimeMillis()-7L*24*3600*1000;
          for(SessionStats.Entry e:SessionStats.entries(prefs)) if(e.grown&&e.epoch>=cut){m+=e.minutes;t++;}
          shareWeekly(m,t);});
        rep.addView(rb);
    }
}
