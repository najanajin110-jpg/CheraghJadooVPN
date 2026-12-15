package com.quantumcaller.nexus

import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.google.i18n.phonenumbers.PhoneNumberUtil
import com.google.i18n.phonenumbers.PhoneNumberUtil.PhoneNumberType
import com.google.i18n.phonenumbers.geocoding.PhoneNumberOfflineGeocoder
import com.google.i18n.phonenumbers.PhoneNumberToCarrierMapper
import java.util.Locale

data class PhoneLookupResult(
    val formatted: String,
    val country: String,
    val area: String,
    val lineType: String,
    val carrier: String,
    val summary: String,
    val latitude: Double,
    val longitude: Double,
    val zoom: Int
)

private data class MapPoint(val lat: Double, val lon: Double, val zoom: Int)
private val countryPoints = mapOf(
    "DE" to MapPoint(51.16,10.45,5), "IR" to MapPoint(32.4,53.7,5),
    "US" to MapPoint(39.5,-98.35,4), "CA" to MapPoint(56.1,-106.3,4),
    "GB" to MapPoint(54.5,-3.4,5), "FR" to MapPoint(46.2,2.2,5),
    "TR" to MapPoint(39.0,35.0,5), "AE" to MapPoint(24.2,54.3,7),
    "SA" to MapPoint(23.9,45.1,5), "IT" to MapPoint(42.8,12.5,5),
    "ES" to MapPoint(40.2,-3.7,5), "NL" to MapPoint(52.2,5.3,7),
    "BE" to MapPoint(50.5,4.5,7), "AT" to MapPoint(47.5,14.5,6),
    "CH" to MapPoint(46.8,8.2,7), "IN" to MapPoint(22.5,79.0,4),
    "PK" to MapPoint(30.4,69.3,5), "AU" to MapPoint(-25.3,133.8,4),
    "JP" to MapPoint(36.2,138.2,5), "CN" to MapPoint(35.9,104.2,4),
    "RU" to MapPoint(61.5,105.3,3), "BR" to MapPoint(-10.8,-52.9,4)
)
private val areaPoints = mapOf(
    "Hamburg" to MapPoint(53.5511,9.9937,10), "Berlin" to MapPoint(52.52,13.405,10),
    "Munich" to MapPoint(48.137,11.576,10), "München" to MapPoint(48.137,11.576,10),
    "Frankfurt" to MapPoint(50.11,8.682,10), "London" to MapPoint(51.507,-0.128,10),
    "Paris" to MapPoint(48.857,2.352,10), "Rome" to MapPoint(41.903,12.496,10),
    "Madrid" to MapPoint(40.416,-3.704,10), "Istanbul" to MapPoint(41.008,28.978,10),
    "Tehran" to MapPoint(35.689,51.389,10), "New York" to MapPoint(40.713,-74.006,10),
    "Los Angeles" to MapPoint(34.052,-118.244,10), "Toronto" to MapPoint(43.653,-79.383,10),
    "Sydney" to MapPoint(-33.869,151.209,10), "Tokyo" to MapPoint(35.676,139.65,10),
    "Dubai" to MapPoint(25.204,55.271,10)
)

