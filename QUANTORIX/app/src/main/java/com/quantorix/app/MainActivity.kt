package com.quantorix.app

import android.os.Bundle
import android.os.Build
import android.Manifest
import android.bluetooth.BluetoothManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.wifi.WifiManager
import android.content.Context
import android.content.Intent
import android.app.KeyguardManager
import android.provider.Settings
import android.content.pm.PackageManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

private val Background = Color(0xFF070711)
val SurfaceDark = Color(0xFF101126)
private val SurfaceRaised = Color(0xFF171A35)
val Cyan = Color(0xFF00E5F2)
val Purple = Color(0xFF9464FF)
val Pink = Color(0xFFFF2AC6)
val Lime = Color(0xFFB6FF35)
val Orange = Color(0xFFFF824A)
val TextMain = Color(0xFFE8E9FF)
val TextMuted = Color(0xFF929BBF)
private val Border = Color(0xFF292D59)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val sharedText = SharedTextParser.extract(
            intent?.action,
            intent?.type,
            intent?.getCharSequenceExtra(Intent.EXTRA_TEXT)
        ).orEmpty()
        setContent { QuantorixApp(sharedText = sharedText) }
    }
}

private enum class AppTab(val title: String, val glyph: String) {
    HOME("خانه", "⌂"),
    NETWORK("شبکه", "⌁"),
    RADAR("رادار", "◎"),
    PRIVACY("حریم خصوصی", "◇"),
    SETTINGS("تنظیمات", "⚙"),
    DEVICE("سازگاری", "▦")
}

@Composable
private fun QuantorixApp(sharedText: String = "") {
    var selectedTab by remember { mutableStateOf(AppTab.HOME) }
    var message by remember { mutableStateOf(sharedText) }
    var result by remember { mutableStateOf<ScamResult?>(null) }

    MaterialTheme(
        colorScheme = darkColorScheme(
            background = Background,
            surface = SurfaceDark,
            primary = Cyan,
            onBackground = TextMain,
            onSurface = TextMain
        )
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Surface(Modifier.fillMaxSize(), color = Background) {
                Column(Modifier.fillMaxSize()) {
                    Column(
                        Modifier.weight(1f).verticalScroll(rememberScrollState())
                            .padding(horizontal = 18.dp, vertical = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        Header()
                        when (selectedTab) {
                            AppTab.HOME -> HomeScreen(
                                message = message,
                                onMessageChange = { message = it; result = null },
                                result = result,
                                onAnalyze = { result = ScamAnalyzer.analyze(message) }
                            )
                            AppTab.NETWORK -> NetworkSecurityScreen()
                            AppTab.RADAR -> RadarScreen(
                                message = message,
                                onMessageChange = { message = it; result = null },
                                result = result,
                                onAnalyze = { result = ScamAnalyzer.analyze(message) }
                            )
                            AppTab.PRIVACY -> VaultScreen()
                            AppTab.SETTINGS -> DeviceSecurityScreen()
                            AppTab.DEVICE -> DeviceCapabilitiesScreen()
                        }
                        FooterNote()
                    }
                    BottomBar(selectedTab = selectedTab, onSelect = { selectedTab = it })
                }
            }
        }
    }
}

@Composable
private fun Header() {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("کوانتوریکس", color = Cyan, fontSize = 29.sp, fontWeight = FontWeight.Black)
            Text("امنیت سایبری نسل آینده", color = TextMuted, fontSize = 13.sp)
        }
        Surface(
            color = Color(0xFF17220F),
            shape = RoundedCornerShape(50),
            border = BorderStroke(1.dp, Lime)
        ) {
            Text("نسخهٔ توسعه", color = Lime, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
        }
    }
}

