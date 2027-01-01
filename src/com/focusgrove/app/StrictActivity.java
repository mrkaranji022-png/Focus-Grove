package com.focusgrove.app;

import android.app.Activity;
import android.app.AlertDialog;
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

public class StrictActivity extends PageActivity {
    private TextView status; private Button fixBtn; private final Handler h=new Handler(Looper.getMainLooper());
    private Runnable tick;
    @Override protected void onCreate(Bundle b){
        super.onCreate(b); setup("Strict Mode","Lock your shield for a while. Calls and Settings always stay open.");
        LinearLayout card=Ui.card(this); page.addView(card);
        status=label("",17,Ui.TEXT,true); card.addView(status);
        fixBtn=button("Open Accessibility Settings");
        fixBtn.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,dp(54)));
        fixBtn.setOnClickListener(v->{
            try{ startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); }
            catch(Exception e){ startActivity(new Intent(Settings.ACTION_SETTINGS)); }
        });
        card.addView(fixBtn);
        final TextView dur=label("",16,Ui.MUTED,false); card.addView(dur);
        final SeekBar slider=new SeekBar(this); slider.setMax(465); // 15..480 step15
        slider.setProgress(45);
        card.addView(slider);
        Runnable upd=()->dur.setText("Duration: "+fmtDur(15+slider.getProgress()));
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar s,int p,boolean u){ upd.run(); }
            public void onStartTrackingTouch(SeekBar s){}
            public void onStopTrackingTouch(SeekBar s){}
        }); upd.run();
        Button act=primary("Activate Strict Mode");
        act.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,dp(58)));
        act.setOnClickListener(v->{
            long mins=15+slider.getProgress();
            String problem=protectionProblem();
            if(problem!=null){
                // Never pretend Strict Mode protects when it cannot:
                // previously it turned "on" with the accessibility
                // service off/dead or no apps chosen, and blocked
                // nothing at all.
                new AlertDialog.Builder(this)
                    .setTitle("Strict Mode will not block anything")
                    .setMessage(problem)
                    .setNegativeButton("Cancel",null)
                    .setNeutralButton("Open Settings",(d,w)->{
                        try{ startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); }
                        catch(Exception e){ startActivity(new Intent(Settings.ACTION_SETTINGS)); }
                    })
                    .setPositiveButton("Activate Anyway",(d,w)->activate(mins))
                    .show();
            } else activate(mins);
        }); card.addView(act);

        LinearLayout pro=Ui.card(this); page.addView(pro);
        pro.addView(label("Premium Shield",19,Ui.TEXT,true));
        final Switch proSw=new Switch(this); proSw.setText("Strict Pro: no early exit");
        proSw.setTextColor(Ui.TEXT); proSw.setChecked(prefs.getBoolean("strictPro",false));
        proSw.setOnCheckedChangeListener((v,on)->{
            if(on && !Premium.isUnlocked(prefs)){v.setChecked(false);
                startActivity(new Intent(this,PremiumActivity.class));return;}
            prefs.edit().putBoolean("strictPro",on).commit();});
        pro.addView(proSw);
        final Switch reelsSw=new Switch(this);
        reelsSw.setText("Block YouTube / Instagram / Facebook in sessions");
        reelsSw.setTextColor(Ui.TEXT); reelsSw.setChecked(prefs.getBoolean("reelsBlock",false));
        reelsSw.setOnCheckedChangeListener((v,on)->{
            if(on && !Premium.isUnlocked(prefs)){v.setChecked(false);
                startActivity(new Intent(this,PremiumActivity.class));return;}
            prefs.edit().putBoolean("reelsBlock",on).commit();});
        pro.addView(reelsSw);
        pro.addView(label("Honest note: Focus Grove never reads your screen, so it cannot block only the Reels/Shorts feed inside an app. This Premium switch blocks those whole apps during focus and Strict Mode.",13,Ui.MUTED,false));
        LinearLayout em=Ui.card(this); page.addView(em);
        em.addView(label("Emergency unlock",19,Ui.TEXT,true));
        em.addView(label("Type the phrase, wait 60 seconds, then confirm. "
                +"This is meant to make you pause and think.",14,Ui.MUTED,false));
        em.addView(label("Phrase:  I choose to stop",15,Ui.PRIMARY,true));
        final EditText input=new EditText(this); input.setHint("Type the phrase");
        input.setTextColor(Ui.TEXT); input.setHintTextColor(Ui.MUTED);
        em.addView(input);
        final Button wait=button("Start 60 second wait");
        final Button confirm=button("Confirm unlock"); confirm.setEnabled(false);
        wait.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,dp(54)));
        confirm.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,dp(54)));
        wait.setOnClickListener(v->{
            if(!"I choose to stop".equals(input.getText().toString().trim())){
                toast("Type the exact phrase first"); return;
            }
            wait.setEnabled(false);
            final long end=System.currentTimeMillis()+60000L;
            Runnable r=new Runnable(){ public void run(){
                long left=(end-System.currentTimeMillis()+999)/1000;
                if(left>0){ wait.setText("Wait "+left+"s..."); h.postDelayed(this,500); }
                else { wait.setText("Wait complete"); confirm.setEnabled(true);
                    Ui.stylePrimary(confirm,StrictActivity.this); }
            }}; h.post(r);
        });
        confirm.setOnClickListener(v->{
            if(prefs.getBoolean("strictPro",false) && Premium.isUnlocked(prefs)
                && prefs.getLong("strictUntil",0)>System.currentTimeMillis()){
                toast("Strict Pro is on: no early exit"); return; }
            prefs.edit().putLong("strictUntil",0).commit();
            SessionService.sync(this);
            confirm.setEnabled(false); wait.setEnabled(true);
            wait.setText("Start 60 second wait"); input.setText("");
            toast("Strict Mode unlocked"); refresh();
        });
        em.addView(wait); em.addView(confirm);
        tick=()->{ refresh(); h.postDelayed(tick,1000); };
        refresh();
    }
    String fmtDur(int mins){ return mins<60?mins+" min":(mins/60)+"h"+(mins%60==0?"":" "+(mins%60)+"m"); }
    void activate(long mins){
        prefs.edit().putLong("strictUntil",System.currentTimeMillis()+mins*60000L).commit();
        // Foreground keep-alive so ColorOS does not kill blocking.
        SessionService.sync(this);
        toast("Strict Mode on for "+fmtDur((int)mins)); refresh();
    }
    /** Why Strict Mode would not actually block anything, or null. */
    String protectionProblem(){
        int count=BlockStore.blockedApps(this).size();
        int a11y=BlockStore.a11yState(this);
        if(count==0) return "No apps are chosen to block yet. "
                +"Go to the Shield tab and turn on a switch for each "
                +"app you want blocked, then activate Strict Mode.";
        if(a11y==BlockStore.A11Y_OFF) return "Focus Grove is not turned "
                +"on in Accessibility Settings, so blocked apps will "
                +"still open. Turn it on: Accessibility > Installed "
                +"apps > Focus Grove.";
        if(a11y==BlockStore.A11Y_ENABLED_NOT_RUNNING) return "Focus Grove "
                +"is on in Accessibility, but your phone has stopped "
                +"the service, so blocked apps will still open. Turn "
                +"Focus Grove off and on again in Accessibility "
                +"Settings. On Oppo/ColorOS also allow autostart and "
                +"set battery to unrestricted for Focus Grove.";
        return null;
    }
    void refresh(){
        long until=prefs.getLong("strictUntil",0), left=until-System.currentTimeMillis();
        String problem=protectionProblem();
        int count=BlockStore.blockedApps(this).size();
        if(fixBtn!=null) fixBtn.setVisibility(
                BlockStore.a11yState(this)==BlockStore.A11Y_RUNNING
                        ? View.GONE : View.VISIBLE);
        if(left>0){
            status.setText(problem==null
                ? "Strict Mode is ON \u00B7 "+fmtDur((int)Math.ceil(left/60000.0))+" left\n"
                    +"\u2713 Blocking "+count+(count==1?" app":" apps")
                    +". Shield switches are locked."
                : "Strict Mode is ON \u00B7 "+fmtDur((int)Math.ceil(left/60000.0))+" left\n"
                    +"\u26A0 NOT protecting you: "+problem);
        } else {
            status.setText(problem==null
                ? "Strict Mode is off.\n\u2713 Ready: blocking is on for "
                    +count+(count==1?" app":" apps")+"."
                : "Strict Mode is off.\n\u26A0 Not ready: "+problem);
        }
    }
    @Override protected void onResume(){ super.onResume(); h.removeCallbacks(tick); h.post(tick); }
    @Override protected void onPause(){ super.onPause(); h.removeCallbacks(tick); }
}
