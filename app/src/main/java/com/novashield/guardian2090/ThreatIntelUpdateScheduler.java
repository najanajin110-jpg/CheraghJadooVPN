package com.novashield.guardian2090;

import android.content.Context;
import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import java.util.concurrent.TimeUnit;

public final class ThreatIntelUpdateScheduler {
    private ThreatIntelUpdateScheduler() {}

    public static void schedule(Context context) {
        Context app = context.getApplicationContext();

        Constraints network = new Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build();
        PeriodicWorkRequest intel = new PeriodicWorkRequest.Builder(
                ThreatIntelUpdateWorker.class, 12, TimeUnit.HOURS)
                .setConstraints(network)
                .setBackoffCriteria(androidx.work.BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
                .build();
        WorkManager.getInstance(app).enqueueUniquePeriodicWork(
                "novashield-threat-intel-refresh", ExistingPeriodicWorkPolicy.KEEP, intel);

        // A bounded local scan runs independently of network availability.
        PeriodicWorkRequest installedScan = new PeriodicWorkRequest.Builder(
                InstalledAppsScanWorker.class, 24, TimeUnit.HOURS, 6, TimeUnit.HOURS)
                .setBackoffCriteria(androidx.work.BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
                .build();
        WorkManager.getInstance(app).enqueueUniquePeriodicWork(
                "novashield-installed-apps-scan", ExistingPeriodicWorkPolicy.KEEP, installedScan);
    }
}
