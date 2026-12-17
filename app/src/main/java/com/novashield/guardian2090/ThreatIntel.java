package com.novashield.guardian2090;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** Authenticated abuse.ch threat-intelligence feed client. Keys are supplied by the user and never hard-coded. */
public final class ThreatIntel {
    private static final String PREFS = "novashield_intel";
    private static final String HASHES = "malware_sha256";
    private static final String DOMAINS = "urlhaus_domains";
    private static final int CONNECT_TIMEOUT_MS = 12000;
    private static final int READ_TIMEOUT_MS = 20000;
    // Recent feeds are time-bounded; expired indicators must never be treated as current.
    private static final long HASH_FEED_MAX_AGE_MS = 14L * 24L * 60L * 60L * 1000L;
    private static final long DOMAIN_FEED_MAX_AGE_MS = 48L * 60L * 60L * 1000L;
    private ThreatIntel() {}

    public static final class UpdateResult {
        public final int count;
        public final String message;
        UpdateResult(int count, String message) { this.count = count; this.message = message; }
    }

    public static UpdateResult refreshMalwareBazaar(Context context, String authKey) throws Exception {
        if (authKey == null || authKey.trim().isEmpty()) throw new IllegalArgumentException("کلید MalwareBazaar وارد نشده است.");
        Set<String> hashes = new HashSet<>();
        int labelled = 0;
        // MalwareBazaar's recent_detections endpoint returns labelled malware detections from the recent window.
        byte[] detections = postForm("https://mb-api.abuse.ch/api/v1/", "query=recent_detections&hours=168", authKey.trim());
        JSONObject recentRoot = new JSONObject(new String(detections, StandardCharsets.UTF_8));
        String recentStatus = recentRoot.optString("query_status", "");
        if ("ok".equalsIgnoreCase(recentStatus)) {
            JSONArray recentData = recentRoot.optJSONArray("data");
            if (recentData != null) for (int i = 0; i < recentData.length(); i++) {
                JSONObject item = recentData.optJSONObject(i);
                String hash = item == null ? "" : item.optString("sha256_hash", "");
                if (hash.matches("(?i)[0-9a-f]{64}")) { hashes.add(hash.toLowerCase(Locale.ROOT)); labelled++; }
            }
        } else if (!"no_results".equalsIgnoreCase(recentStatus)) {
            throw new IllegalStateException("پاسخ recent_detections: " + recentStatus);
        }
        // Add the latest 100 additions as a second, complementary feed.
        byte[] response = postForm("https://mb-api.abuse.ch/api/v1/", "query=get_recent&selector=100", authKey.trim());
        JSONObject root = new JSONObject(new String(response, StandardCharsets.UTF_8));
        String status = root.optString("query_status", "");
        if (!"ok".equalsIgnoreCase(status) && !"no_results".equalsIgnoreCase(status)) throw new IllegalStateException("پاسخ get_recent: " + status);
        JSONArray data = root.optJSONArray("data");
        if (data != null) for (int i = 0; i < data.length(); i++) {
            JSONObject item = data.optJSONObject(i);
            String hash = item == null ? "" : item.optString("sha256_hash", "");
            if (hash.matches("(?i)[0-9a-f]{64}")) hashes.add(hash.toLowerCase(Locale.ROOT));
        }
        // A valid no_results response is an empty snapshot, not a refresh failure.
        // Replacing stale data prevents old indicators from being silently revived.
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        // Replace the previous feed snapshot: merging would silently refresh expired indicators.
        // Exact direct lookups are stored separately with their own timestamps below.
        prefs.edit().putStringSet(HASHES, new java.util.LinkedHashSet<>(hashes))
                .putLong("hashes_updated", System.currentTimeMillis())
                .putInt("hashes_last_batch", hashes.size()).putInt("hashes_labelled_batch", labelled).apply();
        return new UpdateResult(hashes.size(), "فهرست ترکیبی شامل " + labelled + " تشخیص برچسب‌خورده در بازه ۷ روزه و آخرین افزوده‌ها دریافت شد.");
    }