@Composable
private fun HomeScreen(
    message: String,
    onMessageChange: (String) -> Unit,
    result: ScamResult?,
    onAnalyze: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(
            Modifier.fillMaxWidth()
                .background(
                    Brush.linearGradient(listOf(Color(0xFF17183B), Color(0xFF101126), Color(0xFF21123B))),
                    RoundedCornerShape(26.dp)
                )
                .padding(20.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(13.dp)) {
                Text("مرکز فرمان امنیت", color = TextMain, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text("وضعیت واقعی قابلیت‌های این نسخه", color = TextMuted, fontSize = 12.sp)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    MetricCard("۷", "ابزار فعال", Lime, Modifier.weight(1f))
                    MetricCard("۲", "پایش جدید", Cyan, Modifier.weight(1f))
                    MetricCard("۰", "محافظت بلادرنگ", Pink, Modifier.weight(1f))
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(8.dp).background(Lime, CircleShape))
                    Text(if (message.isNotBlank()) "متن اشتراک‌گذاری‌شده آمادهٔ تحلیل است" else "تحلیل آفلاین و دریافت پیام اشتراکی فعال است", color = Lime, fontSize = 12.sp)
                }
            }
        }

        SectionTitle("ماژول‌های امنیتی", "وضعیت پیاده‌سازی")
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ModuleRow("تحلیل‌گر ضد فیشینگ", "بررسی متن و پیام‌های اشتراک‌گذاری‌شده به‌صورت محلی", "فعال", Lime)
            ModuleRow("گزارش اتصال شبکه", "وضعیت اتصال، اینترنت تأییدشده، نوع شبکه و VPN فعال", "فعال", Lime)
            ModuleRow("فایروال DNS", "فیلتر اولیهٔ DNS؛ فقط IPv4/UDP و با رضایت VPN کاربر", if (DnsFirewallService.isActive) "فعال" else if (DnsFirewallService.lastError != null) "خطا در اجرا" else "خاموش", if (DnsFirewallService.isActive) Lime else Orange)
            ModuleRow("صندوق امن", "ذخیره‌سازی رمزگذاری‌شدهٔ محلی", "نسخهٔ اولیه فعال", Lime)
            ModuleRow("پایش حسگرهای حرکتی", "نمایش حسگرهای موجود و دادهٔ شتاب‌سنج فقط هنگام بازبودن این صفحه", "فعال", Lime)
            ModuleRow("وضعیت رادیویی Wi-Fi و Bluetooth", "نمایش روشن یا خاموش بودن رادیوها؛ بدون اسکن طیف RF", "فعال", Lime)

            ModuleRow("آزمایش ML-KEM-768", "آزمون FIPS 203 و رمزگذاری آزمایشی پیام با AES-GCM", "آزمایش فعال", Lime)
            ModuleRow("پیام‌رسان امن", "نمونهٔ تبادل دستی آفلاین بین دو دستگاه؛ بدون سرور، هویت‌سنجی یا ارسال خودکار", "نمونهٔ آزمایشی", Lime)
            ModuleRow("قفل ضدسرقت محلی", "قفل همین گوشی پس از تأیید مجوز Device Admin", "قابل آزمایش", Lime)
            ModuleRow("پایش و فرمان از راه دور", "برای اجرا به سرور امن، ثبت‌نام دستگاه و احراز هویت نیاز دارد", "نیازمند زیرساخت", Orange)
            ModuleRow("محافظت پساکوانتومی سراسری", "ML-KEM در تبادل آزمایشی پیام استفاده می‌شود؛ صندوق و همهٔ ارتباطات هنوز پوشش ندارند", "در حال توسعه", Orange)
        }

        PostQuantumLabCard()
        AdvancedFeatureLab()

        SectionTitle("آزمایش امنیت پیام", "پردازش کاملاً محلی")
        Card(
            colors = CardDefaults.cardColors(containerColor = SurfaceDark),
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.dp, Border)
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("متن یا پیام مشکوک را وارد کن", color = TextMain, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = message,
                    onValueChange = onMessageChange,
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 4,
                    placeholder = { Text("متن پیام را اینجا وارد یا جای‌گذاری کن…", color = TextMuted) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Cyan,
                        unfocusedBorderColor = Border,
                        focusedTextColor = TextMain,
                        unfocusedTextColor = TextMain,
                        cursorColor = Cyan
                    )
                )
                Button(
                    onClick = onAnalyze,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Pink, contentColor = Color.White),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("تحلیل امنیتی پیام", fontWeight = FontWeight.Bold, modifier = Modifier.padding(5.dp))
                }
                result?.let { AnalysisResultCard(it) }
                Text(
                    "برای بررسی پیام از برنامه‌های دیگر، گزینهٔ اشتراک‌گذاری را بزن و QUANTORIX را انتخاب کن. تحلیل فقط محلی و بر پایهٔ نشانه‌هاست؛ مقصد لینک باز یا اعتبارسنجی آنلاین نمی‌شود. نتیجهٔ کم‌خطر به معنی امن‌بودن پیام نیست.",
                    color = TextMuted, fontSize = 11.sp, lineHeight = 17.sp
                )
            }
        }
    }
}


