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
        String detail = blocked
                ? "شماره " + masked + " قبلاً توسط خود کاربر در فهرست مسدودسازی محلی ثبت شده است؛ تماس رد شد."
                : number == null || number.trim().isEmpty()
                    ? "تماس ورودی با شماره پنهان یا شناسهٔ در دسترس‌نبودن؛ هویت تماس‌گیرنده تأیید نشد."
                    : "تماس ورودی از شماره " + masked + " دریافت شد. اعتبار این شماره از سوی پایگاه جهانی تأیید نشده است.";
        SecurityEventStore.record(this, "incoming_call", blocked ? "NovaShield: شمارهٔ مسدودشده" : "NovaShield: بررسی تماس ورودی", detail, blocked ? "malicious" : "unknown", blocked);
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

    private static String mask(String number) {
        if (number == null) return "نامشخص";
        String digits = number.replaceAll("\\D", "");
        return digits.length() <= 4 ? "••••" : "••••" + digits.substring(digits.length() - 4);
    }
}
