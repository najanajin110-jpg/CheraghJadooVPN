package com.novashield.guardian2090;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.Build;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.text.TextUtils;
import java.net.IDN;
import java.util.*;
import java.util.regex.*;

import org.json.JSONArray;
import org.json.JSONObject;

/** Local notification screening. Notification text is never uploaded. */
public class ThreatNotificationListener extends NotificationListenerService {
    private static final String CHANNEL = "novashield_threats";
    private static final Pattern URL = Pattern.compile("(?i)(https?://[^\\s<>\\\"']+|www\\.[^\\s<>\\\"']+)");
    private static final Pattern URGENCY = Pattern.compile("(?i)(فوری|همین الان|مسدود|تعلیق|آخرین فرصت|urgent|immediately|suspend|verify now)");
    private static final Pattern CREDENTIALS = Pattern.compile("(?i)(رمز عبور|رمز یکبارمصرف|کد تایید|کد تأیید|otp|password|one.?time.?code)");
    private static final Pattern PAYMENT = Pattern.compile("(?i)(واریز|کارت به کارت|انتقال وجه|پرداخت|wallet|crypto|payment|bank transfer)");
    private static final Pattern PRIZE = Pattern.compile("(?i)(برنده شدی|جایزه|هدیه رایگان|سود تضمینی|prize|giveaway|free reward)");

    private static final class LinkCheck {
        final String url, host, verdict, reason;
        LinkCheck(String u, String h, String v, String r) { url=u; host=h; verdict=v; reason=r; }
    }

