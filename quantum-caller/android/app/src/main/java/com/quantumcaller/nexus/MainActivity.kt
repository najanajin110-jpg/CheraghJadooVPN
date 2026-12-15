package com.quantumcaller.nexus

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.role.RoleManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : ComponentActivity() {
    private val roleLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { recreate() }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("caller_id", "شناسه تماس", NotificationManager.IMPORTANCE_DEFAULT))
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 22)
        setContent { CallerScreen(isEnabled(), { enableRole() }) }
    }
    private fun isEnabled(): Boolean = Build.VERSION.SDK_INT >= 29 && getSystemService(RoleManager::class.java).let { it.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING) && it.isRoleHeld(RoleManager.ROLE_CALL_SCREENING) }
    private fun enableRole() { if (Build.VERSION.SDK_INT >= 29) { val rm=getSystemService(RoleManager::class.java); if (rm.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING) && !rm.isRoleHeld(RoleManager.ROLE_CALL_SCREENING)) roleLauncher.launch(rm.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING)) } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CallerScreen(screeningEnabled: Boolean, enableScreening: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var tab by remember { mutableIntStateOf(0) }
    var number by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var reportKind by remember { mutableStateOf("مزاحم") }
    var details by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("جست‌وجو در دفترچه و گزارش‌های همین دستگاه انجام می‌شود.") }
    var business by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    val entries = remember(refresh) { LocalData.entries(context) }
    val reports = remember(refresh) { LocalData.reports(context) }
    val foundNumber = normalizeNumber(query)
    val foundNames = entries.filter { it.number == foundNumber }
    val foundReports = reports.count { it.number == foundNumber }

    MaterialTheme(colorScheme = darkColorScheme(primary = androidx.compose.ui.graphics.Color(0xFF72D7FF), secondary = androidx.compose.ui.graphics.Color(0xFFB49CFF), background = androidx.compose.ui.graphics.Color(0xFF080D1C), surface = androidx.compose.ui.graphics.Color(0xFF141C31))) {
        Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = { TopAppBar(title = { Text("Quantum Caller", color = MaterialTheme.colorScheme.primary) }, colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)) }, bottomBar = {
            NavigationBar {
                NavigationBarItem(selected=tab==0,onClick={tab=0},icon={Icon(Icons.Default.Search,null)},label={Text("جست‌وجو")})
                NavigationBarItem(selected=tab==1,onClick={tab=1},icon={Icon(Icons.Default.Person,null)},label={Text("دفترچه")})
                NavigationBarItem(selected=tab==2,onClick={ {tab=2} },icon={Icon(Icons.Default.Security,null)},label={Text("گزارش‌ها")})
            }
        }) { padding ->
            Column(Modifier.padding(padding).padding(16.dp).fillMaxSize(), verticalArrangement=Arrangement.spacedBy(12.dp)) {
                Card { Column(Modifier.padding(14.dp)) {
                    Text("شناسه تماس و محافظت در برابر مزاحمت", style=MaterialTheme.typography.titleMedium)
                    Text(if (screeningEnabled) "سرویس شناسه تماس فعال است." else "برای اعلان تماس ورودی، مجوز غربالگری تماس را فعال کن.", style=MaterialTheme.typography.bodySmall)
                    Button(onClick=enableScreening,modifier=Modifier.fillMaxWidth()) { Text(if(screeningEnabled) "مجوز فعال است" else "فعال‌سازی شناسه تماس") }
                } }
                when(tab) {
                    0 -> {
                        OutlinedTextField(query,{query=it},modifier=Modifier.fillMaxWidth(),label={Text("شماره با کد کشور، مانند +491234567890")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Phone),singleLine=true)
                        Button(onClick={ message = if(foundNumber==null) "شماره معتبر نیست؛ با + و کد کشور وارد کن." else (if(foundNames.isEmpty()) "نامی در دفترچه محلی پیدا نشد." else "نام ثبت‌شده: "+foundNames.joinToString { it.name }) + if(foundReports>0) "\nگزارش محلی: $foundReports مورد (تأییدنشده)." else "" },modifier=Modifier.fillMaxWidth()) { Text("جست‌وجوی شماره") }
                        Card { Text(message,Modifier.padding(16.dp)) }
                        Text("این نسخه پایگاه جهانی ندارد و مالک خصوصی شماره را از روی شماره تلفن استخراج نمی‌کند.",style=MaterialTheme.typography.bodySmall)
                    }
                    1 -> {
                        OutlinedTextField(number,{number=it},modifier=Modifier.fillMaxWidth(),label={Text("شماره بین‌المللی")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Phone),singleLine=true)
                        OutlinedTextField(name,{name=it},modifier=Modifier.fillMaxWidth(),label={Text("نام یا عنوان نمایشی")},singleLine=true)
                        Row { Checkbox(business,{business=it}); Text("کسب‌وکار / مرکز عمومی",Modifier.padding(top=12.dp)) }
                        Button(onClick={val n=normalizeNumber(number); if(n==null||name.isBlank()) message="شماره معتبر و نام را وارد کن." else {LocalData.addEntry(context,CallerEntry(n,name.trim(),if(business) "کسب‌وکار" else "مخاطب"));message="در دفترچه همین دستگاه ذخیره شد.";refresh++}},modifier=Modifier.fillMaxWidth()){Text("ذخیره نام")}
                        Text(message)
                        LazyColumn { items(entries) { Text(it.name+" · "+it.number,Modifier.fillMaxWidth().padding(8.dp)) } }
                    }
                    else -> {
                        OutlinedTextField(number,{number=it},modifier=Modifier.fillMaxWidth(),label={Text("شماره گزارش‌شده")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Phone),singleLine=true)
                        var expanded by remember { mutableStateOf(false) }
                        ExposedDropdownMenuBox(expanded=expanded,onExpandedChange={expanded=it}) {
                            OutlinedTextField(reportKind,{reportKind=it},readOnly=true,label={Text("نوع گزارش")},modifier=Modifier.menuAnchor().fillMaxWidth())
                            ExposedDropdownMenu(expanded=expanded,onDismissRequest={expanded=false}) { listOf("مزاحم","مشکوک به کلاهبرداری","تماس خودکار").forEach { DropdownMenuItem(text={Text(it)},onClick={reportKind=it;expanded=false}) } }
                        }
                        OutlinedTextField(details,{details=it},modifier=Modifier.fillMaxWidth(),label={Text("توضیح اختیاری؛ اطلاعات شخصی ننویس")})
                        Button(onClick={val n=normalizeNumber(number);if(n==null)message="شماره معتبر نیست." else {LocalData.addReport(context,CallerReport(n,reportKind,details.take(180)));message="گزارش روی همین دستگاه ذخیره شد؛ تأییدشده نیست.";refresh++}},modifier=Modifier.fillMaxWidth()){Text("ثبت گزارش")}
                        Text(message)
                        LazyColumn { items(reports) { Text(it.number+" · "+it.kind,Modifier.fillMaxWidth().padding(8.dp)) } }
                    }
                }
            }
        }
    }
}

