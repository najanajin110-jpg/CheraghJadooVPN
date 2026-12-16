package com.novashield.guardian2090;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Build;

import java.io.InputStream;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;

/** Static APK metadata and permission audit. This is not a malware verdict engine. */
public final class ApkAnalyzer {
    private ApkAnalyzer() {}

    private static final long MAX_APK_BYTES = 256L * 1024L * 1024L;

    public static String analyze(Context context, Uri uri) throws Exception {
        java.io.File temp = java.io.File.createTempFile("novashield-", ".apk", context.getCacheDir());
        try {
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            long size = 0L;
            byte[] buffer = new byte[16384];
            try (InputStream in = context.getContentResolver().openInputStream(uri);
                 java.io.FileOutputStream out = new java.io.FileOutputStream(temp)) {
                if (in == null) throw new IllegalStateException("Cannot open selected file");
                int n;
                while ((n = in.read(buffer)) != -1) {
                    size += n;
                    if (size > MAX_APK_BYTES) {
                        throw new IllegalArgumentException("فایل بزرگ‌تر از سقف اسکن ایمن ۲۵۶ مگابایت است؛ نتیجه سالم صادر نمی‌شود.");
                    }
                    sha.update(buffer, 0, n);
                    out.write(buffer, 0, n);
                }
            }
            if (size == 0L || temp.length() != size) {
                throw new IllegalStateException("فایل انتخاب‌شده خالی یا هنگام خواندن تغییر کرده است.");
            }
            String fileHash = hex(sha.digest());
            PackageManager pm = context.getPackageManager();
            PackageInfo pi;
            if (Build.VERSION.SDK_INT >= 28) {
                pi = pm.getPackageArchiveInfo(temp.getAbsolutePath(),
                        PackageManager.GET_PERMISSIONS | PackageManager.GET_SIGNING_CERTIFICATES | PackageManager.GET_SERVICES | PackageManager.GET_RECEIVERS);
            } else {
                pi = pm.getPackageArchiveInfo(temp.getAbsolutePath(),
                        PackageManager.GET_PERMISSIONS | PackageManager.GET_SIGNATURES | PackageManager.GET_SERVICES | PackageManager.GET_RECEIVERS);
            }
            if (pi == null) return "فایل انتخاب‌شده ساختار APK قابل‌خواندن ندارد.\nSHA-256: " + fileHash;
            List<String> findings = new ArrayList<>();
            StringBuilder report = new StringBuilder();
            report.append("گزارش ایستای APK\n")
                    .append("نام بسته: ").append(pi.packageName).append("\n")
                    .append("نسخه: ").append(pi.versionName == null ? "نامشخص" : pi.versionName).append("\n")
                    .append("اندازه: ").append(size).append(" بایت\n")
                    .append("SHA-256 فایل: ").append(fileHash).append("\n");
            if (ThreatIntel.isKnownMalwareHash(context, fileHash)) {
                report.append("هشدار پایگاه تهدید: تطابق دقیق SHA-256 با نمونه ثبت‌شده در MalwareBazaar پیدا شد.\n");
            } else {
                report.append("پایگاه هش: ").append(ThreatIntel.getHashCount(context))
                        .append(" هش شناخته‌شده در حافظه محلی موجود است؛ نبود تطابق، سالم‌بودن فایل را ثابت نمی‌کند.\n");
            }

            String[] sensitive = {
                    "android.permission.READ_SMS", "android.permission.RECEIVE_SMS",
                    "android.permission.SEND_SMS", "android.permission.READ_CONTACTS",
                    "android.permission.WRITE_CONTACTS", "android.permission.RECORD_AUDIO",
                    "android.permission.CAMERA", "android.permission.ACCESS_FINE_LOCATION",
                    "android.permission.ACCESS_BACKGROUND_LOCATION", "android.permission.READ_CALL_LOG",
                    "android.permission.READ_PHONE_STATE", "android.permission.REQUEST_INSTALL_PACKAGES",
                    "android.permission.SYSTEM_ALERT_WINDOW", "android.permission.BIND_ACCESSIBILITY_SERVICE",
                    "android.permission.READ_EXTERNAL_STORAGE", "android.permission.MANAGE_EXTERNAL_STORAGE"
            };
            report.append("\nمجوزهای حساس درخواستی:\n");
            int sensitiveCount = 0;
            if (pi.requestedPermissions != null) {
                for (String p : pi.requestedPermissions) {
                    for (String s : sensitive) if (s.equals(p)) {
                        report.append("• ").append(p).append("\n");
                        findings.add(p);
                        sensitiveCount++;
                    }
                }
            }
            if (sensitiveCount == 0) report.append("مجوز حساس شناخته‌شده‌ای در فهرست درخواست‌ها پیدا نشد.\n");

            Signature[] signatures = null;
            if (Build.VERSION.SDK_INT >= 28 && pi.signingInfo != null) {
                signatures = pi.signingInfo.hasMultipleSigners()
                        ? pi.signingInfo.getApkContentsSigners()
                        : pi.signingInfo.getSigningCertificateHistory();
            } else if (pi.signatures != null) signatures = pi.signatures;
            report.append("\nگواهی امضای APK:\n");
            if (signatures != null && signatures.length > 0) {
                for (Signature sig : signatures) {
                    MessageDigest certDigest = MessageDigest.getInstance("SHA-256");
                    report.append("SHA-256 گواهی: ").append(hex(certDigest.digest(sig.toByteArray()))).append("\n");
                }
            } else report.append("گواهی امضا قابل استخراج نبود.\n");

            report.append("\nارزیابی: ");
            if (sensitiveCount >= 6) report.append("مجوزهای حساس متعدد؛ بررسی منبع و ضرورت آن‌ها توصیه می‌شود.");
            else if (sensitiveCount > 0) report.append("برخی مجوزهای حساس درخواست شده‌اند؛ این موضوع به‌تنهایی نشانه بدافزار نیست.");
            else report.append("از نظر فهرست مجوزهای حساس، مورد برجسته‌ای دیده نشد.");
            report.append("\n\n").append(ThreatScanner.scan(temp, pi).summary());
            return report.toString();
        } finally {
            //noinspection ResultOfMethodCallIgnored
            temp.delete();
        }
    }

    private static String hex(byte[] bytes) {
        StringBuilder out = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) out.append(String.format(java.util.Locale.US, "%02x", b & 0xff));
        return out.toString();
    }
}