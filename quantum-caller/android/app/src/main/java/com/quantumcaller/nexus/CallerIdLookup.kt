package com.quantumcaller.nexus

import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

data class PublicCallerIdentity(
    val publicName: String?,
    val nameSource: String?,
    val nameConfidence: Double?,
    val verdict: String,
    val evidence: String,
    val evidenceStrength: Int,
    val region: String?,
    val lineType: String?,
    val carrier: String?,
    val reportCount: Int,
    val sourceUrl: String?,
    val message: String
)

object CallerIdLookup {
    private val executor = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    fun lookup(rawNumber: String, callback: (PublicCallerIdentity?, String?) -> Unit) {
        executor.execute {
            var connection: HttpURLConnection? = null
            try {
                val digits = rawNumber.filter { it.isDigit() }
                require(digits.length in 7..15) { "شماره معتبر نیست." }
                connection = (URL("https://whocalls.app/api/v1/number/$digits").openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 9000
                    readTimeout = 9000
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("User-Agent", "QuantumCaller-Android/1.0")
                }
                val status = connection.responseCode
                if (status == 404) throw IllegalStateException("برای این شماره هنوز سابقه عمومی در پایگاه شناسه تماس پیدا نشد.")
                if (status == 429) throw IllegalStateException("سهمیه جست‌وجوی رایگان موقتاً تمام شده؛ کمی بعد دوباره امتحان کنید.")
                if (status !in 200..299) throw IllegalStateException("سرویس شناسه تماس فعلاً پاسخ‌گو نیست (HTTP $status).")
                val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val root = JSONObject(body)
                val number = root.optJSONObject("number")
                val owner = root.optJSONObject("public_owner")
                val verifiedOwner = root.optJSONObject("verified_owner")
                val name = owner?.optString("name")?.takeIf { it.isNotBlank() && it != "null" }
                val source = owner?.optString("source")?.takeIf { it.isNotBlank() && it != "null" }
                val confidence = owner?.let { if (it.has("confidence") && !it.isNull("confidence")) it.optDouble("confidence") else null }
                val verdict = root.optJSONObject("verdict")?.optString("label")?.takeIf { it.isNotBlank() } ?: "سابقه مشخصی ثبت نشده"
                val evidenceObj = root.optJSONObject("evidence")
                val evidence = evidenceObj?.optString("label")?.takeIf { it.isNotBlank() } ?: "none"
                val strength = evidenceObj?.optInt("strength", 0) ?: 0
                val region = number?.optString("region")?.takeIf { it.isNotBlank() && it != "null" }
                val lineType = number?.optString("type")?.takeIf { it.isNotBlank() && it != "null" }
                val carrier = number?.optString("original_carrier")?.takeIf { it.isNotBlank() && it != "null" }
                val reports = root.optJSONObject("stats")?.optInt("reviews", 0) ?: 0
                val url = root.optString("url")?.takeIf { it.startsWith("https://") }
                val message = when {
                    name != null -> "نام عمومی ثبت‌شده پیدا شد."
                    verifiedOwner != null && verifiedOwner.length() > 0 -> "این شماره نشان تأیید دارد، اما نام شخص خصوصی ارائه نمی‌شود."
                    else -> "نام عمومی معتبری برای این شماره ثبت نشده است؛ نتیجه ساختگی نمایش داده نمی‌شود."
                }
                val result = PublicCallerIdentity(name, source, confidence, verdict, evidence, strength, region, lineType, carrier, reports, url, message)
                main.post { callback(result, null) }
            } catch (e: Exception) {
                val msg = e.message ?: "اتصال به سرویس شناسه تماس ناموفق بود."
                main.post { callback(null, msg) }
            } finally {
                connection?.disconnect()
            }
        }
    }
}