    public static UpdateResult refreshUrlhaus(Context context, String authKey) throws Exception {
        if (authKey == null || authKey.trim().isEmpty()) throw new IllegalArgumentException("کلید URLhaus وارد نشده است.");
        String key = URLEncoder.encode(authKey.trim(), "UTF-8");
        URL url = new URL("https://urlhaus-api.abuse.ch/v2/files/exports/" + key + "/hostfile.txt");
        HttpURLConnection c = (HttpURLConnection) url.openConnection();
        c.setConnectTimeout(CONNECT_TIMEOUT_MS);
        c.setReadTimeout(READ_TIMEOUT_MS);
        c.setRequestMethod("GET");
        c.setRequestProperty("Accept", "text/plain");
        c.setRequestProperty("User-Agent", "NovaShield2090/2.6");
        try {
            int code = c.getResponseCode();
            InputStream stream = code >= 200 && code < 300 ? c.getInputStream() : c.getErrorStream();
            String body = readText(stream, 6 * 1024 * 1024);
            if (code < 200 || code >= 300) throw new IllegalStateException("URLhaus HTTP " + code + ": " + safeError(body));
            Set<String> domains = new HashSet<>();
            for (String line : body.split("\\r?\\n")) {
                String s = line.trim();
                if (s.isEmpty() || s.startsWith("#") || s.startsWith("!")) continue;
                String[] parts = s.split("\\s+");
                String candidate = parts.length > 1 && (parts[0].equals("0.0.0.0") || parts[0].equals("127.0.0.1") || parts[0].equals("::1")) ? parts[1] : parts[0];
                candidate = candidate.toLowerCase(Locale.ROOT);
                if (candidate.startsWith("www.")) candidate = candidate.substring(4);
                if (candidate.length() <= 253 && candidate.matches("(?i)(?=.{1,253}$)(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\\.)+[a-z]{2,63}")) {
                    domains.add(candidate);
                    if (domains.size() >= 100000) break;
                }
            }
            if (domains.isEmpty()) throw new IllegalStateException("فهرست دامنه معتبر از URLhaus دریافت نشد.");
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    .putStringSet(DOMAINS, domains).putLong("domains_updated", System.currentTimeMillis()).apply();
            return new UpdateResult(domains.size(), "فهرست دامنه‌های توزیع بدافزار URLhaus به‌روزرسانی شد.");
        } finally { c.disconnect(); }
    }

    /** Query the full MalwareBazaar hash index for one exact file hash (not only the cached recent feed). */
    public static String lookupMalwareHash(Context context, String authKey, String sha256) throws Exception {
        if (authKey == null || authKey.trim().isEmpty()) throw new IllegalArgumentException("کلید MalwareBazaar تنظیم نشده است.");
        if (sha256 == null || !sha256.matches("(?i)[0-9a-f]{64}")) throw new IllegalArgumentException("SHA-256 معتبر نیست.");
        byte[] response = postForm("https://mb-api.abuse.ch/api/v1/", "query=get_info&hash=" + sha256.toLowerCase(Locale.ROOT), authKey.trim());
        JSONObject root = new JSONObject(new String(response, StandardCharsets.UTF_8));
        String status = root.optString("query_status", "");
        if ("hash_not_found".equalsIgnoreCase(status) || "no_result".equalsIgnoreCase(status)) {
            return "در جست‌وجوی مستقیم MalwareBazaar تطابقی برای این SHA-256 ثبت نشده است؛ این نتیجه سالم‌بودن فایل را ثابت نمی‌کند.";
        }
        if (!"ok".equalsIgnoreCase(status)) throw new IllegalStateException("پاسخ MalwareBazaar: " + status);
        JSONArray data = root.optJSONArray("data");
        JSONObject item = data == null || data.length() == 0 ? null : data.optJSONObject(0);
        if (item == null) throw new IllegalStateException("گزارش معتبر برای هش دریافت نشد.");
        String returnedHash = item.optString("sha256_hash", "").toLowerCase(Locale.ROOT);
        if (!sha256.equalsIgnoreCase(returnedHash)) throw new IllegalStateException("هش پاسخ سرور با فایل درخواستی مطابقت ندارد؛ نتیجه رد شد.");
        String family = item.optString("signature", "نامشخص");
        String fileType = item.optString("file_type", "نامشخص");
        String firstSeen = item.optString("first_seen", "نامشخص");
        String tags = item.optJSONArray("tags") == null ? "" : item.optJSONArray("tags").toString();
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String normalizedHash = sha256.toLowerCase(Locale.ROOT);
        prefs.edit()
                .putString("lookup_" + normalizedHash, family + "|" + fileType + "|" + firstSeen)
                .putLong("lookup_time_" + normalizedHash, System.currentTimeMillis())
                .apply();
        return "هش دقیق در MalwareBazaar پیدا شد.\nخانواده/امضا: " + family + "\nنوع فایل: " + fileType
                + "\nاولین مشاهده: " + firstSeen + (tags.isEmpty() ? "" : "\nبرچسب‌ها: " + tags)
                + "\nاین تطبیق دقیق، هشدار قوی درباره فایل است؛ فایل را اجرا نکن.";
    }

