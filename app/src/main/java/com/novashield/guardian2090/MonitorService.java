package com.novashield.guardian2090;

import android.app.*;
import android.content.*;
import android.net.*;
import android.os.*;
import android.content.pm.ServiceInfo;
import java.util.concurrent.Executor;

/** User-started, visible foreground observer for connectivity and Android thermal status. */
public final class MonitorService extends Service {
    private static final String CHANNEL = "novashield_monitor";
    private static final int NOTIFICATION_ID = 2091;
    private ConnectivityManager connectivity;
    private ConnectivityManager.NetworkCallback callback;
    private PowerManager powerManager;
    private PowerManager.OnThermalStatusChangedListener thermalListener;
    private BroadcastReceiver batteryReceiver;
    private boolean registered;
    private String networkState = "در حال بررسی شبکه";
    private String thermalState = "وضعیت حرارتی در حال بررسی";
    private String batteryState = "دمای باتری در دسترس نیست";
    private String lastLoggedNetworkState = "";
    private String lastLoggedThermalState = "";

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        ensureChannel();
        Notification initial = buildNotification("پایش امنیتی فعال است");
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(NOTIFICATION_ID, initial, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            } else {
                startForeground(NOTIFICATION_ID, initial);
            }
        } catch (RuntimeException e) {
            stopSelf(startId);
            return START_NOT_STICKY;
        }
        if (registered) return START_STICKY;
        connectivity = (ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);
        powerManager = (PowerManager)getSystemService(POWER_SERVICE);
        if (connectivity == null) { stopSelf(startId); return START_NOT_STICKY; }
        updateNetworkState();
        callback = new ConnectivityManager.NetworkCallback() {
            @Override public void onAvailable(Network n) { updateNetworkState(); }
            @Override public void onLost(Network n) { updateNetworkState(); }
            @Override public void onCapabilitiesChanged(Network n, NetworkCapabilities c) { updateNetworkState(); }
        };
        try {
            if (Build.VERSION.SDK_INT >= 24) connectivity.registerDefaultNetworkCallback(callback);
            else connectivity.registerNetworkCallback(new NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(), callback);
            registerBatteryObserver();
            registerThermalObserver();
            registered = true;
            updateNotification();
        } catch (RuntimeException e) {
            stopSelf(startId);
            return START_NOT_STICKY;
        }
        return START_STICKY;
    }

    private void updateNetworkState() {
        try {
            Network n = connectivity == null ? null : connectivity.getActiveNetwork();
            NetworkCapabilities c = n == null || connectivity == null ? null : connectivity.getNetworkCapabilities(n);
            networkState = c == null ? "بدون اتصال اینترنت" :
                c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ? "Wi-Fi متصل" :
                c.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ? "داده همراه متصل" : "شبکه متصل";
        } catch (RuntimeException e) { networkState = "وضعیت شبکه در دسترس نیست"; }
        if (!networkState.equals(lastLoggedNetworkState)) {
            lastLoggedNetworkState = networkState;
            recordLocalMonitorEvent("monitor_network", "تغییر وضعیت اتصال", networkState);
        }
        updateNotification();
    }

    private void registerThermalObserver() {
        if (Build.VERSION.SDK_INT < 29 || powerManager == null) {
            thermalState = "پایش حرارتی API از Android 10 پشتیبانی می‌شود";
            return;
        }
        thermalListener = status -> {
            String[] levels = {"عادی", "خفیف", "متوسط", "شدید", "بحرانی", "اضطراری", "خاموشی"};
            thermalState = "وضعیت حرارتی: " + levels[Math.max(0, Math.min(status, levels.length - 1))];
            if (!thermalState.equals(lastLoggedThermalState)) {
                lastLoggedThermalState = thermalState;
                recordLocalMonitorEvent("monitor_thermal", "تغییر وضعیت حرارتی دستگاه", thermalState);
            }
            updateNotification();
        };
        try {
            powerManager.addThermalStatusListener(thermalListener);
            thermalListener.onThermalStatusChanged(powerManager.getCurrentThermalStatus());
        } catch (RuntimeException ignored) { thermalState = "خواندن وضعیت حرارتی ممکن نشد"; }
    }

    private void registerBatteryObserver() {
        batteryReceiver = new BroadcastReceiver() {
            @Override public void onReceive(Context context, Intent intent) {
                if (intent != null && intent.hasExtra("temperature")) {
                    float c = intent.getIntExtra("temperature", -1) / 10.0f;
                    batteryState = c >= 0 ? String.format(java.util.Locale.US, "دمای باتری: %.1f°C", c) : "دمای باتری در دسترس نیست";
                    updateNotification();
                }
            }
        };
        try { registerReceiver(batteryReceiver, new IntentFilter(Intent.ACTION_BATTERY_CHANGED)); }
        catch (RuntimeException ignored) {}
    }

    /** Records only device-level connectivity/thermal state changes; no traffic, app content or identifiers. */
    private void recordLocalMonitorEvent(String source, String title, String detail) {
        try {
            android.content.SharedPreferences prefs = getSharedPreferences("novashield_alerts", MODE_PRIVATE);
            org.json.JSONArray old = new org.json.JSONArray(prefs.getString("items", "[]"));
            org.json.JSONArray next = new org.json.JSONArray();
            org.json.JSONObject item = new org.json.JSONObject();
            long now = System.currentTimeMillis();
            item.put("id", now);
            item.put("source", source);
            item.put("package", "");
            item.put("app", "پایش دستگاه");
            item.put("title", title);
            item.put("reasons", detail);
            item.put("level", "info");
            item.put("score", 0);
            item.put("time", now);
            next.put(item);
            for (int i = 0; i < old.length() && next.length() < 50; i++) {
                org.json.JSONObject previous = old.optJSONObject(i);
                if (previous != null) next.put(previous);
            }
            prefs.edit().putString("items", next.toString()).apply();
        } catch (Exception ignored) {}
    }

    private void ensureChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel c = new NotificationChannel(CHANNEL, "پایش NovaShield", NotificationManager.IMPORTANCE_LOW);
            c.setDescription("پایش آشکار وضعیت شبکه و حرارت دستگاه با درخواست کاربر");
            ((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(c);
        }
    }

    private Notification buildNotification(String detail) {
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
        return b.setContentTitle("NovaShield 2090")
            .setContentText(detail)
            .setStyle(new Notification.BigTextStyle().bigText(detail + "\\n" + networkState + "\\n" + thermalState + "\\n" + batteryState))
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build();
    }

    private void updateNotification() {
        NotificationManager nm = (NotificationManager)getSystemService(NOTIFICATION_SERVICE);
        if (nm != null) nm.notify(NOTIFICATION_ID, buildNotification("پایش امنیتی پس‌زمینه فعال است"));
    }

    @Override public void onDestroy() {
        if (registered && connectivity != null && callback != null) {
            try { connectivity.unregisterNetworkCallback(callback); } catch (RuntimeException ignored) {}
        }
        if (Build.VERSION.SDK_INT >= 29 && powerManager != null && thermalListener != null) {
            try { powerManager.removeThermalStatusListener(thermalListener); } catch (RuntimeException ignored) {}
        }
        if (batteryReceiver != null) {
            try { unregisterReceiver(batteryReceiver); } catch (RuntimeException ignored) {}
        }
        registered = false;
        stopForeground(true);
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}