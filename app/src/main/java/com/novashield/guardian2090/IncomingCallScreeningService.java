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
        String detail = number == null || number.trim().isEmpty()
                ? "تماس ورودی با شماره پنهان یا در دسترس‌نبودن شناسه تماس؛ هویت تماس‌گیرنده تأیید نشد."
                : "تماس ورودی از شماره " + masked + " دریافت شد. هویت و اعتبار این شماره از سوی NovaShield تأیید نشده است.";
        SecurityEventStore.record(this, "incoming_call", "NovaShield: بررسی تماس ورودی", detail, "unknown", false);
        CallResponse response = new CallResponse.Builder()
                .setDisallowCall(false)
                .setRejectCall(false)
                .setSkipCallLog(false)
                .setSkipNotification(false)
                .build();
        respondToCall(details, response);
    }

    private static String mask(String number) {
        if (number == null) return "نامشخص";
        String digits = number.replaceAll("\\D", "");
        return digits.length() <= 4 ? "••••" : "••••" + digits.substring(digits.length() - 4);
    }
}
