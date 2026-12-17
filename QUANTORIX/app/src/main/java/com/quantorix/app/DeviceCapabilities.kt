package com.quantorix.app

import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private data class DeviceCapability(val name: String, val detail: String, val supported: Boolean)

@Composable
fun DeviceCapabilitiesScreen() {
    val context = LocalContext.current
    val capabilities = remember(context) { readDeviceCapabilities(context) }
    val supportedCount = capabilities.count { it.supported }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("سازگاری و قابلیت‌های دستگاه", color = Cyan, fontSize = 22.sp, fontWeight = FontWeight.Black)
        Text("این صفحه سخت‌افزار و APIهای قابل‌تشخیص را روی همین گوشی بررسی می‌کند. قابلیت‌های سازگار در دستگاه‌های دیگر نیز هنگام اجرا دوباره شناسایی می‌شوند.", color = TextMuted, fontSize = 12.sp)
        ModuleRow("قابلیت‌های شناسایی‌شده", "تعداد قابلیت‌های موجود روی این دستگاه", "$supportedCount از ${capabilities.size}", Lime)
        capabilities.forEach { item ->
            ModuleRow(item.name, item.detail, if (item.supported) "پشتیبانی می‌شود" else "موجود نیست", if (item.supported) Lime else Orange)
        }
        Text("شناسایی سخت‌افزار به معنی اجازهٔ استفاده نیست. دسترسی حساس باید با مجوز Android و تأیید کاربر انجام شود. نرم‌افزار نمی‌تواند قطعهٔ سخت‌افزاریِ غایب را فعال کند.", color = TextMuted, fontSize = 11.sp)
    }
}

private fun readDeviceCapabilities(context: Context): List<DeviceCapability> {
    val pm = context.packageManager
    val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    val sensors = sensorManager.getSensorList(Sensor.TYPE_ALL)
    fun feature(name: String, feature: String): DeviceCapability =
        DeviceCapability(name, "قابلیت سخت‌افزاری Android", pm.hasSystemFeature(feature))
    fun sensor(name: String, type: Int): DeviceCapability {
        val present = sensorManager.getDefaultSensor(type) != null
        return DeviceCapability(name, if (present) "حسگر در SensorManager شناسایی شد." else "این حسگر در فهرست دستگاه نیست.", present)
    }
    return listOf(
        feature("Wi-Fi", PackageManager.FEATURE_WIFI),
        feature("Bluetooth", PackageManager.FEATURE_BLUETOOTH),
        feature("Bluetooth کم‌مصرف (BLE)", PackageManager.FEATURE_BLUETOOTH_LE),
        feature("NFC", PackageManager.FEATURE_NFC),
        feature("دوربین", PackageManager.FEATURE_CAMERA_ANY),
        feature("فلاش دوربین", PackageManager.FEATURE_CAMERA_FLASH),
        feature("موقعیت‌یابی GPS", PackageManager.FEATURE_LOCATION_GPS),
        feature("مخابرات موبایل", PackageManager.FEATURE_TELEPHONY),
        feature("اثر انگشت", PackageManager.FEATURE_FINGERPRINT),
        DeviceCapability("StrongBox Keystore", "وجود سخت‌افزار امن برای نگهداری کلید؛ وابسته به سازنده و نسخهٔ Android.", Build.VERSION.SDK_INT >= 28 && pm.hasSystemFeature(PackageManager.FEATURE_STRONGBOX_KEYSTORE)),
        sensor("شتاب‌سنج", Sensor.TYPE_ACCELEROMETER),
        sensor("ژیروسکوپ", Sensor.TYPE_GYROSCOPE),
        sensor("میدان مغناطیسی", Sensor.TYPE_MAGNETIC_FIELD),
        sensor("حسگر نور", Sensor.TYPE_LIGHT),
        sensor("حسگر مجاورت", Sensor.TYPE_PROXIMITY),
        sensor("فشارسنج", Sensor.TYPE_PRESSURE),
        DeviceCapability("مجموع حسگرهای سیستم", "تعداد حسگرهای فهرست‌شده: ${sensors.size}", sensors.isNotEmpty()),
        DeviceCapability("Android VPNService API", "API در Android موجود است؛ سرویس تونل QUANTORIX هنوز ساخته نشده.", Build.VERSION.SDK_INT >= 14)
    )
}
