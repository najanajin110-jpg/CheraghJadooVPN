package com.quantorix.app

import android.app.admin.DevicePolicyManager
import android.content.ClipData
import android.content.ClipboardManager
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.bouncycastle.crypto.AsymmetricCipherKeyPair
import org.bouncycastle.crypto.generators.MLKEMKeyPairGenerator
import org.bouncycastle.crypto.kems.MLKEMExtractor
import org.bouncycastle.crypto.kems.MLKEMGenerator
import org.bouncycastle.crypto.params.MLKEMKeyGenerationParameters
import org.bouncycastle.crypto.params.MLKEMParameters
import org.bouncycastle.crypto.params.MLKEMPrivateKeyParameters
import org.bouncycastle.crypto.params.MLKEMPublicKeyParameters
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class QuantorixAdminReceiver : DeviceAdminReceiver()

data class LocalMessageRoundTrip(val recovered: String, val ciphertextBytes: Int, val kemBytes: Int)
data class PqRecipientSession(val publicKeyText: String, internal val privateKey: MLKEMPrivateKeyParameters)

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
            require(MessageDigest.isEqual(senderSecret, receiverSecret)) { "تبادل راز ناموفق بود." }
            val encrypt = Cipher.getInstance("AES/GCM/NoPadding")
            encrypt.init(Cipher.ENCRYPT_MODE, SecretKeySpec(senderSecret.copyOf(32), "AES"))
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

    fun createRecipientSession(): PqRecipientSession {
        val generator = MLKEMKeyPairGenerator()
        generator.init(MLKEMKeyGenerationParameters(SecureRandom(), MLKEMParameters.ml_kem_768))
        val pair = generator.generateKeyPair()
        val publicKey = pair.public as MLKEMPublicKeyParameters
        val privateKey = pair.private as MLKEMPrivateKeyParameters
        return PqRecipientSession(Base64.getEncoder().encodeToString(publicKey.encoded), privateKey)
    }

    fun encryptForRecipient(publicKeyText: String, message: String): String {
        require(message.isNotBlank()) { "پیام خالی است." }
        require(message.toByteArray(Charsets.UTF_8).size <= 4096) { "پیام حداکثر ۴ کیلوبایت باشد." }
        val publicBytes = Base64.getDecoder().decode(publicKeyText.trim())
        val publicKey = MLKEMPublicKeyParameters(MLKEMParameters.ml_kem_768, publicBytes)
        val encapsulated = MLKEMGenerator(SecureRandom()).generateEncapsulated(publicKey)
        val secret = encapsulated.secret
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(secret.copyOf(32), "AES"))
            val ciphertext = cipher.doFinal(message.toByteArray(Charsets.UTF_8))
            return listOf("QX1", Base64.getEncoder().encodeToString(encapsulated.encapsulation),
                Base64.getEncoder().encodeToString(cipher.iv), Base64.getEncoder().encodeToString(ciphertext)).joinToString(".")
        } finally {
            secret.fill(0)
            encapsulated.destroy()
        }
    }

    fun decryptForRecipient(session: PqRecipientSession, envelope: String): String {
        val parts = envelope.trim().split(".")
        require(parts.size == 4 && parts[0] == "QX1") { "بستهٔ پیام QUANTORIX معتبر نیست." }
        val kemCiphertext = Base64.getDecoder().decode(parts[1])
        val iv = Base64.getDecoder().decode(parts[2])
        val ciphertext = Base64.getDecoder().decode(parts[3])
        require(iv.size == 12) { "بردار رمزنگاری نامعتبر است." }
        val secret = MLKEMExtractor(session.privateKey).extractSecret(kemCiphertext)
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(secret.copyOf(32), "AES"), GCMParameterSpec(128, iv))
            return String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        } finally {
            secret.fill(0)
        }
    }
}

