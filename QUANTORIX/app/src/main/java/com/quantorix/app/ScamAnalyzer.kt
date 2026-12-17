package com.quantorix.app

data class ScamResult(
    val level: String,
    val explanation: String,
    val signals: List<String>
)

object ScamAnalyzer {
    private val urgency = listOf("urgent", "immediately", "act now", "account suspended", "limited time", "فوری", "همین الان", "مسدود")
    private val credentials = listOf("password", "passcode", "verification code", "otp", "رمز عبور", "کد تایید", "کد تأیید")
    private val payment = listOf("gift card", "crypto wallet", "wire transfer", "پرداخت فوری", "کارت هدیه", "کیف پول")
    private val linkPattern = Regex("""https?://|www\.""", RegexOption.IGNORE_CASE)

    fun analyze(input: String): ScamResult {
        val text = input.trim().lowercase()
        if (text.isBlank()) return ScamResult("REVIEW", "متنی برای بررسی وارد نشده است.", emptyList())
        val signals = buildList {
            if (urgency.any { indicator -> text.contains(indicator) }) add("عبارت‌های ایجادکنندهٔ فوریت یا فشار زمانی دیده شد")
            if (credentials.any { indicator -> text.contains(indicator) }) add("درخواست رمز عبور یا کد تأیید شناسایی شد")
            if (payment.any { indicator -> text.contains(indicator) }) add("عبارت مرتبط با روش پرداخت غیرمعمول دیده شد")
            if (linkPattern.containsMatchIn(text)) add("پیوند اینترنتی وجود دارد؛ مقصد آن بررسی نشده است")
        }
        val level = when {
            signals.size >= 3 -> "HIGH"
            signals.size in 1..2 -> "REVIEW"
            else -> "LOW"
        }
        val explanation = when (level) {
            "HIGH" -> "چند نشانهٔ رایج کلاهبرداری پیدا شد. با احتیاط برخورد کن."
            "REVIEW" -> "برخی نشانه‌های هشدار دیده شد. هویت فرستنده را از راهی مستقل بررسی کن."
            else -> "از میان نشانه‌های تعریف‌شده موردی پیدا نشد؛ این نتیجه امن‌بودن پیام را ثابت نمی‌کند."
        }
        return ScamResult(level, explanation, signals)
    }
}