@Composable
private fun RadarScreen(
    message: String,
    onMessageChange: (String) -> Unit,
    result: ScamResult?,
    onAnalyze: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("رادار تهدید", color = Cyan, fontSize = 22.sp, fontWeight = FontWeight.Black)
        Text(
            "تحلیل آفلاین و دستی متن پیام‌ها. این ابزار شنود، پایش پس‌زمینه یا اسکن امواج رادیویی انجام نمی‌دهد.",
            color = TextMuted, fontSize = 12.sp, lineHeight = 18.sp
        )
        Card(
            colors = CardDefaults.cardColors(containerColor = SurfaceDark),
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, Purple)
        ) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("متن برای تحلیل", color = TextMain, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = message,
                    onValueChange = onMessageChange,
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 5,
                    placeholder = { Text("متن پیام یا نشانی را وارد کن…", color = TextMuted) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Cyan,
                        unfocusedBorderColor = Border,
                        focusedTextColor = TextMain,
                        unfocusedTextColor = TextMain,
                        cursorColor = Cyan
                    )
                )
                Button(
                    onClick = onAnalyze,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Pink)
                ) { Text("اجرای تحلیل آفلاین") }
                result?.let { AnalysisResultCard(it) }
                Text(
                    "نتیجه بر اساس الگوهای متنی است و جایگزین بررسی انسانی یا اعتبارسنجی آنلاین مقصد لینک نیست.",
                    color = TextMuted, fontSize = 11.sp, lineHeight = 17.sp
                )
            }
        }
        DeviceSensorsScreen()
    }
}


