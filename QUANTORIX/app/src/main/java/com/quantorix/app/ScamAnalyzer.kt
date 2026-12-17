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
            if (urgency.any { indicator -> text.contains(indicator) }) add("Urgency or pressure language detected")
            if (credentials.any { indicator -> text.contains(indicator) }) add("Request involving passwords or verification codes detected")
            if (payment.any { indicator -> text.contains(indicator) }) add("Unusual payment wording detected")
            if (linkPattern.containsMatchIn(text)) add("A web link is present; its destination was not checked")
        }
        val level = when {
            signals.size >= 3 -> "HIGH"
            signals.size in 1..2 -> "REVIEW"
            else -> "LOW"
        }
        val explanation = when (level) {
            "HIGH" -> "Several common scam indicators were found. Treat this message with caution."
            "REVIEW" -> "Some warning signs were found. Verify the sender independently."
            else -> "No listed indicators were detected. This does not establish that the message is safe."
        }
        return ScamResult(level, explanation, signals)
    }
}
