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
    private const val ENDPOINT = "https://llbrsozccasfifmbnobt.supabase.co/functions/v1/community-caller"
    // Supabase legacy anon key is a public client key; database access is still restricted by RLS.
    private const val API_KEY = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6ImxsYnJzb3pjY2FzZmlmbmJub3QiLCJyb2xlIjoiYW5vbiIsImlhdCI6MTc5NzMzNTIwMSwiZXhwIjoyMTEyOTExMjAxfQ.j-TOMjUuQlfRsLO8uH5vsl46MdvpKU7F9-Ix1jpHKCk"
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

    fun lookupForCall(context: Context, rawNumber: String, callback: (CommunityCallerResult?, String?) -> Unit) {
        val normalized = analyzePhoneNumber(rawNumber)?.formatted ?: rawNumber
        request(context, normalized, "lookup", null, callback, 2600)
    }

    fun checkBackend(context: Context, callback: (Boolean, String) -> Unit) {
        executor.execute {
            var connection: HttpURLConnection? = null
            try {
                connection = (URL(ENDPOINT).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 4000
                    readTimeout = 4000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("apikey", API_KEY)
                    setRequestProperty("x-device-id", deviceId(context))
                }
                connection.outputStream.use { it.write(JSONObject().put("action", "health").toString().toByteArray(Charsets.UTF_8)) }
                val status = connection.responseCode
                val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                val root = if (body.isNotBlank()) JSONObject(body) else JSONObject()
                if (status !in 200..299 || !root.optBoolean("ok", false)) {
                    throw IllegalStateException(root.optString("message").ifBlank { "سرویس آنلاین پاسخ معتبر نداد (HTTP $status)." })
                }
                main.post { callback(true, "پایگاه جامعه متصل است؛ ارتباط با HTTPS رمزنگاری می‌شود.") }
            } catch (e: Exception) {
                main.post { callback(false, e.message ?: "اتصال آنلاین برقرار نشد.") }
            } finally {
                connection?.disconnect()
            }
        }
    }

    fun report(context: Context, rawNumber: String, category: String, callback: (CommunityCallerResult?, String?) -> Unit) {
        request(context, rawNumber, "report", category, callback)
    }

    fun sendOwnerOtp(context: Context, rawNumber: String, callback: (String?) -> Unit) {
        val phone = rawNumber.filter { it.isDigit() || it == '+' }
        authRequest(context, "/auth/v1/otp", JSONObject().put("phone", phone), callback)
    }

    fun verifyOwnerOtp(context: Context, rawNumber: String, code: String, displayName: String, callback: (String?) -> Unit) {
        executor.execute {
            try {
                val phone = rawNumber.filter { it.isDigit() || it == '+' }
                val payload = JSONObject().put("phone", phone).put("token", code).put("type", "sms")
                val connection = (URL("https://llbrsozccasfifmbnobt.supabase.co/auth/v1/verify").openConnection() as HttpURLConnection)
                connection.requestMethod = "POST"
                connection.connectTimeout = 12000
                connection.readTimeout = 12000
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.setRequestProperty("apikey", API_KEY)
                connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
                val status = connection.responseCode
                val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                connection.disconnect()
                val auth = JSONObject(body)
                if (status !in 200..299) throw IllegalStateException(auth.optString("msg").ifBlank { auth.optString("message").ifBlank { "تأیید کد ناموفق بود؛ سرویس پیامک را بررسی کنید." } })
                val token = auth.optString("access_token")
                if (token.isBlank()) throw IllegalStateException("نشست تأییدشده دریافت نشد.")
                val prefs = context.getSharedPreferences("qc_community", Context.MODE_PRIVATE)
                prefs.edit().putString("owner_access_token", token).apply()
                val claim = JSONObject().put("action", "claim").put("phone", phone).put("display_name", displayName.trim())
                val result = postOwnerAction(context, claim, token)
                if (!result.optBoolean("ok", false)) throw IllegalStateException(result.optString("message").ifBlank { result.optString("error").ifBlank { "ثبت نام انجام نشد." } })
                main.post { callback(null) }
            } catch (e: Exception) {
                main.post { callback(e.message ?: "خطای نامشخص") }
            }
        }
    }

    private fun authRequest(context: Context, path: String, payload: JSONObject, callback: (String?) -> Unit) {
        executor.execute {
            try {
                val connection = (URL("https://llbrsozccasfifmbnobt.supabase.co$path").openConnection() as HttpURLConnection)
                connection.requestMethod = "POST"
                connection.connectTimeout = 12000
                connection.readTimeout = 12000
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.setRequestProperty("apikey", API_KEY)
                connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
                val status = connection.responseCode
                val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                connection.disconnect()
                if (status !in 200..299) {
                    val error = JSONObject(body)
                    throw IllegalStateException(error.optString("msg").ifBlank { error.optString("message").ifBlank { "ارسال کد ناموفق بود؛ ارائه‌دهنده پیامک Supabase هنوز تنظیم نشده است." } })
                }
                main.post { callback(null) }
            } catch (e: Exception) {
                main.post { callback(e.message ?: "خطای نامشخص") }
            }
        }
    }

    private fun postOwnerAction(context: Context, payload: JSONObject, token: String): JSONObject {
        val connection = (URL(ENDPOINT).openConnection() as HttpURLConnection)
        connection.requestMethod = "POST"
        connection.connectTimeout = 12000
        connection.readTimeout = 12000
        connection.doOutput = true
        connection.setRequestProperty("Content-Type", "application/json")
        connection.setRequestProperty("apikey", API_KEY)
        connection.setRequestProperty("Authorization", "Bearer $token")
        connection.setRequestProperty("x-device-id", deviceId(context))
        connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
        val status = connection.responseCode
        val stream = if (status in 200..299) connection.inputStream else connection.errorStream
        val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        connection.disconnect()
        return JSONObject(body).also {
            if (status !in 200..299) throw IllegalStateException(it.optString("message").ifBlank { it.optString("error").ifBlank { "ثبت نام ناموفق بود." } })
        }
    }

    private fun request(
        context: Context,
        rawNumber: String,
        action: String,
        category: String?,
        callback: (CommunityCallerResult?, String?) -> Unit,
        timeoutMs: Int = 12000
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
                    connectTimeout = timeoutMs
                    readTimeout = timeoutMs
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