@Composable
private fun DeviceSensorsScreen() {
    val context = LocalContext.current
    val sensorManager = remember {
        context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    }
    val availableSensors = remember(sensorManager) {
        sensorManager.getSensorList(Sensor.TYPE_ALL).distinctBy { it.type }
    }
    val monitoredTypes = remember {
        listOf(
            Sensor.TYPE_ACCELEROMETER,
            Sensor.TYPE_GYROSCOPE,
            Sensor.TYPE_MAGNETIC_FIELD,
            Sensor.TYPE_LIGHT,
            Sensor.TYPE_PROXIMITY,
            Sensor.TYPE_PRESSURE
        )
    }
    val monitoredSensors = remember(sensorManager, availableSensors) {
        monitoredTypes.mapNotNull { sensorManager.getDefaultSensor(it) }
    }
    val sensorReadings = remember { mutableStateMapOf<Int, String>() }

    DisposableEffect(sensorManager, monitoredSensors) {
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val values = event.values.take(3).joinToString("  |  ") {
                    String.format(Locale.US, "%.2f", it)
                }
                val unit = when (event.sensor.type) {
                    Sensor.TYPE_ACCELEROMETER, Sensor.TYPE_GRAVITY, Sensor.TYPE_LINEAR_ACCELERATION -> "m/s²"
                    Sensor.TYPE_GYROSCOPE -> "rad/s"
                    Sensor.TYPE_MAGNETIC_FIELD -> "µT"
                    Sensor.TYPE_LIGHT -> "lux"
                    Sensor.TYPE_PROXIMITY -> "cm"
                    Sensor.TYPE_PRESSURE -> "hPa"
                    else -> ""
                }
                sensorReadings[event.sensor.type] = if (unit.isBlank()) values else "$values $unit"
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        monitoredSensors.forEach { sensor ->
            sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
        }
        onDispose { sensorManager.unregisterListener(listener) }
    }

    val canReadBluetooth = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
    var bluetoothStatus by remember {
        mutableStateOf(if (canReadBluetooth) readBluetoothRadioStatus(context) else "برای خواندن وضعیت، مجوز لازم است")
    }
    var wifiStatus by remember { mutableStateOf(readWifiRadioStatus(context)) }
    val bluetoothPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        bluetoothStatus = if (granted) readBluetoothRadioStatus(context) else "مجوز داده نشد"
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionTitle("پایش حسگرها و رادیوها", "فقط هنگام بازبودن این صفحه")
        ModuleRow(
            "حسگرهای شناسایی‌شده",
            if (availableSensors.isEmpty()) "حسگری از طریق Android گزارش نشد."
            else availableSensors.joinToString("، ") { it.name },
            "${availableSensors.size} مورد",
            Cyan
        )
        SectionTitle("خوانش زندهٔ حسگرها", "فقط حسگرهای موجود دستگاه")
        if (monitoredSensors.isEmpty()) {
            ModuleRow("حسگر قابل پایش", "هیچ‌یک از حسگرهای پشتیبانی‌شده در این دستگاه پیدا نشد.", "موجود نیست", Orange)
        } else {
            monitoredSensors.forEach { sensor ->
                val reading = sensorReadings[sensor.type] ?: "در انتظار نخستین نمونه…"
                ModuleRow(sensorLabel(sensor.type), reading, "زنده", Lime)
            }
        }
        Text(
            "شتاب‌سنج، ژیروسکوپ، میدان مغناطیسی، نور، مجاورت و فشار (در صورت وجود) فقط هنگام نمایش این صفحه خوانده می‌شوند. داده‌ها ذخیره یا ارسال نمی‌شوند.",
            color = TextMuted, fontSize = 11.sp, lineHeight = 17.sp
        )
        SectionTitle("وضعیت رادیویی پایه", "بدون اسکن محیط")
        ModuleRow("Wi-Fi", "وضعیت روشن/خاموش رادیوی Wi-Fi", wifiStatus, if (wifiStatus == "روشن") Lime else TextMuted)
        ModuleRow("Bluetooth", "وضعیت رادیوی Bluetooth", bluetoothStatus, if (bluetoothStatus == "روشن") Lime else TextMuted)
        Button(
            onClick = {
                wifiStatus = readWifiRadioStatus(context)
                val permitted = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                    context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
                if (permitted) {
                    bluetoothStatus = readBluetoothRadioStatus(context)
                } else {
                    bluetoothPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                }
            },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Purple)
        ) { Text("به‌روزرسانی وضعیت رادیوها") }
        Text(
            "محدودیت RF: این بخش فقط وضعیت روشن/خاموش Wi-Fi و Bluetooth را می‌خواند؛ شبکه‌های اطراف، بسته‌های دیگران یا طیف فرکانسی را اسکن نمی‌کند. همچنین Android اجازهٔ مشاهدهٔ دسترسی حسگرهای سایر برنامه‌ها را به یک اپ معمولی نمی‌دهد.",
            color = Orange, fontSize = 11.sp, lineHeight = 17.sp
        )
        BluetoothScanPanel()
        BleScanPanel()
    }
}

