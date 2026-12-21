package com.novashield.guardian2090;

import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.Enumeration;
import java.util.regex.Pattern;

/**
 * Local static APK screening. This is a heuristic scanner, not a certified
 * antivirus engine and it cannot prove that an APK is safe or malicious.
 */
public final class ThreatScanner {
    private static final long MAX_APK_BYTES = 256L * 1024L * 1024L;
    private static final long MAX_ENTRY_BYTES = 128L * 1024L * 1024L;
    private static final long MAX_TOTAL_UNCOMPRESSED_BYTES = 512L * 1024L * 1024L;
    private static final long MAX_COMPRESSION_RATIO = 100L;
    private static final int MAX_DEX_BYTES = 32 * 1024 * 1024;
    private static final int MAX_NATIVE_BYTES = 24 * 1024 * 1024;
    private static final int MAX_ZIP_ENTRIES = 10000;
    private static final int MAX_FINDINGS = 24;
    private ThreatScanner() {}

    public static final class Result {
        public final int score;
        public final String verdict;
        public final List<String> findings;
        public final String sha256;
        Result(int score, String verdict, List<String> findings, String sha256) {
            this.score = score; this.verdict = verdict; this.findings = findings; this.sha256 = sha256;
        }
        public String summary() {
            StringBuilder b = new StringBuilder();
            b.append("نتیجه غربالگری ایستای NovaShield\n")
             .append("وضعیت: ").append(verdict).append("\n")
             .append("امتیاز ریسک: ").append(score).append("/100\n")
             .append("SHA-256: ").append(sha256).append("\n\n");
            if (findings.isEmpty()) b.append("قاعده مشکوک شناخته‌شده‌ای در محدوده بررسی‌شده پیدا نشد. این به معنی تضمین سالم‌بودن نیست.\n");
            else {
                b.append("نشانه‌های پیدا‌شده:\n");
                for (String f : findings) b.append("• ").append(f).append("\n");
            }
            b.append("\nمحدوده: فراداده قابل‌خواندن APK، مجوزها، نام اجزای بسته و رشته‌های قابل‌استخراج از فایل‌های DEX بررسی شدند. این تحلیل ایستا است؛ کد را اجرا نمی‌کند، همه رفتارها را نمی‌بیند و برای تأیید قطعی به موتور امضای معتبر و تحلیل پویا نیاز است.");
            return b.toString();
        }
    }

