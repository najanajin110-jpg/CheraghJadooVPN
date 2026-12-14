package com.novashield.guardian2090;
import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.Build;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.text.TextUtils;
import java.util.regex.Pattern;
import java.util.regex.Matcher;
import org.json.JSONArray;
import org.json.JSONObject;

public class ThreatNotificationListener extends NotificationListenerService {
 private static final String CHANNEL="novashield_threats";
 private static final Pattern URL=Pattern.compile("(?i)(https?://[^\\s<>]+|www\\.[^\\s<>]+)");
 private static final Pattern URGENCY=Pattern.compile("(?i)(فوری|همین الان|مسدود|تعلیق|آخرین فرصت|urgent|immediately|suspend|verify now)");
 private static final Pattern CREDENTIALS=Pattern.compile("(?i)(رمز عبور|رمز یکبارمصرف|کد تایید|کد تأیید|otp|password|one.?time.?code)");
 private static final Pattern PAYMENT=Pattern.compile("(?i)(واریز|کارت به کارت|انتقال وجه|پرداخت|wallet|crypto|payment|bank transfer)");
 private static final Pattern PRIZE=Pattern.compile("(?i)(برنده شدی|جایزه|هدیه رایگان|سود تضمینی|prize|giveaway|free reward)");
 @Override public void onNotificationPosted(StatusBarNotification sbn){
  if(sbn==null||getPackageName().equals(sbn.getPackageName()))return;
  Notification n=sbn.getNotification(); if(n==null||n.extras==null)return;
  CharSequence title=n.extras.getCharSequence(Notification.EXTRA_TITLE);
  CharSequence body=n.extras.getCharSequence(Notification.EXTRA_BIG_TEXT);
  if(TextUtils.isEmpty(body))body=n.extras.getCharSequence(Notification.EXTRA_TEXT);
  CharSequence[] lines=n.extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES);
  StringBuilder all=new StringBuilder();
  if(!TextUtils.isEmpty(title))all.append(title).append(' ');
  if(!TextUtils.isEmpty(body))all.append(body).append(' ');
  if(lines!=null)for(CharSequence line:lines)if(!TextUtils.isEmpty(line))all.append(line).append(' ');
  String value=all.toString(); if(value.trim().isEmpty())return;
  int score=0;StringBuilder reasons=new StringBuilder();
  if(URL.matcher(value).find()){score++;reasons.append("لینک در اعلان؛ ");}
  if(URGENCY.matcher(value).find()){score++;reasons.append("فشار زمانی یا تهدید؛ ");}
  if(CREDENTIALS.matcher(value).find()){score+=2;reasons.append("درخواست رمز یا کد ورود؛ ");}
  if(PAYMENT.matcher(value).find()){score++;reasons.append("درخواست پرداخت؛ ");}
  if(PRIZE.matcher(value).find()){score++;reasons.append("وعده جایزه؛ ");}
  if(score<1)return;
  String blockedDomain="";
  // Only high-confidence combinations are added to the local DNS blocklist; no app is force-stopped.
  if(score>=3){
   Matcher matcher=URL.matcher(value);
   if(matcher.find()){
    try{
     String raw=matcher.group(); if(raw.toLowerCase(java.util.Locale.ROOT).startsWith("www."))raw="https://"+raw;
     String host=Uri.parse(raw).getHost();
     if(host!=null){
      host=java.net.IDN.toASCII(host.toLowerCase(java.util.Locale.ROOT));
      if(host.length()<=253&&host.matches("(?i)[a-z0-9.-]+")&&!host.equals("localhost")&&!host.matches("\\d{1,3}(\\.\\d{1,3}){3}")){
       android.content.SharedPreferences prefs=getSharedPreferences("novashield_dns",MODE_PRIVATE);
       java.util.Set<String> domains=new java.util.HashSet<>(prefs.getStringSet("blocked_domains",java.util.Collections.emptySet()));
       domains.add(host);prefs.edit().putStringSet("blocked_domains",domains).apply();blockedDomain=host;
      }
     }
    }catch(Exception ignored){}
   }
  }
  if(!blockedDomain.isEmpty())reasons.append("دامنه ").append(blockedDomain).append(" به فهرست مسدودسازی DNS افزوده شد؛ اعمال آن نیازمند فعال‌بودن محافظ DNS است؛ ");
  String packageName=sbn.getPackageName(), appName=packageName;
  try{appName=getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(packageName,0)).toString();}catch(Exception ignored){}
  String level=score>=3?"احتمال خطر بالاتر":"پیوند یا نشانه نیازمند بررسی";
  long when=System.currentTimeMillis();
  try{
   android.content.SharedPreferences prefs=getSharedPreferences("novashield_alerts",MODE_PRIVATE);
   JSONArray old=new JSONArray(prefs.getString("items","[]")), next=new JSONArray();
   JSONObject item=new JSONObject();
   item.put("id",when);item.put("package",packageName);item.put("app",appName);
   item.put("title",TextUtils.isEmpty(title)?"اعلان مشکوک":title.toString().substring(0,Math.min(100,title.length())));
   item.put("reasons",reasons.toString());item.put("score",score);item.put("time",when);
   if(!blockedDomain.isEmpty())item.put("blockedDomain",blockedDomain);
   next.put(item);
   for(int i=0;i<old.length()&&i<29;i++)next.put(old.getJSONObject(i));
   prefs.edit().putString("items",next.toString()).apply();
  }catch(Exception ignored){}
  NotificationManager nm=(NotificationManager)getSystemService(Context.NOTIFICATION_SERVICE);if(nm==null)return;
  if(Build.VERSION.SDK_INT>=26){NotificationChannel ch=new NotificationChannel(CHANNEL,"هشدارهای امنیتی NovaShield",NotificationManager.IMPORTANCE_HIGH);ch.setDescription("غربالگری محلی اعلان‌های مجاز");nm.createNotificationChannel(ch);}
  Intent open=new Intent(this,MainActivity.class).putExtra("open_security_alerts",true).putExtra("alert_package",packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
  PendingIntent tap=PendingIntent.getActivity(this,(int)(sbn.getId()^sbn.getPostTime()),open,PendingIntent.FLAG_UPDATE_CURRENT|(Build.VERSION.SDK_INT>=23?PendingIntent.FLAG_IMMUTABLE:0));
  Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(this,CHANNEL):new Notification.Builder(this);
  b.setSmallIcon(android.R.drawable.ic_dialog_alert).setContentTitle("NovaShield: اعلان مشکوک")
   .setContentText(level+" • برای مشاهده جزئیات لمس کن")
   .setStyle(new Notification.BigTextStyle().bigText("برنامه منبع: "+appName+" ("+packageName+")\\nنشانه‌ها: "+reasons+"\\nبرای دیدن گزارش و تنظیمات برنامه لمس کن."))
   .setContentIntent(tap).setAutoCancel(true);
  nm.notify((int)(sbn.getId()^sbn.getPostTime()),b.build());
 }
}