private fun sensorLabel(type: Int): String = when (type) {
    Sensor.TYPE_ACCELEROMETER -> "شتاب‌سنج"
    Sensor.TYPE_GYROSCOPE -> "ژیروسکوپ"
    Sensor.TYPE_MAGNETIC_FIELD -> "میدان مغناطیسی"
    Sensor.TYPE_LIGHT -> "نور محیط"
    Sensor.TYPE_PROXIMITY -> "مجاورت"
    Sensor.TYPE_PRESSURE -> "فشار هوا"
    else -> "حسگر"
}

private fun readWifiRadioStatus(context: Context): String {
    return try {
        val manager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        if (manager.isWifiEnabled) "روشن" else "خاموش"
    } catch (_: Exception) {
        "در دسترس نیست"
    }
}

@Suppress("DEPRECATION")
private fun readBluetoothRadioStatus(context: Context): String {
    return try {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = manager?.adapter
        when {
            adapter == null -> "پشتیبانی نمی‌شود"
            adapter.isEnabled -> "روشن"
            else -> "خاموش"
        }
    } catch (_: SecurityException) {
        "مجوز لازم است"
    } catch (_: Exception) {
        "در دسترس نیست"
    }
}

@Composable
private fun NetworkSecurityScreen() {
    val context = LocalContext.current
    var snapshot by remember { mutableStateOf(NetworkDiagnostics.read(context)) }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("وضعیت شبکه", color = Cyan, fontSize = 22.sp, fontWeight = FontWeight.Black)
        Text(
            "گزارش محلی اتصال دستگاه و کنترل فیلتر DNS انتخابی. فیلتر فقط درخواست‌های DNS پشتیبانی‌شده را پردازش می‌کند.",
            color = TextMuted, fontSize = 12.sp, lineHeight = 18.sp
        )
        ModuleRow(
            "اتصال شبکه",
            NetworkStatusText.connectionLabel(snapshot.hasInternet, snapshot.validated),
            if (snapshot.hasInternet) "متصل" else "قطع",
            if (snapshot.hasInternet && snapshot.validated) Lime else Orange
        )
        ModuleRow("نوع اتصال", snapshot.transport, "گزارش سیستم", Cyan)
        ModuleRow(
            "VPN دستگاه",
            if (snapshot.vpnActive) "Android یک انتقال VPN فعال را گزارش می‌کند." else "انتقال VPN در اتصال فعال شناسایی نشد.",
            if (snapshot.vpnActive) "فعال" else "شناسایی نشد",
            if (snapshot.vpnActive) Lime else TextMuted
        )
        ModuleRow(
            "مصرف شبکه",
            if (snapshot.metered) "اتصال فعلی محدود یا هزینه‌دار علامت‌گذاری شده است." else "اتصال فعلی به‌عنوان شبکهٔ نامحدود گزارش شده است.",
            if (snapshot.metered) "محدود" else "نامحدود",
            if (snapshot.metered) Orange else Cyan
        )
        Button(
            onClick = { snapshot = NetworkDiagnostics.read(context) },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Purple)
        ) { Text("به‌روزرسانی وضعیت اتصال") }
        DnsFirewallPanel()

        WifiScanPanel()
    }
}

