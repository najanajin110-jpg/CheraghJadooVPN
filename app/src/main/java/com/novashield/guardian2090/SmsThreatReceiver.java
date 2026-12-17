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
    private static final Pattern IMPERSONATION = Pattern.compile("(?i)(بانک مرکزی|پلیس فتا|قوه قضاییه|سامانه ثنا|یارانه|گمرک|مالیات|پست جمهوری اسلامی|\u0645\u0627\u0645\u0648\u0631)");
    private static final Pattern REMOTE_ACCESS = Pattern.compile("(?i)(anydesk|rustdesk|teamviewer|\u0627\u062a\u0635\u0627\u0644 \u0627\u0632 \u0631\u0627\u0647 \u062f\u0648\u0631|\u0646\u0635\u0628 \u0628\u0631\u0646\u0627\u0645\u0647|install this app)");
    private static final java.util.Set<String> SHORTENERS = new java.util.HashSet<>(java.util.Arrays.asList(
            "bit.ly", "t.co", "tinyurl.com", "is.gd", "cutt.ly", "rb.gy", "lnkd.in", "shorturl.at", "ow.ly", "buff.ly", "rebrand.ly"));
    private static final Pattern IPV4_HOST = Pattern.compile("^(?:\\\\d{1,3}\\\\.){3}\\\\d{1,3}$");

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
            if (IMPERSONATION.matcher(text).find()) { score++; reasons.append("احتمال جعل هویت سازمان یا نهاد؛ "); }
            if (REMOTE_ACCESS.matcher(text).find()) { score += 2; reasons.append("درخواست نصب برنامه یا دسترسی از راه دور؛ "); }

            Matcher matcher = URL.matcher(text);
            java.util.Set<String> inspectedHosts = new java.util.HashSet<>();
            java.util.Set<String> feedDomains = ThreatIntel.getThreatDomains(context);
            java.util.Set<String> localBlocked = context.getSharedPreferences("novashield_dns", Context.MODE_PRIVATE)
                    .getStringSet("blocked_domains", java.util.Collections.emptySet());
            StringBuilder hosts = new StringBuilder();
            int inspectedLinks = 0;
            boolean localDomainBlocked = false;
            while (matcher.find() && inspectedLinks < 8) {
                inspectedLinks++;
                String candidate = matcher.group().replaceAll("[),.،؛!?]+$", "");
                if (candidate.toLowerCase(Locale.ROOT).startsWith("www.")) candidate = "https://" + candidate;
                try {
                    Uri uri = Uri.parse(candidate);
                    if (uri.getHost() == null || uri.getUserInfo() != null) {
                        score++;
                        reasons.append("پیوند ناقص یا دارای ساختار غیرعادی؛ ");
                        continue;
                    }
                    String host = IDN.toASCII(uri.getHost().toLowerCase(Locale.ROOT));
                    if (!inspectedHosts.add(host)) continue;
                    if (hosts.length() > 0) hosts.append(", ");
                    hosts.append(host);
                    boolean feedMatch = false;
                    if (feedDomains != null) for (String domain : feedDomains) {
                        if (host.equals(domain) || host.endsWith("." + domain)) {
                            feedMatch = true;
                            break;
                        }
                    }
                    boolean userBlocked = false;
                    if (localBlocked != null) for (String domain : localBlocked) {
                        if (host.equals(domain) || host.endsWith("." + domain)) {
                            userBlocked = true;
                            break;
                        }
                    }
                    if (feedMatch) {
                        knownThreat = true;
                        score = Math.max(score, 5);
                        reasons.append("حداقل یکی از دامنه‌ها با فهرست تهدید URLhaus تطبیق دارد؛ ");
                    } else if (userBlocked) {
                        localDomainBlocked = true;
                        score = Math.max(score, 3);
                        reasons.append("حداقل یکی از دامنه‌ها در فهرست مسدودسازی محلی است؛ ");
                    }
                    String normalizedHost = host.startsWith("www.") ? host.substring(4) : host;
                    if (normalizedHost.matches("\\d{1,3}(?:\\.\\d{1,3}){3}") || normalizedHost.indexOf(':') >= 0) {
                        score++;
                        reasons.append("پیوند از نشانی IP مستقیم استفاده می‌کند؛ ");
                    }
                    if (normalizedHost.contains("xn--")) {
                        score++;
                        reasons.append("نام دامنه دارای نویسه‌گردانی بین‌المللی (punycode) است؛ ");
                    }
                    if (uri.getScheme() != null && "http".equalsIgnoreCase(uri.getScheme())) {
                        score++;
                        reasons.append("پیوند از HTTP رمزنگاری‌نشده استفاده می‌کند؛ ");
                    }
                    if (isKnownShortener(normalizedHost)) {
                        score++;
                        reasons.append("پیوند کوتاه‌شده است و مقصد نهایی از روی پیام مشخص نیست؛ ");
                    }
                } catch (Exception e) {
                    score++;
                    reasons.append("یکی از پیوندها قابل اعتبارسنجی نیست؛ ");
                }
            }
            if (matcher.find()) {
                score++;
                reasons.append("تعداد پیوندهای پیام از سقف بررسی محلی بیشتر است؛ ");
            }
            String host = hosts.length() == 0 ? null : hosts.toString();
            if (inspectedLinks > 0 && !knownThreat && !localDomainBlocked && score == 0) {
                reasons.append("پیوند دارد؛ تطبیق تهدید شناخته‌شده پیدا نشد و سلامت قطعی نیست؛ ");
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
            SecurityEventStore.record(context, "sms_incoming", title, detail, level, true);
        } catch (Exception ignored) {}
    }

    private static boolean isKnownShortener(String host) {
        return host.equals("bit.ly") || host.endsWith(".bit.ly")
                || host.equals("t.co") || host.equals("tinyurl.com") || host.endsWith(".tinyurl.com")
                || host.equals("goo.gl") || host.equals("ow.ly") || host.equals("is.gd")
                || host.equals("buff.ly") || host.equals("cutt.ly") || host.equals("rb.gy")
                || host.equals("rebrand.ly") || host.equals("shorturl.at");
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