    public static Result scan(File apk, PackageInfo info) throws Exception {
        if (apk == null || !apk.isFile() || !apk.canRead()) throw new IllegalArgumentException("APK is not readable");
        if (apk.length() <= 0 || apk.length() > MAX_APK_BYTES) {
            throw new IllegalArgumentException("APK size is outside the safe scanning limit; no clean verdict can be issued.");
        }
        String hash = sha256(apk);
        List<String> findings = new ArrayList<>();
        int score = 0;

        if (info != null && info.requestedPermissions != null) {
            boolean smsRead = has(info, "android.permission.READ_SMS");
            boolean smsReceive = has(info, "android.permission.RECEIVE_SMS");
            boolean smsSend = has(info, "android.permission.SEND_SMS");
            if (smsRead && smsReceive && smsSend) score += add(findings, 14, "برنامه هم‌زمان مجوز خواندن، دریافت و ارسال SMS را درخواست کرده است.");
            if (has(info, "android.permission.REQUEST_INSTALL_PACKAGES")) score += add(findings, 8, "مجوز درخواست نصب بسته‌های دیگر وجود دارد.");
            if (has(info, "android.permission.SYSTEM_ALERT_WINDOW")) score += add(findings, 7, "مجوز نمایش پنجره روی برنامه‌های دیگر وجود دارد.");
            if (has(info, "android.permission.RECEIVE_BOOT_COMPLETED")) score += add(findings, 3, "امکان دریافت رویداد راه‌اندازی دستگاه درخواست شده است.");
            if (has(info, "android.permission.READ_CALL_LOG") && has(info, "android.permission.READ_CONTACTS")) score += add(findings, 5, "دسترسی هم‌زمان به گزارش تماس و مخاطبان درخواست شده است.");
            if (has(info, "android.permission.BIND_ACCESSIBILITY_SERVICE")) score += add(findings, 8, "مجوز مرتبط با سرویس دسترس‌پذیری در فهرست مجوزها دیده می‌شود؛ کاربرد آن باید بررسی شود.");
            if (has(info, "android.permission.BIND_DEVICE_ADMIN")) score += add(findings, 7, "مجوز مدیریت دستگاه در فراداده دیده می‌شود.");
        }

        if (info != null && info.services != null) {
            for (android.content.pm.ServiceInfo service : info.services) {
                if (service == null) continue;
                String permission = service.permission == null ? "" : service.permission;
                String name = service.name == null ? "" : service.name.toLowerCase(Locale.ROOT);
                if ("android.permission.BIND_ACCESSIBILITY_SERVICE".equals(permission)) {
                    score += add(findings, 12, "سرویس Accessibility با مجوز سیستمی در Manifest تعریف شده است؛ کاربرد و رضایت کاربر باید بررسی شود.");
                }
                if ("android.permission.BIND_DEVICE_ADMIN".equals(permission) || name.contains("deviceadmin")) {
                    score += add(findings, 10, "سرویس یا جزء مرتبط با مدیریت دستگاه در Manifest تعریف شده است.");
                }
            }
        }
        if (info != null && info.receivers != null) {
            for (android.content.pm.ActivityInfo receiver : info.receivers) {
                if (receiver == null || receiver.name == null) continue;
                String name = receiver.name.toLowerCase(Locale.ROOT);
                if (name.contains("boot") && has(info, "android.permission.RECEIVE_BOOT_COMPLETED")) {
                    score += add(findings, 4, "گیرنده‌ای با نام مرتبط با راه‌اندازی دستگاه همراه با مجوز Boot وجود دارد.");
                }
            }
        }
        if (info != null && info.applicationInfo != null
                && (info.applicationInfo.flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            score += add(findings, 3, "نسخه نصب‌شده با پرچم debuggable ساخته شده است؛ این مورد به‌تنهایی بدافزار نیست.");
        }

        int dexFiles = 0;
        int scannedBytes = 0;
        int nativeScannedBytes = 0;
        int entryCount = 0;
        long totalUncompressedBytes = 0L;
        boolean scanComplete = true;
        try (ZipFile zip = new ZipFile(apk)) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                if (++entryCount > MAX_ZIP_ENTRIES) {
                    score += add(findings, 5, "تعداد ورودی‌های APK از سقف بررسی ایمن بیشتر است؛ اسکن ناقص ماند.");
                    scanComplete = false;
                    break;
                }
                ZipEntry entry = entries.nextElement();
                if (entry.isDirectory()) continue;
                long uncompressed = entry.getSize();
                long compressed = entry.getCompressedSize();
                if (uncompressed < 0 || compressed < 0) {
                    score += add(findings, 3, "اندازه یکی از ورودی‌های فشرده‌سازی قابل‌تأیید نبود؛ اسکن ناقص علامت‌گذاری شد.");
                    scanComplete = false;
                    continue;
                }
                totalUncompressedBytes += uncompressed;
                if (uncompressed > MAX_ENTRY_BYTES || totalUncompressedBytes > MAX_TOTAL_UNCOMPRESSED_BYTES) {
                    score += add(findings, 8, "محدودیت اندازه محتوای بازشده ZIP رد شد؛ برای جلوگیری از مصرف بیش‌ازحد منابع، ادامه اسکن متوقف شد.");
                    scanComplete = false;
                    break;
                }
                if (uncompressed > 1024L * 1024L
                        && (compressed == 0 || uncompressed / Math.max(1L, compressed) > MAX_COMPRESSION_RATIO)) {
                    score += add(findings, 8, "نسبت فشرده‌سازی غیرعادی در یکی از ورودی‌های ZIP دیده شد؛ احتمال فایل فشرده‌سازی‌شده مخرب یا غیرعادی بررسی شود.");
                    scanComplete = false;
                    continue;
                }
                String name = entry.getName().toLowerCase(Locale.ROOT);
                if ((name.startsWith("assets/") || name.startsWith("res/raw/"))
                        && (name.endsWith(".apk") || name.endsWith(".dex") || name.endsWith(".jar"))) {
                    score += add(findings, 8, "فایل اجرایی ثانویه در مسیر منابع/دارایی‌ها جاسازی شده است: " + safeName(entry.getName()));
                }
                if (name.endsWith(".so") && name.contains("/lib/")) {
                    if (nativeScannedBytes >= MAX_NATIVE_BYTES) {
                        score += add(findings, 3, "سقف بررسی کتابخانه‌های بومی تکمیل شد؛ بخشی از فایل‌های native بررسی نشدند.");
                        scanComplete = false;
                        continue;
                    }
                    int remainingNative = MAX_NATIVE_BYTES - nativeScannedBytes;
                    int requested = (int) Math.min(entry.getSize(), (long) remainingNative);
                    byte[] nativeBytes;
                    try (java.io.InputStream in = zip.getInputStream(entry)) {
                        nativeBytes = readLimited(in, requested);
                    }
                    nativeScannedBytes += nativeBytes.length;
                    if (nativeBytes.length < entry.getSize()) {
                        score += add(findings, 3, "بررسی کتابخانه native به سقف اندازه رسید؛ نتیجه این بخش ناقص است.");
                        scanComplete = false;
                    }
                    if (!hasValidElfHeader(nativeBytes)) {
                        score += add(findings, 5, "فایل با پسوند کتابخانه native دارای سرآیند معتبر ELF نبود: " + safeName(entry.getName()));
                    }
                    String nativeText = new String(nativeBytes, StandardCharsets.ISO_8859_1).toLowerCase(Locale.ROOT);
                    if (containsAny(nativeText, "frida-gadget", "gum-js-loop", "libfrida")) {
                        score += add(findings, 18, "نشانه مشخص ابزار instrumentation به نام Frida در کتابخانه native پیدا شد.");
                    }
                    if (containsAny(nativeText, "xposedbridge", "libsubstrate", "substratehook")) {
                        score += add(findings, 10, "نشانه چارچوب hook کردن فرایندها در کتابخانه native پیدا شد؛ کاربرد آن باید بررسی شود.");
                    }
                    if (containsAny(nativeText, "/system/bin/sh", "execve", "ptrace")
                            && containsAny(nativeText, "https://", "http://", "socket", "connect")) {
                        score += add(findings, 8, "ترکیب اجرای فرمان یا ردیابی فرایند با قابلیت ارتباط شبکه‌ای در کتابخانه native دیده شد.");
                    }
                }
                if (name.matches("classes([0-9]+)?\\.dex")) {
                    dexFiles++;
                    if (entry.getSize() > MAX_DEX_BYTES || scannedBytes >= MAX_DEX_BYTES) {
                        score += add(findings, 3, "بخشی از DEX به‌دلیل عبور از سقف اندازه بررسی نشد؛ نتیجه ناقص است.");
                        scanComplete = false;
                        continue;
                    }
                    byte[] bytes;
                    try (java.io.InputStream in = zip.getInputStream(entry)) {
                        bytes = readLimited(in, MAX_DEX_BYTES - scannedBytes);
                    }
                    scannedBytes += bytes.length;
                    if ((entry.getSize() >= 0 && bytes.length < entry.getSize()) || scannedBytes >= MAX_DEX_BYTES) {
                        score += add(findings, 3, "خواندن DEX به سقف اندازه رسید؛ بخشی از محتوای فایل بررسی نشد.");
                        scanComplete = false;
                    }
                    String strings = new String(bytes, StandardCharsets.ISO_8859_1);
                    String lower = strings.toLowerCase(Locale.ROOT);
                    if (containsAny(lower, "dalvik.system.dexclassloader", "dalvik.system.pathclassloader", "dalvik.system.inmemorydexclassloader")) score += add(findings, 10, "نشانه بارگذاری پویای DEX در حافظه یا از مسیر خارجی پیدا شد.");
                    if (containsAny(lower, "java.lang.runtime", "java.lang.processbuilder", "execve", "libcore.io.posix")) score += add(findings, 9, "نشانه اجرای فرمان یا دسترسی سطح پایین به فرایندهای سیستم در DEX پیدا شد.");
                    if (containsAny(lower, "smsmanager", "sendtextmessage") && containsAny(lower, "getmessagesfromintent", "content://sms")) score += add(findings, 9, "نشانه‌های مرتبط با ارسال و دسترسی برنامه‌ای به SMS هم‌زمان دیده شد.");
                    if (containsAny(lower, "devicepolicymanager", "locknow") && containsAny(lower, "boot_completed", "bootreceiver")) score += add(findings, 8, "نشانه ترکیب مدیریت دستگاه و ماندگاری پس از راه‌اندازی پیدا شد.");
                    if (containsAny(lower, "su -c", "busybox", "/system/bin/sh", "chmod 777", "mount -o rw")) score += add(findings, 7, "رشته‌های مرتبط با اجرای فرمان‌های سطح سیستم پیدا شد.");
                    if (containsAny(lower, "accessibilityservice", "onaccessibilityevent") && containsAny(lower, "getrootinactivewindow", "getsource", "performglobalaction")) score += add(findings, 9, "ترکیب APIهای Accessibility برای مشاهده یا تعامل با رابط برنامه‌ها پیدا شد.");
                    if (containsAny(lower, "android.telephony.telephonymanager", "getimei", "getdeviceid") && containsAny(lower, "http://", "https://", "socket")) score += add(findings, 6, "نشانه دسترسی به شناسه‌های تلفن همراه همراه با قابلیت ارتباط شبکه‌ای دیده شد.");
                    if (containsAny(lower, "android.content.clipboardmanager", "getprimaryclip") && containsAny(lower, "http://", "https://", "okhttp", "java.net.socket")) score += add(findings, 5, "نشانه خواندن Clipboard همراه با قابلیت ارسال داده از شبکه دیده شد.");
                    if (containsAny(lower, "http://") && containsAny(lower, "password", "passwd", "token", "authorization")) score += add(findings, 4, "رشته‌های HTTP همراه با واژه‌های حساس احراز هویت دیده شد؛ زمینه استفاده نیازمند بررسی است.");
                    // Correlated indicators reduce false positives compared with isolated API names.
                    if (containsAny(lower, "accessibilityservice", "onaccessibilityevent")
                            && containsAny(lower, "password", "passwd", "credential", "login")
                            && containsAny(lower, "system_alert_window", "TYPE_APPLICATION_OVERLAY", "draw_overlays")) {
                        score += add(findings, 16, "ترکیب Accessibility، واژه‌های اعتبارنامه و قابلیت نمایش Overlay دیده شد؛ احتمال فیشینگ یا سرقت ورودی باید بررسی شود.");
                    }
                    if (containsAny(lower, "contactscontract", "content://com.android.contacts", "content://sms")
                            && containsAny(lower, "okhttp", "httpurlconnection", "java.net.socket", "retrofit")
                            && containsAny(lower, "workmanager", "jobintentservice", "startforeground", "alarmmanager")) {
                        score += add(findings, 12, "ترکیب دسترسی به داده‌های ارتباطی، شبکه و اجرای پس‌زمینه دیده شد؛ احتمال خروج داده نیازمند بررسی است.");
                    }
                    if (containsAny(lower, "dexclassloader", "inmemorydexclassloader")
                            && containsAny(lower, "javax.crypto.cipher", "aes/gcm", "base64.decode", "android.util.base64")
                            && containsAny(lower, "assets/", "getcacheddir", "getfilesdir")) {
                        score += add(findings, 13, "ترکیب بارگذاری کد پویا، رمزگشایی و ذخیره‌سازی محلی دیده شد؛ احتمال بارگذاری پنهان کد بررسی شود.");
                    }
                    if (containsAny(lower, "encrypt", "cipher.getinstance", "aes/gcm", "aes/cbc")
                            && containsAny(lower, "delete", "deletefile", "deleteall", "wipe")
                            && containsAny(lower, "externalstorage", "environment.getexternalstoragedirectory", "mediastore")) {
                        score += add(findings, 14, "ترکیب عملیات رمزنگاری، حذف فایل و دسترسی به فضای ذخیره‌سازی دیده شد؛ کاربرد پشتیبان‌گیری یا رمزگذاری مشروع را نیز بررسی کنید.");
                    }
                    if (containsAny(lower, "getdeviceid", "getimei", "android_id", "advertising_id")
                            && containsAny(lower, "https://", "http://", "socket")
                            && containsAny(lower, "background", "workmanager", "jobservice", "startforeground")) {
                        score += add(findings, 8, "ترکیب شناسه دستگاه، ارتباط شبکه و اجرای پس‌زمینه دیده شد؛ هدف جمع‌آوری داده باید بررسی شود.");
                    }
                    if (containsAny(lower, "com.android.vending.billing", "google.android.finsky")) {
                        // Common legitimate billing strings; intentionally not a finding.
                    }
                }
            }
        }
        if (dexFiles == 0) score += add(findings, 4, "فایل DEX استاندارد در APK پیدا نشد؛ قالب فایل باید بررسی شود.");
        score = Math.min(100, score);
        if (!scanComplete) score = Math.min(100, score + 5);
        String verdict = score >= 40 ? "ریسک بالا — نیازمند بررسی تخصصی"
                : score >= 20 ? "مشکوک — بررسی بیشتر توصیه می‌شود"
                : score > 0 ? "چند نشانه محدود — نتیجه قطعی نیست"
                : "نشانه شناخته‌شده‌ای پیدا نشد — سالم‌بودن تضمین نمی‌شود";
        if (!scanComplete) verdict += " (اسکن ناقص)";
        return new Result(score, verdict, findings, hash);
    }

    private static boolean hasValidElfHeader(byte[] b) {
        if (b == null || b.length < 52 || b[0] != 0x7f || b[1] != 'E' || b[2] != 'L' || b[3] != 'F') return false;
        int elfClass = b[4] & 0xff;
        int data = b[5] & 0xff;
        if ((elfClass != 1 && elfClass != 2) || (data != 1 && data != 2) || (b[6] & 0xff) != 1) return false;
        if (elfClass == 2 && b.length < 64) return false;
        int machine = data == 1 ? ((b[19] & 0xff) << 8) | (b[18] & 0xff)
                : ((b[18] & 0xff) << 8) | (b[19] & 0xff);
        // Common Android/Linux ELF machine IDs: x86, ARM, x86_64, AArch64, RISC-V.
        return machine == 3 || machine == 40 || machine == 62 || machine == 183 || machine == 243;
    }

    private static boolean has(PackageInfo p, String permission) {
        if (p.requestedPermissions == null) return false;
        for (String x : p.requestedPermissions) if (permission.equals(x)) return true;
        return false;
    }
    private static int add(List<String> list, int points, String finding) {
        if (list.contains(finding) || list.size() >= MAX_FINDINGS) return 0;
        list.add(finding);
        return points;
    }
    private static boolean containsAny(String s, String... values) {
        for (String v : values) if (s.contains(v)) return true;
        return false;
    }
    private static String safeName(String s) { return s.length() > 90 ? s.substring(0, 87) + "..." : s; }
    private static byte[] readLimited(java.io.InputStream in, int limit) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int n;
        while ((n = in.read(buffer)) != -1 && out.size() < limit) {
            int keep = Math.min(n, limit - out.size());
            out.write(buffer, 0, keep);
        }
        return out.toByteArray();
    }
    private static String sha256(File f) throws Exception {
        MessageDigest d = MessageDigest.getInstance("SHA-256");
        try (FileInputStream in = new FileInputStream(f)) {
            byte[] b = new byte[32768]; int n;
            while ((n = in.read(b)) != -1) d.update(b, 0, n);
        }
        StringBuilder out = new StringBuilder();
        for (byte b : d.digest()) out.append(String.format(Locale.US, "%02x", b & 255));
        return out.toString();
    }
}
