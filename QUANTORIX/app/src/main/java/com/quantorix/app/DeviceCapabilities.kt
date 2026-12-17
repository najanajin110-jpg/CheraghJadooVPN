package com.quantorix.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorManager
import android.location.LocationManager
import android.os.Build
import android.bluetooth.BluetoothManager
import android.app.KeyguardManager
import android.net.wifi.WifiManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private enum class CapabilityState(val label: String) {
    READY("سازگار"), PERMISSION("نیازمند مجوز"), UNAVAILABLE("ناسازگار"),
    SERVICE("نیازمند زیرساخت"), OPTIONAL("قابل استفاده با محدودیت")
}
private data class DeviceCapability(val name: String, val detail: String, val state: CapabilityState)

@Composable
fun DeviceCapabilitiesScreen() {
    val context = LocalContext.current
    val capabilities = remember(context) { readDeviceCapabilities(context) }
    val usable = capabilities.count { it.state == CapabilityState.READY || it.state == CapabilityState.OPTIONAL }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("سازگاری و قابلیت‌های دستگاه", color = Cyan, fontSize = 22.sp, fontWeight = FontWeight.Black)
        Text("این گزارش روی همین گوشی و براساس سخت‌افزار، نسخهٔ Android، سرویس‌های سیستم و مجوزهای فعلی ساخته می‌شود. با نصب روی گوشی دیگر، وضعیت‌ها دوباره محاسبه می‌شوند.", color = TextMuted, fontSize = 12.sp)
        ModuleRow("قابلیت‌های قابل استفاده", "سازگار یا قابل استفاده با محدودیت", "$usable از ${capabilities.size}", Lime)
        capabilities.forEach { item ->
            val color = when (item.state) {
                CapabilityState.READY -> Lime
                CapabilityState.PERMISSION -> Orange
                CapabilityState.UNAVAILABLE -> Orange
                CapabilityState.SERVICE -> Cyan
                CapabilityState.OPTIONAL -> Purple
            }
            ModuleRow(item.name, item.detail, item.state.label, color)
        }
        Text("سازگاری سخت‌افزاری به معنی فعال بودن خودکار نیست. قابلیت‌های حساس فقط پس از مجوز Android یا تأیید صریح کاربر شروع می‌شوند. سرویس‌های ابری و رمزنگاری تخصصی بدون زیرساخت لازم فعال نمی‌شوند.", color = TextMuted, fontSize = 11.sp)
    }
}

