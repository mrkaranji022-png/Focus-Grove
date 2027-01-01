package com.focusgrove.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Real cloud account via Firebase REST (v44) — no Firebase SDK.
 *
 * Auth: Identity Toolkit REST (email + password sign-up / sign-in,
 * password-reset email, refresh-token exchange).
 * Sync: Firestore REST, one document users/{uid} holding the same
 * typed-values JSON the local backup uses. Firestore rules must
 * allow a signed-in user only their own document:
 *   match /users/{uid}/{document=**} {
 *     allow read, write: if request.auth != null
 *                        && request.auth.uid == uid; }
 *
 * Premium is NEVER synced or trusted from the cloud: premium keys
 * and cloud tokens are excluded from the payload, and restore
 * preserves this phone's Premium state exactly like local import.
 *
 * Phone OTP is intentionally not faked: Firebase phone auth REST
 * needs a reCAPTCHA / Play Integrity token plus SMS quota (new
 * projects get ~10 SMS/day; more needs Blaze billing). The mobile
 * number stays a profile field until that is set up.
 */
final class Cloud {
    static final String PROJECT = "focus-grove-19a8c";
    static final String API_KEY = "AIzaSyAMwcBic_7Lj1ko0YyGnVSTo06Zzm5JHxQ";
    // Web OAuth client (for a future real Google Sign-In flow).
    static final String WEB_CLIENT_ID =
            "907979849016-kbg66mt4ej95c2cn72pn9e36saaje4m5.apps.googleusercontent.com";

    static final String K_UID = "cloudUid";
    static final String K_EMAIL = "cloudEmail";
    static final String K_REFRESH = "cloudRefreshToken";
    static final String K_IDTOKEN = "cloudIdToken";
    static final String K_IDEXP = "cloudIdTokenExpiryMs";
    static final String K_LASTSYNC = "cloudLastSyncMs";
    static final String K_STATUS = "cloudSyncStatus";

    interface Callback {
        void onResult(boolean ok, String message);
    }

    private static final ScheduledExecutorService IO =
            Executors.newSingleThreadScheduledExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static volatile boolean backupQueued = false;

    private Cloud() { }

    static boolean signedIn(SharedPreferences prefs) {
        String uid = prefs.getString(K_UID, "");
        return uid != null && !uid.isEmpty();
    }

    static String email(SharedPreferences prefs) {
        String e = prefs.getString(K_EMAIL, "");
        return e == null ? "" : e;
    }

    static void signOut(SharedPreferences prefs) {
        prefs.edit().remove(K_UID).remove(K_EMAIL).remove(K_REFRESH)
                .remove(K_IDTOKEN).remove(K_IDEXP)
                .putString(K_STATUS, "Signed out").commit();
    }

    // ---------- Auth ----------

    static void signUp(Context ctx, String email, String password,
                       Callback cb) {
        auth(ctx, "signUp", email, password, cb);
    }

    static void signIn(Context ctx, String email, String password,
                       Callback cb) {
        auth(ctx, "signInWithPassword", email, password, cb);
    }

    private static void auth(Context ctx, String op, String email,
                             String password, Callback cb) {
        final Context app = ctx.getApplicationContext();
        IO.execute(() -> {
            try {
                JSONObject body = new JSONObject();
                body.put("email", email);
                body.put("password", password);
                body.put("returnSecureToken", true);
                JSONObject r = postJson(
                        "https://identitytoolkit.googleapis.com/v1/accounts:"
                                + op + "?key=" + API_KEY, body);
                SharedPreferences prefs = BlockStore.prefs(app);
                prefs.edit()
                        .putString(K_UID, r.getString("localId"))
                        .putString(K_EMAIL, r.optString("email", email))
                        .putString(K_REFRESH, r.optString("refreshToken", ""))
                        .putString(K_IDTOKEN, r.optString("idToken", ""))
                        .putLong(K_IDEXP, System.currentTimeMillis()
                                + r.optLong("expiresIn", 3600) * 1000L)
                        .putString("accountEmail", r.optString("email", email))
                        .putString("accountSource", "cloud")
                        .putBoolean("accountPromptDone", true)
                        .commit();
                post(cb, true, "signUp".equals(op)
                        ? "Cloud account created" : "Signed in");
            } catch (Exception e) {
                post(cb, false, friendly(e));
            }
        });
    }

