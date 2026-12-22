package com.novashield.guardian2090;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;

/** Small bounded local event journal for operations summaries. */
public final class OpsEventStore {
    private static final String PREFS = "novashield_ops_events";
    private static final int LIMIT = 300;
    private OpsEventStore() {}

    public static synchronized void record(Context context, String type, String detail) {
        try {
            SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            JSONArray old = new JSONArray(p.getString("items", "[]"));
            JSONArray next = new JSONArray();
            JSONObject item = new JSONObject();
            item.put("at", System.currentTimeMillis());
            item.put("type", type == null ? "event" : type.substring(0, Math.min(50, type.length())));
            item.put("detail", detail == null ? "" : detail.substring(0, Math.min(240, detail.length())));
            next.put(item);
            for (int i = 0; i < old.length() && next.length() < LIMIT; i++) {
                JSONObject previous = old.optJSONObject(i);
                if (previous != null) next.put(previous);
            }
            p.edit().putString("items", next.toString()).apply();
        } catch (Exception ignored) { }
    }

    public static JSONArray list(Context context) {
        try { return new JSONArray(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("items", "[]")); }
        catch (Exception e) { return new JSONArray(); }
    }
}
