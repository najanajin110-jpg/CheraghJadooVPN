package com.quantorix.app

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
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

/**
 * Manual, foreground-only Bluetooth Classic discovery.
 * Names and signal levels stay in memory while this screen is composed.
 * Device addresses are deliberately not displayed or persisted.
 */
@Composable
internal fun BluetoothScanPanel() {
    val context = LocalContext.current
    val manager = remember {
        context.applicationContext.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
    }
    val adapter = remember(manager) { manager.adapter }
    var status by remember { mutableStateOf("اسکن فقط با اقدام دستی و مجوز Android انجام می‌شود.") }
    var scanning by remember { mutableStateOf(false) }
    val foundDevices = remember { mutableStateListOf<String>() }

    fun requiredPermissions(): Array<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }

    fun hasRequiredPermissions(): Boolean = requiredPermissions().all {
        context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        status = if (grants.values.all { it }) {
            "مجوزها اعطا شدند؛ برای شروع، دوباره دکمهٔ اسکن را بزن."
        } else {
            "مجوز لازم داده نشد؛ اسکن Bluetooth اجرا نمی‌شود."
        }
    }

    DisposableEffect(context, adapter) {
        val receiver = object : BroadcastReceiver() {
            @Suppress("DEPRECATION")
            override fun onReceive(ctx: Context?, intent: Intent?) {
                when (intent?.action) {
                    BluetoothDevice.ACTION_FOUND -> {
                        try {
                            val device = intent.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)
                            val rssi = intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE).toInt()
                            if (device != null) {
                                val name = try {
                                    device.name?.takeIf { it.isNotBlank() } ?: "دستگاه بدون نام"
                                } catch (_: SecurityException) {
                                    "دستگاه Bluetooth"
                                }
                                val row = if (rssi == Short.MIN_VALUE.toInt()) name else "$name  •  $rssi dBm"
                                if (!foundDevices.contains(row)) foundDevices.add(row)
                            }
                        } catch (_: SecurityException) {
                            status = "Android اجازهٔ خواندن جزئیات دستگاه را نداد."
                        }
                    }
                    BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                        scanning = false
                        status = if (foundDevices.isEmpty()) {
                            "اسکن تمام شد؛ دستگاهی گزارش نشد."
                        } else {
                            "اسکن تمام شد؛ ${foundDevices.size} دستگاه گزارش شد."
                        }
                    }
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            context.registerReceiver(receiver, filter)
        }
        onDispose {
            try {
                if (adapter?.isDiscovering == true && hasRequiredPermissions()) adapter.cancelDiscovery()
            } catch (_: SecurityException) {
            } catch (_: IllegalStateException) {
            }
            try { context.unregisterReceiver(receiver) } catch (_: IllegalArgumentException) { }
        }
    }

    fun startScan() {
        if (adapter == null) {
            status = "Bluetooth در این دستگاه پشتیبانی نمی‌شود."
            return
        }
        if (!hasRequiredPermissions()) {
            permissionLauncher.launch(requiredPermissions())
            return
        }
        try {
            if (!adapter.isEnabled) {
                status = "Bluetooth خاموش است؛ آن را از تنظیمات گوشی روشن کن."
                return
            }
            foundDevices.clear()
            scanning = true
            status = "در حال جست‌وجوی دستی دستگاه‌های قابل‌کشف Bluetooth…"
            if (!adapter.startDiscovery()) {
                scanning = false
                status = "Android اسکن را شروع نکرد؛ وضعیت Bluetooth را بررسی کن."
            }
        } catch (_: SecurityException) {
            scanning = false
            status = "مجوز Bluetooth در دسترس نیست."
        } catch (_: IllegalStateException) {
            scanning = false
            status = "در حال حاضر اسکن Bluetooth ممکن نیست."
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF101126))
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("کشف دستی دستگاه‌های Bluetooth", color = Color(0xFF00E5F2))
            Text(
                "فقط دستگاه‌هایی دیده می‌شوند که در محدوده باشند و خود را قابل‌کشف کرده باشند. اسکن خودکار یا پس‌زمینه انجام نمی‌شود. نام و قدرت سیگنال فقط در حافظهٔ موقت همین صفحه نمایش داده می‌شوند؛ نشانی دستگاه‌ها ذخیره یا ارسال نمی‌شود.",
                color = Color(0xFF929BBF)
            )
            Button(
                onClick = { startScan() },
                enabled = !scanning,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF9464FF))
            ) { Text(if (scanning) "در حال اسکن…" else "شروع اسکن Bluetooth") }
            Text(status, color = Color(0xFFE8E9FF))
            foundDevices.forEach { Text(it, color = Color(0xFFB6FF35)) }
        }
    }
}
