#!/usr/bin/env python3
"""Fast source-level regression checks for NovaShield security-critical invariants."""
from pathlib import Path

root = Path(__file__).resolve().parents[1]
scanner = (root / "app/src/main/java/com/novashield/guardian2090/ThreatScanner.java").read_text()
quarantine = (root / "app/src/main/java/com/novashield/guardian2090/QuarantineStore.java").read_text()
intel = (root / "app/src/main/java/com/novashield/guardian2090/ThreatIntel.java").read_text()
manifest = (root / "app/src/main/AndroidManifest.xml").read_text()
gradle = (root / "app/build.gradle").read_text()
workflow = (root / ".github/workflows/android.yml").read_text()
main = (root / "app/src/main/java/com/novashield/guardian2090/MainActivity.java").read_text()
apk_analyzer = (root / "app/src/main/java/com/novashield/guardian2090/ApkAnalyzer.java").read_text()
dns_guard = (root / "app/src/main/java/com/novashield/guardian2090/DnsGuardVpnService.java").read_text()
install_receiver = (root / "app/src/main/java/com/novashield/guardian2090/PackageInstallReceiver.java").read_text()
worker = (root / "app/src/main/java/com/novashield/guardian2090/ThreatIntelUpdateWorker.java").read_text()
gemini_worker = (root / "backend/cloudflare/novashield-gemini/worker.js").read_text()
html = (root / "app/src/main/assets/index.html").read_text()
scheduler = (root / "app/src/main/java/com/novashield/guardian2090/ThreatIntelUpdateScheduler.java").read_text()
background_scan = (root / "app/src/main/java/com/novashield/guardian2090/InstalledAppsScanWorker.java").read_text()
sms_receiver = (root / "app/src/main/java/com/novashield/guardian2090/SmsThreatReceiver.java").read_text()
call_screening = (root / "app/src/main/java/com/novashield/guardian2090/IncomingCallScreeningService.java").read_text()
event_store = (root / "app/src/main/java/com/novashield/guardian2090/SecurityEventStore.java").read_text()
monitor_service = (root / "app/src/main/java/com/novashield/guardian2090/MonitorService.java").read_text()
scan_scheduler = (root / "app/src/main/java/com/novashield/guardian2090/InstalledAppsScanScheduler.java").read_text()
package_review_rules = (root / "app/src/main/java/com/novashield/guardian2090/PackageReviewRules.java").read_text()

