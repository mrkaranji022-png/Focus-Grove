package com.focusgrove.app;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Lets the user tick which installed apps to block during focus sessions.
 * The list comes from a MAIN/LAUNCHER query declared in <queries> in the
 * manifest, so no QUERY_ALL_PACKAGES permission is needed.
 */
public class AppPickerActivity extends Activity {

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Ui.apply(BlockStore.prefs(this));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(20), dp(20), dp(20));
        root.setBackground(Ui.pageBackground());

        TextView title = new TextView(this);
        title.setText("Block apps during focus");
        title.setTextSize(24);
        title.setTextColor(Ui.TEXT);
        title.setTypeface(title.getTypeface(), android.graphics.Typeface.BOLD);
        root.addView(title);

        TextView sub = new TextView(this);
        sub.setText("Tick the apps Focus Grove should block while your tree is growing. "
                + "Settings, the Phone app and your home screen are never blocked, "
                + "so you can always turn blocking off.");
        sub.setTextSize(14);
        sub.setTextColor(Ui.MUTED);
        sub.setPadding(0, dp(6), 0, dp(12));
        root.addView(sub);

        ScrollView scroll = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        Set<String> exempt = BlockStore.exemptPackages(this);
        Set<String> blocked = BlockStore.blockedApps(this);

        PackageManager pm = getPackageManager();
        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> found = pm.queryIntentActivities(launcher, 0);

        // One row per package, sorted by app name.
        Map<String, String> labels = new HashMap<String, String>();
        for (ResolveInfo ri : found) {
            if (ri.activityInfo == null) continue;
            String pkg = ri.activityInfo.packageName;
            if (exempt.contains(pkg) || labels.containsKey(pkg)) continue;
            CharSequence label = ri.loadLabel(pm);
            labels.put(pkg, label == null ? pkg : label.toString());
        }
        List<String> pkgs = new ArrayList<String>(labels.keySet());
        Collections.sort(pkgs, new Comparator<String>() {
            @Override public int compare(String a, String b) {
                return labels.get(a).compareToIgnoreCase(labels.get(b));
            }
        });

        if (pkgs.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("No apps found to block.");
            empty.setTextSize(16);
            empty.setGravity(Gravity.CENTER);
            list.addView(empty);
        }

        for (final String pkg : pkgs) {
            CheckBox cb = new CheckBox(this);
            cb.setText(labels.get(pkg));
            cb.setTextSize(17);
            cb.setTextColor(Ui.TEXT);
            cb.setPadding(dp(12), dp(12), dp(12), dp(12));
            cb.setBackground(Ui.rounded(Ui.CARD, 16, this));
            cb.setElevation(dp(2));
            cb.setChecked(blocked.contains(pkg));
            // Strict Mode locks the blocked list everywhere.
            if (BlockStore.strictActive(this)) cb.setEnabled(false);
            cb.setOnCheckedChangeListener((buttonView, isChecked) -> {
                    if (BlockStore.strictActive(AppPickerActivity.this)) {
                        cb.setChecked(!isChecked); return;
                    }
                    BlockStore.setBlocked(AppPickerActivity.this, pkg, isChecked);
            });
            LinearLayout.LayoutParams cbLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cbLp.setMargins(0, dp(4), 0, dp(4));
            list.addView(cb, cbLp);
        }

        setContentView(root);
    }
}