    static void sendPasswordReset(String email, Callback cb) {
        IO.execute(() -> {
            try {
                JSONObject body = new JSONObject();
                body.put("requestType", "PASSWORD_RESET");
                body.put("email", email);
                postJson("https://identitytoolkit.googleapis.com/v1/accounts:"
                        + "sendOobCode?key=" + API_KEY, body);
                post(cb, true, "Password reset email sent to " + email);
            } catch (Exception e) {
                post(cb, false, friendly(e));
            }
        });
    }

    /** Valid idToken, refreshing via the stored refresh token. */
    private static String freshToken(SharedPreferences prefs)
            throws Exception {
        String token = prefs.getString(K_IDTOKEN, "");
        long exp = prefs.getLong(K_IDEXP, 0);
        if (token != null && !token.isEmpty()
                && System.currentTimeMillis() < exp - 60000) return token;
        String refresh = prefs.getString(K_REFRESH, "");
        if (refresh == null || refresh.isEmpty())
            throw new IllegalStateException("Please sign in again");
        String form = "grant_type=refresh_token&refresh_token="
                + URLEncoder.encode(refresh, "UTF-8");
        JSONObject r = postForm(
                "https://securetoken.googleapis.com/v1/token?key=" + API_KEY,
                form);
        token = r.getString("id_token");
        prefs.edit().putString(K_IDTOKEN, token)
                .putString(K_REFRESH, r.optString("refresh_token", refresh))
                .putLong(K_IDEXP, System.currentTimeMillis()
                        + r.optLong("expires_in", 3600) * 1000L)
                .commit();
        return token;
    }

    // ---------- Sync ----------

    /** Debounced auto-backup (session end, profile/settings change). */
    static void queueBackup(Context ctx) {
        SharedPreferences prefs = BlockStore.prefs(ctx);
        if (!signedIn(prefs) || backupQueued) return;
        backupQueued = true;
        final Context app = ctx.getApplicationContext();
        IO.schedule(() -> {
            backupQueued = false;
            try { backupNow(app); } catch (Exception ignored) { }
        }, 4, TimeUnit.SECONDS);
    }

    static void backup(Context ctx, Callback cb) {
        final Context app = ctx.getApplicationContext();
        IO.execute(() -> {
            try {
                backupNow(app);
                post(cb, true, "Backed up to your cloud account");
            } catch (Exception e) {
                post(cb, false, friendly(e));
            }
        });
    }

    private static void backupNow(Context ctx) throws Exception {
        SharedPreferences prefs = BlockStore.prefs(ctx);
        if (!signedIn(prefs)) throw new IllegalStateException("Not signed in");
        String token = freshToken(prefs);
        String uid = prefs.getString(K_UID, "");
        JSONObject fields = new JSONObject();
        fields.put("data", strField(payloadJson(prefs)));
        fields.put("email", strField(email(prefs)));
        fields.put("name", strField(prefs.getString("userName", "")));
        fields.put("mobile", strField(prefs.getString("accountMobile", "")));
        fields.put("updatedAtMs", new JSONObject().put("integerValue",
                String.valueOf(System.currentTimeMillis())));
        JSONObject body = new JSONObject().put("fields", fields);
        String url = docUrl(uid)
                + "?updateMask.fieldPaths=data&updateMask.fieldPaths=email"
                + "&updateMask.fieldPaths=name&updateMask.fieldPaths=mobile"
                + "&updateMask.fieldPaths=updatedAtMs";
        request("PATCH", url, body.toString(), token);
        prefs.edit().putLong(K_LASTSYNC, System.currentTimeMillis())
                .putString(K_STATUS, "Backed up").commit();
    }