    private LinkCheck checkLink(String raw) {
        try {
            String value = raw == null ? "" : raw.trim().replaceAll("[),.،؛!?]+$", "");
            if (value.toLowerCase(Locale.ROOT).startsWith("www.")) value = "https://" + value;
            if (value.length() > 4096) return new LinkCheck("", "", "invalid", "پیوند بیش از حد طولانی است.");
            Uri uri = Uri.parse(value);
            String scheme = uri.getScheme(), rawHost = uri.getHost();
            if (scheme == null || rawHost == null ||
                    !(scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https")) ||
                    uri.getUserInfo() != null) {
                return new LinkCheck(value, "", "review", "نشانی کامل HTTP/HTTPS یا میزبان معتبر نیست.");
            }
            String host = IDN.toASCII(rawHost.toLowerCase(Locale.ROOT));
            if (host.length() > 253 || !host.matches("(?i)(?=.{1,253}$)(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\\.)*[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?")) {
                return new LinkCheck(value, "", "review", "نام دامنه معتبر نیست.");
            }
            boolean feedKnown = containsDomain(ThreatIntel.getThreatDomains(this), host);
            Set<String> local = getSharedPreferences("novashield_dns", MODE_PRIVATE)
                    .getStringSet("blocked_domains", Collections.emptySet());
            boolean userBlocked = containsDomain(local, host);
            if (feedKnown) {
                Set<String> updated = new HashSet<>(local);
                updated.add(host);
                getSharedPreferences("novashield_dns", MODE_PRIVATE).edit().putStringSet("blocked_domains", updated).apply();
                return new LinkCheck(value, host, "malicious", "دامنه با فهرست تازهٔ تهدید URLhaus تطبیق دارد و به فهرست DNS افزوده شد.");
            }
            if (userBlocked) return new LinkCheck(value, host, "blocked", "دامنه قبلاً در فهرست مسدودسازی محلی قرار گرفته است.");
            boolean ip = host.matches("\\d{1,3}(\\.\\d{1,3}){3}");
            boolean deceptive = ip || host.startsWith("xn--") || host.contains(".xn--");
            return new LinkCheck(value, host, deceptive ? "review" : "unknown",
                    deceptive ? "نشانهٔ دامنهٔ غیرمعمول دیده شد؛ هویت سایت تأیید نشده است."
                    : "در فهرست تهدیدهای محلیِ تازه، تطبیقی پیدا نشد؛ این نتیجه تضمین سلامت نیست.");
        } catch (Exception e) {
            return new LinkCheck(raw == null ? "" : raw, "", "review", "پیوند قابل اعتبارسنجی نیست.");
        }
    }

    private boolean containsDomain(Set<String> domains, String host) {
        if (domains == null) return false;
        for (String domain : domains) if (domain != null &&
                (host.equalsIgnoreCase(domain) || host.toLowerCase(Locale.ROOT).endsWith("." + domain.toLowerCase(Locale.ROOT)))) return true;
        return false;
    }

    @Override public void onNotificationPosted(StatusBarNotification sbn) {
        if (sbn == null || getPackageName().equals(sbn.getPackageName())) return;
        Notification n = sbn.getNotification();
        if (n == null || n.extras == null) return;
        CharSequence title = n.extras.getCharSequence(Notification.EXTRA_TITLE);
        CharSequence body = n.extras.getCharSequence(Notification.EXTRA_BIG_TEXT);
        if (TextUtils.isEmpty(body)) body = n.extras.getCharSequence(Notification.EXTRA_TEXT);
        CharSequence[] lines = n.extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES);
        StringBuilder all = new StringBuilder();
        if (!TextUtils.isEmpty(title)) all.append(title).append(' ');
        if (!TextUtils.isEmpty(body)) all.append(body).append(' ');
        if (lines != null) for (CharSequence line : lines) if (!TextUtils.isEmpty(line)) all.append(line).append(' ');
        String value = all.toString();
        if (value.trim().isEmpty()) return;

        int score = 0;
        StringBuilder reasons = new StringBuilder();
        if (URGENCY.matcher(value).find()) { score++; reasons.append("فشار زمانی یا تهدید؛ "); }
        if (CREDENTIALS.matcher(value).find()) { score += 2; reasons.append("درخواست رمز یا کد ورود؛ "); }
        if (PAYMENT.matcher(value).find()) { score++; reasons.append("درخواست پرداخت؛ "); }
        if (PRIZE.matcher(value).find()) { score++; reasons.append("وعده جایزه؛ "); }

        LinkCheck link = null;
        Matcher matcher = URL.matcher(value);
        if (matcher.find()) {
            link = checkLink(matcher.group());
            score = Math.max(score, 1);
            reasons.append("پیوند بررسی شد: ").append(link.verdict).append("؛ ");
            if ("malicious".equals(link.verdict)) { score = Math.max(score, 5); reasons.append("تطبیق با دامنه تهدید شناخته‌شده؛ "); }
        }
        if (score < 1) return;

        String packageName = sbn.getPackageName(), appName = packageName;
        try { appName = getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(packageName, 0)).toString(); }
        catch (Exception ignored) {}
        String level = link != null && "malicious".equals(link.verdict) ? "پیوند مخربِ شناخته‌شده"
                : link != null && "blocked".equals(link.verdict) ? "پیوند در فهرست مسدودسازی"
                : link != null && "review".equals(link.verdict) ? "پیوند نیازمند احتیاط"
                : link != null ? "پیوند بررسی شد؛ سلامت قطعی نیست"
                : score >= 3 ? "نشانه‌های کلاهبرداری احتمالی" : "نشانه نیازمند بررسی";
        long when = System.currentTimeMillis();
        try {
            android.content.SharedPreferences prefs = getSharedPreferences("novashield_alerts", MODE_PRIVATE);
            JSONArray old = new JSONArray(prefs.getString("items", "[]")), next = new JSONArray();
            JSONObject item = new JSONObject();
            item.put("id", when); item.put("package", packageName); item.put("app", appName);
            item.put("title", TextUtils.isEmpty(title) ? "بررسی اعلان" : title.toString().substring(0, Math.min(100, title.length())));
            item.put("reasons", reasons.toString()); item.put("score", score); item.put("time", when);
            if (link != null) {
                item.put("link", link.url); item.put("linkHost", link.host);
                item.put("linkVerdict", link.verdict); item.put("linkReason", link.reason);
                if ("blocked".equals(link.verdict)) item.put("blockedDomain", link.host);
            }
            next.put(item);
            for (int i = 0; i < old.length() && i < 29; i++) next.put(old.getJSONObject(i));
            prefs.edit().putString("items", next.toString()).apply();
        } catch (Exception ignored) {}

        NotificationManager nm = (NotificationManager)getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, "هشدارهای امنیتی NovaShield", NotificationManager.IMPORTANCE_HIGH);
            ch.setDescription("غربالگری محلی پیش‌نمایش اعلان‌ها و پیوندها");
            nm.createNotificationChannel(ch);
        }
        Intent open = new Intent(this, MainActivity.class).putExtra("open_security_alerts", true)
                .putExtra("alert_package", packageName)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent tap = PendingIntent.getActivity(this, (int)(sbn.getId() ^ sbn.getPostTime()), open,
                PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0));
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
        String detail = "برنامه منبع: " + appName + "\n" + reasons +
                (link == null ? "" : "\nنشانی: " + link.host + "\nنتیجه: " + link.reason);
        b.setSmallIcon(android.R.drawable.ic_dialog_alert).setContentTitle("NovaShield: " + level)
                .setContentText("برای مشاهده نتیجه و جزئیات لمس کن")
                .setStyle(new Notification.BigTextStyle().bigText(detail))
                .setContentIntent(tap).setAutoCancel(true);
        nm.notify((int)(sbn.getId() ^ sbn.getPostTime()), b.build());
    }
}
