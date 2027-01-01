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

/** Achievements: 18 badges from real local data. */
public class AchievementsActivity extends PageActivity {
    static class Badge{ String icon,name,desc; int cur,target; boolean done;
        Badge(String i,String n,String d,int c,int t){icon=i;name=n;desc=d;cur=c;target=t;done=c>=t;} }
    @Override protected void onCreate(Bundle b){
        super.onCreate(b); setup("Achievements","Your forest milestones, earned on this phone.");
        List<Badge> badges=compute();
        int done=0; for(Badge x:badges) if(x.done) done++;
        LinearLayout card=Ui.card(this); page.addView(card);
        card.addView(label("Collection  "+done+" / 18",20,Ui.TEXT,true));
        card.addView(progressBar(done,18));
        Badge next=null; double best=-1;
        for(Badge x:badges) if(!x.done){ double r=(double)x.cur/Math.max(1,x.target);
            if(r>best){best=r;next=x;} }
        if(next!=null){
            card.addView(label("Next milestone",14,Ui.PRIMARY,true));
            card.addView(label(next.icon+"  "+next.name,19,Ui.TEXT,true));
            card.addView(label(next.desc+"  \u00B7  "+next.cur+" / "+next.target
                    +"  \u00B7  "+Math.max(0,next.target-next.cur)+" to go",14,Ui.MUTED,false));
            card.addView(progressBar(next.cur,next.target));
        } else card.addView(label("Every badge earned. Amazing forest!",16,Ui.PRIMARY,true));

        LinearLayout grid=new LinearLayout(this); grid.setOrientation(LinearLayout.VERTICAL);
        page.addView(grid);
        LinearLayout row=null;
        for(int i=0;i<badges.size();i++){
            if(i%3==0){ row=new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL); grid.addView(row); }
            Badge x=badges.get(i);
            LinearLayout cell=Ui.card(this);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,LinearLayout.LayoutParams.WRAP_CONTENT,1f);
            lp.setMargins(dp(4),dp(4),dp(4),dp(4)); cell.setLayoutParams(lp);
            cell.setPadding(dp(10),dp(12),dp(10),dp(12));
            TextView ic=center(x.icon,34,x.done?Ui.TEXT:Ui.MUTED,false);
            if(!x.done) ic.setAlpha(0.35f);
            cell.addView(ic);
            cell.addView(center(x.name,14,x.done?Ui.TEXT:Ui.MUTED,true));
            cell.addView(center(x.desc,11,Ui.MUTED,false));
            cell.addView(center(x.done?"Unlocked \u2713":x.cur+" / "+x.target,12,
                    x.done?Ui.PRIMARY:Ui.MUTED,true));
            if(!x.done) cell.addView(progressBar(x.cur,x.target));
            cell.setAlpha(0f); cell.setTranslationY(dp(24));
            cell.setScaleX(0.92f); cell.setScaleY(0.92f);
            cell.animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f)
                    .setStartDelay(45L*i).setDuration(520)
                    .setInterpolator(new android.view.animation.OvershootInterpolator(1.4f))
                    .start();
            row.addView(cell);
        }
        while(row!=null && row.getChildCount()<3){
            View sp=new View(this);
            sp.setLayoutParams(new LinearLayout.LayoutParams(0,dp(10),1f)); row.addView(sp);
        }
    }
    LinearLayout progressBar(int cur,int target){
        LinearLayout track=new LinearLayout(this); track.setOrientation(LinearLayout.HORIZONTAL);
        track.setBackground(Ui.rounded(Ui.BORDER,8,this));
        float f=Math.max(0.01f,Math.min(1f,(float)cur/Math.max(1,target)));
        LinearLayout fill=new LinearLayout(this); fill.setBackground(Ui.rounded(Ui.PRIMARY,8,this));
        track.addView(fill,new LinearLayout.LayoutParams(0,dp(9),f));
        track.addView(new View(this),new LinearLayout.LayoutParams(0,dp(9),1f-f));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,dp(9));
        lp.setMargins(0,dp(8),0,dp(4)); track.setLayoutParams(lp);
        return track;
    }
    List<Badge> compute(){
        int trees=prefs.getInt("treesGrown",0), minutes=prefs.getInt("totalMinutes",0);
        int coins=prefs.getInt("coins",0), walk=prefs.getInt("breathWalkaways",0);
        int sessions=0,longest=0,night=0,early=0,weekMin=0;
        Map<String,Integer> subj=new HashMap<String,Integer>();
        Set<String> days=new HashSet<String>();
        Map<String,Integer> dayMin=new HashMap<String,Integer>();
        SimpleDateFormat kf=new SimpleDateFormat("yyyy-MM-dd",Locale.US);
        Calendar wk=Calendar.getInstance(); wk.set(Calendar.HOUR_OF_DAY,0);
        wk.set(Calendar.MINUTE,0); wk.set(Calendar.SECOND,0);
        int dow=(wk.get(Calendar.DAY_OF_WEEK)+5)%7; wk.add(Calendar.DAY_OF_YEAR,-dow);
        long weekStart=wk.getTimeInMillis();
        String log=prefs.getString("sessionLog","");
        if(!log.isEmpty()) for(String l:log.split("\n")){
            String[] p=l.split("\\|"); if(p.length<4) continue;
            try{
                long epoch=Long.parseLong(p[0]); int mins=Integer.parseInt(p[1]);
                boolean grown="grown".equals(p[2]); if(!grown) continue;
                sessions++; longest=Math.max(longest,mins);
                Calendar c=Calendar.getInstance(); c.setTimeInMillis(epoch);
                int h=c.get(Calendar.HOUR_OF_DAY);
                if(h>=22||h<5) night++; if(h>=5&&h<7) early++;
                String day=kf.format(new Date(epoch)); days.add(day);
                Integer dm=dayMin.get(day); dayMin.put(day,(dm==null?0:dm)+mins);
                if(epoch>=weekStart) weekMin+=mins;
                String s=p.length>4?p[4].trim():"General";
                Integer cur=subj.get(s); subj.put(s,(cur==null?0:cur)+mins);
            }catch(Exception ignored){}
        }
        int maxSubj=0; for(int v:subj.values()) maxSubj=Math.max(maxSubj,v);
        int streak=0; Calendar d=Calendar.getInstance();
        for(int i=0;i<365;i++){ if(days.contains(kf.format(d.getTime()))) streak++;
            else if(i>0) break; d.add(Calendar.DAY_OF_YEAR,-1); }
        int goalMin=prefs.getInt("dailyGoalMin",60)*5;
        List<Badge> out=new ArrayList<Badge>();
        out.add(new Badge("\uD83C\uDF31","First Sprout","Complete 1 session",sessions,1));
        out.add(new Badge("\uD83D\uDD25","3-Day Streak","Focus 3 days in a row",streak,3));
        out.add(new Badge("\uD83C\uDF33","Week Streak","Focus 7 days in a row",streak,7));
        out.add(new Badge("\u23F0","5 Hours","Focus 5 hours total",minutes,300));
        out.add(new Badge("\uD83D\uDCDA","10 Hours","Focus 10 hours total",minutes,600));
        out.add(new Badge("\uD83C\uDFC6","100 Hours","Focus 100 hours total",minutes,6000));
        out.add(new Badge("\uD83E\uDD89","Night Owl","5 sessions late at night",night,5));
        out.add(new Badge("\uD83C\uDF05","Early Bird","5 sessions before 7 am",early,5));
        out.add(new Badge("\uD83C\uDF0A","Deep Diver","One 90 min session",longest,90));
        out.add(new Badge("\u270B","Steady Hand","Complete 25 sessions",sessions,25));
        out.add(new Badge("\uD83D\uDC51","Forest Crown","Grow 50 trees",trees,50));
        out.add(new Badge("\uD83D\uDCAF","Triple Digits","Grow 100 trees",trees,100));
        out.add(new Badge("\uD83C\uDFC3","Marathon","One 180 min session",longest,180));
        out.add(new Badge("\uD83C\uDF2C\uFE0F","Breath Master","Walk away 5 times",walk,5));
        out.add(new Badge("\u2B50","Perfectionist","Hit weekly goal",weekMin,Math.max(1,goalMin)));
        out.add(new Badge("\uD83C\uDFAF","Subject Master","10h in one subject",maxSubj,600));
        out.add(new Badge("\uD83C\uDF19","Night Shift","10 night sessions",night,10));
        out.add(new Badge("\uD83E\uDE99","Coin Keeper","Earn 500 coins",coins,500));
        return out;
    }
}
