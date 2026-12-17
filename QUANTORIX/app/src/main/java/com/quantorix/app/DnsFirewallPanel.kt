package com.quantorix.app

import android.app.Activity
import android.content.Intent
import android.net.VpnService
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

@Composable
internal fun DnsFirewallPanel() {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(DnsFirewallService.isActive) }
    var status by remember { mutableStateOf(if (enabled) "فیلتر DNS فعال است." else "فیلتر DNS خاموش است. برای شروع، اجازهٔ اتصال VPN را تأیید کن.") }

    LaunchedEffect(Unit) {
        while (true) {
            val actual = DnsFirewallService.isActive
            if (actual != enabled) {
                enabled = actual
                status = if (actual) "فیلتر DNS فعال شد و سرویس در حال اجراست." else DnsFirewallService.lastError ?: "فیلتر DNS متوقف شده است."
            } else if (!actual && DnsFirewallService.lastError != null) {
                status = DnsFirewallService.lastError!!
            }
            delay(500)
        }
    }

    fun startFirewall() {
        status = "درخواست فعال‌سازی ارسال شد؛ منتظر تأیید وضعیت واقعی سرویس..."
        try {
            val intent = Intent(context, DnsFirewallService::class.java).setAction(DnsFirewallService.ACTION_START)
            if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(intent) else context.startService(intent)
        } catch (e: Exception) {
            status = "شروع فایروال ناموفق بود: ${e.localizedMessage ?: "خطای سیستم"}"
        }
    }

    val consentLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) startFirewall()
        else status = "اجازهٔ VPN داده نشد؛ فیلتر فعال نشد."
    }

    Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("فایروال DNS محلی", fontSize = 18.sp, color = Cyan)
        Text(status, fontSize = 12.sp, color = if (enabled) Lime else TextMuted)
        if (!enabled) {
            Button(onClick = {
                val prepare = VpnService.prepare(context)
                if (prepare == null) startFirewall() else consentLauncher.launch(prepare)
            }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Lime, contentColor = Color.Black)) {
                Text("فعال‌سازی فایروال DNS")
            }
        } else {
            OutlinedButton(onClick = {
                try {
                    context.startService(Intent(context, DnsFirewallService::class.java).setAction(DnsFirewallService.ACTION_STOP))
                    status = "درخواست توقف ارسال شد..."
                } catch (e: Exception) {
                    status = "توقف سرویس ناموفق بود: ${e.localizedMessage ?: "خطای سیستم"}"
                }
            }, modifier = Modifier.fillMaxWidth()) { Text("توقف فایروال DNS") }
        }
        Text("این نسخه فقط DNS معمولی IPv4 روی UDP را فیلتر می‌کند. DNS-over-HTTPS، DNS-over-TLS، درخواست‌های IPv6 و DNS مبتنی بر TCP ممکن است از فیلتر عبور کنند. این ابزار VPN ناشناس‌کننده نیست و IP را مخفی نمی‌کند. وضعیت «فعال» فقط پس از راه‌اندازی موفق سرویس نمایش داده می‌شود.", fontSize = 11.sp, color = Orange, lineHeight = 16.sp)
    }
}
