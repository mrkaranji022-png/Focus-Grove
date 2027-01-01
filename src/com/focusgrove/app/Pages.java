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

abstract class PageActivity extends Activity {
    SharedPreferences prefs;
    LinearLayout page;
    int dp(int v){ return (int)(v*getResources().getDisplayMetrics().density+0.5f); }
    TextView label(String s,float size,int color,boolean bold){
        TextView t=new TextView(this); t.setText(s); t.setTextSize(size);
        t.setTextColor(color); t.setGravity(Gravity.START);
        if(bold) t.setTypeface(t.getTypeface(),android.graphics.Typeface.BOLD);
        return t;
    }
    TextView center(String s,float size,int color,boolean bold){
        TextView t=label(s,size,color,bold); t.setGravity(Gravity.CENTER); return t;
    }
    Button button(String s){
        Button b=new Button(this); b.setText(s); b.setAllCaps(false);
        b.setTextSize(16); b.setTypeface(b.getTypeface(),android.graphics.Typeface.BOLD);
        Ui.styleSecondary(b,this); return b;
    }
    Button primary(String s){ Button b=button(s); Ui.stylePrimary(b,this); return b; }
    void setup(String title,String sub){
        prefs=BlockStore.prefs(this); Ui.apply(prefs);
        ScrollView scroll=new ScrollView(this);
        scroll.setBackground(Ui.pageBackground());
        page=new LinearLayout(this); page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(16),dp(18),dp(16),dp(24));
        scroll.addView(page); setContentView(scroll);
        LinearLayout head=new LinearLayout(this); head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        Button back=button("\u2190"); back.setLayoutParams(new LinearLayout.LayoutParams(dp(52),dp(52)));
        back.setOnClickListener(v->finish()); head.addView(back);
        TextView t=label(title,30,Ui.TEXT,true);
        t.setPadding(dp(12),0,0,0);
        t.setLayoutParams(new LinearLayout.LayoutParams(0,LinearLayout.LayoutParams.WRAP_CONTENT,1f));
        head.addView(t); page.addView(head);
        if(sub!=null && !sub.isEmpty()){
            TextView s=label(sub,15,Ui.MUTED,false); s.setPadding(dp(64),dp(2),0,dp(8)); page.addView(s);
        }
    }
    LinearLayout row(String title,String value,Runnable action){
        LinearLayout r=new LinearLayout(this); r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL); r.setPadding(dp(4),dp(14),dp(4),dp(14));
        TextView t=label(title,16,Ui.TEXT,false);
        t.setLayoutParams(new LinearLayout.LayoutParams(0,LinearLayout.LayoutParams.WRAP_CONTENT,1f));
        r.addView(t); r.addView(label(value+"  \u203A",15,Ui.MUTED,false));
        if(action!=null) r.setOnClickListener(v->action.run());
        return r;
    }
    void toast(String m){ android.widget.Toast.makeText(this,m,android.widget.Toast.LENGTH_SHORT).show(); }
    boolean usageGranted(){
        try{
            AppOpsManager ops=(AppOpsManager)getSystemService(Context.APP_OPS_SERVICE);
            if(ops==null) return false;
            int mode=ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                    android.os.Process.myUid(),getPackageName());
            return mode==AppOpsManager.MODE_ALLOWED;
        }catch(Exception e){ return false; }
    }
    boolean notifGranted(){
        try{
            if(Build.VERSION.SDK_INT>=33){
                return checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                        ==android.content.pm.PackageManager.PERMISSION_GRANTED;
            }
            android.app.NotificationManager nm=(android.app.NotificationManager)
                    getSystemService(Context.NOTIFICATION_SERVICE);
            return nm!=null && nm.areNotificationsEnabled();
        }catch(Exception e){ return false; }
    }
    boolean a11yGranted(){
        try{ return BlockStore.a11yState(this)==BlockStore.A11Y_RUNNING; }
        catch(Exception e){ return false; }
    }
}
