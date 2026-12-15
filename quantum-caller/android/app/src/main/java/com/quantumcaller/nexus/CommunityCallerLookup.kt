package com.quantumcaller.nexus

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import java.util.concurrent.Executors

data class PublicBusinessMatch(val name: String, val category: String, val address: String, val latitude: Double, val longitude: Double, val source: String)

data class CommunityCallerResult(
    val publicName: String?,
    val verifiedOwner: Boolean,
    val reports90d: Int,
    val spamReports: Int,
    val scamReports: Int,
    val telemarketingReports: Int,
    val safeReports: Int,
    val risk: String,
    val attribution: String,
    val communityLabels: List<Pair<String, Int>> = emptyList()
)

object CommunityCallerLookup {
    private const val ENDPOINT = "https://llbrsozccasfifmbnobt.supabase.co/functions/v1/community-caller"
    // Supabase publishable key: public client identifier, never a service-role secret.
    private const val API_KEY = "sb_publishable_UtuIJOx1Ejyt7GJvwd0kWA_iVK74sAF"
    private val executor = Executors.newSingleThreadExecutor()
    private val businessExecutor = Executors.newSingleThreadExecutor()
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

    fun lookupPublicBusinesses(context: Context, rawNumber: String, callback: (List<PublicBusinessMatch>, String?) -> Unit) {
        businessExecutor.execute {
            var connection: HttpURLConnection? = null
            try {
                val phone = rawNumber.filter { it.isDigit() || it == '+' }
                require(phone.startsWith("+") && phone.count { it.isDigit() } in 7..15) {
                    "شماره باید با کد کشور وارد شود."
                }
                val region = analyzePhoneNumber(phone)?.regionCode
                    ?: throw IllegalArgumentException("کد کشور شماره قابل تشخیص نیست.")
                val payload = JSONObject()
                    .put("action", "business_lookup")
                    .put("phone", phone)
                    .put("region", region)
                connection = (URL(ENDPOINT).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 9000
                    readTimeout = 22000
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
                if (status !in 200..299 || !root.optBoolean("ok", false)) {
                    throw IllegalStateException(root.optString("message").ifBlank { "جست‌وجوی فهرست عمومی ناموفق بود (HTTP $status)." })
                }
                val array = root.optJSONArray("businesses") ?: JSONArray()
                val matches = (0 until array.length()).mapNotNull { index ->
                    val item = array.optJSONObject(index) ?: return@mapNotNull null
                    val lat = item.optDouble("latitude", Double.NaN)
                    val lon = item.optDouble("longitude", Double.NaN)
                    if (!lat.isFinite() || !lon.isFinite()) return@mapNotNull null
                    PublicBusinessMatch(
                        name = item.optString("name"),
                        category = item.optString("category"),
                        address = item.optString("address"),
                        latitude = lat,
                        longitude = lon,
                        source = item.optString("source", "OpenStreetMap")
                    )
                }
                main.post { callback(matches, null) }
            } catch (e: Exception) {
                main.post { callback(emptyList(), e.message ?: "جست‌وجوی عمومی ناموفق بود.") }
            } finally {
                connection?.disconnect()
            }
        }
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
                    connectTimeout = 10000
                    readTimeout = 10000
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
                    val detail = root.optString("message").ifBlank { root.optString("error") }
                    val gatewayCode = connection.getHeaderField("sb-error-code")?.takeIf { it.isNotBlank() }
                    val diagnostic = listOfNotNull(detail.takeIf { it.isNotBlank() }, gatewayCode).joinToString("؛ ")
                    throw IllegalStateException(if (diagnostic.isNotBlank()) "$diagnostic (HTTP $status)." else "سرویس آنلاین پاسخ معتبر نداد (HTTP $status).")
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


    fun submitCommunityLabel(context: Context, rawNumber: String, label: String, callback: (CommunityCallerResult?, String?) -> Unit) {
        val clean = label.trim().replace(Regex("\\s+"), " ").take(48)
        if (clean.length !in 2..48) {
            callback(null, "نام یا برچسب باید بین ۲ تا ۴۸ نویسه باشد.")
            return
        }
        executor.execute {
            var connection: HttpURLConnection? = null
            try {
                val phone = rawNumber.filter { it.isDigit() || it == '+' }
                require(phone.startsWith("+") && phone.count { it.isDigit() } in 7..15) { "شماره باید با کد کشور وارد شود." }
                val payload = JSONObject().put("action", "label").put("phone", phone).put("label", clean)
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
                if (status !in 200..299 || !root.optBoolean("ok", false)) throw IllegalStateException(root.optString("message").ifBlank { "ثبت برچسب ناموفق بود (HTTP $status)." })
                val reputation = root.optJSONObject("reputation") ?: JSONObject()
                val labels = root.optJSONArray("community_labels")?.let { arr -> (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let { it.optString("label") to it.optInt("votes") } } } ?: emptyList()
                val result = CommunityCallerResult(null, false, reputation.optInt("reports_90d"), reputation.optInt("spam"), reputation.optInt("scam"), reputation.optInt("telemarketing"), reputation.optInt("safe"), reputation.optString("risk", "insufficient_data"), root.optString("attribution"), labels)
                main.post { callback(result, null) }
            } catch (e: Exception) {
                main.post { callback(null, e.message ?: "ثبت برچسب ناموفق بود.") }
            } finally {
                connection?.disconnect()
            }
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
                    attribution = root.optString("attribution", "گزارش‌های داوطلبانه کاربران؛ اثبات هویت نیست."),
                    communityLabels = root.optJSONArray("community_labels")?.let { arr -> (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let { it.optString("label") to it.optInt("votes") } } } ?: emptyList()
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