@Composable
private fun DeviceSecurityScreen() {
    val context = LocalContext.current
    val packageInfo = remember {
        context.packageManager.getPackageInfo(context.packageName, 0)
    }
    val appInfo = context.applicationInfo
    val isDebuggable = (appInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
    val version = packageInfo.versionName ?: "نامشخص"
    val patch = Build.VERSION.SECURITY_PATCH.ifBlank { "در دسترس نیست" }
    val declaredPermissions = remember { readDeclaredPermissions(context) }
    val keyguardManager = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
    val hasSecureLock = keyguardManager.isDeviceSecure

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("گزارش امنیت دستگاه", color = Cyan, fontSize = 22.sp, fontWeight = FontWeight.Black)
        Text(
            "این صفحه فقط اطلاعاتی را می‌خواند که خود Android در اختیار برنامه گذاشته است؛ هیچ اسکن پنهانی یا تغییر تنظیماتی انجام نمی‌شود.",
            color = TextMuted, fontSize = 12.sp, lineHeight = 18.sp
        )
        ModuleRow("نسخهٔ اندروید", "Android ${Build.VERSION.RELEASE} — API ${Build.VERSION.SDK_INT}", "اطلاعات سیستم", Cyan)
        ModuleRow("سطح وصلهٔ امنیتی", patch, "گزارش سیستم", Cyan)
        ModuleRow(
            "قفل امن صفحه",
            if (hasSecureLock) "برای دستگاه، روش قفل امن تنظیم شده است." else "قفل امن صفحه تنظیم نشده؛ از تنظیمات دستگاه آن را فعال کن.",
            if (hasSecureLock) "تنظیم شده" else "نیازمند اقدام",
            if (hasSecureLock) Lime else Orange
        )
        ModuleRow("نسخهٔ QUANTORIX", version, "اطلاعات برنامه", Purple)

        SectionTitle("مرکز تنظیمات امنیت گوشی", "بازکردن صفحه‌های رسمی اندروید")
        Text(
            "این میانبرها تنظیمات خود گوشی را باز می‌کنند. بررسی و تغییر گزینه‌ها با خودت است؛ QUANTORIX بدون اجازه تنظیمات سیستم را دستکاری نمی‌کند.",
            color = TextMuted, fontSize = 12.sp, lineHeight = 18.sp
        )
        SettingsShortcutButton("امنیت و قفل صفحه", Settings.ACTION_SECURITY_SETTINGS)
        SettingsShortcutButton("حریم خصوصی و مجوزها", Settings.ACTION_PRIVACY_SETTINGS)
        SettingsShortcutButton("دسترسی‌پذیری", Settings.ACTION_ACCESSIBILITY_SETTINGS)
        SettingsShortcutButton("تنظیمات VPN", Settings.ACTION_VPN_SETTINGS)
        SettingsShortcutButton("مدیریت برنامه‌ها", Settings.ACTION_APPLICATION_SETTINGS)
        OutlinedButton(
            onClick = {
                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = android.net.Uri.parse("package:${context.packageName}")
                }
                context.startActivity(intent)
            },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Cyan)
        ) { Text("بازکردن صفحهٔ مجوزهای QUANTORIX") }

        SectionTitle("مجوزهای خود QUANTORIX", "شفافیت دسترسی‌ها")
        if (declaredPermissions.isEmpty()) {
            ModuleRow(
                "مجوزی در Manifest درخواست نشده",
                "این نسخه برای قابلیت‌های فعلی خود مجوز زمان‌اجرایی از کاربر نمی‌خواهد.",
                "بدون مجوز", Lime
            )
        } else {
            declaredPermissions.forEach { permission ->
                val granted = context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
                ModuleRow(
                    permission.substringAfterLast("."),
                    permission,
                    if (granted) "اعطا شده" else "اعطا نشده",
                    if (granted) Lime else Orange
                )
            }
        }
        ModuleRow(
            "نوع ساخت برنامه",
            if (isDebuggable) "این نسخه قابلیت اشکال‌زدایی دارد." else "پرچم اشکال‌زدایی فعال نیست.",
            if (isDebuggable) "آزمایشی" else "غیرفعال",
            if (isDebuggable) Orange else Lime
        )
        Card(
            colors = CardDefaults.cardColors(containerColor = SurfaceDark),
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, Orange.copy(alpha = .45f))
        ) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("محدودیت مهم", color = Orange, fontWeight = FontWeight.Bold)
                Text(
                    "این گزارش به‌تنهایی امنیت دستگاه را تأیید نمی‌کند. به‌روز بودن وصله‌ها را با تنظیمات سیستم بررسی کن. نسخهٔ برنامه نیز هنوز جایگزین ابزار امنیتی کامل نیست.",
                    color = TextMuted, fontSize = 12.sp, lineHeight = 18.sp
                )
            }
        }
    }
}

