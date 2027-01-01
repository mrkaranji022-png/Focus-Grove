package com.focusgrove.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

public class NotifyReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent intent) {
        SharedPreferences p = BlockStore.prefs(c);
        if (Notify.quietNow(p)) return;
        int code = intent != null ? intent.getIntExtra("code", 101) : 101;
        if (code == 102) {
            if (!p.getBoolean("notifStreak", false)) return;
            String today = new java.text.SimpleDateFormat("yyyy-MM-dd",
                    java.util.Locale.US).format(new java.util.Date());
            boolean doneToday = today.equals(p.getString("todayDate", ""))
                    && p.getInt("todaySessions", 0) > 0;
            if (!doneToday) {
                Notify.show(c, 102, "Keep your streak alive",
                        "One short focus session today keeps your tree growing.", false);
            }
        } else {
            if (!p.getBoolean("notifReminders", false)) return;
            Notify.show(c, 101, "Time to focus",
                    "Plant a tree and grow your forest today.", false);
        }
    }
}