private fun readDeviceCapabilities(context: Context): List<DeviceCapability> {
    val pm = context.packageManager
    val sensors = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    val location = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    val bluetooth = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
    fun has(feature: String) = pm.hasSystemFeature(feature)
    fun granted(permission: String) = context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
    fun feature(name: String, id: String) = DeviceCapability(name, if (has(id)) "قابلیت توسط Android شناسایی شد." else "این قابلیت در مشخصات گوشی وجود ندارد.", if (has(id)) CapabilityState.READY else CapabilityState.UNAVAILABLE)
    fun sensor(name: String, type: Int): DeviceCapability {
        val present = sensors.getDefaultSensor(type) != null
        return DeviceCapability(name, if (present) "حسگر شناسایی شد؛ خواندن فقط هنگام استفاده از رادار انجام می‌شود." else "این حسگر در فهرست دستگاه نیست.", if (present) CapabilityState.READY else CapabilityState.UNAVAILABLE)
    }
    val wifiScan = when {
        !has(PackageManager.FEATURE_WIFI) -> CapabilityState.UNAVAILABLE
        !granted(Manifest.permission.ACCESS_FINE_LOCATION) -> CapabilityState.PERMISSION
        Build.VERSION.SDK_INT >= 28 && !location.isLocationEnabled -> CapabilityState.PERMISSION
        else -> CapabilityState.OPTIONAL
    }
    val btScan = when {
        !has(PackageManager.FEATURE_BLUETOOTH) -> CapabilityState.UNAVAILABLE
        Build.VERSION.SDK_INT >= 31 && !granted(Manifest.permission.BLUETOOTH_SCAN) -> CapabilityState.PERMISSION
        Build.VERSION.SDK_INT < 31 && !granted(Manifest.permission.ACCESS_FINE_LOCATION) -> CapabilityState.PERMISSION
        else -> CapabilityState.OPTIONAL
    }
    val camera = when {
        !has(PackageManager.FEATURE_CAMERA_ANY) -> CapabilityState.UNAVAILABLE
        !granted(Manifest.permission.CAMERA) -> CapabilityState.PERMISSION
        else -> CapabilityState.READY
    }
    val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    val btAdapter = bluetooth?.adapter
    val sensorCount = sensors.getSensorList(Sensor.TYPE_ALL).size
    return listOf(
        feature("Wi-Fi", PackageManager.FEATURE_WIFI),
        DeviceCapability("اسکن Wi-Fi", when (wifiScan) {
            CapabilityState.PERMISSION -> "مجوز مکان و در برخی نسخه‌ها روشن بودن Location لازم است."
            CapabilityState.UNAVAILABLE -> "رادیوی Wi-Fi پشتیبانی نمی‌شود."
            else -> "اسکن دستی با محدودیت‌های Android؛ رادیو: ${if (wifi?.isWifiEnabled == true) "روشن" else "خاموش"}."
        }, wifiScan),
        feature("Bluetooth", PackageManager.FEATURE_BLUETOOTH),
        DeviceCapability("اسکن Bluetooth Classic و BLE", when (btScan) {
            CapabilityState.PERMISSION -> "مجوز Bluetooth Scan یا Location متناسب با نسخهٔ Android لازم است."
            CapabilityState.UNAVAILABLE -> "Bluetooth پشتیبانی نمی‌شود."
            else -> "اسکن دستی در پیش‌زمینه؛ رادیو: ${if (btAdapter?.isEnabled == true) "روشن" else "خاموش"}."
        }, btScan),
        feature("NFC", PackageManager.FEATURE_NFC),
        feature("دوربین", PackageManager.FEATURE_CAMERA_ANY),
        DeviceCapability("استفاده از دوربین", "وضعیت مجوز دوربین بررسی شد.", camera),
        feature("فلاش دوربین", PackageManager.FEATURE_CAMERA_FLASH),
        feature("GPS", PackageManager.FEATURE_LOCATION_GPS),
        feature("مخابرات موبایل", PackageManager.FEATURE_TELEPHONY),
        feature("اثر انگشت", PackageManager.FEATURE_FINGERPRINT),
        DeviceCapability("قفل امن صفحه", if (keyguard.isDeviceSecure) "قفل امن تنظیم شده است." else "قفل امن تنظیم نشده؛ از تنظیمات گوشی فعالش کن.", if (keyguard.isDeviceSecure) CapabilityState.READY else CapabilityState.PERMISSION),
        DeviceCapability("StrongBox Keystore", if (Build.VERSION.SDK_INT < 28) "API این نسخهٔ Android از StrongBox پشتیبانی نمی‌کند." else if (has(PackageManager.FEATURE_STRONGBOX_KEYSTORE)) "پشتیبانی StrongBox اعلام شده است." else "StrongBox اعلام نشده؛ Keystore معمولی ممکن است موجود باشد.", if (Build.VERSION.SDK_INT >= 28 && has(PackageManager.FEATURE_STRONGBOX_KEYSTORE)) CapabilityState.READY else CapabilityState.OPTIONAL),
        sensor("شتاب‌سنج", Sensor.TYPE_ACCELEROMETER),
        sensor("ژیروسکوپ", Sensor.TYPE_GYROSCOPE),
        sensor("میدان مغناطیسی", Sensor.TYPE_MAGNETIC_FIELD),
        sensor("حسگر نور", Sensor.TYPE_LIGHT),
        sensor("حسگر مجاورت", Sensor.TYPE_PROXIMITY),
        sensor("فشارسنج", Sensor.TYPE_PRESSURE),
        DeviceCapability("مجموع حسگرها", "تعداد حسگرهای شناسایی‌شده: $sensorCount", if (sensorCount > 0) CapabilityState.READY else CapabilityState.UNAVAILABLE),
        DeviceCapability("Android VPNService", if (Build.VERSION.SDK_INT >= 26) "API فایروال DNS اولیه موجود است؛ شروع نیازمند تأیید VPN کاربر است." else "نسخهٔ Android پشتیبانی نمی‌شود.", if (Build.VERSION.SDK_INT >= 26) CapabilityState.PERMISSION else CapabilityState.UNAVAILABLE),
        DeviceCapability("فایروال DNS QUANTORIX", "نسخهٔ اولیه فقط DNS معمولی IPv4/UDP را پوشش می‌دهد؛ DNS رمزگذاری‌شده، TCP و IPv6 پوشش داده نمی‌شوند.", CapabilityState.OPTIONAL),
        DeviceCapability("محافظت پساکوانتومی", "به کتابخانهٔ استاندارد و آزموده‌شده و تست سازگاری نیاز دارد؛ هنوز پیاده‌سازی نشده است.", CapabilityState.SERVICE),
        DeviceCapability("پیام‌رسان سرتاسری", "به پروتکل بررسی‌شده، مدیریت کلید و زیرساخت انتقال پیام نیاز دارد؛ هنوز پیاده‌سازی نشده است.", CapabilityState.SERVICE),
        DeviceCapability("ضدسرقت از راه دور", "به حساب کاربری، سرور امن و سازوکار بازیابی نیاز دارد؛ هنوز پیاده‌سازی نشده است.", CapabilityState.SERVICE),
        DeviceCapability("هوش مصنوعی محلی", "تا زمان افزودن مدل واقعی و آزمون حافظه و توان پردازشی، قابل اعلام به‌عنوان فعال نیست.", CapabilityState.SERVICE)
    )
}