@Composable
private fun SettingsShortcutButton(label: String, action: String) {
    val context = LocalContext.current
    OutlinedButton(
        onClick = {
            try {
                context.startActivity(Intent(action))
            } catch (_: android.content.ActivityNotFoundException) {
                android.widget.Toast.makeText(context, "این صفحه در نسخهٔ اندروید دستگاه در دسترس نیست.", android.widget.Toast.LENGTH_SHORT).show()
            } catch (_: SecurityException) {
                android.widget.Toast.makeText(context, "دسترسی به این صفحه ممکن نیست.", android.widget.Toast.LENGTH_SHORT).show()
            }
        },
        modifier = Modifier.fillMaxWidth(),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Cyan)
    ) {
        Text(label)
    }
}


@Suppress("DEPRECATION")
private fun readDeclaredPermissions(context: Context): List<String> {
    return context.packageManager
        .getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
        .requestedPermissions
        ?.distinct()
        .orEmpty()
}


@Composable
private fun VaultScreen() {
    val context = LocalContext.current
    var secretText by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("صندوق هنوز آزمایش نشده است.") }
    var hasSavedData by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("صندوق امن", color = Cyan, fontSize = 22.sp, fontWeight = FontWeight.Black)
        Text("یادداشت‌ها در حافظهٔ داخلی برنامه و با کلید AES-256 در Android Keystore رمزگذاری می‌شوند.", color = TextMuted, fontSize = 12.sp, lineHeight = 18.sp)
        Card(
            colors = CardDefaults.cardColors(containerColor = SurfaceDark),
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, Purple)
        ) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("یادداشت محرمانه", color = TextMain, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = secretText,
                    onValueChange = { secretText = it },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 5,
                    placeholder = { Text("متن محرمانه را اینجا بنویس…", color = TextMuted) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Cyan,
                        unfocusedBorderColor = Border,
                        focusedTextColor = TextMain,
                        unfocusedTextColor = TextMain,
                        cursorColor = Cyan
                    )
                )
                Button(
                    onClick = {
                        status = try {
                            require(secretText.isNotBlank()) { "ابتدا متنی وارد کن." }
                            VaultStore.save(context, secretText)
                            hasSavedData = true
                            "یادداشت به‌صورت رمزگذاری‌شده ذخیره شد."
                        } catch (error: Exception) {
                            "ذخیره انجام نشد: ${error.localizedMessage ?: "خطای نامشخص"}"
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Purple)
                ) { Text("ذخیرهٔ رمزگذاری‌شده") }
                OutlinedButton(
                    onClick = {
                        status = try {
                            val loaded = VaultStore.load(context)
                            if (loaded == null) {
                                hasSavedData = false
                                "یادداشتی در صندوق وجود ندارد."
                            } else {
                                secretText = loaded
                                hasSavedData = true
                                "یادداشت رمزگشایی و بارگذاری شد."
                            }
                        } catch (error: Exception) {
                            "خواندن ممکن نشد؛ کلید یا داده ممکن است در دسترس نباشد."
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("بازکردن یادداشت ذخیره‌شده") }
                OutlinedButton(
                    onClick = {
                        status = try {
                            VaultStore.delete(context)
                            secretText = ""
                            hasSavedData = false
                            "دادهٔ صندوق و کلید رمزنگاری حذف شدند."
                        } catch (error: Exception) {
                            "حذف کامل نشد: ${error.localizedMessage ?: "خطای نامشخص"}"
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFFF7078))
                ) { Text("حذف یادداشت و کلید") }
                Text(status, color = if (status.contains("نشد") || status.contains("ممکن")) Orange else Lime, fontSize = 12.sp)
            }
        }
        Text("نکته: این نسخه فقط یک یادداشت محلی را نگه می‌دارد؛ همگام‌سازی ابری، بازیابی کلید و قفل جداگانه با گذرواژه هنوز وجود ندارد. حذف دادهٔ برنامه یا پاک‌شدن کلید می‌تواند بازیابی را ناممکن کند.", color = TextMuted, fontSize = 11.sp, lineHeight = 17.sp)
    }
}

