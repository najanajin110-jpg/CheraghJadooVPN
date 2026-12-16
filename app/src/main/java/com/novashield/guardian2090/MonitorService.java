package com.novashield.guardian2090;
import android.app.*;
import android.content.*;
import android.net.*;
import android.os.*;

/** Best-effort, user-requested connectivity observer; not a foreground service. */
public final class MonitorService extends Service {
 private static final String CHANNEL="novashield_monitor";
 private static final int NOTIFICATION_ID=2091;
 private ConnectivityManager connectivity;
 private ConnectivityManager.NetworkCallback callback;
 private boolean previous, registered;
 @Override public int onStartCommand(Intent intent,int flags,int startId) {
  connectivity=(ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);
  if(connectivity==null){stopSelf(startId);return START_NOT_STICKY;}
  if(registered)return START_NOT_STICKY;
  previous=connected();
  callback=new ConnectivityManager.NetworkCallback(){
   @Override public void onAvailable(Network n){publish(true);}
   @Override public void onLost(Network n){publish(connected());}
   @Override public void onCapabilitiesChanged(Network n,NetworkCapabilities c){publish(c!=null&&c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET));}
  };
  try {
   if(Build.VERSION.SDK_INT>=24) connectivity.registerDefaultNetworkCallback(callback);
   else connectivity.registerNetworkCallback(new NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(),callback);
   registered=true; ensureChannel(); notifyState(previous?"پایش وضعیت شبکه فعال است":"اتصال اینترنت شناسایی نشد");
  } catch(RuntimeException e){stopSelf(startId);}
  return START_NOT_STICKY;
 }
 private boolean connected(){
  try{Network n=connectivity.getActiveNetwork();NetworkCapabilities c=n==null?null:connectivity.getNetworkCapabilities(n);return c!=null&&c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);}
  catch(RuntimeException e){return false;}
 }
 private void publish(boolean value){if(value==previous)return;previous=value;notifyState(value?"اتصال شبکه برقرار شد":"اتصال شبکه قطع شد");}
 private void ensureChannel(){
  if(Build.VERSION.SDK_INT>=26){NotificationChannel c=new NotificationChannel(CHANNEL,"پایش NovaShield",NotificationManager.IMPORTANCE_LOW);c.setDescription("اعلان تغییر وضعیت اتصال شبکه");((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(c);}
 }
 private void notifyState(String text){
  Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(this,CHANNEL):new Notification.Builder(this);
  Notification n=b.setContentTitle("NovaShield 2090").setContentText(text).setSmallIcon(android.R.drawable.ic_lock_lock).setOnlyAlertOnce(true).build();
  ((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).notify(NOTIFICATION_ID,n);
 }
 @Override public void onDestroy(){
  if(registered&&connectivity!=null&&callback!=null){try{connectivity.unregisterNetworkCallback(callback);}catch(RuntimeException ignored){}}
  registered=false;((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).cancel(NOTIFICATION_ID);super.onDestroy();
 }
 @Override public IBinder onBind(Intent intent){return null;}
}