data class CallerEntry(val number:String,val name:String,val kind:String)
data class CallerReport(val number:String,val kind:String,val details:String)
object LocalData {
    private fun prefs(c:Context)=c.getSharedPreferences("qc_local",Context.MODE_PRIVATE)
    fun entries(c:Context):List<CallerEntry> = try { val a=JSONArray(prefs(c).getString("entries","[]"));(0 until a.length()).map{val o=a.getJSONObject(it);CallerEntry(o.getString("number"),o.getString("name"),o.optString("kind"))} } catch(_:Exception){emptyList()}
    fun reports(c:Context):List<CallerReport> = try { val a=JSONArray(prefs(c).getString("reports","[]"));(0 until a.length()).map{val o=a.getJSONObject(it);CallerReport(o.getString("number"),o.getString("kind"),o.optString("details"))} } catch(_:Exception){emptyList()}
    fun addEntry(c:Context,e:CallerEntry){val a=JSONArray();(entries(c).filterNot{it.number==e.number}+e).takeLast(500).forEach{a.put(JSONObject().put("number",it.number).put("name",it.name).put("kind",it.kind))};prefs(c).edit().putString("entries",a.toString()).apply()}
    fun addReport(c:Context,r:CallerReport){val a=JSONArray();(reports(c)+r).takeLast(500).forEach{a.put(JSONObject().put("number",it.number).put("kind",it.kind).put("details",it.details))};prefs(c).edit().putString("reports",a.toString()).apply()}
}
fun normalizeNumber(raw:String):String?{val s=raw.trim().replace(Regex("[^0-9+]"),"");return if(s.startsWith("+")&&s.drop(1).all{it.isDigit()}&&s.length in 8..16)s else null}