    /**
     * Fetch the cloud document.
     * Callback message: "none" (no cloud data yet),
     * "restored" (applied), or "exists:<updatedAtMs>" when local
     * data is present and the caller should ask the user first
     * (then call restoreForce).
     */
    static void checkAndRestore(Context ctx, Callback cb) {
        final Context app = ctx.getApplicationContext();
        IO.execute(() -> {
            try {
                SharedPreferences prefs = BlockStore.prefs(app);
                JSONObject doc = fetchDoc(prefs);
                if (doc == null) { post(cb, true, "none"); return; }
                boolean localEmpty =
                        prefs.getInt("totalMinutes", 0) == 0
                        && prefs.getInt("treesGrown", 0) == 0
                        && prefs.getString("history", "").isEmpty();
                if (localEmpty) {
                    applyDoc(prefs, doc);
                    post(cb, true, "restored");
                } else {
                    post(cb, true, "exists:" + docUpdatedAt(doc));
                }
            } catch (Exception e) {
                post(cb, false, friendly(e));
            }
        });
    }

    static void restoreForce(Context ctx, Callback cb) {
        final Context app = ctx.getApplicationContext();
        IO.execute(() -> {
            try {
                SharedPreferences prefs = BlockStore.prefs(app);
                JSONObject doc = fetchDoc(prefs);
                if (doc == null) { post(cb, false, "No cloud backup found"); return; }
                applyDoc(prefs, doc);
                post(cb, true, "Cloud data restored");
            } catch (Exception e) {
                post(cb, false, friendly(e));
            }
        });
    }

    private static JSONObject fetchDoc(SharedPreferences prefs)
            throws Exception {
        String token = freshToken(prefs);
        String uid = prefs.getString(K_UID, "");
        try {
            String text = request("GET", docUrl(uid), null, token);
            JSONObject doc = new JSONObject(text);
            return doc.has("fields") ? doc : null;
        } catch (HttpError e) {
            if (e.code == 404) return null;
            throw e;
        }
    }

    private static long docUpdatedAt(JSONObject doc) {
        try {
            return Long.parseLong(doc.getJSONObject("fields")
                    .getJSONObject("updatedAtMs").getString("integerValue"));
        } catch (Exception e) { return 0; }
    }

    private static void applyDoc(SharedPreferences prefs, JSONObject doc)
            throws Exception {
        String data = doc.getJSONObject("fields")
                .getJSONObject("data").getString("stringValue");
        JSONObject root = new JSONObject(data);
        JSONObject values = root.getJSONObject("values");
        // Preserve this phone's Premium + cloud tokens: never trust
        // or overwrite them from the cloud payload.
        boolean premium = Premium.isUnlocked(prefs);
        int plan = Premium.selectedPlan(prefs);
        long premiumExpiry = Premium.expiryMs(prefs);
        String premiumSource = prefs.getString(Premium.SOURCE_KEY, "");
        String uid = prefs.getString(K_UID, "");
        String mail = prefs.getString(K_EMAIL, "");
        String refresh = prefs.getString(K_REFRESH, "");
        String idToken = prefs.getString(K_IDTOKEN, "");
        long idExp = prefs.getLong(K_IDEXP, 0);
        SharedPreferences.Editor e = prefs.edit();
        e.clear();
        Iterator<String> keys = values.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            if (excluded(key)) continue;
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
        e.putString(K_UID, uid).putString(K_EMAIL, mail)
                .putString(K_REFRESH, refresh).putString(K_IDTOKEN, idToken)
                .putLong(K_IDEXP, idExp)
                .putString("accountEmail", mail)
                .putString("accountSource", "cloud")
                .putBoolean("accountPromptDone", true)
                .putLong(K_LASTSYNC, System.currentTimeMillis())
                .putString(K_STATUS, "Restored from cloud");
        e.commit();
        Premium.refreshTreeStyle(prefs);
    }

    private static boolean excluded(String key) {
        return Premium.KEY.equals(key) || Premium.EXPIRY_KEY.equals(key)
                || Premium.SOURCE_KEY.equals(key)
                || "premiumPlan".equals(key)
                || key.startsWith("cloud");
    }

