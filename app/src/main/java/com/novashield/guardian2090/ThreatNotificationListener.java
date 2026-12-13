package com.novashield.guardian2090;
import android.app.*;
import android.content.Context;
import android.os.Build;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.text.TextUtils;
import java.util.regex.Pattern;

public class ThreatNotificationListener extends NotificationListenerService {
 private static final String CHANNEL="novashield_threats";
 private static final Pattern URL=Pattern.compile("(?i)(https?://|www\\.)");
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
  if(score<2)return;
  NotificationManager nm=(NotificationManager)getSystemService(Context.NOTIFICATION_SERVICE);if(nm==null)return;
  if(Build.VERSION.SDK_INT>=26){NotificationChannel ch=new NotificationChannel(CHANNEL,"هشدارهای امنیتی NovaShield",NotificationManager.IMPORTANCE_HIGH);ch.setDescription("غربالگری محلی اعلان‌های مجاز");nm.createNotificationChannel(ch);}
  String level=score>=3?"احتمال خطر بالاتر":"نیازمند بررسی";
  Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(this,CHANNEL):new Notification.Builder(this);
  b.setSmallIcon(android.R.drawable.ic_dialog_alert).setContentTitle("NovaShield: اعلان مشکوک")
   .setContentText(level+" • "+reasons)
   .setStyle(new Notification.BigTextStyle().bigText("برنامه منبع: "+sbn.getPackageName()+"\nنشانه‌ها: "+reasons+"\nاین غربالگری قطعی نیست؛ فرستنده را مستقل بررسی کن."))
   .setAutoCancel(true);
  nm.notify((int)(sbn.getId()^sbn.getPostTime()),b.build());
 }
}