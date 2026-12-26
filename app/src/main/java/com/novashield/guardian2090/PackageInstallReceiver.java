package com.novashield.guardian2090;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Performs bounded static screening when a new non-system package is installed or updated. */
public final class PackageInstallReceiver extends BroadcastReceiver {
    private static final String CHANNEL = "novashield_install_scan";
    private static final int MAX_APK_FILES = 16;

    @Override public void onReceive(Context context, Intent intent) {
        if (intent == null || !(Intent.ACTION_PACKAGE_ADDED.equals(intent.getAction())
                || Intent.ACTION_PACKAGE_REPLACED.equals(intent.getAction()))) return;
        Uri data = intent.getData();
        if (data == null || data.getSchemeSpecificPart() == null) return;
        String packageName = data.getSchemeSpecificPart().trim();
        if (packageName.isEmpty() || packageName.length() > 255) return;

        final PendingResult pending = goAsync();
        final Context app = context.getApplicationContext();
        new Thread(() -> {
            try {
                inspectInstalledPackage(app, packageName, intent.getAction());
            } catch (Exception ignored) {
                // A failed or inaccessible scan must not be reported as clean.
            } finally {
                pending.finish();
            }
        }, "NovaShield-Install-Scan").start();
    }

    private static void inspectInstalledPackage(Context context, String packageName, String packageAction) throws Exception {
        PackageManager pm = context.getPackageManager();
        int flags = PackageManager.GET_PERMISSIONS | PackageManager.GET_SERVICES | PackageManager.GET_RECEIVERS;
        PackageInfo info = pm.getPackageInfo(packageName, flags);
        if (info.applicationInfo == null || (info.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0) return;

        List<String> paths = new ArrayList<>();
        if (info.applicationInfo.sourceDir != null) paths.add(info.applicationInfo.sourceDir);
        if (info.applicationInfo.splitSourceDirs != null) Collections.addAll(paths, info.applicationInfo.splitSourceDirs);
        if (paths.isEmpty() || paths.size() > MAX_APK_FILES) return;

        int highestScore = 0;
        boolean knownMalware = false;
        boolean incomplete = false;
        int scanned = 0;
        List<String> findings = new ArrayList<>();
        for (String path : paths) {
            if (path == null) continue;
            ThreatScanner.Result result = ThreatScanner.scan(new File(path), info);
            scanned++;
            highestScore = Math.max(highestScore, result.score);
            knownMalware |= ThreatIntel.isKnownMalwareHash(context, result.sha256);
            incomplete |= result.verdict.contains("اسکن ناقص");
            for (String finding : result.findings) if (findings.size() < 24 && !findings.contains(finding)) findings.add(finding);
        }
        String action = Intent.ACTION_PACKAGE_REPLACED.equals(packageAction) ? "به‌روزرسانی" : "نصب";
        String label;
        try { label = pm.getApplicationLabel(info.applicationInfo).toString(); }
        catch (Exception ignored) { label = packageName; }
        SecurityEventStore.recordPackageScreening(context, packageName, label, action,
                highestScore, knownMalware, incomplete || scanned == 0, scanned, findings);
        OpsEventStore.record(context, "package_install_screening", packageName + ", action=" + action + ", score=" + highestScore);
        boolean userAllowed = PackageReviewRules.isAllowed(context, packageName);
        boolean userDenied = PackageReviewRules.isDenied(context, packageName);
        // Allow-labels only suppress heuristic alerts; known malware matches always remain visible.
        if (scanned > 0 && (knownMalware || userDenied || (highestScore >= 20 && !userAllowed)))
            postAlert(context, pm, info, knownMalware, highestScore, scanned, incomplete, userDenied);
    }

    private static void postAlert(Context context, PackageManager pm, PackageInfo info,
                                  boolean knownMalware, int score, int scanned, boolean incomplete, boolean userDenied) {
        NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) return;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(CHANNEL,
                    "هشدار نصب برنامه NovaShield", NotificationManager.IMPORTANCE_HIGH);
            channel.setDescription("هشدار غربالگری ایستای برنامه‌های تازه نصب‌شده");
            manager.createNotificationChannel(channel);
        }
        String label;
        try { label = pm.getApplicationLabel(info.applicationInfo).toString(); }
        catch (Exception ignored) { label = info.packageName; }
        String title = knownMalware ? "هشدار جدی: تطبیق بدافزار" : userDenied && score < 20 ? "برنامه در فهرست سیاه محلی کاربر است" : "برنامه تازه نصب‌شده مشکوک است";
        String detail = label + " • " + info.packageName + "\n"
                + "فایل‌های بررسی‌شده: " + scanned + " • امتیاز قواعد: " + score + "/100"
                + (knownMalware ? "\nSHA-256 با نمونه ثبت‌شده در فهرست تهدید تطبیق دارد." : "")
                + (incomplete ? "\nبخشی از اسکن ناقص بوده است." : "")
                + "\nاین غربالگری ایستا است و نتیجه قطعی محسوب نمی‌شود.";
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(context, CHANNEL) : new Notification.Builder(context);
        builder.setSmallIcon(android.R.drawable.ic_dialog_alert)
                .setContentTitle(title)
                .setContentText(label + " — برای بررسی بیشتر اقدام کن.")
                .setStyle(new Notification.BigTextStyle().bigText(detail))
                .setAutoCancel(true);

        // Offer immediate, user-confirmed remediation. Android owns the final
        // uninstall confirmation; NovaShield never silently removes packages.
        int requestBase = info.packageName.hashCode() & 0x0fffffff;
        int pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        Intent detailsIntent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + info.packageName))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent detailsPending = PendingIntent.getActivity(context,
                requestBase ^ 0x13579, detailsIntent, pendingFlags);
        Intent uninstallIntent = new Intent(Intent.ACTION_DELETE,
                Uri.parse("package:" + info.packageName))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent uninstallPending = PendingIntent.getActivity(context,
                requestBase ^ 0x24680, uninstallIntent, pendingFlags);
        builder.addAction(android.R.drawable.ic_menu_info_details, "بررسی برنامه", detailsPending);
        builder.addAction(android.R.drawable.ic_menu_delete, "حذف با تأیید Android", uninstallPending);
        try { manager.notify(3100 + requestBase, builder.build()); }
        catch (SecurityException ignored) { /* Notification permission may be disabled by the user. */ }
    }
}