    /** Same typed-values format as BackupActivity's JSON backup. */
    private static String payloadJson(SharedPreferences prefs)
            throws Exception {
        JSONObject root = new JSONObject();
        root.put("app", "Focus Grove");
        root.put("backupVersion", 1);
        root.put("exportedAt", System.currentTimeMillis());
        JSONObject values = new JSONObject();
        for (Map.Entry<String, ?> en : prefs.getAll().entrySet()) {
            String key = en.getKey();
            if (excluded(key)) continue;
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
            } else continue;
            values.put(key, item);
        }
        root.put("values", values);
        return root.toString();
    }

    // ---------- HTTP ----------

    private static String docUrl(String uid) {
        return "https://firestore.googleapis.com/v1/projects/" + PROJECT
                + "/databases/(default)/documents/users/" + uid;
    }

    private static JSONObject strField(String v) throws Exception {
        return new JSONObject().put("stringValue", v == null ? "" : v);
    }

    static final class HttpError extends Exception {
        final int code;
        HttpError(int code, String msg) { super(msg); this.code = code; }
    }

    private static JSONObject postJson(String url, JSONObject body)
            throws Exception {
        return new JSONObject(request("POST", url, body.toString(), null));
    }

    private static JSONObject postForm(String url, String form)
            throws Exception {
        HttpURLConnection c = open(url, "POST");
        c.setRequestProperty("Content-Type",
                "application/x-www-form-urlencoded");
        writeBody(c, form);
        return new JSONObject(readResponse(c));
    }

    private static String request(String method, String url, String json,
                                  String bearer) throws Exception {
        HttpURLConnection c = open(url, method);
        if (bearer != null)
            c.setRequestProperty("Authorization", "Bearer " + bearer);
        if (json != null) {
            c.setRequestProperty("Content-Type", "application/json");
            writeBody(c, json);
        }
        return readResponse(c);
    }

    private static HttpURLConnection open(String url, String method)
            throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setRequestMethod(method);
        c.setConnectTimeout(15000);
        c.setReadTimeout(20000);
        return c;
    }

    private static void writeBody(HttpURLConnection c, String body)
            throws Exception {
        c.setDoOutput(true);
        OutputStream out = c.getOutputStream();
        out.write(body.getBytes(StandardCharsets.UTF_8));
        out.close();
    }

    private static String readResponse(HttpURLConnection c) throws Exception {
        int code = c.getResponseCode();
        InputStream in = code >= 200 && code < 300
                ? c.getInputStream() : c.getErrorStream();
        StringBuilder sb = new StringBuilder();
        if (in != null) {
            BufferedReader r = new BufferedReader(
                    new InputStreamReader(in, StandardCharsets.UTF_8));
            String line;
            while ((line = r.readLine()) != null) sb.append(line);
            r.close();
        }
        if (code < 200 || code >= 300)
            throw new HttpError(code, sb.toString());
        return sb.toString();
    }

    private static String friendly(Exception e) {
        String m = e.getMessage() == null ? "" : e.getMessage();
        if (m.contains("EMAIL_EXISTS"))
            return "This email already has an account. Sign in instead.";
        if (m.contains("INVALID_LOGIN_CREDENTIALS")
                || m.contains("INVALID_PASSWORD")
                || m.contains("EMAIL_NOT_FOUND"))
            return "Email or password is wrong.";
        if (m.contains("WEAK_PASSWORD"))
            return "Password must be at least 6 characters.";
        if (m.contains("INVALID_EMAIL")) return "Enter a valid email.";
        if (m.contains("TOO_MANY_ATTEMPTS"))
            return "Too many tries. Wait a little and try again.";
        if (m.contains("PERMISSION_DENIED"))
            return "Cloud permission denied. Firestore rules need updating.";
        if (e instanceof java.net.UnknownHostException
                || e instanceof java.net.SocketTimeoutException)
            return "No internet connection.";
        return "Could not reach the cloud. Try again.";
    }

    private static void post(Callback cb, boolean ok, String msg) {
        if (cb == null) return;
        MAIN.post(() -> cb.onResult(ok, msg));
    }
}