    public static boolean isKnownMalwareHash(Context context, String sha256) {
        if (sha256 == null || !sha256.matches("(?i)[0-9a-f]{64}")) return false;
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String normalizedHash = sha256.toLowerCase(Locale.ROOT);
        if (isFresh(prefs.getLong("lookup_time_" + normalizedHash, 0L), HASH_FEED_MAX_AGE_MS)) return true;
        if (!isFresh(prefs.getLong("hashes_updated", 0L), HASH_FEED_MAX_AGE_MS)) return false;
        Set<String> hashes = prefs.getStringSet(HASHES, java.util.Collections.emptySet());
        return hashes != null && hashes.contains(normalizedHash);
    }

    public static Set<String> getThreatDomains(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (!isFresh(prefs.getLong("domains_updated", 0L), DOMAIN_FEED_MAX_AGE_MS)) return new HashSet<>();
        Set<String> domains = prefs.getStringSet(DOMAINS, java.util.Collections.emptySet());
        return domains == null ? new HashSet<>() : new HashSet<>(domains);
    }

    public static int getHashCount(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (!isFresh(prefs.getLong("hashes_updated", 0L), HASH_FEED_MAX_AGE_MS)) return 0;
        Set<String> hashes = prefs.getStringSet(HASHES, java.util.Collections.emptySet());
        return hashes == null ? 0 : hashes.size();
    }

    public static int getDomainCount(Context context) { return getThreatDomains(context).size(); }

    private static boolean isFresh(long updatedAt, long maxAge) {
        long now = System.currentTimeMillis();
        return updatedAt > 0L && updatedAt <= now && now - updatedAt <= maxAge;
    }

    private static byte[] postForm(String endpoint, String form, String authKey) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(endpoint).openConnection();
        c.setConnectTimeout(CONNECT_TIMEOUT_MS);
        c.setReadTimeout(READ_TIMEOUT_MS);
        c.setRequestMethod("POST");
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
        c.setRequestProperty("Auth-Key", authKey);
        c.setRequestProperty("Accept", "application/json");
        c.setRequestProperty("User-Agent", "NovaShield2090/2.6");
        try {
            try (OutputStream out = c.getOutputStream()) { out.write(form.getBytes(StandardCharsets.UTF_8)); }
            int code = c.getResponseCode();
            InputStream stream = code >= 200 && code < 300 ? c.getInputStream() : c.getErrorStream();
            String body = readText(stream, 2 * 1024 * 1024);
            if (code < 200 || code >= 300) throw new IllegalStateException("MalwareBazaar HTTP " + code + ": " + safeError(body));
            return body.getBytes(StandardCharsets.UTF_8);
        } finally { c.disconnect(); }
    }

    private static String readText(InputStream in, int maxBytes) throws Exception {
        if (in == null) return "";
        try (InputStream stream = in; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int n, total = 0;
            while ((n = stream.read(buffer)) != -1) {
                total += n;
                if (total > maxBytes) throw new IllegalStateException("پاسخ سرور بیش از حد بزرگ است.");
                out.write(buffer, 0, n);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    private static String safeError(String body) {
        if (body == null || body.isEmpty()) return "پاسخ خطای خالی";
        return body.length() > 180 ? body.substring(0, 180) : body;
    }
}
