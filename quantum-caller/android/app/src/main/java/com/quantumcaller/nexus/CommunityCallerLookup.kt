package com.quantumcaller.nexus

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import java.util.concurrent.Executors

data class CommunityCallerResult(
    val publicName: String?,
    val verifiedOwner: Boolean,
    val reports90d: Int,
    val spamReports: Int,
    val scamReports: Int,
    val telemarketingReports: Int,
    val safeReports: Int,
    val risk: String,
    val attribution: String
)

object CommunityCallerLookup {
    private const val ENDPOINT = "https://hvjvxixeftynfbtfxxct.supabase.co/functions/v1/community-caller"
    // Supabase legacy anon key is a public client key; database access is still restricted by RLS.
    private const val API_KEY = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6Imh2anZ4aXhlZnR5bmZidGZ4eGN0Iiwicm9sZSI6ImFub24iLCJpYXQiOjE3OTY0NjI1NzIsImV4cCI6MjExMjAzODU3Mn0.xHKdtPCCMBojdLT3UP5Usdt4AtSpxKR2hRDqVKjdrXM"
    private val executor = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    private fun deviceId(context: Context): String {
        val prefs = context.getSharedPreferences("qc_community", Context.MODE_PRIVATE)
        val current = prefs.getString("device_id", null)
        if (!current.isNullOrBlank()) return current
        val created = UUID.randomUUID().toString()
        prefs.edit().putString("device_id", created).apply()
        return created
    }

    fun lookup(context: Context, rawNumber: String, callback: (CommunityCallerResult?, String?) -> Unit) {
        request(context, rawNumber, "lookup", null, callback)
    }

    fun report(context: Context, rawNumber: String, category: String, callback: (CommunityCallerResult?, String?) -> Unit) {
        request(context, rawNumber, "report", category, callback)
    }

    private fun request(
        context: Context,
        rawNumber: String,
        action: String,
        category: String?,
        callback: (CommunityCallerResult?, String?) -> Unit
    ) {
        executor.execute {
            var connection: HttpURLConnection? = null
            try {
                val phone = rawNumber.filter { it.isDigit() || it == '+' }
                require(phone.startsWith("+") && phone.count { it.isDigit() } in 7..15) {
                    "برای جست‌وجوی جامعه، شماره را با کد کشور وارد کنید."
                }
                val payload = JSONObject().put("action", action).put("phone", phone)
                if (category != null) payload.put("category", category)
                connection = (URL(ENDPOINT).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 12000
                    readTimeout = 12000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("apikey", API_KEY)
                    setRequestProperty("x-device-id", deviceId(context))
                }
                connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
                val status = connection.responseCode
                val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                val root = if (body.isNotBlank()) JSONObject(body) else JSONObject()
                if (status !in 200..299 || root.optBoolean("ok", false).not()) {
                    val message = when (root.optString("error")) {
                        "rate_limited" -> "محدودیت موقت درخواست؛ کمی بعد دوباره امتحان کنید."
                        "daily_report_limit" -> "سقف گزارش روزانه این دستگاه رسیده است."
                        "invalid_api_key" -> "اتصال پایگاه جامعه پیکربندی نشده است."
                        else -> root.optString("message").ifBlank { "سرویس جامعه پاسخ معتبر نداد (HTTP $status)." }
                    }
                    throw IllegalStateException(message)
                }
                val profile = root.optJSONObject("profile")
                val reputation = root.optJSONObject("reputation") ?: JSONObject()
                val result = CommunityCallerResult(
                    publicName = profile?.optString("display_name")?.takeIf { it.isNotBlank() && it != "null" },
                    verifiedOwner = profile?.optBoolean("verified_owner", false) == true,
                    reports90d = reputation.optInt("reports_90d", 0),
                    spamReports = reputation.optInt("spam", 0),
                    scamReports = reputation.optInt("scam", 0),
                    telemarketingReports = reputation.optInt("telemarketing", 0),
                    safeReports = reputation.optInt("safe", 0),
                    risk = reputation.optString("risk", "insufficient_data"),
                    attribution = root.optString("attribution", "گزارش‌های داوطلبانه کاربران؛ اثبات هویت نیست.")
                )
                main.post { callback(result, null) }
            } catch (e: Exception) {
                main.post { callback(null, e.message ?: "ارتباط با پایگاه جامعه ناموفق بود.") }
            } finally {
                connection?.disconnect()
            }
        }
    }
}
