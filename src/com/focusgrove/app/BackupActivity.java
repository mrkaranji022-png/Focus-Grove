package com.focusgrove.app;

import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Premium Backup & export (v35).
 *
 *  Uses Android's file picker (Storage Access Framework), so the
 *  user chooses exactly where the file goes and no storage
 *  permission is needed. Nothing is uploaded anywhere.
 *  Export: full JSON backup + sessions CSV.
 *  Import: restores a JSON backup. The Premium unlock flag is
 *  never exported/restored, so a backup file cannot unlock
 *  Premium by itself. */
public class BackupActivity extends PageActivity {
    private static final int REQ_EXPORT_JSON = 41;
    private static final int REQ_EXPORT_CSV = 42;
    private static final int REQ_IMPORT = 43;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setup("Backup & export", "Your data, in a file you choose.");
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
        TextView t = center("Back up all your Focus Grove data to a file, "
                + "export your sessions as CSV, and restore a backup "
                + "on this phone. Files go only where you choose.",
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

    private Button fullButton(LinearLayout card, String text, boolean primaryBtn) {
        Button b = primaryBtn ? primary(text) : button(text);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(56));
        lp.setMargins(0, dp(10), 0, 0);
        b.setLayoutParams(lp);
        card.addView(b);
        return b;
    }

    private void build() {
        LinearLayout card = Ui.card(this);
        page.addView(card);
        card.addView(label("Backup", 18, Ui.TEXT, true));
        TextView t = label("The backup file contains your sessions, trees, "
                + "goals, settings and local profile. Keep it somewhere "
                + "safe. It is never uploaded by the app.",
                15, Ui.MUTED, false);
        t.setPadding(0, dp(6), 0, dp(2));
        card.addView(t);
        String stamp = new SimpleDateFormat("yyyy-MM-dd", Locale.US)
                .format(new Date());
        fullButton(card, "Export backup (JSON)", true)
                .setOnClickListener(v -> createDoc(REQ_EXPORT_JSON,
                        "application/json", "focus-grove-backup-" + stamp + ".json"));
        fullButton(card, "Export sessions (CSV)", false)
                .setOnClickListener(v -> createDoc(REQ_EXPORT_CSV,
                        "text/csv", "focus-grove-sessions-" + stamp + ".csv"));
        fullButton(card, "Import backup (JSON)", false)
                .setOnClickListener(v -> {
                    Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                    i.addCategory(Intent.CATEGORY_OPENABLE);
                    i.setType("application/json");
                    try { startActivityForResult(i, REQ_IMPORT); }
                    catch (Exception e) { toast("No file picker available."); }
                });
        TextView warn = label("Import replaces the app data on this phone "
                + "with the backup. Your Premium state is not changed "
                + "by importing.", 13.5f, Ui.MUTED, false);
        warn.setPadding(0, dp(12), 0, dp(2));
        card.addView(warn);
    }

    private void createDoc(int req, String mime, String name) {
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType(mime);
        i.putExtra(Intent.EXTRA_TITLE, name);
        try { startActivityForResult(i, req); }
        catch (Exception e) { toast("No file picker available."); }
    }

    @Override protected void onActivityResult(int req, int result, Intent data) {
        super.onActivityResult(req, result, data);
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        try {
            if (req == REQ_EXPORT_JSON) {
                write(uri, backupJson());
                toast("Backup exported.");
            } else if (req == REQ_EXPORT_CSV) {
                write(uri, sessionsCsv());
                toast("Sessions exported.");
            } else if (req == REQ_IMPORT) {
                String text = read(uri);
                importJson(text);
                Premium.refreshTreeStyle(prefs);
                toast("Backup imported. Restart the app to see everything.");
                recreate();
            }
        } catch (Exception e) {
            toast("Could not complete that. The file may not be a "
                    + "Focus Grove backup.");
        }
    }

    private void write(Uri uri, String text) throws Exception {
        OutputStream out = getContentResolver().openOutputStream(uri, "wt");
        if (out == null) throw new IllegalStateException("no stream");
        try { out.write(text.getBytes(StandardCharsets.UTF_8)); }
        finally { out.close(); }
    }

    private String read(Uri uri) throws Exception {
        InputStream in = getContentResolver().openInputStream(uri);
        if (in == null) throw new IllegalStateException("no stream");
        StringBuilder sb = new StringBuilder();
        BufferedReader r = new BufferedReader(
                new InputStreamReader(in, StandardCharsets.UTF_8));
        try {
            String line;
            while ((line = r.readLine()) != null) sb.append(line).append("\n");
        } finally { r.close(); }
        return sb.toString();
    }

