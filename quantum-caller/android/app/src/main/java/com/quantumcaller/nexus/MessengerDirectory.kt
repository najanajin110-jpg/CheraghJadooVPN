package com.quantumcaller.nexus

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private data class MessengerLink(val name: String, val category: String, val url: String)

@Composable
fun MessengerDirectoryCard() {
    val context = LocalContext.current
    val iranian = listOf(
        MessengerLink("ایتا", "ایرانی", "https://eitaa.com/"),
        MessengerLink("بله", "ایرانی", "https://ble.ir/"),
        MessengerLink("روبیکا", "ایرانی", "https://rubika.ir/"),
        MessengerLink("سروش‌پلاس", "ایرانی", "https://splus.ir/"),
        MessengerLink("گپ", "ایرانی", "https://gap.im/"),
        MessengerLink("آی‌گپ", "ایرانی", "https://igap.net/")
    )
    val international = listOf(
        MessengerLink("تلگرام", "بین‌المللی", "https://telegram.org/apps"),
        MessengerLink("واتساپ", "بین‌المللی", "https://www.whatsapp.com/download/"),
        MessengerLink("سیگنال", "بین‌المللی", "https://signal.org/download/")
    )
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("راهنمای حساب‌های پیام‌رسان", color = Color(0xFF28DFFF), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
        Text(
            "برای حفظ حریم خصوصی، این برنامه نمی‌تواند با واردکردن شماره، عضویت خصوصی شخص دیگری را در پیام‌رسان‌ها استخراج کند. این بخش فقط درگاه رسمی سرویس‌ها را برای بررسی حساب خودتان باز می‌کند؛ نتیجه عضویت اشخاص دیگر را گزارش نمی‌کند.",
            color = Color(0xFFAAC9E8), style = MaterialTheme.typography.bodySmall
        )
        Text("پیام‌رسان‌های ایرانی", color = Color(0xFF00E9A1), fontWeight = FontWeight.Bold)
        iranian.forEach { item ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text(item.name, color = Color.White, fontWeight = FontWeight.SemiBold)
                    Text("درگاه رسمی", color = Color(0xFFAAC9E8), style = MaterialTheme.typography.labelSmall)
                }
                Button(onClick = {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.url)))
                }) { Text("باز کردن") }
            }
        }
        Text("پیام‌رسان‌های بین‌المللی", color = Color(0xFF28DFFF), fontWeight = FontWeight.Bold)
        international.forEach { item ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text(item.name, color = Color.White, fontWeight = FontWeight.SemiBold)
                    Text("درگاه رسمی", color = Color(0xFFAAC9E8), style = MaterialTheme.typography.labelSmall)
                }
                Button(onClick = {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.url)))
                }) { Text("باز کردن") }
            }
        }
        Text(
            "وضعیت عضویت: از این برنامه قابل تأیید نیست. برای حساب خودتان، ثبت‌نام و تأیید را فقط داخل برنامه رسمی انجام دهید.",
            color = Color(0xFFFFC857), style = MaterialTheme.typography.labelSmall
        )
    }
}
