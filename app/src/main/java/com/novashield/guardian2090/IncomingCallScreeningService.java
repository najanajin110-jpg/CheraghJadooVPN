package com.novashield.guardian2090;

import android.net.Uri;
import android.os.Build;
import android.telecom.Call;
import android.telecom.CallScreeningService;

/** User-selected Android incoming-call screening role. No call audio or conversation content is accessed. */
public class IncomingCallScreeningService extends CallScreeningService {
    @Override public void onScreenCall(Call.Details details) {
        if (details == null) return;
        String number = "";
        try {
            Uri handle = details.getHandle();
            if (handle != null) number = handle.getSchemeSpecificPart();
        } catch (Exception ignored) {}
        String masked = mask(number);
        boolean blocked = isLocallyBlocked(number);
        boolean trusted = !blocked && isLocallyTrusted(number);
        String detail = blocked
                ? "شماره " + masked + " توسط خود کاربر مسدود شده است؛ تماس رد شد."
                : trusted
                    ? "شماره " + masked + " را خود کاربر به‌عنوان مورد اعتماد علامت‌گذاری کرده است. این فقط اعتماد شخصی محلی است."
                    : number == null || number.trim().isEmpty()
                        ? "تماس ورودی با شماره پنهان؛ هویت تماس‌گیرنده تأیید نشد."
                        : "تماس ورودی از شماره " + masked + "؛ در فهرست محلی اعتماد یا مسدودسازی نیست. هویت و اعتبار جهانی تأیید نشده است.";
        String level = blocked ? "malicious" : trusted ? "safe" : "unknown";
        String title = blocked ? "NovaShield: شماره مسدودشده" : trusted ? "NovaShield: تماس از شماره مورد اعتماد" : "NovaShield: تماس از شماره تأییدنشده";
        SecurityEventStore.record(this, "incoming_call", title, detail, level, true);
        CallResponse response = new CallResponse.Builder()
                .setDisallowCall(blocked)
                .setRejectCall(blocked)
                .setSkipCallLog(false)
                .setSkipNotification(false)
                .build();
        respondToCall(details, response);
    }

    private boolean isLocallyBlocked(String number) {
        if (number == null) return false;
        String normalized = number.replaceAll("\\D", "");
        if (normalized.length() < 7 || normalized.length() > 15) return false;
        java.util.Set<String> blocked = getSharedPreferences("novashield_phone_reputation", MODE_PRIVATE)
                .getStringSet("blocked_numbers", java.util.Collections.emptySet());
        return blocked != null && blocked.contains(normalized);
    }

    private boolean isLocallyTrusted(String number) {
        if (number == null) return false;
        String normalized = number.replaceAll("\\D", "");
        if (normalized.length() < 7 || normalized.length() > 15) return false;
        java.util.Set<String> trusted = getSharedPreferences("novashield_phone_reputation", MODE_PRIVATE)
                .getStringSet("trusted_numbers", java.util.Collections.emptySet());
        return trusted != null && trusted.contains(normalized);
    }

    private static String mask(String number) {
        if (number == null) return "نامشخص";
        String digits = number.replaceAll("\\D", "");
        return digits.length() <= 4 ? "••••" : "••••" + digits.substring(digits.length() - 4);
    }
}