@Composable
fun AdvancedFeatureLab() {
    val context = LocalContext.current
    val admin = remember(context) { ComponentName(context, QuantorixAdminReceiver::class.java) }
    val policy = remember(context) { context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager }
    var draft by rememberSaveable { mutableStateOf("پیام آزمایشی کوانتوریکس") }
    var messageResult by remember { mutableStateOf<LocalMessageRoundTrip?>(null) }
    var messageError by remember { mutableStateOf<String?>(null) }
    var recipientPublicKey by rememberSaveable { mutableStateOf("") }
    var outgoingEnvelope by rememberSaveable { mutableStateOf("") }
    var incomingEnvelope by rememberSaveable { mutableStateOf("") }
    var recipientSession by remember { mutableStateOf<PqRecipientSession?>(null) }
    var exchangeStatus by remember { mutableStateOf("") }
    var aiText by remember { mutableStateOf("") }
    var aiReport by remember { mutableStateOf<ScamResult?>(null) }
    var adminStatus by remember { mutableStateOf("") }

    fun copyToClipboard(label: String, value: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(label, value))
    }

    fun pasteFromClipboard(): String {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        return clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
    }

    Card(colors = CardDefaults.cardColors(containerColor = SurfaceDark), shape = RoundedCornerShape(22.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("پیام‌رسان آزمایشی پساکوانتومی", color = Cyan, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text("نمونهٔ تبادل آفلاین بین دو دستگاه با انتقال دستی متن: دستگاه گیرنده کلید ML-KEM-768 می‌سازد؛ فرستنده با کلید عمومی پیام را رمز می‌کند؛ گیرنده بسته را باز می‌کند. سرور یا ارسال خودکار وجود ندارد. کلید خصوصی فقط تا وقتی این صفحه و فرایند برنامه زنده است در حافظه می‌ماند.", color = TextMuted, fontSize = 11.sp)
            Text("گوشی گیرنده", color = Cyan, fontWeight = FontWeight.Bold)
            Text("اگر این گوشی پیام را دریافت می‌کند، اول برایش کلید بساز.", color = TextMuted, fontSize = 11.sp)
            Button(onClick = {
                exchangeStatus = try {
                    recipientSession = LocalPqMessageLab.createRecipientSession()
                    "کلید ساخته شد؛ آن را کپی کن و برای گوشی فرستنده بفرست."
                } catch (e: Exception) { "ساخت کلید ناموفق بود: " + (e.message ?: "خطای نامشخص") }
            }, modifier = Modifier.fillMaxWidth()) { Text("۱. ساخت کلید برای این گوشی") }

            recipientSession?.let { session ->
                Text("کلید این گوشی آماده است.", color = Lime, fontSize = 12.sp)
                Button(onClick = {
                    copyToClipboard("QUANTORIX recipient public key", session.publicKeyText)
                    exchangeStatus = "کلید کپی شد؛ آن را با واتساپ برای گوشی فرستنده بفرست."
                }, modifier = Modifier.fillMaxWidth()) { Text("کپی کلید این گوشی") }
            }

            OutlinedTextField(value = incomingEnvelope, onValueChange = { incomingEnvelope = it }, modifier = Modifier.fillMaxWidth(), label = { Text("پیام رمز‌شده‌ای که از گوشی دیگر گرفتی") }, minLines = 2)
            Button(onClick = {
                val pasted = pasteFromClipboard()
                if (pasted.isNotBlank()) incomingEnvelope = pasted
                exchangeStatus = if (pasted.isNotBlank()) "متن از حافظه چسبانده شد." else "چیزی در حافظه کپی نیست."
            }, modifier = Modifier.fillMaxWidth()) { Text("چسباندن پیام کپی‌شده") }
            Button(onClick = {
                exchangeStatus = try {
                    val session = recipientSession ?: error("این گوشی هنوز کلید گیرنده نساخته است. اول دکمه ساخت کلید را بزن.")
                    "پیام دریافتی: " + LocalPqMessageLab.decryptForRecipient(session, incomingEnvelope)
                } catch (e: Exception) { "بازکردن پیام ناموفق بود: " + (e.message ?: "متن یا کلید نامعتبر است.") }
            }, modifier = Modifier.fillMaxWidth()) { Text("۳. بازکردن پیام دریافتی") }

            Text("گوشی فرستنده", color = Cyan, fontWeight = FontWeight.Bold)
            Text("کلید عمومی گوشی گیرنده را اینجا بچسبان؛ بسته رمز‌شده را در این کادر نگذار.", color = TextMuted, fontSize = 11.sp)
            OutlinedTextField(value = recipientPublicKey, onValueChange = { recipientPublicKey = it }, modifier = Modifier.fillMaxWidth(), label = { Text("کلید عمومی گوشی گیرنده") }, minLines = 2)
            Button(onClick = {
                val pasted = pasteFromClipboard()
                if (pasted.isNotBlank()) recipientPublicKey = pasted
                exchangeStatus = if (pasted.isNotBlank()) "کلید از حافظه چسبانده شد." else "چیزی در حافظه کپی نیست."
            }, modifier = Modifier.fillMaxWidth()) { Text("چسباندن کلید کپی‌شده") }
            OutlinedTextField(value = draft, onValueChange = { draft = it }, modifier = Modifier.fillMaxWidth(), label = { Text("پیامی که می‌خواهی بفرستی") })
            Button(onClick = {
                exchangeStatus = try {
                    outgoingEnvelope = LocalPqMessageLab.encryptForRecipient(recipientPublicKey, draft)
                    "پیام رمز شد. بسته را کپی کن و برای گوشی گیرنده بفرست."
                } catch (e: Exception) {
                    val reason = if (recipientPublicKey.trim().startsWith("QX1.")) "این بسته رمز‌شده است، نه کلید عمومی. این کادر فقط کلید عمومی را می‌پذیرد." else (e.message ?: "کلید عمومی نامعتبر است.")
                    "رمزگذاری انجام نشد: " + reason
                }
            }, modifier = Modifier.fillMaxWidth()) { Text("۲. رمزگذاری پیام برای گوشی گیرنده") }
            if (outgoingEnvelope.isNotBlank()) {
                Text("بسته رمز‌شده آماده است.", color = Lime, fontSize = 12.sp)
                Button(onClick = {
                    copyToClipboard("QUANTORIX encrypted message", outgoingEnvelope)
                    exchangeStatus = "بسته کپی شد؛ آن را با واتساپ برای گوشی گیرنده بفرست."
                }, modifier = Modifier.fillMaxWidth()) { Text("کپی بسته رمز‌شده برای ارسال") }
            }
            if (exchangeStatus.isNotBlank()) Text(exchangeStatus, color = if (exchangeStatus.contains("ناموفق") || exchangeStatus.contains("نشد")) Orange else Lime, fontSize = 12.sp)

            Text("آزمون سریع محلی", color = Cyan, fontWeight = FontWeight.Bold)
            Button(onClick = {
                messageError = null
                messageResult = try { LocalPqMessageLab.roundTrip(draft) } catch (e: Exception) { messageError = e.message ?: "خطا"; null }
            }, modifier = Modifier.fillMaxWidth()) { Text("اجرای آزمون رفت‌وبرگشت همین گوشی") }
            messageResult?.let { Text(if (it.recovered == draft) "موفق: پیام بازیابی شد. رمزمتن: ${it.ciphertextBytes} بایت | KEM: ${it.kemBytes} بایت" else "خطا: پیام بازیابی‌شده متفاوت است.", color = Lime, fontSize = 12.sp) }
            messageError?.let { Text(it, color = Orange) }

            Text("آزمایش تحلیل محلی", color = Cyan, fontWeight = FontWeight.Bold)
            Text("این بخش تحلیل‌گر قانون‌محور آفلاین است، نه مدل هوش مصنوعی یا اسکنر بدافزار.", color = TextMuted, fontSize = 11.sp)
            OutlinedTextField(value = aiText, onValueChange = { aiText = it; aiReport = null }, modifier = Modifier.fillMaxWidth(), label = { Text("متن برای ارزیابی") })
            Button(onClick = { aiReport = ScamAnalyzer.analyze(aiText) }, modifier = Modifier.fillMaxWidth()) { Text("اجرای تحلیل محلی") }
            aiReport?.let { Text("خروجی قانون‌محور: ${it.level} — ${it.explanation}", color = TextMain, fontSize = 12.sp) }

            Text("ضدسرقت محلی / قفل دستگاه", color = Cyan, fontWeight = FontWeight.Bold)
            Text("پس از تأیید مجوز Android، می‌توانی همین گوشی را از داخل برنامه قفل کنی. این قابلیت مکان‌یابی یا فرمان از راه دور نیست.", color = TextMuted, fontSize = 11.sp)
            Button(onClick = {
                if (policy.isAdminActive(admin)) adminStatus = "مدیریت دستگاه فعال است."
                else {
                    val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                        .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin)
                        .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "برای آزمایش قفل‌کردن همین دستگاه توسط خود کاربر.")
                    context.startActivity(intent)
                    adminStatus = "صفحهٔ تأیید Android باز شد."
                }
            }, modifier = Modifier.fillMaxWidth()) { Text("فعال‌سازی مجوز مدیریت دستگاه") }
            Button(onClick = {
                if (policy.isAdminActive(admin)) {
                    policy.lockNow()
                    adminStatus = "فرمان قفل همین دستگاه ارسال شد."
                } else adminStatus = "ابتدا مجوز مدیریت دستگاه را فعال کن."
            }, modifier = Modifier.fillMaxWidth()) { Text("قفل‌کردن همین گوشی") }
            if (adminStatus.isNotBlank()) Text(adminStatus, color = Lime, fontSize = 12.sp)
        }
    }
}
