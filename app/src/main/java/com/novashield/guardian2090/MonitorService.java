package com.novashield.guardian2090;
import android.app.*;
import android.content.*;
import android.net.*;
import android.os.*;
public class MonitorService extends Service {
 private static final String CHANNEL="novashield_monitor";
 private final Handler handler=new Handler(Looper.getMainLooper());
 private boolean previous;
 private final Runnable poll=new Runnable(){public void run(){
  boolean current=connected();
  if(current!=previous){
   previous=current;
   NotificationManager nm=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);
   nm.notify(2091,notification(current?"اتصال شبکه برقرار شد":"هشدار: اتصال شبکه قطع شد"));
  }
  handler.postDelayed(this,30000);
 }};
 @Override public void onCreate(){super.onCreate();if(Build.VERSION.SDK_INT>=26){NotificationChannel c=new NotificationChannel(CHANNEL,"پایش NovaShield",NotificationManager.IMPORTANCE_LOW);c.setDescription("اعلان دائمی پایش محلی");((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(c);}}
 @Override public int onStartCommand(Intent i,int flags,int id){previous=connected();startForeground(2090,notification("پایش محلی فعال است؛ بررسی شبکه هر ۳۰ ثانیه"));handler.removeCallbacks(poll);handler.postDelayed(poll,30000);return START_STICKY;}
 private boolean connected(){try{ConnectivityManager cm=(ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);Network n=cm.getActiveNetwork();NetworkCapabilities c=n==null?null:cm.getNetworkCapabilities(n);return c!=null&&c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);}catch(Exception e){return false;}}
 private Notification notification(String msg){Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(this,CHANNEL):new Notification.Builder(this);return b.setContentTitle("NovaShield 2090").setContentText(msg).setSmallIcon(android.R.drawable.ic_lock_lock).setOngoing(true).setOnlyAlertOnce(true).build();}
 @Override public void onDestroy(){handler.removeCallbacks(poll);super.onDestroy();}
 @Override public IBinder onBind(Intent i){return null;}
}