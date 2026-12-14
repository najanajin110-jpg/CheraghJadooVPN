package com.novashield.guardian2090;
import android.content.Context;import androidx.work.Constraints;import androidx.work.ExistingPeriodicWorkPolicy;import androidx.work.NetworkType;import androidx.work.PeriodicWorkRequest;import androidx.work.WorkManager;import java.util.concurrent.TimeUnit;
public final class ThreatIntelUpdateScheduler {private ThreatIntelUpdateScheduler(){} public static void schedule(Context c){
 Constraints constraints=new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build();
 PeriodicWorkRequest request=new PeriodicWorkRequest.Builder(ThreatIntelUpdateWorker.class,12,TimeUnit.HOURS).setConstraints(constraints).setBackoffCriteria(androidx.work.BackoffPolicy.EXPONENTIAL,30,TimeUnit.MINUTES).build();
 WorkManager.getInstance(c.getApplicationContext()).enqueueUniquePeriodicWork("novashield-threat-intel-refresh",ExistingPeriodicWorkPolicy.KEEP,request);
}}