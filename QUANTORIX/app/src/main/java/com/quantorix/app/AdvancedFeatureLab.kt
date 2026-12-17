package com.quantorix.app

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.app.admin.DeviceAdminReceiver
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import org.bouncycastle.crypto.AsymmetricCipherKeyPair
import org.bouncycastle.crypto.generators.MLKEMKeyPairGenerator
import org.bouncycastle.crypto.kems.MLKEMExtractor
import org.bouncycastle.crypto.kems.MLKEMGenerator
import org.bouncycastle.crypto.params.MLKEMKeyGenerationParameters
import org.bouncycastle.crypto.params.MLKEMParameters
import org.bouncycastle.crypto.params.MLKEMPrivateKeyParameters
import org.bouncycastle.crypto.params.MLKEMPublicKeyParameters
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class QuantorixAdminReceiver : DeviceAdminReceiver()

data class LocalMessageRoundTrip(val recovered: String, val ciphertextBytes: Int, val kemBytes: Int)

object LocalPqMessageLab {
    fun roundTrip(message: String): LocalMessageRoundTrip {
        require(message.isNotBlank()) { "ابتدا یک پیام آزمایشی وارد کن." }
        require(message.toByteArray(Charsets.UTF_8).size <= 4096) { "پیام آزمایشی حداکثر ۴ کیلوبایت باشد." }
        val random = SecureRandom()
        val generator = MLKEMKeyPairGenerator()
        generator.init(MLKEMKeyGenerationParameters(random, MLKEMParameters.ml_kem_768))
        val pair: AsymmetricCipherKeyPair = generator.generateKeyPair()
        val publicKey = pair.public as MLKEMPublicKeyParameters
        val privateKey = pair.private as MLKEMPrivateKeyParameters
        val encapsulated = MLKEMGenerator(random).generateEncapsulated(publicKey)
        val senderSecret = encapsulated.secret
        val receiverSecret = MLKEMExtractor(privateKey).extractSecret(encapsulated.encapsulation)
        try {
            require(java.security.MessageDigest.isEqual(senderSecret, receiverSecret)) { "تبادل راز ناموفق بود." }
            val aesKey = SecretKeySpec(senderSecret.copyOf(32), "AES")
            val encrypt = Cipher.getInstance("AES/GCM/NoPadding")
            encrypt.init(Cipher.ENCRYPT_MODE, aesKey)
            val encrypted = encrypt.doFinal(message.toByteArray(Charsets.UTF_8))
            val decrypt = Cipher.getInstance("AES/GCM/NoPadding")
            decrypt.init(Cipher.DECRYPT_MODE, SecretKeySpec(receiverSecret.copyOf(32), "AES"), GCMParameterSpec(128, encrypt.iv))
            val recovered = String(decrypt.doFinal(encrypted), Charsets.UTF_8)
            return LocalMessageRoundTrip(recovered, encrypted.size, encapsulated.encapsulation.size)
        } finally {
            senderSecret.fill(0)
            receiverSecret.fill(0)
            encapsulated.destroy()
        }
    }
}

@Composable
fun AdvancedFeatureLab() {
    val context = LocalContext.current
    val admin = remember(context) { ComponentName(context, QuantorixAdminReceiver::class.java) }
    val policy = remember(context) { context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager }
    var draft by remember { mutableStateOf("پیام آزمایشی کوانتوریکس") }
    var messageResult by remember { mutableStateOf<LocalMessageRoundTrip?>(null) }
    var messageError by remember { mutableStateOf<String?>(null) }
    var aiText by remember { mutableStateOf("") }
    var aiReport by remember { mutableStateOf<ScamResult?>(null) }
    var adminStatus by remember { mutableStateOf("") }
    Card(colors = CardDefaults.cardColors(containerColor = SurfaceDark), shape = RoundedCornerShape(22.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("آزمایش پیام‌رسان پساکوانتومی", color = Cyan, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text("این آزمایش روی یک گوشی دو سمت فرستنده/گیرنده را شبیه‌سازی می‌کند: ML-KEM-768 راز مشترک می‌سازد و AES-GCM پیام را رمزگذاری و بازیابی می‌کند. سرور، ارسال بین دو گوشی و احراز هویت هویت مخاطب ندارد.", color = TextMuted, fontSize = 11.sp)
            OutlinedTextField(value = draft, onValueChange = { draft = it }, modifier = Modifier.fillMaxWidth(), label = { Text("پیام آزمایشی") })
            Button(onClick = {
                messageError = null
                messageResult = try { LocalPqMessageLab.roundTrip(draft) } catch (e: Exception) { messageError = e.message ?: "خطا"; null }
            }, modifier = Modifier.fillMaxWidth()) { Text("رمزگذاری و بازیابی پیام") }
            messageResult?.let { Text(if (it.recovered == draft) "موفق: پیام پس از رمزگذاری دقیقاً بازیابی شد. متن: ${it.recovered}\nحجم رمزمتن: ${it.ciphertextBytes} بایت | KEM: ${it.kemBytes} بایت" else "خطا: پیام بازیابی‌شده متفاوت است.", color = Lime, fontSize = 12.sp) }
            messageError?.let { Text(it, color = Orange) }

            Text("آزمایش تحلیل محلی", color = Cyan, fontWeight = FontWeight.Bold)
            Text("فعلاً مدل یادگیری ماشین در بسته وجود ندارد؛ این بخش فقط تحلیل‌گر قانون‌محور آفلاین را اجرا می‌کند و برای سنجش پایه است.", color = TextMuted, fontSize = 11.sp)
            OutlinedTextField(value = aiText, onValueChange = { aiText = it; aiReport = null }, modifier = Modifier.fillMaxWidth(), label = { Text("متن برای ارزیابی") })
            Button(onClick = { aiReport = ScamAnalyzer.analyze(aiText) }, modifier = Modifier.fillMaxWidth()) { Text("اجرای تحلیل محلی") }
            aiReport?.let { Text("خروجی قانون‌محور: ${it.level} — ${it.explanation}", color = TextMain, fontSize = 12.sp) }

            Text("ضدسرقت محلی / کنترل دستگاه", color = Cyan, fontWeight = FontWeight.Bold)
            Text("با رضایت خودت مجوز مدیریت دستگاه را فعال کن. دکمهٔ قفل فقط همین گوشی را فوراً قفل می‌کند؛ ردیابی یا کنترل از راه دور انجام نمی‌شود.", color = TextMuted, fontSize = 11.sp)
            Button(onClick = {
                if (policy.isAdminActive(admin)) adminStatus = "مدیریت دستگاه فعال است."
                else {
                    val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin).putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "برای آزمایش قفل‌کردن همین دستگاه توسط خود کاربر.")
                    context.startActivity(intent)
                    adminStatus = "صفحهٔ تأیید Android باز شد."
                }
            }, modifier = Modifier.fillMaxWidth()) { Text("فعال‌سازی مجوز مدیریت دستگاه") }
            Button(onClick = {
                if (policy.isAdminActive(admin)) {
                    policy.lockNow()
                    adminStatus = "فرمان قفل دستگاه ارسال شد."
                } else adminStatus = "ابتدا مجوز مدیریت دستگاه را فعال کن."
            }, modifier = Modifier.fillMaxWidth()) { Text("قفل‌کردن همین گوشی") }
            if (adminStatus.isNotBlank()) Text(adminStatus, color = Lime, fontSize = 12.sp)
        }
    }
}