    private String backupJson() throws Exception {
        JSONObject root = new JSONObject();
        root.put("app", "Focus Grove");
        root.put("backupVersion", 1);
        root.put("exportedAt", System.currentTimeMillis());
        JSONObject values = new JSONObject();
        for (Map.Entry<String, ?> en : prefs.getAll().entrySet()) {
            String key = en.getKey();
            // Never let a file carry the Premium unlock.
            if (Premium.KEY.equals(key) || Premium.EXPIRY_KEY.equals(key)
                    || Premium.SOURCE_KEY.equals(key)
                    || "premiumPlan".equals(key)) continue;
            Object v = en.getValue();
            JSONObject item = new JSONObject();
            if (v instanceof String) {
                item.put("type", "string"); item.put("value", v);
            } else if (v instanceof Integer) {
                item.put("type", "int"); item.put("value", v);
            } else if (v instanceof Long) {
                item.put("type", "long"); item.put("value", v);
            } else if (v instanceof Boolean) {
                item.put("type", "boolean"); item.put("value", v);
            } else if (v instanceof Float) {
                item.put("type", "float"); item.put("value", ((Float) v).doubleValue());
            } else if (v instanceof Set) {
                item.put("type", "stringSet");
                JSONArray arr = new JSONArray();
                for (Object o : (Set<?>) v) arr.put(String.valueOf(o));
                item.put("value", arr);
            } else {
                continue;
            }
            values.put(key, item);
        }
        root.put("values", values);
        return root.toString(2);
    }

    private void importJson(String text) throws Exception {
        JSONObject root = new JSONObject(text);
        if (!"Focus Grove".equals(root.optString("app")))
            throw new IllegalArgumentException("not a Focus Grove backup");
        JSONObject values = root.getJSONObject("values");
        boolean premium = Premium.isUnlocked(prefs);
        int plan = Premium.selectedPlan(prefs);
        long premiumExpiry = Premium.expiryMs(prefs);
        String premiumSource = prefs.getString(Premium.SOURCE_KEY, "");
        SharedPreferences.Editor e = prefs.edit();
        e.clear();
        Iterator<String> keys = values.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            if (Premium.KEY.equals(key) || Premium.EXPIRY_KEY.equals(key)
                    || Premium.SOURCE_KEY.equals(key)
                    || "premiumPlan".equals(key)) continue;
            JSONObject item = values.getJSONObject(key);
            String type = item.getString("type");
            if ("string".equals(type)) e.putString(key, item.getString("value"));
            else if ("int".equals(type)) e.putInt(key, item.getInt("value"));
            else if ("long".equals(type)) e.putLong(key, item.getLong("value"));
            else if ("boolean".equals(type)) e.putBoolean(key, item.getBoolean("value"));
            else if ("float".equals(type))
                e.putFloat(key, (float) item.getDouble("value"));
            else if ("stringSet".equals(type)) {
                JSONArray arr = item.getJSONArray("value");
                Set<String> set = new HashSet<String>();
                for (int i = 0; i < arr.length(); i++) set.add(arr.getString(i));
                e.putStringSet(key, set);
            }
        }
        e.putBoolean(Premium.KEY, premium);
        e.putInt("premiumPlan", plan);
        e.putLong(Premium.EXPIRY_KEY, premiumExpiry);
        e.putString(Premium.SOURCE_KEY, premiumSource);
        e.commit();
    }

    private String sessionsCsv() {
        StringBuilder sb = new StringBuilder();
        sb.append("date,time,minutes,result,coins,subject,mode,tree\n");
        SimpleDateFormat d = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        SimpleDateFormat t = new SimpleDateFormat("HH:mm", Locale.US);
        for (SessionStats.Entry e : SessionStats.entries(prefs)) {
            sb.append(d.format(new Date(e.epoch))).append(',')
              .append(t.format(new Date(e.epoch))).append(',')
              .append(e.minutes).append(',')
              .append(e.grown ? "grown" : "withered").append(',')
              .append(e.coins).append(',')
              .append(csv(e.subject)).append(',')
              .append(csv(e.mode)).append(',')
              .append(csv(e.tree)).append('\n');
        }
        return sb.toString();
    }

    private String csv(String s) {
        if (s == null) return "";
        if (s.contains(",") || s.contains("\"") || s.contains("\n"))
            return "\"" + s.replace("\"", "\"\"") + "\"";
        return s;
    }
}
