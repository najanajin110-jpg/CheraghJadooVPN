package com.novashield.guardian2090;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.app.PendingIntent;
import android.content.pm.PackageManager;
import android.os.Build;
import org.json.JSONArray;
import org.json.JSONObject;

/** Stores minimal local security-event metadata; message bodies and call audio are never persisted. */
public final class SecurityEventStore {
    private static final String CHANNEL = "novashield_communications";
    private SecurityEventStore() {}


    /** Stores a bounded install/update screening event with package metadata only. */
    public static void recordPackageScreening(Context context, String packageName, String appName,
            String action, int score, boolean knownMalware, boolean incomplete,
            int scannedFiles, java.util.List<String> findings) {
        long now = System.currentTimeMillis();
        try {
            android.content.SharedPreferences prefs = context.getSharedPreferences("novashield_alerts", Context.MODE_PRIVATE);
            JSONArray old = new JSONArray(prefs.getString("items", "[]"));
            JSONArray next = new JSONArray();
            JSONObject item = new JSONObject();
            item.put("id", now);
            item.put("source", "package_install_screening");
            item.put("package", packageName == null ? "" : packageName);
            item.put("app", appName == null ? packageName : appName);
            item.put("title", "غربالگری " + action + " برنامه");
            item.put("reasons", knownMalware ? "هش SHA-256 با نمونه ثبت‌شده در فهرست تهدید تطبیق دارد." : (score >= 20 ? "چند نشانه ایستای مشکوک شناسایی شد." : "در قواعد بررسی‌شده نشانه پرامتیازی ثبت نشد."));
            item.put("score", score);
            item.put("level", knownMalware ? "malicious" : score >= 20 || incomplete ? "review" : "info");
            item.put("knownMalware", knownMalware);
            item.put("incomplete", incomplete);
            item.put("scannedFiles", scannedFiles);
            item.put("findings", new JSONArray(findings == null ? java.util.Collections.emptyList() : findings));
            item.put("time", now);
            next.put(item);
            for (int i = 0; i < old.length() && next.length() < 50; i++) {
                JSONObject previous = old.optJSONObject(i);
                if (previous != null) next.put(previous);
            }
            prefs.edit().putString("items", next.toString()).apply();
        } catch (Exception ignored) {}
    }

    public static void record(Context context, String source, String title, String detail,
                              String level, boolean notify) {
        long now = System.currentTimeMillis();
        try {
            android.content.SharedPreferences prefs = context.getSharedPreferences("novashield_alerts", Context.MODE_PRIVATE);
            JSONArray old = new JSONArray(prefs.getString("items", "[]"));
            JSONArray next = new JSONArray();
            JSONObject item = new JSONObject();
            item.put("id", now);
            item.put("source", source);
            item.put("package", source);
            item.put("app", source.equals("sms_incoming") ? "پیامک ورودی" : "پایش تماس ورودی");
            item.put("title", title == null ? "رویداد ارتباطی" : title);
            item.put("reasons", detail == null ? "" : detail);
            item.put("score", "malicious".equals(level) ? 100 : "review".equals(level) ? 30 : 0);
            item.put("level", level);
            item.put("time", now);
            next.put(item);
            for (int i = 0; i < old.length() && i < 49; i++) next.put(old.getJSONObject(i));
            prefs.edit().putString("items", next.toString()).apply();
        } catch (Exception ignored) {}

        if (!notify || (Build.VERSION.SDK_INT >= 33 &&
                context.checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED)) return;
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(CHANNEL, "هشدارهای پیام و تماس NovaShield", NotificationManager.IMPORTANCE_HIGH);
            channel.setDescription("هشدارهای محلی درباره رویدادهای ارتباطی");
            nm.createNotificationChannel(channel);
        }
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(context, CHANNEL) : new Notification.Builder(context);
        Intent open = new Intent(context, MainActivity.class)
                .putExtra("open_security_alerts", true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent tap = PendingIntent.getActivity(context, (int)(now & 0x7fffffff), open,
                PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0));
        int alertColor = "malicious".equals(level) ? android.graphics.Color.rgb(255, 80, 110)
                : "safe".equals(level) ? android.graphics.Color.rgb(55, 220, 150)
                : android.graphics.Color.rgb(245, 190, 70);
        builder.setSmallIcon(android.R.drawable.ic_dialog_alert)
                .setColor(alertColor)
                .setCategory("incoming_call".equals(source) ? Notification.CATEGORY_CALL : Notification.CATEGORY_MESSAGE)
                .setContentTitle(title == null ? "NovaShield: رویداد ارتباطی" : title)
                .setContentText(detail == null ? "" : detail)
                .setStyle(new Notification.BigTextStyle().bigText(detail == null ? "" : detail))
                .setContentIntent(tap)
                .setAutoCancel(true);
        nm.notify((int)(now & 0x7fffffff), builder.build());
    }
}
