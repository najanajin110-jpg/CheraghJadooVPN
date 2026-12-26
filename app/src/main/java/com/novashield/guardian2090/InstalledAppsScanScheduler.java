package com.novashield.guardian2090;

import android.content.Context;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.ExistingWorkPolicy;
import androidx.work.PeriodicWorkRequest;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkManager;
import java.util.concurrent.TimeUnit;

/** User-controlled bounded installed-app scan scheduling. */
public final class InstalledAppsScanScheduler {
    private static final String UNIQUE_PERIODIC = "novashield-user-installed-scan";
    private static final String UNIQUE_MANUAL = "novashield-manual-installed-scan";
    private InstalledAppsScanScheduler() {}

    public static boolean schedule(Context context, int hours) {
        if (hours < 24 || hours > 168) return false;
        PeriodicWorkRequest request = new PeriodicWorkRequest.Builder(
                InstalledAppsScanWorker.class, hours, TimeUnit.HOURS)
                .setBackoffCriteria(androidx.work.BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
                .build();
        WorkManager.getInstance(context.getApplicationContext()).enqueueUniquePeriodicWork(
                UNIQUE_PERIODIC, ExistingPeriodicWorkPolicy.UPDATE, request);
        context.getSharedPreferences("novashield_scan_schedule", Context.MODE_PRIVATE)
                .edit().putBoolean("enabled", true).putInt("hours", hours).apply();
        OpsEventStore.record(context, "scan_schedule_enabled", hours + "h");
        return true;
    }

    public static void cancel(Context context) {
        WorkManager.getInstance(context.getApplicationContext()).cancelUniqueWork(UNIQUE_PERIODIC);
        WorkManager.getInstance(context.getApplicationContext()).cancelUniqueWork("novashield-installed-apps-scan");
        OpsEventStore.record(context, "scan_schedule_disabled", "user");
        context.getSharedPreferences("novashield_scan_schedule", Context.MODE_PRIVATE)
                .edit().putBoolean("enabled", false).apply();
    }

    public static void runNow(Context context) {
        OneTimeWorkRequest request = new OneTimeWorkRequest.Builder(InstalledAppsScanWorker.class).build();
        WorkManager.getInstance(context.getApplicationContext()).enqueueUniqueWork(
                UNIQUE_MANUAL, ExistingWorkPolicy.KEEP, request);
        OpsEventStore.record(context, "manual_scan_requested", "WorkManager one-time bounded batch");
    }
}
