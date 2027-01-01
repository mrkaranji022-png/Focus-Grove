package com.focusgrove.app;

import android.app.Activity;
import android.app.AppOpsManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class NotificationsActivity extends PageActivity {
    @Override protected void onCreate(Bundle b){
        super.onCreate(b); setup("Notifications","Gentle local reminders. Nothing leaves your phone.");
        LinearLayout card=Ui.card(this); page.addView(card);
        card.addView(toggleRow("Session reminders","A morning nudge to focus","notifReminders"));
        card.addView(toggleRow("Streak risk","Evening reminder if today is empty","notifStreak"));
        card.addView(toggleRow("Quiet hours","No reminders 10 pm \u2013 7 am","notifQuiet",true));
        card.addView(toggleRow("Timer notification","Show running timer in notifications","notifTimer"));
        LinearLayout perm=Ui.card(this); page.addView(perm);
        perm.addView(label("Permission",19,Ui.TEXT,true));
        final TextView st=label("",15,Ui.MUTED,false); perm.addView(st);
        Button req=primary("Allow notifications");
        req.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,dp(54)));
        req.setOnClickListener(v->{
            if(Build.VERSION.SDK_INT>=33){
                requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},7);
            } else toast("Notifications are allowed on this Android version");
        }); perm.addView(req);
        Button test=button("Send a test notification");
        test.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,dp(54)));
        test.setOnClickListener(v->Notify.show(this,199,"Focus Grove",
                "This is how your reminders will look.",false));
        perm.addView(test);
        st.setText(notifGranted()?"Notifications: Granted":"Notifications: Not granted yet");
        Notify.scheduleAll(this);
    }
    LinearLayout toggleRow(String t,String s,String key){ return toggleRow(t,s,key,false); }
    LinearLayout toggleRow(String title,String sub,final String key,boolean def){
        LinearLayout r=new LinearLayout(this); r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL); r.setPadding(dp(4),dp(12),dp(4),dp(12));
        LinearLayout texts=new LinearLayout(this); texts.setOrientation(LinearLayout.VERTICAL);
        texts.setLayoutParams(new LinearLayout.LayoutParams(0,LinearLayout.LayoutParams.WRAP_CONTENT,1f));
        texts.addView(label(title,17,Ui.TEXT,false));
        texts.addView(label(sub,13,Ui.MUTED,false)); r.addView(texts);
        Switch sw=new Switch(this); sw.setChecked(prefs.getBoolean(key,def));
        sw.setOnCheckedChangeListener((btn,checked)->{
            prefs.edit().putBoolean(key,checked).apply(); Notify.scheduleAll(this);
        }); r.addView(sw); return r;
    }
}
