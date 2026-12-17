package com.novashield.guardian2090;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.telephony.SmsMessage;
import android.text.TextUtils;
import android.provider.Telephony;
import java.net.IDN;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Incoming SMS only. Examines the live broadcast locally; never reads message history. */
public class SmsThreatReceiver extends BroadcastReceiver {
    private static final Pattern URL = Pattern.compile("(?i)(https?://[^\\s<>\\\"']+|www\\.[^\\s<>\\\"']+)");
    private static final Pattern URGENCY = Pattern.compile("(?i)(فوری|همین الان|تعلیق|مسدود|آخرین فرصت|urgent|suspend|verify now)");
    private static final Pattern CREDENTIALS = Pattern.compile("(?i)(رمز عبور|رمز یکبارمصرف|کد تایید|کد تأیید|otp|password|one.?time.?code)");
    private static final Pattern MONEY = Pattern.compile("(?i)(واریز|کارت به کارت|انتقال وجه|پرداخت|wallet|crypto|payment|bank transfer)");
    private static final Pattern PRIZE = Pattern.compile("(?i)(برنده شدی|جایزه|هدیه رایگان|سود تضمینی|prize|giveaway|free reward)");

    @Override public void onReceive(Context context, Intent intent) {
        if (intent == null || !Telephony.Sms.Intents.SMS_RECEIVED_ACTION.equals(intent.getAction())) return;
        try {
            SmsMessage[] messages = Telephony.Sms.Intents.getMessagesFromIntent(intent);
            if (messages == null || messages.length == 0) return;
            StringBuilder body = new StringBuilder();
            String sender = "";
            for (SmsMessage message : messages) {
                if (message == null) continue;
                if (sender.isEmpty() && message.getOriginatingAddress() != null) sender = message.getOriginatingAddress();
                if (message.getMessageBody() != null) body.append(message.getMessageBody()).append(' ');
            }
            String text = body.toString();
            if (text.trim().isEmpty()) return;
            int score = 0;
            StringBuilder reasons = new StringBuilder();
            boolean knownThreat = false;
            boolean userReported = isUserReportedNumber(context, sender);
            boolean userTrusted = isUserTrustedNumber(context, sender);
            if (userReported) { score += 5; knownThreat = true; reasons.append("فرستنده قبلاً توسط کاربر در فهرست محلی مسدودسازی ثبت شده است؛ "); }
            if (URGENCY.matcher(text).find()) { score++; reasons.append("فشار زمانی یا تهدید؛ "); }
            if (CREDENTIALS.matcher(text).find()) { score += 2; reasons.append("درخواست رمز یا کد ورود؛ "); }
            if (MONEY.matcher(text).find()) { score++; reasons.append("درخواست پرداخت یا انتقال وجه؛ "); }
            if (PRIZE.matcher(text).find()) { score++; reasons.append("وعده جایزه یا سود؛ "); }

            Matcher matcher = URL.matcher(text);
            String host = null;
            if (matcher.find()) {
                String candidate = matcher.group().replaceAll("[),.،؛!?]+$", "");
                if (candidate.toLowerCase(Locale.ROOT).startsWith("www.")) candidate = "https://" + candidate;
                try {
                    Uri uri = Uri.parse(candidate);
                    if (uri.getHost() != null && uri.getUserInfo() == null) {
                        host = IDN.toASCII(uri.getHost().toLowerCase(Locale.ROOT));
                        for (String domain : ThreatIntel.getThreatDomains(context))
                            if (host.equals(domain) || host.endsWith("." + domain)) { knownThreat = true; break; }
                        java.util.Set<String> blocked = context.getSharedPreferences("novashield_dns", Context.MODE_PRIVATE)
                                .getStringSet("blocked_domains", java.util.Collections.emptySet());
                        boolean userBlocked = false;
                        if (blocked != null) for (String domain : blocked)
                            if (host.equals(domain) || host.endsWith("." + domain)) { userBlocked = true; break; }
                        if (knownThreat) { score = Math.max(score, 5); reasons.append("دامنه با فهرست تهدید تازه URLhaus تطبیق دارد؛ "); }
                        else if (userBlocked) { score = Math.max(score, 1); reasons.append("دامنه در فهرست مسدودسازی محلی است؛ "); }
                        else reasons.append("پیوند دارد؛ تطبیق تهدید شناخته‌شده پیدا نشد و سلامت قطعی نیست؛ ");
                    } else { score++; reasons.append("پیوند ناقص یا غیرمعمول؛ "); }
                } catch (Exception e) { score++; reasons.append("پیوند قابل اعتبارسنجی نیست؛ "); }
            }
            String masked = mask(sender);
            String level = knownThreat ? "malicious" : score > 0 ? "review" : userTrusted ? "safe" : "unknown";
            String title = knownThreat ? "NovaShield: پیامک از فرستنده/دامنه مسدودشده"
                    : score > 0 ? "NovaShield: پیامک نیازمند احتیاط"
                    : userTrusted ? "NovaShield: پیامک از فرستنده مورد اعتماد"
                    : "NovaShield: پیامک بدون نشانه مشکوک آشکار";
            String detail = "فرستنده: " + masked + "\n" +
                    (host == null ? "پیوندی در پیش‌نمایش پیامک پیدا نشد. " : "دامنه: " + host + "\n") +
                    (reasons.length() == 0 ? "نشانه آشکار خودکار پیدا نشد؛ این پیام تأییدشده یا تضمیناً سالم نیست." : reasons.toString()) +
                    "\nمحتوای کامل پیامک ذخیره یا ارسال نشد.";
            SecurityEventStore.record(context, "sms_incoming", title, detail, level, score > 0);
        } catch (Exception ignored) {}
    }

    private static boolean isUserReportedNumber(Context context, String number) {
        if (number == null) return false;
        String normalized = number.replaceAll("\\D", "");
        if (normalized.length() < 7 || normalized.length() > 15) return false;
        java.util.Set<String> blocked = context.getSharedPreferences("novashield_phone_reputation", Context.MODE_PRIVATE)
                .getStringSet("blocked_numbers", java.util.Collections.emptySet());
        return blocked != null && blocked.contains(normalized);
    }

    private static boolean isUserTrustedNumber(Context context, String number) {
        if (number == null) return false;
        String normalized = number.replaceAll("\\D", "");
        if (normalized.length() < 7 || normalized.length() > 15) return false;
        java.util.Set<String> trusted = context.getSharedPreferences("novashield_phone_reputation", Context.MODE_PRIVATE)
                .getStringSet("trusted_numbers", java.util.Collections.emptySet());
        return trusted != null && trusted.contains(normalized);
    }

    private static String mask(String number) {
        if (TextUtils.isEmpty(number)) return "نامشخص";
        String digits = number.replaceAll("\\D", "");
        return digits.length() <= 4 ? "••••" : "••••" + digits.substring(digits.length() - 4);
    }
}
