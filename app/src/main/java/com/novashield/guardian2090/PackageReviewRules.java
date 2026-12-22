package com.novashield.guardian2090;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** User labels for installed packages. Allow rules never suppress known-hash detections. */
public final class PackageReviewRules {
    private static final String PREFS = "novashield_package_review";
    private PackageReviewRules() {}

    public static boolean save(Context context, String rawJson) {
        if (rawJson == null || rawJson.length() > 24000) return false;
        try {
            JSONObject root = new JSONObject(rawJson);
            Set<String> allow = parse(root.optJSONArray("allow"));
            Set<String> deny = parse(root.optJSONArray("deny"));
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    .putStringSet("allow", allow).putStringSet("deny", deny).apply();
            OpsEventStore.record(context, "package_review_rules_updated", "allow=" + allow.size() + ", deny=" + deny.size());
            return true;
        } catch (Exception e) { return false; }
    }

    private static Set<String> parse(JSONArray array) {
        Set<String> out = new HashSet<>();
        if (array == null) return out;
        for (int i = 0; i < array.length() && out.size() < 200; i++) {
            String value = array.optString(i, "").trim();
            if (value.matches("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+") && value.length() <= 255) out.add(value);
        }
        return out;
    }

    public static boolean isAllowed(Context context, String packageName) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getStringSet("allow", Collections.emptySet()).contains(packageName);
    }

    public static boolean isDenied(Context context, String packageName) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getStringSet("deny", Collections.emptySet()).contains(packageName);
    }

    public static String summary(Context context) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        return "allow=" + p.getStringSet("allow", Collections.emptySet()).size()
                + ", deny=" + p.getStringSet("deny", Collections.emptySet()).size();
    }
}
