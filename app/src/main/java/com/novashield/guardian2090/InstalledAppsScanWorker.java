package com.novashield.guardian2090;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Bounded periodic screening of installed non-system APKs.
 * This is a supplementary static check, not continuous behavioral protection.
 */
public final class InstalledAppsScanWorker extends Worker {
    private static final int PACKAGES_PER_RUN = 20;
    private static final int MAX_APKS_PER_PACKAGE = 8;
    private static final String STATE = "novashield_background_scan";

    public InstalledAppsScanWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull @Override public Result doWork() {
        Context context = getApplicationContext();
        try {
            PackageManager pm = context.getPackageManager();
            List<PackageInfo> packages = pm.getInstalledPackages(
                    PackageManager.GET_PERMISSIONS | PackageManager.GET_SERVICES | PackageManager.GET_RECEIVERS);
            List<PackageInfo> candidates = new ArrayList<>();
            for (PackageInfo info : packages) {
                if (info != null && info.applicationInfo != null
                        && (info.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) == 0) {
                    candidates.add(info);
                }
            }
            Collections.sort(candidates, (a, b) -> a.packageName.compareTo(b.packageName));
            if (candidates.isEmpty()) {
                OpsEventStore.record(context, "installed_scan_completed", "no eligible third-party packages");
                return Result.success();
            }

            SharedPreferences state = context.getSharedPreferences(STATE, Context.MODE_PRIVATE);
            int start = Math.floorMod(state.getInt("cursor", 0), candidates.size());
            int count = Math.min(PACKAGES_PER_RUN, candidates.size());
            int scannedPackages = 0;
            for (int offset = 0; offset < count; offset++) {
                PackageInfo info = candidates.get((start + offset) % candidates.size());
                try {
                    scanPackage(context, pm, info);
                    scannedPackages++;
                } catch (Exception ignored) {
                    // Inaccessible or incomplete packages are never reported as clean.
                }
            }
            state.edit().putInt("cursor", (start + count) % candidates.size())
                    .putLong("last_run", System.currentTimeMillis())
                    .putInt("last_scanned_packages", scannedPackages).apply();
            OpsEventStore.record(context, "installed_scan_completed", "scanned=" + scannedPackages + ", batch=" + count);
            return Result.success();
        } catch (Exception e) {
            return Result.retry();
        }
    }

    private static void scanPackage(Context context, PackageManager pm, PackageInfo info) throws Exception {
        List<String> paths = new ArrayList<>();
        if (info.applicationInfo.sourceDir != null) paths.add(info.applicationInfo.sourceDir);
        if (info.applicationInfo.splitSourceDirs != null) {
            Collections.addAll(paths, info.applicationInfo.splitSourceDirs);
        }
        if (paths.isEmpty() || paths.size() > MAX_APKS_PER_PACKAGE) return;

        int highestScore = 0;
        boolean known = false;
        boolean incomplete = false;
        JSONArray findings = new JSONArray();
        int scannedFiles = 0;
        for (String path : paths) {
            if (path == null) continue;
            ThreatScanner.Result result = ThreatScanner.scan(new File(path), info);
            scannedFiles++;
            highestScore = Math.max(highestScore, result.score);
            known |= ThreatIntel.isKnownMalwareHash(context, result.sha256);
            incomplete |= result.verdict.contains("اسکن ناقص");
            for (String finding : result.findings) {
                if (findings.length() < 24 && !contains(findings, finding)) findings.put(finding);
            }
        }
        if (scannedFiles == 0) return;
        boolean userAllowed = PackageReviewRules.isAllowed(context, info.packageName);
        boolean userDenied = PackageReviewRules.isDenied(context, info.packageName);
        // A user allow-label can suppress heuristic-only alerts, never a known hash match or an explicit deny-label.
        if (!known && userAllowed && !userDenied) return;
        if (!known && highestScore < 20 && !userDenied) return;

        String label;
        try { label = pm.getApplicationLabel(info.applicationInfo).toString(); }
        catch (Exception ignored) { label = info.packageName; }
        long now = System.currentTimeMillis();
        JSONObject alert = new JSONObject();
        alert.put("id", now);
        alert.put("package", info.packageName);
        alert.put("app", label);
        alert.put("title", known ? "تطابق هش بدافزار در اسکن دوره‌ای" : userDenied && highestScore < 20 ? "برنامه در فهرست سیاه محلی کاربر است" : "یافته مشکوک در اسکن دوره‌ای");
        alert.put("score", highestScore);
        alert.put("knownMalware", known);
        alert.put("userDenylisted", userDenied);
        alert.put("userAllowlisted", userAllowed);
        alert.put("incomplete", incomplete);
        alert.put("scannedFiles", scannedFiles);
        alert.put("findings", findings);
        alert.put("source", "periodic_static_scan");
        alert.put("time", now);
        alert.put("reasons", known
                ? "تطابق دقیق SHA-256 با شاخص تهدید محلی؛ فایل را اجرا نکن."
                : userDenied && highestScore < 20 ? "این بسته در فهرست سیاه محلی که کاربر تعریف کرده قرار دارد؛ این برچسب به‌تنهایی اثبات بدافزار نیست."
                : "قواعد غربالگری ایستا نشانه‌هایی برای بررسی بیشتر پیدا کردند.");
        saveAlert(context, alert);
        OpsEventStore.record(context, known ? "known_malware_match" : userDenied && highestScore < 20 ? "user_denylist_match" : "heuristic_scan_finding", info.packageName + ", score=" + highestScore);
    }

    private static boolean contains(JSONArray array, String value) {
        for (int i = 0; i < array.length(); i++) {
            if (value.equals(array.optString(i))) return true;
        }
        return false;
    }

    private static void saveAlert(Context context, JSONObject alert) throws Exception {
        SharedPreferences prefs = context.getSharedPreferences("novashield_alerts", Context.MODE_PRIVATE);
        JSONArray old = new JSONArray(prefs.getString("items", "[]"));
        JSONArray next = new JSONArray();
        String packageName = alert.optString("package");
        // Replace an older periodic result for this package instead of flooding the alert center.
        next.put(alert);
        for (int i = 0; i < old.length() && next.length() < 49; i++) {
            JSONObject item = old.optJSONObject(i);
            if (item == null || packageName.equals(item.optString("package"))
                    && "periodic_static_scan".equals(item.optString("source"))) continue;
            next.put(item);
        }
        prefs.edit().putString("items", next.toString()).apply();
    }
}
