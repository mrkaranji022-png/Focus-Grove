package com.focusgrove.app;
import android.content.Intent;import android.os.Bundle;import android.view.View;
import android.widget.Button;import android.widget.EditText;import android.widget.LinearLayout;import android.widget.TextView;
import java.text.SimpleDateFormat;import java.util.*;
/** Exam Mode + Shield schedules (v46). Exam countdown is Premium;
 *  one daily schedule is free, unlimited schedules are Premium. */
public class ExamModeActivity extends PageActivity{
 private TextView status,schedList;
 @Override protected void onCreate(Bundle b){super.onCreate(b);
  setup("Exam Mode","Countdown, daily shield schedules and strict study blocks.");
  Premium.enforceExpiry(prefs); boolean prem=Premium.isUnlocked(prefs);
  LinearLayout card=Ui.card(this);page.addView(card);
  card.addView(label("Your exam",19,Ui.TEXT,true));
  status=label("",16,Ui.PRIMARY,true);card.addView(status);
  String[] exams={"JEE","NEET","UPSC","Boards","Other"};
  LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);card.addView(row);
  for(String e:exams){Button btn=button(e);btn.setTextSize(13);
   btn.setLayoutParams(new LinearLayout.LayoutParams(0,dp(48),1f));
   btn.setOnClickListener(v->{if(!prem){goPremium();return;}prefs.edit().putString("examName",e).commit();refresh();});
   row.addView(btn);}
  final EditText date=new EditText(this);date.setHint("Exam date: YYYY-MM-DD");
  date.setTextColor(Ui.TEXT);date.setHintTextColor(Ui.MUTED);
  String saved=prefs.getString("examDate","");if(!saved.isEmpty())date.setText(saved);
  card.addView(date);
  Button save=primary(prem?"Save exam countdown":"Exam Mode is Premium");
  save.setLayoutParams(new LinearLayout.LayoutParams(-1,dp(54)));
  save.setOnClickListener(v->{if(!prem){goPremium();return;}
   try{new SimpleDateFormat("yyyy-MM-dd",Locale.US).parse(date.getText().toString().trim());
    prefs.edit().putString("examDate",date.getText().toString().trim()).commit();toast("Exam saved");refresh();}
   catch(Exception e){toast("Use date like 2027-05-01");}});
  card.addView(save);
  card.addView(label("Near the exam, turn on Strict Mode from the Shield tab for a no-exit study block.",14,Ui.MUTED,false));
  LinearLayout sc=Ui.card(this);page.addView(sc);
  sc.addView(label("Shield schedules",19,Ui.TEXT,true));
  sc.addView(label(prem?"Unlimited daily schedules. Blocked apps stay blocked in these hours."
    :"1 daily schedule free. Premium unlocks unlimited schedules.",14,Ui.MUTED,false));
  schedList=label("",15,Ui.TEXT,false);sc.addView(schedList);
  final EditText time=new EditText(this);time.setHint("Hours like 19-21 (7 PM to 9 PM)");
  time.setTextColor(Ui.TEXT);time.setHintTextColor(Ui.MUTED);sc.addView(time);
  Button add=primary("Add schedule");add.setLayoutParams(new LinearLayout.LayoutParams(-1,dp(54)));
  add.setOnClickListener(v->{String t=time.getText().toString().trim();
   if(!t.matches("\\d{1,2}-\\d{1,2}")){toast("Use hours like 19-21");return;}
   String[] a=t.split("-");int s=Integer.parseInt(a[0]),e=Integer.parseInt(a[1]);
   if(s<0||s>23||e<1||e>24||e<=s){toast("End hour must be after start");return;}
   Set<String> set=new HashSet<String>(prefs.getStringSet("shieldSchedules",new HashSet<String>()));
   if(!prem&&set.size()>=1&&!set.contains(t)){goPremium();return;}
   set.add(s+"-"+e);prefs.edit().putStringSet("shieldSchedules",set).commit();time.setText("");refresh();});
  sc.addView(add);
  Button clear=button("Clear schedules");clear.setLayoutParams(new LinearLayout.LayoutParams(-1,dp(50)));
  clear.setOnClickListener(v->{prefs.edit().remove("shieldSchedules").commit();refresh();});sc.addView(clear);
  refresh();}
 void goPremium(){startActivity(new Intent(this,PremiumActivity.class));}
 void refresh(){String name=prefs.getString("examName","Exam");String d=prefs.getString("examDate","");
  if(d.isEmpty())status.setText("No exam date set yet.");
  else try{Date dt=new SimpleDateFormat("yyyy-MM-dd",Locale.US).parse(d);
   long days=(dt.getTime()-System.currentTimeMillis())/(24L*3600*1000);
   status.setText(name+" · "+(days<0?"date passed":days==0?"today. All the best!":days+" days left"));
  }catch(Exception e){status.setText(name);}
  Set<String> set=prefs.getStringSet("shieldSchedules",null);
  schedList.setText(set==null||set.isEmpty()?"No schedules yet.":"Active daily: "+new TreeSet<String>(set));}
 @Override protected void onResume(){super.onResume();if(status!=null)refresh();}
}