checks = {
    "privacy audit persists locally and is included in backup and PDF reports": "novaPrivacyAudit" in html and "localStorage.setItem('novaPrivacyAudit'" in html and "savedPrivacyAudit" in html,
    "security overview summarizes local reports and bounded recent event history": "novaSecurityOverview" in html and "novaRefreshSecurityOverview()" in html and "novaOverviewEvents" in html and "novaOverviewSchedule" in html and "novaOpsCenter" in html,
    "Java imports do not contain escaped newline text": r"\nimport" not in main.split("public class", 1)[0],
    "privacy audit returns bounded per-app sensitive permission details": "MAX_DETAIL_APPS = 100" in (root / "app/src/main/java/com/novashield/guardian2090/PrivacyAudit.java").read_text() and "detailsTruncated" in (root / "app/src/main/java/com/novashield/guardian2090/PrivacyAudit.java").read_text() and "grantedPermissions" in (root / "app/src/main/java/com/novashield/guardian2090/PrivacyAudit.java").read_text(),
    "Android PrintManager provides a user-controlled PDF save flow": "PrintManager" in main and "createPrintDocumentAdapter" in main and "printSecurityReport()" in html,
    "privacy audit UI renders app labels and permission details as text": "privacyAuditApps" in html and "app.permissions" in html and "textContent=String(app.label" in html,
    "English UI language toggle translates primary screens and restores Persian RTL": "novaLanguageToggle" in html and "novaUiLanguage" in html and "Local Reports Backup & Export" in html and "document.documentElement.dir=locale==='en'?'ltr':'rtl'" in html,
    "release version is 3.14.1 with version code 45": "versionName '3.14.1'" in gradle and "versionCode 45" in gradle,
    "Gemini proxy retries transient upstream failures with bounded per-attempt deadlines": "MAX_ATTEMPTS = 2" in gemini_worker and "ATTEMPT_TIMEOUT_MS = 14000" in gemini_worker and "[500, 502, 503, 504]" in gemini_worker and "await upstream.text()" in gemini_worker,
    "Gemini UI timeout leaves time for bounded Worker retries": "setTimeout(()=>controller.abort(),38000)" in html and "مهلت ۳۸ ثانیه‌ای" in html,

    "expanded Persian voice router supports device, DNS, quarantine, threat refresh and reports": "expanded, one-shot Persian voice command router" in html and "نمایش آخرین گزارش اسکن" in html and "فعال‌سازی محافظ DNS" in html and "نمایش قرنطینه" in html,
    "Wi-Fi security check reports active network security type on Android 12+": "wifiSecurityStatus()" in main and "getCurrentSecurityType()" in main and "wifiSecurityCheck()" in html and "ACCESS_WIFI_STATE" in manifest,
    "local health/network/privacy audit history has a dedicated clear control": "clearAuditLog()" in html and "localStorage.removeItem('novaAudit')" in html,
    "APK file scan history is stored locally and can be cleared independently": "novaFileScanHistory" in html and "clearFileScanReports()" in html,
    "installed-app scan report can be cleared independently": "clearInstalledScanReport()" in html and "novaInstalledScanReport" in html,
    "SMS and incoming-call reports are separated and independently clearable": "smsEventReports" in html and "callEventReports" in html and "clearCommunicationReports('sms_incoming')" in html and "clearCommunicationReports('incoming_call')" in html,
    "communication event clearing preserves unrelated security alerts": "clearCommunicationAlerts(String source)" in main and "!source.equals(item.optString(\"source\"))" in main,

    "bounded periodic installed-app screening is explicitly user-scheduled": "InstalledAppsScanWorker.class" in scan_scheduler and "hours, TimeUnit.HOURS" in scan_scheduler and "PACKAGES_PER_RUN = 20" in background_scan and "MAX_APKS_PER_PACKAGE = 8" in background_scan and "cancelUniqueWork(\"novashield-installed-apps-scan\")" in scheduler,
    "periodic scan stores findings without claiming clean results": "periodic_static_scan" in background_scan and "knownMalware" in background_scan and "اسکن ناقص" in background_scan,
    "automatic threat refresh is scheduled with network connectivity": "androidx.work:work-runtime" in gradle and "ThreatIntelUpdateScheduler.schedule(this)" in main and "NetworkType.CONNECTED" in scheduler and "12, TimeUnit.HOURS" in scheduler,
    "automatic updater uses encrypted saved credentials and both threat feeds": "AndroidKeyStore" in worker and "novashield_intel_credentials" in worker and "ThreatIntel.refreshMalwareBazaar" in worker and "ThreatIntel.refreshUrlhaus" in worker,

    "scanner deduplicates findings before scoring": "if (list.contains(finding) || list.size() >= MAX_FINDINGS) return 0;" in scanner,
    "native Base64 text callbacks decode UTF-8 before passing Persian strings to WebView": "decodeBase64Utf8(atob('" in main and "function decodeBase64Utf8(binary)" in (root / "app/src/main/assets/index.html").read_text(),
    "notification alert detail lines use actual line breaks": "'\\\\\\\\nامتیاز نشانه‌ها:" not in (root / "app/src/main/assets/index.html").read_text(),
    "shared links are routed to NovaShield for pre-open review": 'android.intent.action.SEND' in manifest and 'android.intent.action.PROCESS_TEXT' in manifest and "handleIncomingSharedText" in main,
    "link review uses fresh threat-domain and local DNS blocklists": "ThreatIntel.getThreatDomains(MainActivity.this)" in main and '"blocked_domains"' in main and "assessSharedLink" in main,
    "known malicious links are blocked from approved-open action": '"blocked".equals(assessment.optString("verdict"))' not in main and '!"clear".equals(assessment.optString("verdict"))' in main,
    "clean link status does not claim guaranteed safety": "این نتیجه تضمین سلامت سایت نیست" in main and "تهدید شناخته‌شده پیدا نشد" in (root / "app/src/main/assets/index.html").read_text(),
    "external link opening requires an explicit user button": "بازکردن با تأیید من" in (root / "app/src/main/assets/index.html").read_text() and "NovaNative.openApprovedLink(value)" in (root / "app/src/main/assets/index.html").read_text(),
    "permission onboarding explains notification preview scope and Android-controlled consent": "پیش‌نمایش اعلان‌های برنامه‌های دیگر" in (root / "app/src/main/assets/index.html").read_text() and "فعال‌سازی بررسی اعلان پیام‌رسان‌ها" in (root / "app/src/main/assets/index.html").read_text() and "ACTION_NOTIFICATION_LISTENER_SETTINGS" in main,
    "permission onboarding accurately documents user-initiated microphone access and avoids unrelated sensitive permissions": "فقط وقتی خودت دکمه میکروفون را لمس می‌کنی" in html and "همیشه‌شنوا نیست" in html and "android.permission.RECORD_AUDIO" in manifest and "startVoiceRecognition()" in main and "requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO}, VOICE_PERMISSION_REQUEST)" in main and "android.permission.READ_CONTACTS" not in manifest and "android.permission.READ_SMS" not in manifest,
    "notification alerts are persisted for review": 'novashield_alerts' in (root / "app/src/main/java/com/novashield/guardian2090/ThreatNotificationListener.java").read_text() and "getSecurityAlerts" in main,
    "notification alerts open the review screen directly": "open_security_alerts" in (root / "app/src/main/java/com/novashield/guardian2090/ThreatNotificationListener.java").read_text() and "onSecurityAlertFocus" in (root / "app/src/main/assets/index.html").read_text(),
    "notification links receive local threat-feed verdicts": '"linkVerdict"' in (root / "app/src/main/java/com/novashield/guardian2090/ThreatNotificationListener.java").read_text() and "ThreatIntel.getThreatDomains(this)" in (root / "app/src/main/java/com/novashield/guardian2090/ThreatNotificationListener.java").read_text(),
    "incoming SMS monitoring is opt-in and broadcast-only": "android.permission.RECEIVE_SMS" in manifest and '<receiver android:name=".SmsThreatReceiver"' in manifest and "android.provider.Telephony.SMS_RECEIVED" in manifest and "Telephony.Sms.Intents.getMessagesFromIntent" in sms_receiver,
    "SMS monitoring does not request historical message access": "android.permission.READ_SMS" not in manifest and 'new String[]{"android.permission.READ_SMS"}' not in main,
    "SMS alerting separates known feed matches from heuristic suspicion": "knownThreat ? \"malicious\"" in sms_receiver and "SecurityEventStore.record" in sms_receiver,
    "incoming call screening uses Android's user-approved role": "ROLE_CALL_SCREENING" in main and "BIND_SCREENING_SERVICE" in manifest and "respondToCall(details, response)" in call_screening,
    "call screening does not record audio or request call-log access": "READ_CALL_LOG" not in manifest and "AudioRecord" not in main and "MediaRecorder" not in main and "صدای مکالمه" in (root / "app/src/main/assets/index.html").read_text(),
    "SMS and call permissions are controlled from the in-app onboarding": "requestSmsMonitoring()" in (root / "app/src/main/assets/index.html").read_text() and "requestCallScreeningRole()" in (root / "app/src/main/assets/index.html").read_text() and "onMonitoringPermissionStatus" in main,
    "communication event store persists metadata without message body": "novashield_alerts" in event_store and "message bodies" in event_store and "call audio" in event_store and "item.put(\"reasons\"" in event_store,
    "notification text heuristics never auto-block domains": "if (score >= 3)" not in (root / "app/src/main/java/com/novashield/guardian2090/ThreatNotificationListener.java").read_text(),
    "known threat domains can be added to DNS denylist": '"blocked_domains"' in (root / "app/src/main/java/com/novashield/guardian2090/ThreatNotificationListener.java").read_text() and '"malicious".equals(link.verdict)' in (root / "app/src/main/java/com/novashield/guardian2090/ThreatNotificationListener.java").read_text(),
    "Android can route web links to optional pre-open review": 'android.intent.action.VIEW' in manifest and 'android.intent.category.BROWSABLE' in manifest and 'intent.setData(null)' in main,
    "WebView blocks mixed-content downgrade requests": "MIXED_CONTENT_NEVER_ALLOW" in main,
    "WebView cannot open unsolicited JavaScript windows": "setJavaScriptCanOpenWindowsAutomatically(false)" in main and "setSupportMultipleWindows(false)" in main,
    "WebView Safe Browsing is enabled on supported Android versions": "setSafeBrowsingEnabled(true)" in main and "Build.VERSION_CODES.O" in main,
    "boot receiver permission check is present": 'has(info, "android.permission.RECEIVE_BOOT_COMPLETED")) {' in scanner,
    "direct threat lookup validates exact returned SHA-256": "sha256.equalsIgnoreCase(returnedHash)" in intel,
    "threat hash indicators expire after 14 days": "HASH_FEED_MAX_AGE_MS = 14L * 24L * 60L * 60L * 1000L" in intel and 'isFresh(prefs.getLong("hashes_updated", 0L), HASH_FEED_MAX_AGE_MS)' in intel,
    "URLhaus domains expire after 48 hours": "DOMAIN_FEED_MAX_AGE_MS = 48L * 60L * 60L * 1000L" in intel and 'isFresh(prefs.getLong("domains_updated", 0L), DOMAIN_FEED_MAX_AGE_MS)' in intel,
    "single-hash lookups do not refresh the whole feed timestamp": '.putLong("hashes_updated", System.currentTimeMillis()).apply();' not in intel,
    "hash feed refresh replaces rather than revives stale indicators": "Replace the previous feed snapshot" in intel and '.putStringSet(HASHES, new java.util.LinkedHashSet<>(hashes))' in intel,
    "direct exact hash lookups have an independent expiry timestamp": 'putLong("lookup_time_" + normalizedHash, System.currentTimeMillis())' in intel and 'isFresh(prefs.getLong("lookup_time_" + normalizedHash, 0L), HASH_FEED_MAX_AGE_MS)' in intel,
    "threat feed snapshot is bounded by upstream batch and response limits": "selector=100" in intel and "2 * 1024 * 1024" in intel,
    "cleartext network traffic is disabled": 'android:usesCleartextTraffic="false"' in manifest,
    "release version is 3.14.1 with Android 6 minimum and target SDK 36": "versionName '3.14.1'" in gradle and "versionCode 45" in gradle and "minSdk 23" in gradle and "targetSdk 36" in gradle,
    "privacy audit reports granted sensitive permissions without storing message content": "runPrivacyAudit" in main and "PrivacyAudit.inspect" in main and "مجوزهای حساس" in (root / "app/src/main/assets/index.html").read_text(),
    "privacy audit is bounded to visible third-party package metadata": "GET_PERMISSIONS" in (root / "app/src/main/java/com/novashield/guardian2090/PrivacyAudit.java").read_text() and "FLAG_SYSTEM" in (root / "app/src/main/java/com/novashield/guardian2090/PrivacyAudit.java").read_text(),
    "monitor service declares user-visible specialUse foreground monitoring": "FOREGROUND_SERVICE_SPECIAL_USE" in manifest and "PROPERTY_SPECIAL_USE_FGS_SUBTYPE" in manifest,
    "monitor service is a visible event-driven foreground observer": "registerDefaultNetworkCallback" in (root / "app/src/main/java/com/novashield/guardian2090/MonitorService.java").read_text() and "startForeground(" in (root / "app/src/main/java/com/novashield/guardian2090/MonitorService.java").read_text() and "addThermalStatusListener" in (root / "app/src/main/java/com/novashield/guardian2090/MonitorService.java").read_text(),
    "release signing is mandatory": "if (!hasReleaseSigning)" in gradle and "signingConfigs.debug" not in gradle,
    "workflow rejects missing signing secrets": "Required release-signing secret" in workflow,
    "workflow verifies APK certificate": "apksigner" in workflow and "certificate SHA-256 digest:" in workflow,
    "installed scan includes service and receiver metadata": "PackageManager.GET_SERVICES | PackageManager.GET_RECEIVERS" in main,
    "installed APK scan findings are persisted in the alert center and refreshed in the UI": '"installed_apk_scan"' in main and "scanAlerts" in main and "onSecurityAlertsLoaded(decodeBase64Utf8(atob('" in main,
    "alert details show readable multiline source and SHA-256 evidence": "lines.join('\\\\n')" in html and "item.sha256" in html and "item.source" in html,
    "local audit history has its own independent clear action": "localStorage.removeItem('novaAudit')" in html and "function clearAuditLog()" in html and "function clearGeminiReport()" in html,
    "alert center distinguishes local reload from online threat-feed refresh": "بارگذاری دوباره هشدارها" in html and "برای دریافت فید اینترنتی" in html,
    "installed scan iterates split APKs": "splitSourceDirs" in main,
    "new package install broadcast is registered": 'android.intent.action.PACKAGE_ADDED' in manifest and '<receiver android:name=".PackageInstallReceiver"' in manifest,
    "package updates trigger another install-time scan": "Intent.ACTION_PACKAGE_REPLACED" in install_receiver and "android.intent.action.PACKAGE_REPLACED" in manifest,
    "install-time scan is asynchronous and finishes its broadcast": "goAsync()" in install_receiver and "pending.finish()" in install_receiver,
    "install-time scan screens split APKs with a hard count limit": "splitSourceDirs" in install_receiver and "MAX_APK_FILES = 16" in install_receiver,
    "install-time alerts honor known hashes, user deny labels and user allow labels without suppressing known malware": "knownMalware || userDenied || (highestScore >= 20 && !userAllowed)" in install_receiver and "recordPackageScreening" in install_receiver,
    "DEX budget exhaustion marks scan incomplete": "scannedBytes >= MAX_DEX_BYTES" in scanner,
    "native ELF scanning has an independent hard byte budget": "MAX_NATIVE_BYTES = 24 * 1024 * 1024" in scanner and "nativeScannedBytes >= MAX_NATIVE_BYTES" in scanner,
    "native library screening validates ELF headers": "hasValidElfHeader(nativeBytes)" in scanner and "elfClass != 1 && elfClass != 2" in scanner and "machine == 183" in scanner,
    "native scanner checks known instrumentation markers": '"frida-gadget"' in scanner and '"gum-js-loop"' in scanner,
    "user-selected APK import has a hard size limit": "MAX_APK_BYTES = 256L * 1024L * 1024L" in apk_analyzer and "size > MAX_APK_BYTES" in apk_analyzer,
    "APK import is hashed during the bounded copy": "sha.update(buffer, 0, n)" in apk_analyzer and "temp.length() != size" in apk_analyzer,
    "DNS threat domains are logged and notified when blocked for IPv4 and IPv6": dns_guard.count("if(blocked) reportBlockedDomain(domain);") == 2 and "novashield_dns_events" in dns_guard and "ارتباط مشکوک مسدود شد" in dns_guard,
    "DNS threat blocks are persisted in the security alert center": '"blockedDomain"' in dns_guard and '"novashield_alerts"' in dns_guard,
    "DNS block notifications are throttled per domain": "6L*60L*60L*1000L" in dns_guard,
    "DNS upstream replies are transaction and question validated": "validDnsResponse(q,response)" in dns_guard and "u16(query,0)!=u16(response,0)" in dns_guard,
    "DNS upstream socket is pinned to the resolver endpoint": "socket.connect(InetAddress.getByName(server),53)" in dns_guard,
    "fragmented IPv4 packets are not misparsed as DNS": "(u16(p,6)&0x3fff)!=0" in dns_guard,
    "CodeQL analyzes Java and Kotlin on pull requests and a weekly schedule": "github/codeql-action/init@v3" in (root / ".github/workflows/codeql.yml").read_text() and "schedule:" in (root / ".github/workflows/codeql.yml").read_text() and "languages: java-kotlin" in (root / ".github/workflows/codeql.yml").read_text(),
    "Dependabot tracks Gradle and GitHub Actions dependencies": 'package-ecosystem: "gradle"' in (root / ".github/dependabot.yml").read_text() and 'package-ecosystem: "github-actions"' in (root / ".github/dependabot.yml").read_text(),
    "Gemini uses current Interactions API with server-side storage disabled": "/v1beta/interactions" in gemini_worker and "store: false" in gemini_worker and 'type === "model_output"' in gemini_worker and "generateContent" not in gemini_worker,
    "Gemini upstream failures return bounded diagnostics with API key redaction": "providerMessage" in gemini_worker and "providerCode" in gemini_worker and 'split(apiKey).join("[redacted]")' in gemini_worker,
    "Gemini upstream calls have bounded per-attempt timeouts through response-body reading": "new AbortController()" in gemini_worker and "ATTEMPT_TIMEOUT_MS = 14000" in gemini_worker and "await upstream.text()" in gemini_worker and "clearTimeout(timeout)" in gemini_worker,
    "Gemini generation uses a latency-conscious bounded configuration": 'thinking_level: "low"' in gemini_worker and "max_output_tokens: 512" in gemini_worker,
    "Gemini diagnostics are shown in the Android UI": "d.providerMessage" in html and "d.providerCode" in html,
    "Gemini health and end-to-end handlers are async before awaiting fetch": "async function checkGeminiStatus(){" in html and "async function testGeminiEndToEnd(){" in html and "\nfunction checkGeminiStatus(){" not in html and "\nfunction testGeminiEndToEnd(){" not in html,
    "native module buttons do not receive a second mismatched click-action map": "document.querySelectorAll('.module').forEach((x,i)=>{const actions=" not in html and "Module cards are native buttons" in html,
    "Gemini timeout has an explicit local message-screening fallback": "localMessageRiskReview(text)" in html and "فقط غربالگری محلی است" in html and "مهلت ۳۸ ثانیه‌ای" in html,
    "caller blocking is opt-in for numbers explicitly added by the user": "reportPhoneNumberAsSpam" in main and '"blocked_numbers"' in main and "isLocallyBlocked(number)" in call_screening and ".setRejectCall(blocked)" in call_screening,
    "caller blocklist has user-facing add and remove controls": "reportCallerNumberAsSpam()" in html and "removeCallerNumberBlock()" in html,
    "caller allowlist is opt-in and stored locally on device": "trustPhoneNumber" in main and '"trusted_numbers"' in main and "isLocallyTrusted(number)" in call_screening,
    "trusted callers are labeled green only after explicit user marking": 'trusted ? "safe"' in call_screening and "مورد اعتماد (ثبت دستی)" in html,
    "unknown callers are never labeled safe by default": '"unknown"' in call_screening and "ناشناس / نیازمند احتیاط" in html,
    "SMS sender trust is overridden by suspicious or known malicious signals": "userTrusted ? \"safe\"" in sms_receiver and "score > 0" in sms_receiver and "knownThreat ? \"malicious\"" in sms_receiver,
    "communication reports use distinct red amber and green visual states": "'#ff647c'" in html and "'#55ffc0'" in html and "'#ffd36a'" in html,
    "incoming call and SMS notifications are tinted by their risk state": "setColor(alertColor)" in event_store and "Notification.CATEGORY_CALL" in event_store,
    "incoming SMS from user-reported spam numbers is raised for review": "isUserReportedNumber(context, sender)" in sms_receiver and "فرستنده قبلاً توسط کاربر" in sms_receiver,
    "SMS screening examines up to eight distinct links rather than only the first": "inspectedLinks < 8" in sms_receiver and "inspectedHosts.add(host)" in sms_receiver,
    "SMS screening flags known shorteners, plaintext HTTP, IP hosts and punycode for review": "isKnownShortener(normalizedHost)" in sms_receiver and '"http".equalsIgnoreCase(uri.getScheme())' in sms_receiver and "normalizedHost.contains(\"xn--\")" in sms_receiver,
    "SMS screening checks each URL against both current threat feed and local denylist": "for (String domain : feedDomains)" in sms_receiver and "for (String domain : localBlocked)" in sms_receiver and "feedMatch" in sms_receiver,
    "outgoing SMS and calls are not falsely claimed as monitored": "پیامک و تماس خروجی در این نسخه پایش نمی‌شوند." in html,
    "DNS forwarding fails closed if VPN socket protection fails": "if (!protect(socket))" in dns_guard,
    "threat updater retries unless both feeds refresh successfully": "hashesUpdated && domainsUpdated" in worker,
    "SMS phishing checks flag impersonation and remote-access app requests": "IMPERSONATION.matcher(text).find()" in sms_receiver and "REMOTE_ACCESS.matcher(text).find()" in sms_receiver,
    "valid empty MalwareBazaar snapshots replace stale hashes": "A valid no_results response is an empty snapshot" in intel and "putStringSet(HASHES" in intel,
    "scanner correlates Accessibility, credential and overlay indicators": "احتمال فیشینگ یا سرقت ورودی" in scanner and "TYPE_APPLICATION_OVERLAY" in scanner,
    "scanner correlates private communication data with background network activity": "احتمال خروج داده" in scanner and "contactscontract" in scanner and "workmanager" in scanner,
    "scanner flags dynamic code loading combined with decryption": "بارگذاری پنهان کد" in scanner and "inmemorydexclassloader" in scanner and "aes/gcm" in scanner,
    "scanner checks encryption and file deletion combinations without declaring them definitive": "عملیات رمزنگاری، حذف فایل" in scanner and "کاربرد پشتیبان‌گیری یا رمزگذاری مشروع" in scanner,
    "scanner correlates device identifiers with background network activity": "شناسه دستگاه، ارتباط شبکه و اجرای پس‌زمینه" in scanner,
    "user-selected quarantine copies files into app-private storage with a hard size cap": 'getFilesDir(), "quarantine"' in quarantine and "MAX_BYTES = 256L * 1024L * 1024L" in quarantine,
    "quarantine computes SHA-256 and removes partial copies on failure": 'MessageDigest.getInstance("SHA-256")' in quarantine and "target.delete()" in quarantine,
    "quarantine is user-selected and does not claim to remove the original": "ACTION_OPEN_DOCUMENT" in main and "PICK_QUARANTINE_FILE" in main and "فایل اصلی حذف یا غیرفعال نشده است" in main,
    "quarantine entries can be listed and individually deleted": "getQuarantineItems()" in main and "deleteQuarantinedFile(String id)" in main and "QuarantineStore.delete" in main,
    "quarantine dashboard explains copy-only scope": "فایل اصلی حذف یا غیرفعال نمی‌شود" in html and "onQuarantineItems" in html and "quarantineSelectedFile" in html,
    "foreground monitor records only local network and thermal state changes": "recordLocalMonitorEvent" in monitor_service and '"monitor_network"' in monitor_service and '"monitor_thermal"' in monitor_service,
    "device monitor event records contain no app traffic or message content": "پایش دستگاه" in monitor_service and "networkState" in monitor_service and "thermalState" in monitor_service and "no traffic" in monitor_service,
    "alert details show APK findings, incomplete status and link reasoning": "item.findings" in html and "item.incomplete" in html and "item.linkReason" in html and "item.knownMalware" in html,
    "install and update screenings are recorded locally with bounded metadata and findings": "recordPackageScreening" in event_store and '"package_install_screening"' in event_store and "knownMalware" in event_store and "scannedFiles" in event_store and "incomplete" in event_store,
    "package install and update receiver records each completed bounded screening": "SecurityEventStore.recordPackageScreening" in install_receiver and "غربالگری" in install_receiver and "result.findings" in install_receiver,
    "user-confirmed uninstall request uses Android system package deletion UI": "requestPackageUninstall" in main and "Intent.ACTION_DELETE" in main and "NovaNative.requestPackageUninstall(item.package)" in html and "تأییدیه سیستمی اندروید" in html,
    "app removal guidance requires user confirmation and Android settings": "بررسی مجوزها و گزینه حذف برنامه" in html and "NovaNative.openPackageSecuritySettings(item.package)" in html and "NovaShield بدون اجازه تو برنامه را حذف نمی‌کند" in html,
    "high-risk install findings ask the user before opening Android uninstall confirmation": "آیا اجازه می‌دهی NovaShield صفحه تأیید حذف این برنامه را باز کند؟" in html and "بله، درخواست حذف را باز کن" in html and "خیر، فعلاً حذف نکن" in html and "NovaNative.requestPackageUninstall(item.package)" in html,
    "declining guided cleanup leaves the installed app unchanged": "درخواست حذف رد شد؛ هیچ تغییری در برنامه ایجاد نشد." in html,
    "shared-link screening flags unencrypted HTTP links for review": '"http".equalsIgnoreCase(scheme)' in main and "ارتباط HTTP رمزگذاری‌شده نیست" in main,
    "shared-link screening flags unusual explicit ports": "port != -1 && port != 80 && port != 443" in main,
    "shared-link screening detects internationalized and punycode hostnames": "internationalizedHost" in main and "Punycode" in main,
    "shared-link screening checks excessive subdomains and long hostnames": "labels > 5" in main and "lowerHost.length() > 100" in main,
    "shared-link screening checks credential-related URL paths and query strings": "lowerTargetFolded" in main and "credential" in main,
    "shared-link screening recognizes common URL shorteners without resolving them": '"bit.ly"' in main and '"tinyurl.com"' in main and "پیوند کوتاه‌شده است" in main,
    "shared-link review returns structured signals and never auto-opens review results": 'out.put("signals", new JSONArray(signals))' in main and '"review".equals(assessment.optString("verdict"))' not in main and 'if (!"clear".equals(assessment.optString("verdict")))' in main,

    "local backup exports only the three documented browser-side report stores": "novaLocalReportSnapshot()" in html and "novaInstalledScanReport" in html and "novaFileScanHistory" in html and "novaAudit" in html and "schemaVersion:1" in html,
    "local backup import enforces schema, size, allowlist and user confirmation": "file.size>2*1024*1024" in html and "allowed=['novaInstalledScanReport','novaFileScanHistory','novaAudit']" in html and "window.confirm(" in html and "importLocalSecurityBackup(event)" in html,

    "operations center provides explicit self-reported posture scoring and disclosure": 'id="novaOpsCenter"' in html and "چک‌لیست خوداظهاری است" in html and "novaOpsScore" in html,
    "allow and deny package lists validate package identifiers and are explicitly advisory only": "novaOpsSavePackageRules" in html and "novaOpsPackageRules" in html and "نصب، اجرا یا حذف برنامه‌ها را مسدود نمی‌کنند" in html,
    "daily and weekly reports merge bounded local and native scan events": "novaOpsShowReport(1)" in html and "novaOpsShowReport(7)" in html and "slice(-300)" in html and "getOperationsEvents()" in html and "OpsEventStore.list" in main,
    "user scan schedule uses persistent WorkManager periodic work and validates a bounded 24-168 hour interval": "enqueueUniquePeriodicWork" in scan_scheduler and "PeriodicWorkRequest" in scan_scheduler and "hours < 24 || hours > 168" in scan_scheduler and "ExistingPeriodicWorkPolicy.UPDATE" in scan_scheduler,
    "manual scan requests a unique bounded one-time worker": "enqueueUniqueWork" in scan_scheduler and "OneTimeWorkRequest" in scan_scheduler and "InstalledAppsScanWorker.class" in scan_scheduler,
    "native bridge exposes scheduling, cancellation and schedule status": "scheduleInstalledAppScan(int hours)" in main and "cancelInstalledAppScan()" in main and "getInstalledAppScanSchedule()" in main,
    "package review rules validate and bound package identifiers": "value.matches" in package_review_rules and "out.size() < 200" in package_review_rules and "rawJson.length() > 24000" in package_review_rules,
    "allow rules never suppress known malware and deny rules remain advisory": "userAllowed && !userDenied" in background_scan and "known" in background_scan and "userDenylisted" in background_scan and "userDenied" in install_receiver,
    "operations dashboard synchronizes package labels and WorkManager scheduling with native Android": "setPackageReviewLists(JSON.stringify(rules))" in html and "scheduleInstalledAppScan(hours)" in html and "runInstalledAppScanNow()" in html and "cancelInstalledAppScan()" in html,
    "scan scheduling disclosure explains Android background execution deferrals": "WorkManager" in html and "Doze" in html and "setInterval(checkSchedule,60000)" not in html,
    "security report export labels itself as existing local data rather than a fresh scan": "این خروجی اسکن تازه‌ای اجرا نمی‌کند" in html and "downloadLocalSecurityReport()" in html,

    "3.14 alert triage filters stored alerts by advisory severity": "novaSetAlertFilter" in html and "novaCachedSecurityAlerts" in html and "knownMalware===true" in html and "score>=40" in html,
    "3.14 permission manager opens Android settings from stored privacy audit data": "novaRenderPermissionManager" in html and "novaPrivacyAudit" in html and "openPackageSecuritySettings" in html,
    "3.14 scan history stores completed app and file scans with bounded retention": "novaRecordScanHistory" in html and "novaScanHistory" in html and "slice(0,30)" in html and "historyRetentionDays" in html,
    "3.14 network status preserves DNS Guard scope disclosure": "novaRefreshNetworkProtection" in html and "onDnsGuardState" in html and "DoH/DoT" in html,
    "3.14 local backup includes scan history and user settings with bounded allowlisted restore": "snapshot.schemaVersion=2" in html and "novaAdvancedSettings" in html and "novaScanHistory" in html and "file.size>2*1024*1024" in html and "entries.some(([k,v])=>!allowed.includes(k)" in html,
    "3.14 advanced settings are local and user-controlled": "novaSaveAdvancedSettings" in html and "showAlertGuidance" in html and "historyRetentionDays" in html,
    "Android version is 3.14.1 with versionCode 45": "versionName '3.14.1'" in gradle and "versionCode 45" in gradle,
    "Android speech recognition service is visible under package visibility rules": '<action android:name="android.speech.RecognitionService"/>' in manifest,
    "WebView content is kept below Android system bars": "setDecorFitsSystemWindows(true)" in main and "setDecorFitsSystemWindows(false)" not in main,

}
for name, passed in checks.items():
    print(("PASS" if passed else "FAIL") + ": " + name)
if not all(checks.values()):
    raise SystemExit(1)