fun analyzePhoneNumber(raw: String): PhoneLookupResult? {
    return try {
        val util = PhoneNumberUtil.getInstance()
        val defaultRegion = Locale.getDefault().country.takeIf { it.isNotBlank() } ?: "DE"
        val parsed = util.parse(raw, defaultRegion)
        if (!util.isValidNumber(parsed)) {
            null
        } else {
            val region = util.getRegionCodeForNumber(parsed).orEmpty()
            val country = Locale("", region).getDisplayCountry(Locale("fa")).ifBlank { region }
            val description = PhoneNumberOfflineGeocoder.getInstance()
                .getDescriptionForNumber(parsed, Locale.ENGLISH).trim()
            val numberType = util.getNumberType(parsed)
            val lineType = when (numberType) {
                PhoneNumberType.MOBILE -> "همراه / موبایل"
                PhoneNumberType.FIXED_LINE -> "تلفن ثابت"
                PhoneNumberType.FIXED_LINE_OR_MOBILE -> "ثابت یا همراه (نامشخص)"
                PhoneNumberType.TOLL_FREE -> "رایگان"
                PhoneNumberType.PREMIUM_RATE -> "تعرفه ویژه"
                PhoneNumberType.VOIP -> "اینترنتی (VoIP)"
                PhoneNumberType.SHARED_COST -> "هزینه مشترک"
                PhoneNumberType.PAGER -> "پیجر"
                PhoneNumberType.PERSONAL_NUMBER -> "شخصی"
                else -> "نامشخص"
            }
            // Carrier metadata is an original allocation hint, not a live network lookup.
            val carrier = if (numberType == PhoneNumberType.MOBILE ||
                numberType == PhoneNumberType.FIXED_LINE_OR_MOBILE) {
                PhoneNumberToCarrierMapper.getInstance()
                    .getNameForNumber(parsed, Locale.ENGLISH).trim()
            } else ""
            val area = description.ifBlank { country }
            // Do not turn a mobile number's broad geocoder text into a city pin.
            val isFixedLine = numberType == PhoneNumberType.FIXED_LINE
            val cityPoint = if (isFixedLine) areaPoints.entries
                .firstOrNull { area.contains(it.key, ignoreCase = true) }?.value else null
            val point = cityPoint ?: countryPoints[region] ?: MapPoint(20.0, 0.0, 2)
            val scope = if (cityPoint != null) "محدوده تقریبی ناحیه تلفن ثابت" else "مرکز تقریبی کشور"
            val carrierText = carrier.ifBlank { "در داده آفلاین موجود نیست" }
            PhoneLookupResult(
                formatted = util.format(parsed, PhoneNumberUtil.PhoneNumberFormat.INTERNATIONAL),
                country = country,
                area = area,
                lineType = lineType,
                carrier = carrier,
                summary = "کشور: $country · ناحیه شماره‌گذاری: $area · نوع: $lineType · اپراتور اولیه (داده آفلاین): $carrierText · $scope. این اطلاعات هویت مالک یا محل فعلی او را نشان نمی‌دهد؛ ترابرد شماره نیز ممکن است اپراتور فعلی را متفاوت کرده باشد.",
                latitude = point.lat,
                longitude = point.lon,
                zoom = point.zoom
            )
        }
    } catch (_: Exception) {
        null
    }
}

@Composable
fun PhoneAreaMap(result: PhoneLookupResult) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("محدوده شماره: ${result.area} — ${result.country}", color = Color(0xFF28DFFF), style = MaterialTheme.typography.bodyMedium)
        Text("نوع خط: ${result.lineType} · اپراتور اولیه: ${result.carrier.ifBlank { "نامشخص در پایگاه آفلاین" }}", color = Color(0xFFAAC9E8), style = MaterialTheme.typography.bodySmall)
        AndroidView(
            modifier = Modifier.fillMaxWidth().height(230.dp),
            factory = { context ->
                WebView(context).apply {
                    settings.javaScriptEnabled = false
                    settings.domStorageEnabled = false
                    webViewClient = WebViewClient()
                    val delta = if (result.zoom >= 9) 0.12 else if (result.zoom >= 6) 1.0 else 6.0
                    val left = result.longitude - delta
                    val right = result.longitude + delta
                    val bottom = result.latitude - delta
                    val top = result.latitude + delta
                    val html = """<!doctype html><html><head><meta name="viewport" content="width=device-width, initial-scale=1"></head><body style="margin:0;background:#06152c;height:100vh;overflow:hidden"><iframe title="OpenStreetMap" width="100%" height="100%" frameborder="0" scrolling="no" src="https://www.openstreetmap.org/export/embed.html?bbox=$left%2C$bottom%2C$right%2C$top&layer=mapnik&marker=${result.latitude}%2C${result.longitude}" style="border:0;position:absolute;inset:0"></iframe><div style="position:absolute;bottom:0;background:#06152ce8;color:#fff;padding:6px;font:12px sans-serif">محدوده طرح شماره‌گذاری؛ نه محل صاحب شماره</div></body></html>"""
                    loadDataWithBaseURL("https://www.openstreetmap.org/", html, "text/html", "UTF-8", null)
                }
            }
        )
        Text("نقشه از OpenStreetMap بارگذاری می‌شود و به اینترنت نیاز دارد. برای شماره همراه معمولاً فقط کشور قابل تشخیص است؛ نقطه نقشه مرکز تقریبی کشور است.", color = Color(0xFFAAC9E8), style = MaterialTheme.typography.labelSmall)
    }
}
