package com.quantorix.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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

data class MlKemSelfTestResult(
    val passed: Boolean,
    val publicKeyBytes: Int,
    val encapsulationBytes: Int,
    val sharedSecretBytes: Int
)

object PostQuantumEngine {
    fun selfTest(): MlKemSelfTestResult {
        val random = SecureRandom()
        val generator = MLKEMKeyPairGenerator()
        generator.init(MLKEMKeyGenerationParameters(random, MLKEMParameters.ml_kem_768))
        val pair: AsymmetricCipherKeyPair = generator.generateKeyPair()
        val publicKey = pair.public as MLKEMPublicKeyParameters
        val privateKey = pair.private as MLKEMPrivateKeyParameters

        val encapsulated = MLKEMGenerator(random).generateEncapsulated(publicKey)
        try {
            val senderSecret = encapsulated.secret
            val ciphertext = encapsulated.encapsulation
            val receiverSecret = MLKEMExtractor(privateKey).extractSecret(ciphertext)
            val valid = MessageDigest.isEqual(senderSecret, receiverSecret)
            val result = MlKemSelfTestResult(
                passed = valid,
                publicKeyBytes = publicKey.encoded.size,
                encapsulationBytes = ciphertext.size,
                sharedSecretBytes = senderSecret.size
            )
            senderSecret.fill(0)
            receiverSecret.fill(0)
            return result
        } finally {
            encapsulated.destroy()
        }
    }
}

@Composable
fun PostQuantumLabCard() {
    var running by remember { mutableStateOf(false) }
    var report by remember { mutableStateOf<MlKemSelfTestResult?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
        shape = RoundedCornerShape(22.dp)
    ) {
        Column(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("آزمایش رمزنگاری پساکوانتومی", color = Cyan, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text(
                "آزمون واقعی ML-KEM-768 استاندارد FIPS 203 روی همین گوشی: تولید کلید، کپسوله‌سازی و بازیابی راز مشترک. کلیدها فقط برای آزمون حافظه ساخته می‌شوند و ذخیره یا ارسال نمی‌شوند.",
                color = TextMuted, fontSize = 12.sp
            )
            Button(
                onClick = {
                    running = true
                    error = null
                    report = null
                    scope.launch {
                        val outcome = withContext(Dispatchers.Default) {
                            runCatching { PostQuantumEngine.selfTest() }
                        }
                        outcome.onSuccess { report = it }
                            .onFailure { error = it.message ?: "اجرای آزمون ناموفق بود." }
                        running = false
                    }
                },
                enabled = !running,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Pink),
                shape = RoundedCornerShape(14.dp)
            ) {
                if (running) CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp)
                else Text("اجرای آزمون ML-KEM-768", color = Color.White, fontWeight = FontWeight.Bold)
            }
            report?.let {
                Text(
                    if (it.passed) "آزمون موفق: راز مشترک دو سمت دقیقاً یکسان است." else "آزمون ناموفق: رازهای دو سمت یکسان نیستند.",
                    color = if (it.passed) Lime else Orange,
                    fontWeight = FontWeight.Bold
                )
                Text("اندازهٔ کلید عمومی: ${it.publicKeyBytes} بایت", color = TextMain, fontSize = 12.sp)
                Text("اندازهٔ کپسوله‌سازی: ${it.encapsulationBytes} بایت", color = TextMain, fontSize = 12.sp)
                Text("اندازهٔ راز مشترک: ${it.sharedSecretBytes} بایت", color = TextMain, fontSize = 12.sp)
            }
            error?.let { Text("خطا: $it", color = Orange, fontSize = 12.sp) }
            Text(
                "محدودیت: این آزمایش، زیرساخت پیام‌رسان یا محافظت پساکوانتومی سراسری برنامه نیست. برای استفادهٔ واقعی باید تبادل کلید احراز هویت شود و پروتکل پیام‌رسانی بازبینی امنیتی شود.",
                color = TextMuted, fontSize = 11.sp
            )
        }
    }
}
