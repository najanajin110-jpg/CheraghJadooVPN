package com.novashield.guardian2090;

import android.app.Activity;
import android.print.PrintManager;
import android.print.PrintAttributes;
import android.os.Build;
import android.content.pm.PackageManager;
import android.content.Intent;
import android.content.ComponentName;
import android.content.BroadcastReceiver;
import android.content.IntentFilter;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.net.wifi.WifiInfo;
import android.os.Bundle;
import android.os.PowerManager;
import android.telephony.TelephonyManager;
import android.telephony.TelephonyCallback;
import android.telephony.TelephonyDisplayInfo;
import android.provider.Settings;
import android.content.pm.PackageInfo;
import android.content.pm.ApplicationInfo;
import org.json.JSONArray;
import org.json.JSONObject;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.speech.SpeechRecognizer;
import android.speech.RecognizerIntent;
import android.speech.RecognitionListener;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.io.InputStream;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

public class MainActivity extends Activity {
    private static final int PICK_FILE = 1001;
    private static final int PICK_QUARANTINE_FILE = 1003;
    private static final int VPN_REQUEST = 1002;
    private static final int SMS_PERMISSION_REQUEST = 2091;
    private static final int PHONE_STATE_PERMISSION_REQUEST = 2094;
    private static final int CALL_SCREENING_REQUEST = 2092;
    private static final String KEY_ALIAS = "NovaShieldLocalVaultKey";
    private static final String PREFS = "novashield_local";
    private static final String ACTION_DNS_STATE = "com.novashield.guardian2090.DNS_STATE";
    private final BroadcastReceiver dnsStateReceiver = new BroadcastReceiver() {
        @Override public void onReceive(android.content.Context context, Intent intent) {
            boolean active = intent.getBooleanExtra("active", false);
            String detail = intent.getStringExtra("detail");
            if (detail == null) detail = active ? "محافظ DNS فعال است." : "محافظ DNS فعال نیست.";
            String encoded = android.util.Base64.encodeToString(detail.getBytes(java.nio.charset.StandardCharsets.UTF_8), android.util.Base64.NO_WRAP);
            sendJs("onDnsGuardState(" + active + ", decodeBase64Utf8(atob('" + encoded + "')));");
        }
    };
    private boolean dnsReceiverRegistered = false;
    private static final ExecutorService executor = Executors.newSingleThreadExecutor();
    // Keep long APK scans from blocking unrelated native actions.
    private static final ExecutorService scanExecutor = Executors.newSingleThreadExecutor();
    private WebView webView;
    private SpeechRecognizer voiceRecognizer;
    private static final int VOICE_PERMISSION_REQUEST = 2093;
    private NovaTelephonyCallback telephonyCallback;
    private volatile String telephonyDisplayNetwork = "";

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ThreatIntelUpdateScheduler.schedule(this);
        IntentFilter dnsFilter = new IntentFilter(ACTION_DNS_STATE);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(dnsStateReceiver, dnsFilter, RECEIVER_NOT_EXPORTED);
        else registerReceiver(dnsStateReceiver, dnsFilter);
        dnsReceiverRegistered = true;
        getWindow().setStatusBarColor(android.graphics.Color.rgb(3, 5, 17));
        getWindow().setNavigationBarColor(android.graphics.Color.rgb(3, 5, 17));
        webView = new WebView(this);
        webView.setBackgroundColor(android.graphics.Color.rgb(3, 5, 17));
        webView.setWebChromeClient(new WebChromeClient());
        webView.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                promptNotificationPermissionOnce();
                refreshPermissionStatus();
                sendJs("onSecurityAlertsLoaded(decodeBase64Utf8(atob('" + Base64.encodeToString(getSecurityAlertsJson().getBytes(java.nio.charset.StandardCharsets.UTF_8), Base64.NO_WRAP) + "')));");
                handleIncomingSharedText(getIntent());
                if (getIntent() != null && getIntent().getBooleanExtra("open_security_alerts", false)) {
                    String focus = getIntent().getStringExtra("alert_package");
                    String encodedFocus = Base64.encodeToString((focus == null ? "" : focus).getBytes(java.nio.charset.StandardCharsets.UTF_8), Base64.NO_WRAP);
                    sendJs("onSecurityAlertFocus(decodeBase64Utf8(atob('" + encodedFocus + "')));");
                    getIntent().removeExtra("open_security_alerts");
                }
            }
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                return !("file".equals(uri.getScheme()) && uri.getPath() != null
                    && uri.getPath().startsWith("/android_asset/"));
            }
            @Override public void onSafeBrowsingHit(WebView view, WebResourceRequest request,
                    int threatType, android.webkit.SafeBrowsingResponse response) {
                // Fail closed: never continue to a URL flagged by Android WebView Safe Browsing.
                try { response.backToSafety(true); } catch (Exception ignored) {}
                String host = request == null || request.getUrl() == null
                        ? "نامشخص" : String.valueOf(request.getUrl().getHost());
                OpsEventStore.record(MainActivity.this, "webview_safe_browsing_block",
                        "host=" + host + ", threatType=" + threatType);
                runOnUiThread(() -> android.widget.Toast.makeText(MainActivity.this,
                        "Safe Browsing اندروید یک مقصد خطرناک را مسدود کرد.",
                        android.widget.Toast.LENGTH_LONG).show());
            }
        });
        webView.getSettings().setJavaScriptEnabled(true);
        webView.getSettings().setDomStorageEnabled(true);
        webView.getSettings().setAllowFileAccess(true);
        webView.getSettings().setAllowContentAccess(false);
        webView.getSettings().setAllowFileAccessFromFileURLs(false);
        webView.getSettings().setAllowUniversalAccessFromFileURLs(false);
        webView.getSettings().setMixedContentMode(android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        webView.getSettings().setJavaScriptCanOpenWindowsAutomatically(false);
        webView.getSettings().setSupportMultipleWindows(false);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            webView.getSettings().setSafeBrowsingEnabled(true);
        }
        webView.addJavascriptInterface(new NativeTools(), "NovaNative");
        setContentView(webView);
        // Keep the WebView below Android system bars. The dashboard is not
        // edge-to-edge; drawing behind the status bar clips the brand header.
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(true);
        }
        boolean restored = savedInstanceState != null && webView.restoreState(savedInstanceState) != null;
        if (!restored) webView.loadUrl("file:///android_asset/index.html");
    }

    private void startDnsGuardService() {
        try {
            Intent i = new Intent(this, DnsGuardVpnService.class);
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(i); else startService(i);
            sendJs("onDnsGuardState(false,'درخواست فعال‌سازی ارسال شد؛ منتظر تأیید تونل محلی بمان.');");
        } catch (Exception e) {
            sendJs("onDnsGuardState(false,'راه‌اندازی محافظ DNS ناموفق بود. مجوز VPN و اعلان‌ها را بررسی کن.');");
        }
    }

    private void promptNotificationPermissionOnce() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED
                && !getPreferences(MODE_PRIVATE).getBoolean("notification_prompted", false)) {
            getPreferences(MODE_PRIVATE).edit().putBoolean("notification_prompted", true).apply();
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 2090);
        }
    }

    private boolean hasNotificationAccess() {
        String enabled = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
        if (enabled == null) return false;
        ComponentName component = new ComponentName(this, ThreatNotificationListener.class);
        return enabled.contains(component.flattenToString());
    }

    private void refreshPermissionStatus() {
        boolean notifications = Build.VERSION.SDK_INT < 33
                || checkSelfPermission("android.permission.POST_NOTIFICATIONS") == PackageManager.PERMISSION_GRANTED;
        boolean listener = hasNotificationAccess();
        boolean sms = Build.VERSION.SDK_INT < 23 || checkSelfPermission("android.permission.RECEIVE_SMS") == PackageManager.PERMISSION_GRANTED;
        boolean calls = new NativeTools().isCallScreeningRoleHeld();
        sendJs("onPermissionStatus(" + notifications + "," + listener + ");");
        sendJs("onMonitoringPermissionStatus(" + notifications + "," + listener + "," + sms + "," + calls + ");");
    }

    @Override protected void onResume() {
        super.onResume();
        if (webView != null) webView.evaluateJavascript("document.body.classList.remove(\'nova-print-report\')", null);
        if (webView != null) webView.postDelayed(() -> {
            refreshPermissionStatus();
            String encoded = Base64.encodeToString(getSecurityAlertsJson().getBytes(java.nio.charset.StandardCharsets.UTF_8), Base64.NO_WRAP);
            sendJs("onSecurityAlertsLoaded(decodeBase64Utf8(atob('" + encoded + "')));");
        }, 250);
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIncomingSharedText(intent);
        if (webView != null && intent != null && intent.getBooleanExtra("open_security_alerts", false)) {
            String focus = intent.getStringExtra("alert_package");
            String encoded = Base64.encodeToString((focus == null ? "" : focus).getBytes(java.nio.charset.StandardCharsets.UTF_8), Base64.NO_WRAP);
            sendJs("onSecurityAlertFocus(decodeBase64Utf8(atob('" + encoded + "')));");
            intent.removeExtra("open_security_alerts");
        }
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 2090 || requestCode == SMS_PERMISSION_REQUEST || requestCode == PHONE_STATE_PERMISSION_REQUEST) refreshPermissionStatus();
        if (requestCode == PHONE_STATE_PERMISSION_REQUEST && grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) { registerTelephonyDisplayCallback(); sendJs("onDeviceTelemetry(" + JSONObject.quote(new NativeTools().deviceTelemetry()) + ");"); }
        if (requestCode == VOICE_PERMISSION_REQUEST) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) beginVoiceRecognition();
            else sendJs("onVoiceError('مجوز میکروفون داده نشد. برای فرمان صوتی باید خودت اجازه بدهی.');");
        }
    }

    private final class NovaTelephonyCallback extends TelephonyCallback implements TelephonyCallback.DisplayInfoListener {
        @Override public void onDisplayInfoChanged(TelephonyDisplayInfo info) {
            if (info == null) return;
            int override = info.getOverrideNetworkType();
            if (override == TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_NSA
                    || override == TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_ADVANCED) telephonyDisplayNetwork = "5G (NR-NSA)";
            else telephonyDisplayNetwork = "";
        }
    }

    private void registerTelephonyDisplayCallback() {
        if (Build.VERSION.SDK_INT < 31 || checkSelfPermission("android.permission.READ_PHONE_STATE") != PackageManager.PERMISSION_GRANTED) return;
        try {
            TelephonyManager tm = (TelephonyManager)getSystemService(TELEPHONY_SERVICE);
            if (tm != null && telephonyCallback == null) {
                telephonyCallback = new NovaTelephonyCallback();
                tm.registerTelephonyCallback(getMainExecutor(), telephonyCallback);
            }
        } catch (RuntimeException ignored) {}
    }

    private void beginVoiceRecognition() {
        try {
            if (!SpeechRecognizer.isRecognitionAvailable(this)) {
                sendJs("onVoiceError('سرویس تشخیص گفتار روی این دستگاه در دسترس نیست.');");
                return;
            }
            stopVoiceRecognition();
            voiceRecognizer = SpeechRecognizer.createSpeechRecognizer(this);
            voiceRecognizer.setRecognitionListener(new RecognitionListener() {
                @Override public void onReadyForSpeech(Bundle params) { sendJs("onVoiceStatus('آماده‌ام؛ فرمان را بگو.');"); }
                @Override public void onBeginningOfSpeech() { sendJs("onVoiceStatus('در حال تشخیص فرمان…');"); }
                @Override public void onRmsChanged(float rmsdB) {}
                @Override public void onBufferReceived(byte[] buffer) {}
                @Override public void onEndOfSpeech() { sendJs("onVoiceStatus('در حال پردازش فرمان…');"); }
                @Override public void onError(int error) {
                    stopVoiceRecognition();
                    sendJs("onVoiceError('تشخیص گفتار پایان یافت یا موفق نبود. دوباره تلاش کن.');");
                }
                @Override public void onResults(Bundle results) {
                    java.util.ArrayList<String> matches = results == null ? null : results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    String phrase = matches == null || matches.isEmpty() ? "" : matches.get(0);
                    stopVoiceRecognition();
                    sendJs("onVoiceResult(" + JSONObject.quote(phrase) + ");");
                }
                @Override public void onPartialResults(Bundle partialResults) {}
                @Override public void onEvent(int eventType, Bundle params) {}
            });
            Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fa-IR");
            intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3);
            intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false);
            voiceRecognizer.startListening(intent);
            sendJs("onVoiceStatus('میکروفون فقط برای همین فرمان فعال است.');");
        } catch (Exception e) {
            stopVoiceRecognition();
            sendJs("onVoiceError('راه‌اندازی تشخیص گفتار ممکن نشد.');");
        }
    }

    private void stopVoiceRecognition() {
        if (voiceRecognizer != null) {
            try { voiceRecognizer.cancel(); } catch (Exception ignored) {}
            try { voiceRecognizer.destroy(); } catch (Exception ignored) {}
            voiceRecognizer = null;
        }
    }

    private static String sha256File(String path) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (InputStream in = new java.io.FileInputStream(path)) {
                byte[] buffer = new byte[32768];
                int n;
                while ((n = in.read(buffer)) != -1) digest.update(buffer, 0, n);
            }
            byte[] bytes = digest.digest();
            StringBuilder hex = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) hex.append(String.format(java.util.Locale.US, "%02x", b & 255));
            return hex.toString();
        } catch (Exception e) { return ""; }
    }

    private void handleIncomingSharedText(Intent intent) {
        if (intent == null) return;
        String shared = null;
        if (Intent.ACTION_SEND.equals(intent.getAction())) shared = intent.getStringExtra(Intent.EXTRA_TEXT);
        else if (Intent.ACTION_PROCESS_TEXT.equals(intent.getAction())) shared = intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT) == null ? null : intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT).toString();
        else if (Intent.ACTION_VIEW.equals(intent.getAction()) && intent.getData() != null) {
            shared = intent.getData().toString();
            intent.setData(null);
        }
        if (shared == null || shared.trim().isEmpty()) return;
        final String value = shared.trim();
        intent.removeExtra(Intent.EXTRA_TEXT);
        intent.removeExtra(Intent.EXTRA_PROCESS_TEXT);
        sendJs("onSharedLinkReceived(" + JSONObject.quote(value) + ");");
    }

    private String getSecurityAlertsJson() {
        return getSharedPreferences("novashield_alerts", MODE_PRIVATE).getString("items", "[]");
    }

    private final class NativeTools {
        @JavascriptInterface public void startVoiceRecognition() {
            runOnUiThread(() -> {
                if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                    requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO}, VOICE_PERMISSION_REQUEST);
                    return;
                }
                beginVoiceRecognition();
            });
        }
        @JavascriptInterface public void cancelVoiceRecognition() { runOnUiThread(() -> stopVoiceRecognition()); }
        @JavascriptInterface public boolean setPackageReviewLists(String json) {
            return PackageReviewRules.save(MainActivity.this, json);
        }
        @JavascriptInterface public String getPackageReviewListSummary() {
            return PackageReviewRules.summary(MainActivity.this);
        }
        @JavascriptInterface public String getOperationsEvents() {
            return OpsEventStore.list(MainActivity.this).toString();
        }
        @JavascriptInterface public boolean scheduleInstalledAppScan(int hours) {
            return InstalledAppsScanScheduler.schedule(MainActivity.this, hours);
        }
        @JavascriptInterface public void cancelInstalledAppScan() {
            InstalledAppsScanScheduler.cancel(MainActivity.this);
        }
        @JavascriptInterface public String getInstalledAppScanSchedule() {
            android.content.SharedPreferences p = getSharedPreferences("novashield_scan_schedule", MODE_PRIVATE);
            JSONObject out = new JSONObject();
            try {
                out.put("enabled", p.getBoolean("enabled", false));
                out.put("hours", p.getInt("hours", 24));
                out.put("lastRun", getSharedPreferences("novashield_background_scan", MODE_PRIVATE).getLong("last_run", 0L));
            } catch (Exception ignored) { }
            return out.toString();
        }
        @JavascriptInterface public void runInstalledAppScanNow() {
            InstalledAppsScanScheduler.runNow(MainActivity.this);
        }
        @JavascriptInterface public void startDnsGuard() {
            runOnUiThread(() -> {
                Intent consent = android.net.VpnService.prepare(MainActivity.this);
                if (consent != null) startActivityForResult(consent, VPN_REQUEST);
                else startDnsGuardService();
            });
        }
        @JavascriptInterface public void stopDnsGuard() {
            runOnUiThread(() -> { stopService(new Intent(MainActivity.this, DnsGuardVpnService.class)); sendJs("onDnsGuardState(false,'محافظ DNS متوقف شد.');"); });
        }
        @JavascriptInterface public void addBlockedDomain(String domain) {
            try {
                String d = java.net.IDN.toASCII(domain == null ? "" : domain.trim().toLowerCase(java.util.Locale.ROOT));
                if (d.isEmpty() || d.length() > 253 || !d.matches("(?i)[a-z0-9.-]+") || d.startsWith(".") || d.endsWith(".") || d.contains("..")) {
                    sendJs("onDnsBlocklist('دامنه معتبر نیست.');"); return;
                }
                android.content.SharedPreferences p = getSharedPreferences("novashield_dns", MODE_PRIVATE);
                java.util.Set<String> set = new java.util.HashSet<>(p.getStringSet("blocked_domains", java.util.Collections.emptySet()));
                set.add(d); p.edit().putStringSet("blocked_domains", set).apply();
                sendJs("onDnsBlocklist('دامنه به فهرست مسدودسازی محلی اضافه شد: " + d + "');");
            } catch (Exception e) { sendJs("onDnsBlocklist('ثبت دامنه ناموفق بود.');"); }
        }
        @JavascriptInterface public String getBlockedDomains() {
            android.content.SharedPreferences p = getSharedPreferences("novashield_dns", MODE_PRIVATE);
            JSONArray arr = new JSONArray();
            for (String d : p.getStringSet("blocked_domains", java.util.Collections.emptySet())) arr.put(d);
            return arr.toString();
        }

        private String getSecurityAlertsJson() {
            return getSharedPreferences("novashield_alerts", MODE_PRIVATE).getString("items", "[]");
        }
        @JavascriptInterface public String getSecurityAlerts() { return getSecurityAlertsJson(); }

        @JavascriptInterface public void printSecurityReport() {
            runOnUiThread(() -> {
                if (webView == null) return;
                try {
                    webView.evaluateJavascript("document.body.classList.add('nova-print-report')", value -> {
                        try {
                            PrintManager manager=(PrintManager)getSystemService(PRINT_SERVICE);
                            if(manager==null){sendJs("msg('سرویس چاپ اندروید در دسترس نیست.');");return;}
                            PrintAttributes attributes=new PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).setColorMode(PrintAttributes.COLOR_MODE_COLOR).build();
                            manager.print("NovaShield-Security-Report",webView.createPrintDocumentAdapter("NovaShield-Security-Report"),attributes);
                        } catch(Exception e){sendJs("msg('آماده‌سازی گزارش PDF ناموفق بود.');");}
                    });
                } catch(Exception e){sendJs("msg('آماده‌سازی گزارش PDF ناموفق بود.');");}
            });
        }

        @JavascriptInterface public void runPrivacyAudit() {
            executor.execute(() -> {
                String report;
                try {
                    report = PrivacyAudit.inspect(MainActivity.this).toString();
                } catch (Exception e) {
                    report = "{\"error\":\"بررسی حریم خصوصی کامل نشد.\"}";
                }
                String encoded = Base64.encodeToString(report.getBytes(java.nio.charset.StandardCharsets.UTF_8), Base64.NO_WRAP);
                sendJs("onPrivacyAudit(decodeBase64Utf8(atob('" + encoded + "')));");
            });
        }
        @JavascriptInterface public void requestPackageUninstall(String packageName) {
            if (packageName == null || !packageName.matches("[A-Za-z0-9_.]+")
                    || packageName.equals(getPackageName())) return;
            runOnUiThread(() -> {
                try {
                    Intent uninstall = new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + packageName));
                    startActivity(uninstall);
                } catch (Exception ignored) {
                    sendJs("msg('درخواست حذف برنامه توسط اندروید باز نشد.');");
                }
            });
        }
        @JavascriptInterface public void openPackageSecuritySettings(String packageName) {
            if (packageName == null || !packageName.matches("[A-Za-z0-9_.]+")) return;
            runOnUiThread(() -> {
                try { startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + packageName))); }
                catch (Exception ignored) { sendJs("msg('صفحه اطلاعات برنامه باز نشد.');"); }
            });
        }
        @JavascriptInterface public void openDeviceSecuritySettings() {
            runOnUiThread(() -> {
                try {
                    startActivity(new Intent(Settings.ACTION_SECURITY_SETTINGS));
                } catch (Exception first) {
                    try { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
                    catch (Exception ignored) { sendJs("msg('تنظیمات امنیت دستگاه باز نشد.');"); }
                }
            });
        }
        @JavascriptInterface public void openPlayStore() {
            runOnUiThread(() -> {
                try {
                    Intent launch = getPackageManager().getLaunchIntentForPackage("com.android.vending");
                    if (launch == null) throw new android.content.ActivityNotFoundException();
                    startActivity(launch);
                } catch (Exception e) {
                    sendJs("msg('Google Play در این دستگاه در دسترس نیست؛ از تنظیمات برنامه‌ها آن را بررسی کن.');");
                }
            });
        }
        @JavascriptInterface public String getDeviceSecurityPosture() {
            JSONObject out = new JSONObject();
            JSONArray findings = new JSONArray();
            try {
                boolean adbEnabled = Settings.Global.getInt(getContentResolver(), Settings.Global.ADB_ENABLED, 0) == 1;
                boolean developerOptions = Settings.Global.getInt(getContentResolver(), Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1;
                if (adbEnabled) findings.put("اشکال‌زدایی USB فعال است؛ اگر به آن نیاز نداری، آن را خاموش کن.");
                if (developerOptions) findings.put("گزینه‌های توسعه‌دهنده فعال هستند؛ تنظیمات آن‌ها را بازبینی کن.");
                boolean testKeys = Build.TAGS != null && Build.TAGS.contains("test-keys");
                if (testKeys) findings.put("ساخت سیستم از کلیدهای آزمایشی استفاده می‌کند؛ این مورد به‌تنهایی نشانه بدافزار نیست.");
                String patch = Build.VERSION.SECURITY_PATCH == null ? "" : Build.VERSION.SECURITY_PATCH;
                boolean oldPatch = false;
                if (!patch.isEmpty()) {
                    try {
                        java.text.SimpleDateFormat format = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US);
                        format.setLenient(false);
                        java.util.Date patchDate = format.parse(patch);
                        java.util.Calendar threshold = java.util.Calendar.getInstance();
                        threshold.add(java.util.Calendar.MONTH, -18);
                        oldPatch = patchDate != null && patchDate.before(threshold.getTime());
                        if (oldPatch) findings.put("تاریخ وصله امنیتی Android بیش از ۱۸ ماه قدیمی است؛ به‌روزرسانی سیستم را بررسی کن.");
                    } catch (java.text.ParseException ignored) { }
                }
                out.put("status", findings.length() == 0 ? "no_obvious_issue" : "review");
                out.put("findings", findings);
                out.put("usbDebugging", adbEnabled);
                out.put("developerOptions", developerOptions);
                out.put("testKeys", testKeys);
                out.put("securityPatch", patch);
                out.put("androidRelease", Build.VERSION.RELEASE == null ? "" : Build.VERSION.RELEASE);
                out.put("sdkInt", Build.VERSION.SDK_INT);
                out.put("checkedAt", System.currentTimeMillis());
                out.put("scope", "این ارزیابی فقط چند سیگنال قابل‌مشاهدهٔ دستگاه را بررسی می‌کند؛ وضعیت Play Protect، همهٔ تنظیمات سازنده یا نبود بدافزار را تأیید نمی‌کند.");
            } catch (Exception e) {
                try { out.put("status", "unavailable"); out.put("findings", findings); out.put("error", "خواندن برخی تنظیمات دستگاه ممکن نشد."); }
                catch (Exception ignored) { }
            }
            return out.toString();
        }
        private JSONObject assessSharedLink(String raw) {
            JSONObject out = new JSONObject();
            try {
                String value = raw == null ? "" : raw.trim();
                if (value.length() > 4096) throw new IllegalArgumentException("پیوند بیش از حد طولانی است.");
                Uri uri = Uri.parse(value);
                String scheme = uri.getScheme();
                String rawHost = uri.getHost();
                if (scheme == null || rawHost == null || !(scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"))
                        || uri.getUserInfo() != null || uri.getPort() < -1 || uri.getPort() > 65535 || rawHost.length() > 253) {
                    throw new IllegalArgumentException("فقط نشانی کامل HTTP یا HTTPS بدون اطلاعات ورود قابل بررسی است.");
                }
                boolean internationalizedHost = !java.nio.charset.StandardCharsets.US_ASCII.newEncoder().canEncode(rawHost);
                String host = java.net.IDN.toASCII(rawHost.toLowerCase(java.util.Locale.ROOT));
                if (!host.matches("(?i)(?=.{1,253}$)(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\\.)*[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?")) {
                    throw new IllegalArgumentException("نام دامنه معتبر نیست.");
                }
                String lowerHost = host.toLowerCase(java.util.Locale.ROOT);
                boolean ipHost = lowerHost.matches("\\d{1,3}(\\.\\d{1,3}){3}") || lowerHost.contains(":");
                boolean known = false;
                for (String d : ThreatIntel.getThreatDomains(MainActivity.this)) if (lowerHost.equals(d) || lowerHost.endsWith("." + d)) { known = true; break; }
                java.util.Set<String> local = getSharedPreferences("novashield_dns", MODE_PRIVATE).getStringSet("blocked_domains", java.util.Collections.emptySet());
                if (!known) for (String d : local) if (lowerHost.equals(d) || lowerHost.endsWith("." + d)) { known = true; break; }

                java.util.List<String> signals = new java.util.ArrayList<>();
                String lowerTarget = (uri.getPath() == null ? "" : uri.getPath()) + " " + (uri.getQuery() == null ? "" : uri.getQuery());
                String lowerTargetFolded = lowerTarget.toLowerCase(java.util.Locale.ROOT);
                if (ipHost) signals.add("نشانی به‌جای نام دامنه از IP استفاده می‌کند");
                if (internationalizedHost || lowerHost.contains("xn--")) signals.add("دامنه بین‌المللی یا Punycode است؛ احتمال شباهت‌سازی نوشتاری باید بررسی شود");
                if ("http".equalsIgnoreCase(scheme)) signals.add("ارتباط HTTP رمزگذاری‌شده نیست");
                int port = uri.getPort();
                if (port != -1 && port != 80 && port != 443) signals.add("پورت غیرمعمول در نشانی وجود دارد");
                int labels = lowerHost.split("\\.").length;
                if (labels > 5) signals.add("دامنه زیردامنه‌های زیادی دارد");
                if (lowerHost.length() > 100) signals.add("نام دامنه به‌طور غیرمعمول طولانی است");
                if (lowerTargetFolded.matches("(?s).*(login|signin|verify|password|wallet|account|payment|reset|otp|credential).*")) {
                    signals.add("مسیر یا پارامترها شامل واژه‌های مرتبط با ورود یا اطلاعات حساس هستند");
                }
                String[] shorteners = {"bit.ly", "tinyurl.com", "t.co", "goo.gl", "is.gd", "cutt.ly", "rb.gy", "shorturl.at"};
                for (String shortener : shorteners) {
                    if (lowerHost.equals(shortener) || lowerHost.endsWith("." + shortener)) {
                        signals.add("پیوند کوتاه‌شده است و مقصد نهایی در این بررسی مشخص نیست");
                        break;
                    }
                }
                boolean suspicious = !signals.isEmpty();
                String verdict = known ? "blocked" : suspicious ? "review" : "clear";
                String reason = known ? "این دامنه در فهرست تهدیدهای شناخته‌شده یا مسدودسازی محلی است."
                        : suspicious ? android.text.TextUtils.join("؛ ", signals)
                        : "در فهرست‌های محلی فعلی تهدید شناخته‌شده‌ای پیدا نشد؛ این نتیجه تضمین سلامت سایت نیست.";
                out.put("verdict", verdict);
                out.put("host", lowerHost);
                out.put("reason", reason);
                out.put("signals", new JSONArray(signals));
                out.put("url", value);
                if (known) {
                    java.util.Set<String> updated = new java.util.HashSet<>(local);
                    updated.add(lowerHost);
                    getSharedPreferences("novashield_dns", MODE_PRIVATE).edit().putStringSet("blocked_domains", updated).apply();
                }
            } catch (Exception e) {
                try { out.put("verdict", "invalid"); out.put("reason", e.getMessage() == null ? "نشانی قابل بررسی نیست." : e.getMessage()); } catch (Exception ignored) {}
            }
            return out;
        }
        @JavascriptInterface public String inspectSharedLink(String raw) { return assessSharedLink(raw).toString(); }
        @JavascriptInterface public void openApprovedLink(String raw) {
            JSONObject assessment = assessSharedLink(raw);
            if (!"clear".equals(assessment.optString("verdict"))) {
                sendJs("msg('این پیوند تأیید نشده یا مسدود است؛ بازکردن آن مجاز نشد.');");
                return;
            }
            try {
                Uri uri = Uri.parse(assessment.getString("url"));
                Intent view = new Intent(Intent.ACTION_VIEW, uri);
                startActivity(Intent.createChooser(view, "بازکردن پیوند پس از تأیید شما"));
            } catch (Exception e) { sendJs("msg('بازکردن پیوند ممکن نشد.');"); }
        }

        @JavascriptInterface public boolean reportPhoneNumberAsSpam(String number) {
            if (number == null) return false;
            String normalized = number.replaceAll("\\D", "");
            if (normalized.length() < 7 || normalized.length() > 15) return false;
            android.content.SharedPreferences prefs = getSharedPreferences("novashield_phone_reputation", MODE_PRIVATE);
            java.util.Set<String> values = new java.util.HashSet<>(prefs.getStringSet("blocked_numbers", java.util.Collections.emptySet()));
            values.add(normalized);
            prefs.edit().putStringSet("blocked_numbers", values).apply();
            java.util.Set<String> trusted = new java.util.HashSet<>(prefs.getStringSet("trusted_numbers", java.util.Collections.emptySet()));
            trusted.remove(normalized);
            prefs.edit().putStringSet("trusted_numbers", trusted).apply();
            return true;
        }

        @JavascriptInterface public boolean removeBlockedPhoneNumber(String number) {
            if (number == null) return false;
            String normalized = number.replaceAll("\\D", "");
            android.content.SharedPreferences prefs = getSharedPreferences("novashield_phone_reputation", MODE_PRIVATE);
            java.util.Set<String> values = new java.util.HashSet<>(prefs.getStringSet("blocked_numbers", java.util.Collections.emptySet()));
            boolean changed = values.remove(normalized);
            prefs.edit().putStringSet("blocked_numbers", values).apply();
            return changed;
        }

        @JavascriptInterface public int getBlockedPhoneNumberCount() {
            return getSharedPreferences("novashield_phone_reputation", MODE_PRIVATE)
                    .getStringSet("blocked_numbers", java.util.Collections.emptySet()).size();
        }

        @JavascriptInterface public boolean trustPhoneNumber(String number) {
            if (number == null) return false;
            String normalized = number.replaceAll("\\D", "");
            if (normalized.length() < 7 || normalized.length() > 15) return false;
            android.content.SharedPreferences prefs = getSharedPreferences("novashield_phone_reputation", MODE_PRIVATE);
            java.util.Set<String> values = new java.util.HashSet<>(prefs.getStringSet("trusted_numbers", java.util.Collections.emptySet()));
            values.add(normalized);
            prefs.edit().putStringSet("trusted_numbers", values).apply();
            java.util.Set<String> blocked = new java.util.HashSet<>(prefs.getStringSet("blocked_numbers", java.util.Collections.emptySet()));
            blocked.remove(normalized);
            prefs.edit().putStringSet("blocked_numbers", blocked).apply();
            return true;
        }

        @JavascriptInterface public boolean removeTrustedPhoneNumber(String number) {
            if (number == null) return false;
            String normalized = number.replaceAll("\\D", "");
            android.content.SharedPreferences prefs = getSharedPreferences("novashield_phone_reputation", MODE_PRIVATE);
            java.util.Set<String> values = new java.util.HashSet<>(prefs.getStringSet("trusted_numbers", java.util.Collections.emptySet()));
            boolean changed = values.remove(normalized);
            prefs.edit().putStringSet("trusted_numbers", values).apply();
            return changed;
        }

        @JavascriptInterface public int getTrustedPhoneNumberCount() {
            return getSharedPreferences("novashield_phone_reputation", MODE_PRIVATE)
                    .getStringSet("trusted_numbers", java.util.Collections.emptySet()).size();
        }

        @JavascriptInterface public void clearSecurityAlerts() {
            getSharedPreferences("novashield_alerts", MODE_PRIVATE).edit().putString("items", "[]").apply();
            sendJs("onSecurityAlertsLoaded('[]');");
        }

        @JavascriptInterface public void clearCommunicationAlerts(String source) {
            if (!"sms_incoming".equals(source) && !"incoming_call".equals(source)) return;
            try {
                android.content.SharedPreferences prefs = getSharedPreferences("novashield_alerts", MODE_PRIVATE);
                JSONArray old = new JSONArray(prefs.getString("items", "[]"));
                JSONArray kept = new JSONArray();
                for (int i = 0; i < old.length(); i++) {
                    JSONObject item = old.optJSONObject(i);
                    if (item != null && !source.equals(item.optString("source"))) kept.put(item);
                }
                prefs.edit().putString("items", kept.toString()).apply();
                String encoded = Base64.encodeToString(kept.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8), Base64.NO_WRAP);
                sendJs("onSecurityAlertsLoaded(decodeBase64Utf8(atob('" + encoded + "')));");
            } catch (Exception ignored) { }
        }

        @JavascriptInterface public void startMonitoring() { runOnUiThread(() -> {
            try {
                Intent i = new Intent(MainActivity.this, MonitorService.class);
                if (Build.VERSION.SDK_INT >= 26) startForegroundService(i); else startService(i);
                sendJs("onMonitorState(true);");
            } catch (Exception e) { sendJs("onMonitorState(false);msg('شروع پایش پس‌زمینه ممکن نشد؛ مجوز اعلان‌ها و محدودیت‌های باتری را بررسی کن.');"); }
        }); }
        @JavascriptInterface public void requestPhoneStatePermission() {
            runOnUiThread(() -> {
                if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission("android.permission.READ_PHONE_STATE") != PackageManager.PERMISSION_GRANTED)
                    requestPermissions(new String[]{"android.permission.READ_PHONE_STATE"}, PHONE_STATE_PERMISSION_REQUEST);
                else { registerTelephonyDisplayCallback(); sendJs("onDeviceTelemetry(" + JSONObject.quote(deviceTelemetry()) + ");"); }
            });
        }
        @JavascriptInterface public String deviceTelemetry() {
            JSONObject out = new JSONObject();
            try {
                ConnectivityManager cm = (ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);
                Network n = cm == null ? null : cm.getActiveNetwork();
                NetworkCapabilities caps = n == null || cm == null ? null : cm.getNetworkCapabilities(n);
                out.put("network", caps == null ? "بدون اتصال فعال" :
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ? "Wi-Fi" :
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ? "داده همراه" : "شبکه دیگر");
                String mobile = "برای تشخیص نوع شبکه همراه، اجازه تلفن لازم است.";
                if (checkSelfPermission("android.permission.READ_PHONE_STATE") == PackageManager.PERMISSION_GRANTED) {
                    TelephonyManager tm = (TelephonyManager)getSystemService(TELEPHONY_SERVICE);
                    if (tm != null) {
                        int type = Build.VERSION.SDK_INT >= 24 ? tm.getDataNetworkType() : tm.getNetworkType();
                        if (!telephonyDisplayNetwork.isEmpty()) mobile = telephonyDisplayNetwork;
                        else if (Build.VERSION.SDK_INT >= 29 && type == TelephonyManager.NETWORK_TYPE_NR) mobile = "5G (NR-SA)";
                        else if (type == TelephonyManager.NETWORK_TYPE_LTE) mobile = "4G LTE";
                        else if (type == TelephonyManager.NETWORK_TYPE_HSPAP || type == TelephonyManager.NETWORK_TYPE_HSPA) mobile = "3G HSPA";
                        else if (type == TelephonyManager.NETWORK_TYPE_EDGE || type == TelephonyManager.NETWORK_TYPE_GPRS) mobile = "2G";
                        else mobile = "نوع شبکه همراه: " + type;
                    }
                }
                out.put("mobileNetwork", mobile);
                if (Build.VERSION.SDK_INT >= 29) {
                    PowerManager pm = (PowerManager)getSystemService(POWER_SERVICE);
                    int t = pm == null ? 0 : pm.getCurrentThermalStatus();
                    String[] levels = {"عادی","خفیف","متوسط","شدید","بحرانی","اضطراری","خاموشی"};
                    out.put("thermal", levels[Math.max(0, Math.min(t, levels.length - 1))]);
                    out.put("thermalApi", true);
                } else {
                    out.put("thermal", "API حرارتی دستگاه در این نسخه اندروید موجود نیست");
                    out.put("thermalApi", false);
                }
                Intent battery = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
                if (battery != null && battery.hasExtra("temperature"))
                    out.put("batteryTempC", battery.getIntExtra("temperature", -1) / 10.0);
                else out.put("batteryTempC", JSONObject.NULL);
                out.put("androidApi", Build.VERSION.SDK_INT);
            } catch (Exception e) { try { out.put("error", "اطلاعات کامل دستگاه در دسترس نیست"); } catch (Exception ignored) {} }
            return out.toString();
        }
        @JavascriptInterface public void stopMonitoring() { runOnUiThread(() -> { stopService(new Intent(MainActivity.this, MonitorService.class)); sendJs("onMonitorState(false);"); }); }
        @JavascriptInterface public void inspectFile() {
            runOnUiThread(() -> {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("*/*");
                startActivityForResult(i, PICK_FILE);
            });
        }
        @JavascriptInterface public void quarantineSelectedFile() {
            runOnUiThread(() -> {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("*/*");
                startActivityForResult(i, PICK_QUARANTINE_FILE);
            });
        }
        @JavascriptInterface public String getQuarantineItems() {
            return QuarantineStore.list(MainActivity.this).toString();
        }
        @JavascriptInterface public void deleteQuarantinedFile(String id) {
            if (id == null || !id.matches("[a-f0-9-]{36}")) return;
            executor.execute(() -> {
                try {
                    boolean deleted = QuarantineStore.delete(MainActivity.this, id);
                    String payload = QuarantineStore.list(MainActivity.this).toString();
                    String encoded = Base64.encodeToString(payload.getBytes(java.nio.charset.StandardCharsets.UTF_8), Base64.NO_WRAP);
                    sendJs("onQuarantineItems(decodeBase64Utf8(atob('" + encoded + "')));");
                    sendJs(deleted ? "msg('نسخه قرنطینه‌شده حذف شد.');" : "msg('حذف فایل قرنطینه‌شده انجام نشد.');");
                } catch (Exception ignored) {
                    sendJs("msg('حذف فایل قرنطینه‌شده ناموفق بود.');");
                }
            });
        }

        @JavascriptInterface public String networkStatus() {
            try {
                ConnectivityManager cm = (ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);
                Network n = cm.getActiveNetwork();
                NetworkCapabilities c = n == null ? null : cm.getNetworkCapabilities(n);
                if (c == null) return "اتصال شبکه فعال شناسایی نشد.";
                if (c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return "اتصال Wi-Fi فعال است؛ این برنامه ترافیک دستگاه را فیلتر نمی‌کند.";
                if (c.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) return "اتصال داده همراه فعال است؛ این برنامه ترافیک دستگاه را فیلتر نمی‌کند.";
                return "شبکه فعال است؛ نوع اتصال در دسترس نیست.";
            } catch (Exception e) { return "وضعیت شبکه در دسترس نیست."; }
        }


        @JavascriptInterface public String wifiSecurityStatus() {
            if (Build.VERSION.SDK_INT < 31) return "جزئیات نوع رمزنگاری Wi-Fi به Android 12 (API 31) یا بالاتر نیاز دارد.";
            try {
                ConnectivityManager cm = (ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);
                Network network = cm == null ? null : cm.getActiveNetwork();
                NetworkCapabilities caps = network == null || cm == null ? null : cm.getNetworkCapabilities(network);
                if (caps == null || !caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI))
                    return "در حال حاضر اتصال Wi-Fi فعال نیست.";
                Object transport = caps.getTransportInfo();
                if (!(transport instanceof WifiInfo)) return "اطلاعات امنیت شبکه Wi-Fi توسط سیستم ارائه نشد.";
                int security = ((WifiInfo) transport).getCurrentSecurityType();
                switch (security) {
                    case 0: return "شبکه باز (بدون رمزنگاری)؛ برای ورود یا انتقال اطلاعات حساس مناسب نیست.";
                    case 1: return "WEP قدیمی؛ این روش رمزنگاری ناامن و منسوخ است.";
                    case 2: return "شبکه شخصی مبتنی بر PSK (معمولاً WPA/WPA2).";
                    case 3: return "شبکه سازمانی مبتنی بر EAP.";
                    case 4: return "WPA3-Personal (SAE).";
                    case 5: return "WPA3-Enterprise.";
                    case 6: return "Enhanced Open (OWE)؛ رمزنگاری بدون گذرواژه.";
                    case 7: return "WAPI-PSK.";
                    case 8: return "WAPI-CERT.";
                    case 9: return "Passpoint Release 1/2.";
                    case 10: return "Passpoint Release 3.";
                    default: return "نوع امنیت Wi-Fi ناشناخته یا توسط سازنده پشتیبانی‌نشده است (کد " + security + ").";
                }
            } catch (Exception e) {
                return "خواندن نوع امنیت Wi-Fi ممکن نشد.";
            }
        }

        @JavascriptInterface public void requestNotificationPermission() {
            runOnUiThread(() -> {
                if (Build.VERSION.SDK_INT >= 33
                        && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
                    requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 2090);
                } else refreshPermissionStatus();
            });
        }

        @JavascriptInterface public boolean hasNotificationAccess() { return MainActivity.this.hasNotificationAccess(); }

        @JavascriptInterface public void openNotificationAccessSettings() {
            runOnUiThread(() -> { try { startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)); } catch (Exception e) { startActivity(new Intent(Settings.ACTION_SETTINGS)); } });
        }

        @JavascriptInterface public void requestSmsMonitoring() {
            runOnUiThread(() -> {
                if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission("android.permission.RECEIVE_SMS") != PackageManager.PERMISSION_GRANTED) {
                    requestPermissions(new String[]{"android.permission.RECEIVE_SMS"}, SMS_PERMISSION_REQUEST);
                } else refreshPermissionStatus();
            });
        }

        @JavascriptInterface public boolean hasSmsMonitoring() {
            return Build.VERSION.SDK_INT < 23 || checkSelfPermission("android.permission.RECEIVE_SMS") == PackageManager.PERMISSION_GRANTED;
        }

        private boolean isCallScreeningRoleHeld() {
            if (Build.VERSION.SDK_INT < 29) return false;
            android.app.role.RoleManager roles = getSystemService(android.app.role.RoleManager.class);
            return roles != null && roles.isRoleAvailable(android.app.role.RoleManager.ROLE_CALL_SCREENING)
                    && roles.isRoleHeld(android.app.role.RoleManager.ROLE_CALL_SCREENING);
        }

        @JavascriptInterface public boolean hasCallScreeningRole() { return isCallScreeningRoleHeld(); }

        @JavascriptInterface public void requestCallScreeningRole() {
            runOnUiThread(() -> {
                if (Build.VERSION.SDK_INT < 29) {
                    sendJs("msg('برای بررسی تماس به Android 10 یا جدیدتر نیاز است.');");
                    return;
                }
                android.app.role.RoleManager roles = getSystemService(android.app.role.RoleManager.class);
                if (roles == null || !roles.isRoleAvailable(android.app.role.RoleManager.ROLE_CALL_SCREENING)) {
                    sendJs("msg('نقش غربالگری تماس در این نسخه اندروید در دسترس نیست.');");
                    return;
                }
                if (roles.isRoleHeld(android.app.role.RoleManager.ROLE_CALL_SCREENING)) {
                    refreshPermissionStatus();
                    return;
                }
                startActivityForResult(roles.createRequestRoleIntent(android.app.role.RoleManager.ROLE_CALL_SCREENING), CALL_SCREENING_REQUEST);
            });
        }

        @JavascriptInterface public String listInstalledApps() {
            JSONArray out = new JSONArray();
            String[] sensitive = new String[]{ "android.permission.READ_CONTACTS", "android.permission.READ_SMS", "android.permission.RECORD_AUDIO", "android.permission.CAMERA", "android.permission.ACCESS_FINE_LOCATION", "android.permission.READ_CALL_LOG", "android.permission.READ_PHONE_STATE", "android.permission.READ_MEDIA_IMAGES", "android.permission.READ_MEDIA_VIDEO" };
            try {
                java.util.List<PackageInfo> packages = getPackageManager().getInstalledPackages(PackageManager.GET_PERMISSIONS | PackageManager.GET_SERVICES | PackageManager.GET_RECEIVERS);
                for (PackageInfo pi : packages) {
                    if (pi.applicationInfo == null || (pi.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0) continue;
                    JSONObject item = new JSONObject();
                    item.put("package", pi.packageName);
                    item.put("name", getPackageManager().getApplicationLabel(pi.applicationInfo).toString());
                    JSONArray granted = new JSONArray();
                    if (pi.requestedPermissions != null) for (int j=0;j<pi.requestedPermissions.length;j++) {
                        String p=pi.requestedPermissions[j];
                        if (pi.requestedPermissionsFlags != null && j<pi.requestedPermissionsFlags.length && (pi.requestedPermissionsFlags[j] & PackageInfo.REQUESTED_PERMISSION_GRANTED) != 0) {
                            for (String sensitivePermission : sensitive) if (sensitivePermission.equals(p)) granted.put(p);
                        }
                    }
                    item.put("sensitivePermissionsGranted", granted);
                    String apkPath = pi.applicationInfo.sourceDir;
                    item.put("apkSize", apkPath == null ? 0 : new java.io.File(apkPath).length());
                    item.put("apkSha256", apkPath == null ? "" : sha256File(apkPath));
                    item.put("debuggable", (pi.applicationInfo.flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0);
                    out.put(item);
                }
            } catch (Exception ignored) {}
            return out.toString();
        }

        private String scanCacheKey(PackageInfo info, java.io.File apk) {
            return "apk_" + Integer.toHexString((info.packageName + "|" + apk.getAbsolutePath()).hashCode());
        }

        private String scanFingerprint(PackageInfo info, java.io.File apk) {
            return info.packageName + "|" + info.lastUpdateTime + "|" + apk.length() + "|" + apk.lastModified();
        }

        private ThreatScanner.Result readCachedScan(PackageInfo info, java.io.File apk) {
            try {
                android.content.SharedPreferences cache = getSharedPreferences("novashield_scan_cache", MODE_PRIVATE);
                JSONObject saved = new JSONObject(cache.getString(scanCacheKey(info, apk), "{}"));
                if (!scanFingerprint(info, apk).equals(saved.optString("fingerprint"))) return null;
                JSONArray values = saved.optJSONArray("findings");
                java.util.List<String> findings = new java.util.ArrayList<>();
                if (values != null) for (int i = 0; i < values.length(); i++) findings.add(values.optString(i));
                return new ThreatScanner.Result(saved.optInt("score"), saved.optString("verdict"),
                        findings, saved.optString("sha256"));
            } catch (Exception ignored) {
                return null;
            }
        }

        private void writeCachedScan(PackageInfo info, java.io.File apk, ThreatScanner.Result result) {
            try {
                android.content.SharedPreferences cache = getSharedPreferences("novashield_scan_cache", MODE_PRIVATE);
                if (cache.getAll().size() > 400) cache.edit().clear().apply();
                JSONObject saved = new JSONObject();
                saved.put("fingerprint", scanFingerprint(info, apk));
                saved.put("score", result.score);
                saved.put("verdict", result.verdict);
                saved.put("sha256", result.sha256);
                JSONArray values = new JSONArray();
                for (String finding : result.findings) values.put(finding);
                saved.put("findings", values);
                cache.edit().putString(scanCacheKey(info, apk), saved.toString()).apply();
            } catch (Exception ignored) {
                // A cache write failure must never affect scan results.
            }
        }

        private void sendScanProgress(int done, int total, String label) {
            String safe = label == null ? "" : label;
            String encoded = Base64.encodeToString(safe.getBytes(java.nio.charset.StandardCharsets.UTF_8), Base64.NO_WRAP);
            sendJs("onInstalledThreatProgress(" + done + "," + total + ",decodeBase64Utf8(atob('" + encoded + "')));");
        }

        @JavascriptInterface public void scanInstalledThreats() {
            scanExecutor.execute(() -> {
                StringBuilder report = new StringBuilder("گزارش غربالگری امنیتی برنامه‌های نصب‌شده\n");
                int scanned = 0, high = 0, suspicious = 0, errors = 0, knownMatches = 0;
                org.json.JSONArray scanAlerts = new org.json.JSONArray();
                try {
                    int scannedApks = 0;
                    java.util.List<PackageInfo> packages = getPackageManager().getInstalledPackages(
                            PackageManager.GET_PERMISSIONS | PackageManager.GET_SERVICES | PackageManager.GET_RECEIVERS);
                    int totalVisible = 0;
                    for (PackageInfo candidate : packages) {
                        if (candidate.applicationInfo != null && (candidate.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) == 0) totalVisible++;
                    }
                    sendScanProgress(0, totalVisible, "آماده‌سازی فهرست برنامه‌ها");
                    for (PackageInfo pi : packages) {
                        if (pi.applicationInfo == null || (pi.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0) continue;
                        java.util.List<String> apkPaths = new java.util.ArrayList<>();
                        if (pi.applicationInfo.sourceDir != null) apkPaths.add(pi.applicationInfo.sourceDir);
                        if (pi.applicationInfo.splitSourceDirs != null) {
                            java.util.Collections.addAll(apkPaths, pi.applicationInfo.splitSourceDirs);
                        }
                        if (apkPaths.isEmpty()) {
                            errors++;
                            scanned++;
                            sendScanProgress(scanned, totalVisible, "مسیر APK برای " + pi.packageName + " در دسترس نیست");
                            continue;
                        }
                        boolean packageReported = false;
                        for (String apkPath : apkPaths) {
                            sendScanProgress(scanned, totalVisible,
                                    "در حال بررسی " + getPackageManager().getApplicationLabel(pi.applicationInfo)
                                            + " / " + new java.io.File(apkPath).getName());
                            try {
                                java.io.File apkFile = new java.io.File(apkPath);
                                ThreatScanner.Result result = readCachedScan(pi, apkFile);
                                if (result == null) {
                                    result = ThreatScanner.scan(apkFile, pi);
                                    writeCachedScan(pi, apkFile, result);
                                }
                                scannedApks++;
                                boolean knownMalware = ThreatIntel.isKnownMalwareHash(MainActivity.this, result.sha256);
                                if (knownMalware) knownMatches++;
                                if (knownMalware || result.score >= 40) high++;
                                else if (result.score >= 20) suspicious++;
                                // Persist actionable scan findings in the alert center, not only in the transient report.
                                if ((knownMalware || result.score >= 20) && scanAlerts.length() < 120) {
                                    try {
                                        JSONObject alert = new JSONObject();
                                        alert.put("app", getPackageManager().getApplicationLabel(pi.applicationInfo).toString());
                                        alert.put("title", knownMalware ? "تطابق هش با نمونه بدافزار شناخته‌شده" : "یافته نیازمند بررسی در اسکن APK");
                                        alert.put("package", pi.packageName);
                                        alert.put("score", knownMalware ? Math.max(100, result.score) : result.score);
                                        alert.put("source", "installed_apk_scan");
                                        alert.put("sha256", result.sha256);
                                        StringBuilder reasons = new StringBuilder();
                                        for (String finding : result.findings) {
                                            if (reasons.length() > 0) reasons.append("؛ ");
                                            reasons.append(finding);
                                        }
                                        if (knownMalware) {
                                            if (reasons.length() > 0) reasons.append("؛ ");
                                            reasons.append("تطابق دقیق SHA-256 با MalwareBazaar");
                                        }
                                        alert.put("reasons", reasons.toString());
                                        scanAlerts.put(alert);
                                    } catch (Exception ignored) { }
                                }
                                if ((knownMalware || result.score >= 20) && scanned <= 120) {
                                    if (!packageReported) {
                                        report.append("\n").append(getPackageManager().getApplicationLabel(pi.applicationInfo))
                                            .append(" (").append(pi.packageName).append(")\n");
                                        packageReported = true;
                                    }
                                    report.append("فایل: ").append(new java.io.File(apkPath).getName()).append("\n");
                                    if (knownMalware) report.append("تطابق دقیق SHA-256 با نمونه ثبت‌شده در MalwareBazaar — هشدار جدی\n");
                                    report.append(result.verdict).append(" | امتیاز قواعد محلی ").append(result.score).append("/100\n");
                                    for (String finding : result.findings) report.append("• ").append(finding).append("\n");
                                }
                            } catch (Exception e) { errors++; }
                        }
                        scanned++;
                        sendScanProgress(scanned, totalVisible, getPackageManager().getApplicationLabel(pi.applicationInfo).toString());
                    }
                    report.insert(0, "برنامه‌های غیرسیستمی قابل‌مشاهده: " + scanned + " | فایل‌های APK بررسی‌شده: " + scannedApks
                            + "\nتطابق با هش‌های MalwareBazaar: " + knownMatches
                            + "\nریسک بالا: " + high + " | مشکوک: " + suspicious + " | خطای بررسی: " + errors
                            + "\nپایگاه هش محلی: " + ThreatIntel.getHashCount(MainActivity.this) + " نمونه\n\n");
                    if (high == 0 && suspicious == 0) report.append("\nنشانه‌ای مطابق قواعد محلی پیدا نشد؛ این نتیجه تضمین سالم‌بودن برنامه‌ها نیست.");
                    report.append("\n\nاین بررسی ترکیبی از قواعد ایستا و تطبیق دقیق SHA-256 با فهرست اخیر MalwareBazaar است (در صورت دریافت موفق فهرست). فهرست فعلی فقط نمونه‌های اخیر را پوشش می‌دهد؛ نبود تطبیق به معنی سالم‌بودن نیست. رفتار زمان اجرا و تمام فایل‌های خصوصی بررسی نمی‌شوند و این قابلیت جایگزین موتور کامل تجاری یا Google Play Protect نیست.");
                } catch (Exception e) {
                    report.append("\nاسکن کامل نشد؛ دسترسی یا خواندن اطلاعات برنامه‌ها ناموفق بود.");
                }
                // Replace only the previous installed-APK scan alerts; preserve notification, SMS and call alerts.
                try {
                    android.content.SharedPreferences alertPrefs = getSharedPreferences("novashield_alerts", MODE_PRIVATE);
                    org.json.JSONArray previous = new org.json.JSONArray(alertPrefs.getString("items", "[]"));
                    org.json.JSONArray merged = new org.json.JSONArray();
                    for (int i = 0; i < previous.length(); i++) {
                        org.json.JSONObject item = previous.optJSONObject(i);
                        if (item != null && !"installed_apk_scan".equals(item.optString("source", ""))) merged.put(item);
                    }
                    for (int i = 0; i < scanAlerts.length(); i++) {
                        org.json.JSONObject item = scanAlerts.optJSONObject(i);
                        if (item != null) merged.put(item);
                    }
                    alertPrefs.edit().putString("items", merged.toString()).apply();
                    String alertsEncoded = Base64.encodeToString(merged.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8), Base64.NO_WRAP);
                    sendJs("onSecurityAlertsLoaded(decodeBase64Utf8(atob('" + alertsEncoded + "')));");
                } catch (Exception ignored) { }
                String encoded = Base64.encodeToString(report.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8), Base64.NO_WRAP);
                sendJs("onInstalledThreatScan(decodeBase64Utf8(atob('" + encoded + "')));");
            });
        }

        @JavascriptInterface public String saveThreatIntelKey(String key) {
            try {
                String value = key == null ? "" : key.trim();
                if (value.length() < 12 || value.length() > 256 || !value.matches("[A-Za-z0-9._-]+")) return "کلید واردشده معتبر به نظر نمی‌رسد.";
                javax.crypto.Cipher cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding");
                cipher.init(javax.crypto.Cipher.ENCRYPT_MODE, getOrCreateKey());
                byte[] encrypted = cipher.doFinal(value.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                getSharedPreferences("novashield_intel_credentials", MODE_PRIVATE).edit()
                    .putString("key_iv", Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP))
                    .putString("key_data", Base64.encodeToString(encrypted, Base64.NO_WRAP)).apply();
                return "کلید به‌صورت رمزگذاری‌شده در Android Keystore ذخیره شد.";
            } catch (Exception e) { return "ذخیره امن کلید ناموفق بود."; }
        }

        private String loadThreatIntelKey() throws Exception {
            android.content.SharedPreferences p = getSharedPreferences("novashield_intel_credentials", MODE_PRIVATE);
            String iv = p.getString("key_iv", null), data = p.getString("key_data", null);
            if (iv == null || data == null) return "";
            javax.crypto.Cipher cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(javax.crypto.Cipher.DECRYPT_MODE, getOrCreateKey(),
                new GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)));
            return new String(cipher.doFinal(Base64.decode(data, Base64.NO_WRAP)), java.nio.charset.StandardCharsets.UTF_8);
        }

        @JavascriptInterface public void lookupMalwareHash(String sha256) {
            executor.execute(() -> {
                String result;
                try {
                    String key = loadThreatIntelKey();
                    if (key.isEmpty()) throw new IllegalStateException("ابتدا کلید abuse.ch را در بخش پایگاه تهدید ذخیره کن.");
                    result = ThreatIntel.lookupMalwareHash(MainActivity.this, key, sha256);
                } catch (Exception e) { result = "جست‌وجوی آنلاین انجام نشد: " + e.getMessage(); }
                String encoded = Base64.encodeToString(result.getBytes(java.nio.charset.StandardCharsets.UTF_8), Base64.NO_WRAP);
                sendJs("onMalwareHashLookup(decodeBase64Utf8(atob('" + encoded + "')));");
            });
        }

        @JavascriptInterface public void refreshThreatIntel() {
            executor.execute(() -> {
                StringBuilder status = new StringBuilder();
                try {
                    String key = loadThreatIntelKey();
                    if (key.isEmpty()) throw new IllegalStateException("ابتدا کلید رایگان abuse.ch را در همین صفحه ذخیره کن.");
                    try {
                        ThreatIntel.UpdateResult r = ThreatIntel.refreshMalwareBazaar(MainActivity.this, key);
                        status.append("MalwareBazaar: ").append(r.count).append(" هش SHA-256 دریافت شد.\n");
                    } catch (Exception e) { status.append("MalwareBazaar: به‌روزرسانی ناموفق — ").append(e.getMessage()).append("\n"); }
                    try {
                        ThreatIntel.UpdateResult r = ThreatIntel.refreshUrlhaus(MainActivity.this, key);
                        status.append("URLhaus: ").append(r.count).append(" دامنه دریافت شد.\n");
                    } catch (Exception e) { status.append("URLhaus: به‌روزرسانی ناموفق — ").append(e.getMessage()).append("\n"); }
                    status.append("\nهش‌های محلی: ").append(ThreatIntel.getHashCount(MainActivity.this))
                        .append(" | دامنه‌های تهدید: ").append(ThreatIntel.getDomainCount(MainActivity.this));
                } catch (Exception e) { status.append("به‌روزرسانی اطلاعات تهدید انجام نشد: ").append(e.getMessage()); }
                String encoded = Base64.encodeToString(status.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8), Base64.NO_WRAP);
                sendJs("onThreatIntelUpdate(decodeBase64Utf8(atob('" + encoded + "')));");
            });
        }

        @JavascriptInterface public void openAppSettings() {
            runOnUiThread(() -> startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + getPackageName()))));
        }

        @JavascriptInterface public void clearAppCache() {
            executor.execute(() -> {
                try {
                    java.io.File dir = getCacheDir();
                    deleteChildren(dir);
                    sendJs("onNativeResult('پاک‌سازی حافظه موقت برنامه انجام شد.');");
                } catch (Exception e) { sendJs("onNativeResult('پاک‌سازی انجام نشد.');"); }
            });
        }

        @JavascriptInterface public void resetLocalSettings() {
            getSharedPreferences(PREFS, MODE_PRIVATE).edit().clear().apply();
            sendJs("onNativeResult('تنظیمات محلی برنامه بازنشانی شد؛ یادداشت رمزگذاری‌شده نیز پاک شد.');");
        }

        @JavascriptInterface public void saveSecureNote(String note) {
            executor.execute(() -> {
                try {
                    SecretKey key = getOrCreateKey();
                    Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
                    cipher.init(Cipher.ENCRYPT_MODE, key);
                    byte[] encrypted = cipher.doFinal(note.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                    String iv = Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP);
                    String data = Base64.encodeToString(encrypted, Base64.NO_WRAP);
                    getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString("vault_iv", iv).putString("vault_data", data).apply();
                    sendJs("onNativeResult('یادداشت با AES-GCM و کلید Android Keystore ذخیره شد.');");
                } catch (Exception e) { sendJs("onNativeResult('ذخیره امن یادداشت ناموفق بود.');"); }
            });
        }

        @JavascriptInterface public void loadSecureNote() {
            executor.execute(() -> {
                try {
                    android.content.SharedPreferences p = getSharedPreferences(PREFS, MODE_PRIVATE);
                    String iv = p.getString("vault_iv", null), data = p.getString("vault_data", null);
                    if (iv == null || data == null) { sendJs("onVaultLoaded('');"); return; }
                    Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
                    cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(),
                        new GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)));
                    String note = new String(cipher.doFinal(Base64.decode(data, Base64.NO_WRAP)), java.nio.charset.StandardCharsets.UTF_8);
                    String encoded = Base64.encodeToString(note.getBytes(java.nio.charset.StandardCharsets.UTF_8), Base64.NO_WRAP);
                    sendJs("onVaultLoaded(decodeBase64Utf8(atob('" + encoded + "')));");
                } catch (Exception e) { sendJs("onNativeResult('خواندن گاوصندوق ممکن نشد؛ ممکن است کلید دستگاه تغییر کرده باشد.');"); }
            });
        }
    }

    private SecretKey getOrCreateKey() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        if (ks.containsAlias(KEY_ALIAS)) return (SecretKey)ks.getKey(KEY_ALIAS, null);
        KeyGenerator kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        kg.init(new KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true).build());
        return kg.generateKey();
    }

    private void deleteChildren(java.io.File dir) {
        java.io.File[] files = dir.listFiles();
        if (files != null) for (java.io.File f : files) {
            if (f.isDirectory()) deleteChildren(f);
            f.delete();
        }
    }

    private void sendJs(String script) {
        runOnUiThread(() -> { if (webView != null) webView.evaluateJavascript(script, null); });
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == VPN_REQUEST) {
            if (resultCode == RESULT_OK) startDnsGuardService();
            else sendJs("onDnsGuardState(false,'اجازه VPN داده نشد؛ محافظ DNS فعال نیست.');");
            return;
        }
        if (requestCode == CALL_SCREENING_REQUEST) {
            refreshPermissionStatus();
            sendJs(resultCode == RESULT_OK ? "msg('نقش غربالگری تماس بررسی شد.');" : "msg('دسترسی غربالگری تماس فعال نشد.');");
            return;
        }
        if (requestCode == PICK_QUARANTINE_FILE && resultCode == RESULT_OK && data != null && data.getData() != null) {
            Uri selected = data.getData();
            executor.execute(() -> {
                try {
                    JSONObject item = QuarantineStore.quarantine(MainActivity.this, selected);
                    String payload = QuarantineStore.list(MainActivity.this).toString();
                    String encoded = Base64.encodeToString(payload.getBytes(java.nio.charset.StandardCharsets.UTF_8), Base64.NO_WRAP);
                    sendJs("onQuarantineItems(decodeBase64Utf8(atob('" + encoded + "')));");
                    String detail = "فایل در فضای خصوصی برنامه کپی شد. فایل اصلی حذف یا غیرفعال نشده است.\nSHA-256: " + item.optString("sha256");
                    sendJs("onQuarantineResult(" + JSONObject.quote(detail) + ");");
                } catch (Exception e) {
                    sendJs("onQuarantineResult('قرنطینه انجام نشد؛ فایل قابل‌دسترسی و سقف ۲۵۶ مگابایت را بررسی کن.');");
                }
            });
            return;
        }
        if (requestCode == PICK_FILE && resultCode == RESULT_OK && data != null && data.getData() != null) {
            Uri uri = data.getData();
            executor.execute(() -> {
                try {
                    String report = ApkAnalyzer.analyze(MainActivity.this, uri);
                    String encoded = Base64.encodeToString(report.getBytes(java.nio.charset.StandardCharsets.UTF_8), Base64.NO_WRAP);
                    sendJs("onFileInspection(decodeBase64Utf8(atob('" + encoded + "')));");
                } catch (Exception e) { sendJs("onFileInspection('خواندن یا بررسی فایل ناموفق بود.');"); }
            });
        }
    }

    @Override protected void onSaveInstanceState(Bundle outState) {
        if (webView != null) webView.saveState(outState);
        super.onSaveInstanceState(outState);
    }

    @Override public void onBackPressed() {
        if (webView != null && webView.canGoBack()) webView.goBack();
        else super.onBackPressed();
    }

    @Override protected void onDestroy() {
        stopVoiceRecognition();
        if (dnsReceiverRegistered) { try { unregisterReceiver(dnsStateReceiver); } catch (Exception ignored) {} dnsReceiverRegistered = false; }
        if (Build.VERSION.SDK_INT >= 31 && telephonyCallback != null) { try { ((TelephonyManager)getSystemService(TELEPHONY_SERVICE)).unregisterTelephonyCallback(telephonyCallback); } catch (Exception ignored) {} telephonyCallback = null; }
        if (webView != null) { webView.removeJavascriptInterface("NovaNative"); webView.destroy(); webView = null; }
        super.onDestroy();
    }
}