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

public class AppAccessActivity extends PageActivity {
    private LinearLayout card;
    @Override protected void onCreate(Bundle b){
        super.onCreate(b); setup("App access","Permissions Focus Grove uses, all on this phone.");
        card=Ui.card(this); page.addView(card); refresh();
    }
    @Override protected void onResume(){ super.onResume(); if(card!=null) refresh(); }
    void refresh(){
        card.removeAllViews();
        int a11y=BlockStore.a11yState(this);
        card.addView(row("Pause screens (Accessibility)",
                a11y==BlockStore.A11Y_RUNNING?"On \u2713"
                : a11y==BlockStore.A11Y_ENABLED_NOT_RUNNING
                        ?"On, but not running":"Off",
                ()->openSettings(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        card.addView(row("Notifications",
                notifGranted()?"Granted":"Not granted",
                ()->startActivity(new Intent(this,NotificationsActivity.class))));
        card.addView(row("Screen time (Usage access)",
                usageGranted()?"Granted":"Not granted",
                ()->openSettings(Settings.ACTION_USAGE_ACCESS_SETTINGS)));
        card.addView(label("Internet is used only for ads in the free version (Premium: no ads). Your focus data stays on this phone.",
                13,Ui.MUTED,false));
    }
    void openSettings(String action){
        try{ startActivity(new Intent(action)); return; }catch(Exception ignored){}
        try{ startActivity(new Intent(Settings.ACTION_SETTINGS)); }catch(Exception ignored){}
    }
}
