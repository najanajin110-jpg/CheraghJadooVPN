package com.novashield.guardian2090;

import android.content.Context;
import android.net.Uri;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.UUID;

/**
 * User-selected APK quarantine. Copies into app-private storage; it does not
 * claim to disable, uninstall, or remove the source app/file.
 */
public final class QuarantineStore {
    private static final long MAX_BYTES = 256L * 1024L * 1024L;
    private static final String PREFS = "novashield_quarantine";
    private static final String ITEMS = "items";
    private QuarantineStore() {}

    public static JSONObject quarantine(Context context, Uri source) throws Exception {
        File dir = new File(context.getFilesDir(), "quarantine");
        if (!dir.exists() && !dir.mkdirs()) throw new IllegalStateException("ساخت پوشه قرنطینه ممکن نشد.");
        String id = UUID.randomUUID().toString();
        File target = new File(dir, id + ".bin");
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        long total = 0;
        try (InputStream in = context.getContentResolver().openInputStream(source);
             FileOutputStream out = new FileOutputStream(target)) {
            if (in == null) throw new IllegalStateException("خواندن فایل انتخاب‌شده ممکن نشد.");
            byte[] buffer = new byte[32768];
            int n;
            while ((n = in.read(buffer)) != -1) {
                total += n;
                if (total > MAX_BYTES) throw new IllegalArgumentException("اندازه فایل از سقف ۲۵۶ مگابایت بیشتر است.");
                digest.update(buffer, 0, n);
                out.write(buffer, 0, n);
            }
            out.getFD().sync();
        } catch (Exception e) {
            // A partial copy is never retained as a quarantine item.
            //noinspection ResultOfMethodCallIgnored
            target.delete();
            throw e;
        }
        StringBuilder hash = new StringBuilder();
        for (byte b : digest.digest()) hash.append(String.format(java.util.Locale.US, "%02x", b & 255));
        JSONObject item = new JSONObject();
        item.put("id", id);
        item.put("name", safeName(source));
        item.put("size", total);
        item.put("sha256", hash.toString());
        item.put("createdAt", System.currentTimeMillis());
        JSONArray old = getItems(context);
        JSONArray next = new JSONArray();
        next.put(item);
        for (int i = 0; i < old.length() && next.length() < 100; i++) {
            JSONObject previous = old.optJSONObject(i);
            if (previous != null) next.put(previous);
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(ITEMS, next.toString()).apply();
        return item;
    }

    public static JSONArray list(Context context) {
        return getItems(context);
    }

    public static boolean delete(Context context, String id) throws Exception {
        if (id == null || !id.matches("[a-f0-9-]{36}")) return false;
        File target = new File(new File(context.getFilesDir(), "quarantine"), id + ".bin");
        JSONArray old = getItems(context);
        JSONArray next = new JSONArray();
        boolean found = false;
        for (int i = 0; i < old.length(); i++) {
            JSONObject item = old.optJSONObject(i);
            if (item == null) continue;
            if (id.equals(item.optString("id"))) found = true;
            else next.put(item);
        }
        if (!found || !target.isFile()) return false;
        if (!target.delete()) return false;
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(ITEMS, next.toString()).apply();
        return true;
    }

    private static JSONArray getItems(Context context) {
        try {
            return new JSONArray(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .getString(ITEMS, "[]"));
        } catch (Exception ignored) {
            return new JSONArray();
        }
    }

    private static String safeName(Uri uri) {
        String value = uri == null ? "selected-file" : uri.getLastPathSegment();
        if (value == null || value.trim().isEmpty()) value = "selected-file";
        value = value.replaceAll("[^A-Za-z0-9._-]", "_");
        return value.length() > 100 ? value.substring(value.length() - 100) : value;
    }
}
