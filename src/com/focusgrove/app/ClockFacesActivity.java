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

public class ClockFacesActivity extends PageActivity {
    static final String[] FACES={"Flip","Retro","Analog","Segments","Minimal","Serif"};
    private Boolean shownUnlocked=null;
    @Override protected void onResume(){
        super.onResume();
        // Unlocking on the Premium page must clear the Premium
        // labels here immediately on return, no restart needed.
        if(prefs!=null && shownUnlocked!=null
                && shownUnlocked!=Premium.isUnlocked(prefs)) recreate();
    }
    @Override protected void onCreate(Bundle b){
        super.onCreate(b); setup("Clock face","Choose how your focus timer looks.");
        Premium.enforceExpiry(prefs);
        shownUnlocked=Premium.isUnlocked(prefs);
        String cur=prefs.getString("clockFace","Flip");
        LinearLayout grid=new LinearLayout(this); grid.setOrientation(LinearLayout.VERTICAL);
        page.addView(grid); LinearLayout row=null;
        for(int i=0;i<FACES.length;i++){
            if(i%2==0){ row=new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL); grid.addView(row); }
            final String face=FACES[i];
            LinearLayout cell=Ui.card(this);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,LinearLayout.LayoutParams.WRAP_CONTENT,1f);
            lp.setMargins(dp(4),dp(4),dp(4),dp(4)); cell.setLayoutParams(lp);
            MainActivity.FlipClockView preview=new MainActivity.FlipClockView(this);
            preview.setFace(face); preview.setText("25:00");
            cell.addView(preview,new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,dp(96)));
            boolean locked=Premium.isPremiumFace(face) && !Premium.isUnlocked(prefs);
            cell.addView(center((face.equals(cur)?"\u2713 ":"")+face
                    +(locked?"\nPremium":""),16,Ui.TEXT,true));
            cell.setOnClickListener(v->{
                if(Premium.isPremiumFace(face) && !Premium.isUnlocked(prefs)){
                    startActivity(new android.content.Intent(this,PremiumActivity.class));
                    return;
                }
                prefs.edit().putString("clockFace",face).commit();
                toast(face+" clock selected"); recreate();
            });
            row.addView(cell);
        }
    }
}