@Composable
private fun MetricCard(value: String, label: String, accent: Color, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = Color(0xFF0B0D20)),
        shape = RoundedCornerShape(15.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = .55f))
    ) {
        Column(Modifier.padding(vertical = 12.dp, horizontal = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, color = accent, fontSize = 22.sp, fontWeight = FontWeight.Black)
            Text(label, color = TextMuted, fontSize = 9.sp, textAlign = TextAlign.Center, lineHeight = 13.sp)
        }
    }
}

@Composable
private fun SectionTitle(title: String, subtitle: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
        Text(title, color = Cyan, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Text(subtitle, color = TextMuted, fontSize = 10.sp)
    }
}

@Composable
fun ModuleRow(title: String, description: String, status: String, accent: Color) {
    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = .32f))
    ) {
        Row(
            Modifier.fillMaxWidth().padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, color = TextMain, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(description, color = TextMuted, fontSize = 11.sp)
            }
            Spacer(Modifier.width(8.dp))
            Text(status, color = accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
    }
}

private data class ModuleInfo(val title: String, val description: String, val status: String, val accent: Color)

@Composable
private fun ModuleScreen(title: String, description: String, modules: List<ModuleInfo>) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(title, color = Cyan, fontSize = 22.sp, fontWeight = FontWeight.Black)
        Text(description, color = TextMuted, fontSize = 13.sp)
        modules.forEach { item ->
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, item.accent.copy(alpha = .4f))
            ) {
                Column(Modifier.fillMaxWidth().padding(17.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(item.title, color = TextMain, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text(item.status, color = item.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(item.description, color = TextMuted, fontSize = 12.sp, lineHeight = 18.sp)
                }
            }
        }
    }
}

@Composable
private fun AnalysisResultCard(result: ScamResult) {
    val accent = when (result.level) {
        "HIGH" -> Color(0xFFFF555F)
        "REVIEW" -> Orange
        else -> Lime
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF0B0D20)),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, accent)
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(
                when (result.level) {
                    "HIGH" -> "هشدار: ریسک بالا"
                    "REVIEW" -> "نیازمند بررسی"
                    else -> "نشانهٔ مشخصی پیدا نشد"
                },
                color = accent, fontWeight = FontWeight.Black
            )
            Text(result.explanation, color = TextMain, fontSize = 12.sp)
            result.signals.forEach { Text("• $it", color = TextMuted, fontSize = 11.sp) }
        }
    }
}

@Composable
private fun FooterNote() {
    Text(
        "شفافیت امنیتی: بخش‌هایی که هنوز ساخته نشده‌اند، فعال یا محافظت‌کننده معرفی نمی‌شوند.",
        color = TextMuted, fontSize = 10.sp, lineHeight = 16.sp, textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
    )
}

@Composable
private fun BottomBar(selectedTab: AppTab, onSelect: (AppTab) -> Unit) {
    Surface(color = Color(0xFF0B0D1D), shadowElevation = 12.dp) {
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 4.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppTab.values().forEach { tab ->
                val selected = tab == selectedTab
                Column(
                    Modifier.weight(1f).clickable { onSelect(tab) }.padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(tab.glyph, color = if (selected) Cyan else TextMuted, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text(tab.title, color = if (selected) Cyan else TextMuted, fontSize = 9.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
                }
            }
        }
    }
}
