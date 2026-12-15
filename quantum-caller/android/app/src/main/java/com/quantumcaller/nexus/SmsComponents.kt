package com.quantumcaller.nexus

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Telephony
import java.util.Locale

data class SmsRiskResult(val label: String, val explanation: String, val level: Int)

object SmsRiskAnalyzer {
    private val urlPattern = Regex("""(?:https?://|www\.)[^\s<>]+""", RegexOption.IGNORE_CASE)
    private val pressurePattern = Regex(
        """فوری|همین\s*الان|مسدود|مسدودی|جایزه|برنده|واریز|برداشت|حساب\s*بانکی|کارت\s*بانکی|تأیید\s*حساب|suspended|urgent|prize|winner|bank account|verify account""",
        RegexOption.IGNORE_CASE
    )
    private val secretRequestPattern = Regex(
        """(?:ارسال|اعلام|بفرستید|وارد\s*کنید|ارائه\s*کنید).{0,35}(?:رمز|کد\s*تأیید|رمز\s*پویا|cvv|password|one.time.code|otp)""",
        RegexOption.IGNORE_CASE
    )
    private val otpPattern = Regex(
        """کد\s*(?:تأیید|ورود|یکبارمصرف)|رمز\s*پویا|verification code|one.time password|\bOTP\b""",
        RegexOption.IGNORE_CASE
    )

    fun analyze(body: String): SmsRiskResult {
        val text = body.lowercase(Locale.ROOT)
        val hasLink = urlPattern.containsMatchIn(text)
        val asksForSecret = secretRequestPattern.containsMatchIn(text)
        val pressure = pressurePattern.containsMatchIn(text)
        return when {
            asksForSecret || (hasLink && pressure) ->
                SmsRiskResult("نشانه‌های مشکوک", "درخواست اطلاعات محرمانه یا پیوند همراه با پیام فوری دیده شد؛ روی پیوند نزنید و اطلاعات بانکی/کد را ارسال نکنید.", 2)
            hasLink ->
                SmsRiskResult("پیوند نیازمند احتیاط", "پیام دارای پیوند است. نشانی را مستقل بررسی کنید و اطلاعات ورود را در صفحه بازشده وارد نکنید.", 1)
            otpPattern.containsMatchIn(text) ->
                SmsRiskResult("پیام دارای کد تأیید", "کد یکبارمصرف را حتی برای فردی که ادعا می‌کند از بانک یا پشتیبانی تماس گرفته، نفرستید.", 1)
            else ->
                SmsRiskResult("نشانه واضحی پیدا نشد", "این بررسی فقط الگوهای ساده را می‌سنجد و سالم‌بودن پیام را تضمین نمی‌کند.", 0)
        }
    }
}

class SmsDeliverReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_DELIVER_ACTION) return
        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isNullOrEmpty()) return
        val address = messages.firstOrNull()?.originatingAddress ?: return
        val body = messages.joinToString("") { it.messageBody.orEmpty() }
        val values = ContentValues().apply {
            put(Telephony.Sms.ADDRESS, address)
            put(Telephony.Sms.BODY, body)
            put(Telephony.Sms.DATE, System.currentTimeMillis())
            put(Telephony.Sms.READ, 0)
            put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_INBOX)
        }
        try { context.contentResolver.insert(Telephony.Sms.Inbox.CONTENT_URI, values) } catch (_: Exception) { }

        val risk = SmsRiskAnalyzer.analyze(body)
        val notificationId = address.hashCode()
        notifySms(context, notificationId, "بررسی پیامک: " + risk.label, address + " · " + risk.explanation)

        val formatted = analyzePhoneNumber(address)?.formatted
        if (formatted != null) {
            CommunityCallerLookup.lookup(context.applicationContext, formatted) { result, error ->
                val community = when (result?.risk) {
                    "reported_risk" -> "شماره در گزارش‌های جامعه پرریسک گزارش شده است."
                    "mostly_safe_reports" -> "بیشتر گزارش‌های جامعه عادی بوده‌اند؛ تضمین امنیت نیست."
                    "mixed_reports" -> "گزارش‌های جامعه متناقض‌اند."
                    "insufficient_data" -> "داده کافی درباره این شماره وجود ندارد."
                    else -> "بررسی آنلاین شماره انجام نشد: " + (error ?: "اتصال در دسترس نیست")
                }
                notifySms(context.applicationContext, notificationId, "نتیجه تکمیلی پیامک", address + " · " + community)
            }
        }
    }

    private fun notifySms(context: Context, id: Int, title: String, text: String) {
        try {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= 26) {
                manager.createNotificationChannel(
                    NotificationChannel("sms_security", "بررسی امنیت پیامک", NotificationManager.IMPORTANCE_DEFAULT)
                )
            }
            val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(context, "sms_security") else Notification.Builder(context)
            builder.setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(Notification.BigTextStyle().bigText(text))
                .setAutoCancel(true)
            manager.notify(id, builder.build())
        } catch (_: SecurityException) {
            // Notification permission may be disabled; the SMS is still saved.
        }
    }
}

class MmsDeliverReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // MMS payload parsing and storage are not implemented in this version.
    }
}

class RespondViaMessageService : android.app.Service() {
    override fun onBind(intent: Intent?): android.os.IBinder? = null
}
