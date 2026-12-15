package com.quantumcaller.nexus

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.telecom.Call
import android.telecom.CallScreeningService
import java.util.concurrent.atomic.AtomicBoolean

class CallerScreeningService : CallScreeningService() {
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onScreenCall(details: Call.Details) {
        val rawNumber = details.handle?.schemeSpecificPart.orEmpty()
        val number = normalizeNumber(rawNumber)
        if (number == null) {
            respondToCall(details, allowResponse())
            return
        }

        val completed = AtomicBoolean(false)
        fun finish(remote: CommunityCallerResult?, error: String?) {
            if (!completed.compareAndSet(false, true)) return

            val localName = LocalData.entries(this).firstOrNull { sameNumber(it.number, number) }?.name
            val localReports = LocalData.reports(this).count { sameNumber(it.number, number) }
            // Community reports are informational; only the user's local auto-block setting can reject calls.
            val shouldBlock = localReports > 0 && LocalData.autoBlock(this)
            val title = if (remote?.verifiedOwner == true && !remote.publicName.isNullOrBlank()) {
                remote.publicName
            } else localName ?: "تماس ورودی: شماره ناشناس"

            val communityStatus = when (remote?.risk) {
                "reported_risk" -> "گزارش‌های جامعه: ریسک گزارش‌شده"
                "mostly_safe_reports" -> "گزارش‌های جامعه: بیشتر گزارش‌ها عادی"
                "mixed_reports" -> "گزارش‌های جامعه: گزارش‌های متناقض"
                "insufficient_data" -> "گزارش‌های جامعه: داده کافی نیست"
                else -> "بررسی آنلاین انجام نشد؛ ${error ?: "اتصال در دسترس نیست"}"
            }
            val counts = remote?.let {
                "۹۰ روز: ${it.reports90d} · اسپم ${it.spamReports} · کلاهبرداری ${it.scamReports} · تبلیغاتی ${it.telemarketingReports}"
            } ?: "گزارش محلی این گوشی: $localReports"
            val blockText = if (shouldBlock) " · طبق تنظیم شما مسدود شد" else ""
            showNotification(number, title, "$communityStatus · $counts$blockText")

            val response = CallResponse.Builder()
                .setDisallowCall(shouldBlock)
                .setRejectCall(shouldBlock)
                .setSkipCallLog(false)
                .setSkipNotification(false)
                .build()
            respondToCall(details, response)
        }

        // Return promptly to Android if the online reputation service stalls.
        mainHandler.postDelayed({ finish(null, "مهلت بررسی آنلاین تمام شد") }, 3200)
        CommunityCallerLookup.lookupForCall(this, rawNumber) { result, error ->
            finish(result, error)
        }
    }

    private fun allowResponse(): CallResponse = CallResponse.Builder()
        .setDisallowCall(false)
        .setRejectCall(false)
        .setSkipCallLog(false)
        .setSkipNotification(false)
        .build()

    private fun showNotification(number: String, title: String, details: String) {
        try {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= 26) {
                manager.createNotificationChannel(
                    NotificationChannel("caller_id", "شناسه تماس", NotificationManager.IMPORTANCE_DEFAULT)
                )
            }
            val builder = if (Build.VERSION.SDK_INT >= 26) {
                Notification.Builder(this, "caller_id")
            } else {
                @Suppress("DEPRECATION")
                Notification.Builder(this)
            }
            builder.setSmallIcon(android.R.drawable.sym_call_incoming)
                .setContentTitle(title)
                .setContentText("$number · $details")
                .setStyle(Notification.BigTextStyle().bigText("$number\n$details"))
                .setAutoCancel(true)
            manager.notify(number.hashCode(), builder.build())
        } catch (_: SecurityException) {
            // Notification permission may be disabled; call screening still responds.
        }
    }
}
