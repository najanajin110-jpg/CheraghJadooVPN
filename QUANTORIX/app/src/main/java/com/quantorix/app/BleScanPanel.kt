package com.quantorix.app

import android.Manifest
import android.bluetooth.BluetoothManager
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/** Foreground-only BLE advertisement scanner. Device addresses are never exposed or persisted. */
@Composable
internal fun BleScanPanel() {
    val context = LocalContext.current
    val adapter = remember {
        (context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter
    }
    var activeScanner by remember { mutableStateOf<BluetoothLeScanner?>(null) }
    var status by remember { mutableStateOf("اسکن BLE فقط با اقدام دستی کاربر آغاز می‌شود.") }
    var scanning by remember { mutableStateOf(false) }
    val devices = remember { mutableStateListOf<String>() }

    val permissions = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }
    fun hasPermissions() = permissions.all {
        context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        status = if (grants.values.all { it }) {
            "مجوز داده شد؛ برای شروع اسکن دوباره دکمه را بزن."
        } else {
            "مجوز لازم داده نشد؛ اسکن انجام نمی‌شود."
        }
    }

    val callback = remember {
        object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val name = try {
                    result.scanRecord?.deviceName?.takeIf { it.isNotBlank() }
                        ?: "تبلیغ BLE بدون نام"
                } catch (_: SecurityException) { "تبلیغ BLE" }
                val row = "$name  •  ${result.rssi} dBm"
                if (!devices.contains(row)) devices.add(row)
                status = "اسکن BLE فعال است؛ ${devices.size} مورد یکتا در این نشست."
            }

            override fun onBatchScanResults(results: MutableList<ScanResult>) {
                results.forEach { onScanResult(0, it) }
            }

            override fun onScanFailed(errorCode: Int) {
                scanning = false
                status = "اسکن BLE با خطای Android متوقف شد (کد $errorCode)."
            }
        }
    }

    fun stopScan() {
        try { activeScanner?.stopScan(callback) } catch (_: SecurityException) { }
        activeScanner = null
        scanning = false
    }

    DisposableEffect(adapter, callback) {
        onDispose { stopScan() }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF101126))
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("اسکن تبلیغات Bluetooth کم‌مصرف (BLE)", color = Color(0xFF00E5F2))
            Text(
                "این اسکنر بسته‌های تبلیغاتی BLE قابل‌دریافت را فقط در زمان بازبودن صفحه و با فرمان کاربر نمایش می‌دهد. نام و قدرت سیگنال در حافظهٔ موقت می‌مانند؛ شناسه و آدرس دستگاه ذخیره یا ارسال نمی‌شوند. دستگاه‌های غیرقابل‌کشف یا خارج از محدوده دیده نمی‌شوند.",
                color = Color(0xFF929BBF)
            )
            Button(
                onClick = {
                    if (adapter == null) {
                        status = "BLE در این دستگاه پشتیبانی نمی‌شود."
                    } else if (!hasPermissions()) {
                        permissionLauncher.launch(permissions)
                    } else {
                        try {
                            if (!adapter.isEnabled) {
                                status = "ابتدا Bluetooth را از تنظیمات گوشی روشن کن."
                            } else {
                                devices.clear()
                                val scanner = adapter.bluetoothLeScanner
                                if (scanner == null) {
                                    status = "اسکنر BLE در این دستگاه در دسترس نیست."
                                } else {
                                    scanner.startScan(
                                        null,
                                        ScanSettings.Builder()
                                            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                                            .build(),
                                        callback
                                    )
                                    activeScanner = scanner
                                    scanning = true
                                    status = "در حال دریافت تبلیغات BLE… برای پایان، توقف را بزن."
                                }
                            }
                        } catch (_: SecurityException) {
                            status = "مجوز اسکن BLE در دسترس نیست."
                        } catch (_: IllegalStateException) {
                            status = "اسکنر BLE در حال حاضر آماده نیست."
                        }
                    }
                },
                enabled = !scanning,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF9464FF))
            ) { Text("شروع اسکن BLE") }
            OutlinedButton(
                onClick = { stopScan(); status = "اسکن BLE متوقف شد." },
                enabled = scanning,
                modifier = Modifier.fillMaxWidth()
            ) { Text("توقف اسکن BLE") }
            Text(status, color = Color(0xFFE8E9FF))
            devices.take(40).forEach { Text(it, color = Color(0xFFB6FF35)) }
            if (devices.size > 40) {
                Text("۴۰ مورد نخست نمایش داده می‌شود؛ تعداد کل این نشست: ${devices.size}", color = Color(0xFF929BBF))
            }
        }
    }
}
