package com.quantorix.app

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.wifi.WifiManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat

@Composable
internal fun WifiScanPanel() {
    val context = LocalContext.current
    val wifi = remember {
        context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
    }
    var status by remember { mutableStateOf("برای شروع، دکمهٔ اسکن را بزن.") }
    var results by remember { mutableStateOf<List<String>>(emptyList()) }
    var waiting by remember { mutableStateOf(false) }

    fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            status = "مجوز مکان اعطا شد؛ دوباره اسکن را اجرا کن."
        } else {
            status = "مجوز مکان داده نشد؛ اسکن Wi-Fi انجام نمی‌شود."
        }
    }

    DisposableEffect(context, wifi) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action != WifiManager.SCAN_RESULTS_AVAILABLE_ACTION) return
                waiting = false
                if (!hasLocationPermission()) {
                    status = "مجوز مکان در دسترس نیست."
                    results = emptyList()
                    return
                }
                try {
                    val found = wifi.scanResults
                    results = found.take(30).map { item ->
                        val security = when {
                            item.capabilities.contains("WPA3") -> "WPA3"
                            item.capabilities.contains("WPA2") -> "WPA2"
                            item.capabilities.contains("WEP") -> "WEP قدیمی"
                            item.capabilities.contains("WPA") -> "WPA"
                            else -> "باز یا نامشخص"
                        }
                        "${item.SSID.ifBlank { "شبکهٔ بدون نام" }}  •  ${item.level} dBm  •  $security"
                    }
                    status = if (found.isEmpty()) "شبکه‌ای گزارش نشد؛ مکان دستگاه و Wi-Fi را بررسی کن."
                        else "${found.size} شبکه توسط Android گزارش شد؛ حداکثر ۳۰ مورد نمایش داده می‌شود."
                } catch (_: SecurityException) {
                    status = "Android دسترسی به نتایج اسکن را نداد."
                    results = emptyList()
                }
            }
        }
        val filter = IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION)
        if (Build.VERSION.SDK_INT >= 33) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            context.registerReceiver(receiver, filter)
        }
        onDispose {
            try { context.unregisterReceiver(receiver) } catch (_: IllegalArgumentException) { }
        }
    }

    fun startScan() {
        if (!hasLocationPermission()) {
            permissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
            return
        }
        if (!wifi.isWifiEnabled) {
            status = "ابتدا Wi-Fi گوشی را روشن کن."
            return
        }
        try {
            waiting = true
            status = "درخواست اسکن به Android ارسال شد؛ محدودیت زمانی سیستم ممکن است اعمال شود."
            @Suppress("DEPRECATION")
            val started = wifi.startScan()
            if (!started) {
                waiting = false
                status = "Android اسکن تازه را نپذیرفت؛ ممکن است محدودیت دفعات اسکن فعال باشد."
            }
        } catch (_: SecurityException) {
            waiting = false
            status = "مجوز لازم برای اسکن در دسترس نیست."
        } catch (_: Exception) {
            waiting = false
            status = "اسکن در این دستگاه در دسترس نیست."
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = androidx.compose.ui.graphics.Color(0xFF101126))
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("اسکن شبکه‌های Wi-Fi اطراف", color = androidx.compose.ui.graphics.Color(0xFF00E5F2))
            Text(
                "برای مشاهدهٔ نام شبکه‌ها و قدرت سیگنال، Android مجوز مکان را لازم دارد. این برنامه موقعیت جغرافیایی را ذخیره یا ارسال نمی‌کند. نتایج تابع محدودیت‌های اسکن Android هستند.",
                color = androidx.compose.ui.graphics.Color(0xFF929BBF)
            )
            Button(
                onClick = { startScan() },
                enabled = !waiting,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = androidx.compose.ui.graphics.Color(0xFF9464FF))
            ) { Text(if (waiting) "در انتظار نتایج…" else "درخواست اسکن Wi-Fi") }
            Text(status, color = androidx.compose.ui.graphics.Color(0xFFE8E9FF))
            results.forEach { line -> Text(line, color = androidx.compose.ui.graphics.Color(0xFFB6FF35)) }
        }
    }
}
