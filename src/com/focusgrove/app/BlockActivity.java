package com.focusgrove.app;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Choreographer;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.Locale;

/** Breathing pause screen shown instead of a blocked app. */
public class BlockActivity extends Activity {
    static final String EXTRA_BLOCKED_PKG="blockedPkg";
    static final String EXTRA_PREVIEW="preview";
    private TextView phaseText, countText, remainingText;
    private BreathView breath;
    private boolean preview=false;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Runnable ticker=new Runnable(){
        @Override public void run(){ if(update()) handler.postDelayed(this,500); }
    };
    private int dp(int v){ return (int)(v*getResources().getDisplayMetrics().density+0.5f); }

    @Override protected void onCreate(Bundle b){
        super.onCreate(b);
        Ui.apply(BlockStore.prefs(this));
        preview=getIntent()!=null && getIntent().getBooleanExtra(EXTRA_PREVIEW,false);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(dp(24),dp(32),dp(24),dp(32));
        root.setBackground(Ui.pageBackground());
        TextView title=new TextView(this);
        title.setText("A moment to reset"); title.setTextSize(30);
        title.setTextColor(Ui.TEXT);
        title.setTypeface(title.getTypeface(),android.graphics.Typeface.BOLD);
        title.setGravity(Gravity.CENTER); root.addView(title);
        TextView sub=new TextView(this);
        sub.setText("Breathe with the circle before you decide.");
        sub.setTextSize(15); sub.setTextColor(Ui.MUTED); sub.setGravity(Gravity.CENTER);
        sub.setPadding(0,dp(6),0,dp(4)); root.addView(sub);
        breath=new BreathView(this);
        root.addView(breath,new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,dp(300)));
        phaseText=new TextView(this); phaseText.setTextSize(24);
        phaseText.setTextColor(Ui.TEXT);
        phaseText.setTypeface(phaseText.getTypeface(),android.graphics.Typeface.BOLD);
        phaseText.setGravity(Gravity.CENTER); root.addView(phaseText);
        countText=new TextView(this); countText.setTextSize(15);
        countText.setTextColor(Ui.MUTED); countText.setGravity(Gravity.CENTER);
        root.addView(countText);
        remainingText=new TextView(this); remainingText.setTextSize(16);
        remainingText.setTextColor(Ui.PRIMARY); remainingText.setGravity(Gravity.CENTER);
        remainingText.setPadding(0,dp(10),0,dp(16)); root.addView(remainingText);
        Button back=new Button(this); back.setText("Keep the app closed");
        back.setAllCaps(false); back.setTextSize(18); Ui.stylePrimary(back,this);
        back.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,dp(60)));
        back.setOnClickListener(v->{
            if(!preview){
                android.content.SharedPreferences p=BlockStore.prefs(this);
                p.edit().putInt("breathWalkaways",p.getInt("breathWalkaways",0)+1).apply();
            }
            goToFocusGrove();
        }); root.addView(back);
        TextView note=new TextView(this);
        note.setText("Calls, Settings and your home screen always stay open.");
        note.setTextSize(13); note.setTextColor(Ui.MUTED); note.setGravity(Gravity.CENTER);
        note.setPadding(0,dp(14),0,0); root.addView(note);
        setContentView(root);
        breath.start();
    }
    @Override protected void onResume(){ super.onResume();
        // Tell the accessibility service the pause screen really
        // appeared, so its Home fallback does not fire.
        if(!preview) BlockStore.prefs(this).edit()
                .putLong("blockShownAt",System.currentTimeMillis()).apply();
        handler.removeCallbacks(ticker); handler.post(ticker); breath.start(); }
    @Override protected void onPause(){ super.onPause();
        handler.removeCallbacks(ticker); breath.stop(); }

    private boolean update(){
        // Breathing labels from the same clock as the circle.
        long t=breath.elapsedMs();
        long cycle=19000L; long inCycle=t%cycle; int breathNo=(int)Math.min(3,t/cycle+1);
        if(t>=cycle*3){ phaseText.setText("Well done"); countText.setText("3 breaths complete"); }
        else if(inCycle<4000){ phaseText.setText("Breathe in");
            countText.setText("Breath "+breathNo+" of 3 \u00B7 "+(4-inCycle/1000)); }
        else if(inCycle<11000){ phaseText.setText("Hold");
            countText.setText("Breath "+breathNo+" of 3 \u00B7 "+(7-(inCycle-4000)/1000)); }
        else { phaseText.setText("Breathe out");
            countText.setText("Breath "+breathNo+" of 3 \u00B7 "+(8-(inCycle-11000)/1000)); }

        if(preview){ remainingText.setText("Preview of your pause screen"); return true; }
        long strictLeft=BlockStore.prefs(this).getLong("strictUntil",0)-System.currentTimeMillis();
        if(!BlockStore.sessionActive(this) && strictLeft<=0){ goToFocusGrove(); return false; }
        if(BlockStore.flowActive(this)){
            long el=System.currentTimeMillis()-BlockStore.sessionStartMs(this);
            remainingText.setText(BlockStore.sessionSubject(this)+" \u00B7 in flow, "
                    +fmt(el/1000)+" so far");
        } else if(BlockStore.sessionActive(this)){
            long left=BlockStore.sessionEndMs(this)-System.currentTimeMillis();
            remainingText.setText(BlockStore.sessionSubject(this)+" \u00B7 "
                    +fmt(Math.max(0,(left+999)/1000))+" left in your session");
        } else {
            remainingText.setText("Strict Mode \u00B7 "+fmt((strictLeft+999)/1000)+" left");
        }
        return true;
    }
    private String fmt(long s){ return s>=3600
            ?String.format(Locale.US,"%d:%02d:%02d",s/3600,(s%3600)/60,s%60)
            :String.format(Locale.US,"%02d:%02d",s/60,s%60); }
    private void goToFocusGrove(){
        if(preview){ finish(); return; }
        Intent i=new Intent(this,MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP
                |Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(i); finish();
    }
    @Override public void onBackPressed(){ goToFocusGrove(); }

    /** Expanding/contracting breathing circle, 4-7-8, vsync driven. */
    static class BreathView extends View {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private long startMs=0; private boolean posted=false;
        private final Choreographer.FrameCallback cb=new Choreographer.FrameCallback(){
            @Override public void doFrame(long f){ posted=false; invalidate();
                if(startMs>0) postFrame(); }
        };
        BreathView(Context c){ super(c); setLayerType(View.LAYER_TYPE_HARDWARE,null); }
        void start(){ if(startMs==0) startMs=SystemClock.uptimeMillis(); postFrame(); }
        void stop(){ Choreographer.getInstance().removeFrameCallback(cb); posted=false; }
        long elapsedMs(){ return startMs==0?0:SystemClock.uptimeMillis()-startMs; }
        private void postFrame(){ if(!posted){ posted=true;
            Choreographer.getInstance().postFrameCallback(cb); } }
        @Override protected void onDetachedFromWindow(){ stop(); super.onDetachedFromWindow(); }
        private float ease(float t){ t=Math.max(0f,Math.min(1f,t));
            return t<0.5f?4*t*t*t:1f-(float)Math.pow(-2*t+2,3)/2f; }
        @Override protected void onDraw(Canvas canvas){
            super.onDraw(canvas);
            float w=getWidth(),h=getHeight(); if(w<=0||h<=0) return;
            float cx=w/2f,cy=h/2f;
            float maxR=Math.min(w,h)*0.42f, minR=maxR*0.45f;
            long t=elapsedMs()%19000L; float f;
            if(t<4000) f=ease(t/4000f);
            else if(t<11000) f=1f;
            else f=1f-ease((t-11000)/8000f);
            float r=minR+(maxR-minR)*f;
            // Soft halo rings
            for(int i=3;i>=1;i--){
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(Ui.PRIMARY); paint.setAlpha(14+10*i);
                canvas.drawCircle(cx,cy,r+i*14f*getResources().getDisplayMetrics().density,paint);
            }
            paint.setAlpha(255);
            android.graphics.RadialGradient g=new android.graphics.RadialGradient(
                    cx-r*0.3f,cy-r*0.3f,r*1.4f,
                    new int[]{Ui.CHIP_SEL,Ui.PRIMARY,Ui.PRIMARY_DARK},
                    new float[]{0f,0.65f,1f},android.graphics.Shader.TileMode.CLAMP);
            paint.setShader(g);
            canvas.drawCircle(cx,cy,r,paint);
            paint.setShader(null);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2f*getResources().getDisplayMetrics().density);
            paint.setColor(Ui.PRIMARY); paint.setAlpha(120);
            canvas.drawCircle(cx,cy,maxR,paint);
            paint.setAlpha(255); paint.setStyle(Paint.Style.FILL);
        }
    }
}
