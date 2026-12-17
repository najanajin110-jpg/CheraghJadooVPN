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
    private val linkRegex = Regex("""(?:https?://|www\.)[^\s<>()]+""", RegexOption.IGNORE_CASE)
    private val bareDomainRegex = Regex("""(?<![A-Za-z0-9@._-])(?:[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?\.)+(?:[A-Za-z]{2,63}|xn--[A-Za-z0-9-]{2,59})(?::\d{1,5})?(?:/[A-Za-z0-9._~:/?#\[\]@!$&'()*+,;=%-]*)?""")
    private val shorteners = setOf("bit.ly", "tinyurl.com", "t.co", "is.gd", "cutt.ly", "rb.gy", "ow.ly")
    private val trustedSchemes = setOf("http", "https")

    fun analyze(input: String): ScamResult {
        val text = input.trim().lowercase()
        if (text.isBlank()) return ScamResult("REVIEW", "متنی برای بررسی وارد نشده است.", emptyList())

        val explicitMatches = linkRegex.findAll(input).toList()
        val bareMatches = bareDomainRegex.findAll(input).filter { candidate ->
            explicitMatches.none { explicit ->
                candidate.range.first <= explicit.range.last && explicit.range.first <= candidate.range.last
            }
        }.toList()
        val links = (explicitMatches.map { it.value } + bareMatches.map { it.value })
            .map { it.trimEnd('.', ',', '!', '?', ')', '،', '؛') }
            .distinct()

        val signals = buildList {
            if (urgency.any { text.contains(it) }) add("عبارت‌های ایجادکنندهٔ فوریت یا فشار زمانی دیده شد")
            if (credentials.any { text.contains(it) }) add("درخواست رمز عبور یا کد تأیید شناسایی شد")
            if (payment.any { text.contains(it) }) add("عبارت مرتبط با روش پرداخت غیرمعمول دیده شد")
            if (links.isNotEmpty()) add("نشانی اینترنتی شناسایی شد؛ مقصد آن از این برنامه اعتبارسنجی آنلاین نشده است")
            val hosts = links.mapNotNull(::extractHost)
            if (hosts.any { it.startsWith("xn--") || ".xn--" in it }) add("نشانی شامل دامنهٔ بین‌المللی کدگذاری‌شده (Punycode) است؛ بررسی دقیق لازم است")
            if (hosts.any { host -> host in shorteners }) add("از کوتاه‌کنندهٔ لینک استفاده شده و مقصد نهایی پنهان است")
            if (hosts.any(::looksLikeIpAddress)) add("پیوند از نشانی عددی IP استفاده می‌کند، نه نام دامنهٔ معمول")
            if (explicitMatches.any { it.value.substringAfter("://", it.value).substringBefore('/').contains('@') }) add("ساختار نشانی شامل نویسهٔ @ است و ممکن است میزبان واقعی را پنهان کند")
        }
        val level = when {
            signals.size >= 3 -> "HIGH"
            signals.isNotEmpty() -> "REVIEW"
            else -> "LOW"
        }
        val explanation = when (level) {
            "HIGH" -> "چند نشانهٔ هشدار مستقل پیدا شد. روی پیوند نزن و اطلاعات حساس یا پول ارسال نکن."
            "REVIEW" -> "برخی نشانه‌های هشدار دیده شد. فرستنده و مقصد را از راهی مستقل بررسی کن."
            else -> "از میان نشانه‌های تعریف‌شده موردی پیدا نشد؛ این نتیجه امن‌بودن پیام را ثابت نمی‌کند."
        }
        return ScamResult(level, explanation, signals)
    }

    private fun extractHost(raw: String): String? {
        return try {
            val normalized = if (raw.startsWith("www.", true) || "://" !in raw) "https://$raw" else raw
            val uri = java.net.URI(normalized)
            if (uri.scheme != null && uri.scheme.lowercase() !in trustedSchemes) return null
            uri.host?.lowercase()?.removePrefix("www.")
        } catch (_: Exception) {
            null
        }
    }

    private fun looksLikeIpAddress(host: String): Boolean {
        val parts = host.split(".")
        return parts.size == 4 && parts.all { it.toIntOrNull()?.let { n -> n in 0..255 } == true }
    }
}
