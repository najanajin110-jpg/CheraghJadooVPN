package com.quantumcaller.nexus

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.CallLog
import android.provider.ContactsContract
import android.telephony.PhoneNumberUtils
import android.telephony.SmsManager
import android.provider.Telephony
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import android.widget.Toast
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Night = Color(0xFF020817)
private val Panel = Color(0xFF071A35)
private val Cyan = Color(0xFF28DFFF)
private val Blue = Color(0xFF168CFF)
private val Violet = Color(0xFFA43DFF)
private val Green = Color(0xFF00E9A1)
private val Red = Color(0xFFFF3157)
private val Muted = Color(0xFFAAC9E8)

class MainActivity : ComponentActivity() {
    private val roleLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { recreate() }
    private val smsRoleLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { recreate() }
    private val notificationPermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("caller_id", "شناسه تماس", NotificationManager.IMPORTANCE_DEFAULT))
        if (Build.VERSION.SDK_INT >= 33 && androidx.core.content.ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        setContent { QuantumHome(isScreeningEnabled(), { enableScreening() }, isDefaultSmsApp(), { enableSmsRole() }) }
    }
    private fun isScreeningEnabled(): Boolean = Build.VERSION.SDK_INT >= 29 && getSystemService(RoleManager::class.java).let { it.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING) && it.isRoleHeld(RoleManager.ROLE_CALL_SCREENING) }
    private fun enableScreening() {
        if (Build.VERSION.SDK_INT < 29) {
            Toast.makeText(this, "شناسه تماس به Android 10 یا بالاتر نیاز دارد.", Toast.LENGTH_LONG).show()
            return
        }
        val rm=getSystemService(RoleManager::class.java)
        when {
            !rm.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING) -> Toast.makeText(this, "این دستگاه نقش غربالگری تماس را پشتیبانی نمی‌کند.", Toast.LENGTH_LONG).show()
            rm.isRoleHeld(RoleManager.ROLE_CALL_SCREENING) -> Toast.makeText(this, "شناسه تماس از قبل فعال است.", Toast.LENGTH_SHORT).show()
            else -> roleLauncher.launch(rm.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING))
        }
    }
    private fun isDefaultSmsApp():Boolean = if (Build.VERSION.SDK_INT >= 29) {
        getSystemService(RoleManager::class.java).let { it.isRoleAvailable(RoleManager.ROLE_SMS) && it.isRoleHeld(RoleManager.ROLE_SMS) }
    } else Telephony.Sms.getDefaultSmsPackage(this) == packageName
    private fun enableSmsRole(){
        if(Build.VERSION.SDK_INT>=29){
            val rm=getSystemService(RoleManager::class.java)
            when {
                !rm.isRoleAvailable(RoleManager.ROLE_SMS) -> Toast.makeText(this, "نقش برنامه پیامک در این دستگاه در دسترس نیست.", Toast.LENGTH_LONG).show()
                rm.isRoleHeld(RoleManager.ROLE_SMS) -> Toast.makeText(this, "نقش پیامک از قبل فعال است.", Toast.LENGTH_SHORT).show()
                else -> smsRoleLauncher.launch(rm.createRequestRoleIntent(RoleManager.ROLE_SMS))
            }
        } else if (Telephony.Sms.getDefaultSmsPackage(this) == packageName) {
            Toast.makeText(this, "Quantum Caller برنامه پیش‌فرض پیامک است.", Toast.LENGTH_SHORT).show()
        } else {
            val intent = android.content.Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT)
                .putExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME, packageName)
            smsRoleLauncher.launch(intent)
        }
    }
}

private data class DeviceCall(val number:String,val type:String,val date:String)
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuantumHome(screeningEnabled:Boolean, enableScreening:()->Unit, isSmsDefault:Boolean, enableSmsRole:()->Unit) {
    val context=androidx.compose.ui.platform.LocalContext.current
    var tab by remember { mutableIntStateOf(2) }
    var menuExpanded by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var communityLabelInput by remember { mutableStateOf("") }
    var communityLabelStatus by remember { mutableStateOf("") }
    var communityLabelResults by remember { mutableStateOf(emptyList<Pair<String, Int>>()) }
    var saveNumber by remember { mutableStateOf("") }
    var saveName by remember { mutableStateOf("") }
    var reportNumber by remember { mutableStateOf("") }
    var reportDetails by remember { mutableStateOf("") }
    var reportMessage by remember { mutableStateOf("") }
    var smsTo by remember { mutableStateOf("") }
    var smsBody by remember { mutableStateOf("") }
    var smsStatus by remember { mutableStateOf("") }
    var lookup by remember { mutableStateOf("شماره را وارد کنید تا مخاطبان و گزارش‌های همین دستگاه بررسی شوند.") }
    var mapResult by remember { mutableStateOf<PhoneLookupResult?>(null) }
    var publicLookup by remember { mutableStateOf<CommunityCallerResult?>(null) }
    var publicLookupError by remember { mutableStateOf("") }
    var publicLookupLoading by remember { mutableStateOf(false) }
    var publicBusinesses by remember { mutableStateOf(emptyList<PublicBusinessMatch>()) }
    var publicBusinessesLoading by remember { mutableStateOf(false) }
    var publicBusinessesError by remember { mutableStateOf("") }
    var number by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }
    var reportKind by remember { mutableStateOf("spam") }
    var backendStatus by remember { mutableStateOf("در حال بررسی اتصال امن…") }
    var backendConnected by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    var permissionText by remember { mutableStateOf("برای مشاهده تاریخچه تماس، دسترسی لازم را فعال کنید.") }
    var autoBlock by remember { mutableStateOf(LocalData.autoBlock(context)) }
    val entries=remember(refresh){LocalData.entries(context)}
    val reports=remember(refresh){LocalData.reports(context)}
    val smsMessages=remember(refresh,isSmsDefault){if(isSmsDefault) readSms(context) else emptyList()}
    var calls by remember { mutableStateOf(emptyList<DeviceCall>()) }
    val permissionLauncher= androidx.activity.compose.rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        val granted=result[Manifest.permission.READ_CALL_LOG]==true
        permissionText=if(granted) "دسترسی تاریخچه تماس فعال شد." else "مجوز تاریخچه تماس داده نشد."
        if(granted) calls=readCalls(context)
        refresh++
    }
    val hasCallPermission= androidx.core.content.ContextCompat.checkSelfPermission(context,Manifest.permission.READ_CALL_LOG)==PackageManager.PERMISSION_GRANTED
    val hasContactsPermission= androidx.core.content.ContextCompat.checkSelfPermission(context,Manifest.permission.READ_CONTACTS)==PackageManager.PERMISSION_GRANTED
    LaunchedEffect(hasCallPermission,refresh){ if(hasCallPermission) calls=readCalls(context) }
    LaunchedEffect(Unit) {
        CommunityCallerLookup.checkBackend(context) { connected, message ->
            backendConnected = connected
            backendStatus = message
        }
    }
    MaterialTheme(colorScheme=darkColorScheme(primary=Cyan,secondary=Violet,background=Night,surface=Panel,onSurface=Color.White)) {
        Scaffold(containerColor=Night, topBar={
            Row(Modifier.fillMaxWidth().background(Brush.horizontalGradient(listOf(Color(0xFF03132B),Color(0xFF071C42),Color(0xFF020817)))).padding(horizontal=14.dp, vertical=12.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
                Box {
                    IconButton(onClick={menuExpanded=true}) { Icon(Icons.Default.Menu,contentDescription="باز کردن منو",tint=Cyan) }
                    DropdownMenu(expanded=menuExpanded,onDismissRequest={menuExpanded=false}) {
                        listOf("تنظیمات","آزمایشگاه","خانه","تماس‌ها","امنیت").forEachIndexed { index,label ->
                            DropdownMenuItem(text={Text(label)},onClick={menuExpanded=false;tab=index})
                        }
                    }
                }
                Column(horizontalAlignment=Alignment.CenterHorizontally){
                    Text("◈  QUANTUM CALLER  ◈",color=Cyan,fontWeight=FontWeight.Black)
                    Text("NEXT-GEN SECURITY",color=Color.White.copy(alpha=.8f),style=MaterialTheme.typography.labelSmall)
                }
                Text("FA | EN",color=Cyan,fontWeight=FontWeight.Bold)
            }
        },bottomBar={
            NavigationBar(containerColor=Color(0xFF030D20),contentColor=Cyan){
                val labels=listOf("تنظیمات","آزمایشگاه","خانه","تماس‌ها","امنیت")
                val icons=listOf(Icons.Default.Settings,Icons.Default.Biotech,Icons.Default.Home,Icons.Default.History,Icons.Default.Security)
                labels.forEachIndexed { i,label -> NavigationBarItem(selected=tab==i,onClick={tab=i},icon={Icon(icons[i],null)},label={Text(label,style=MaterialTheme.typography.labelSmall)},colors=NavigationBarItemDefaults.colors(selectedIconColor=Cyan,selectedTextColor=Cyan,indicatorColor=Color(0xFF10345C),unselectedIconColor=Muted,unselectedTextColor=Muted)) }
            }
        }) { pad ->
            LazyColumn(Modifier.fillMaxSize().padding(pad).background(Brush.verticalGradient(listOf(Color(0xFF061A38),Night,Color(0xFF08051C)))).padding(horizontal=12.dp),verticalArrangement=Arrangement.spacedBy(10.dp),contentPadding=PaddingValues(top=10.dp,bottom=18.dp)) {
                if(tab==2 || tab==4){
                    item { Row(horizontalArrangement=Arrangement.spacedBy(9.dp)){
                        NeonCard(Modifier.weight(1f),Green){Text("وضعیت غربالگری",color=Muted);Text(if(screeningEnabled)"فعال" else "نیازمند فعال‌سازی",color=if(screeningEnabled) Green else Muted,fontWeight=FontWeight.Bold);Text("با مجوز تماس اندروید",color=Color.White,style=MaterialTheme.typography.labelSmall)}
                        NeonCard(Modifier.weight(1f),Cyan){Text("موتور بررسی",color=Muted);Text("تحلیل الگومحور",color=Cyan,fontWeight=FontWeight.Bold);Text("بدون ادعای هوش مصنوعی متصل",color=Color.White,style=MaterialTheme.typography.labelSmall)}
                    } }
                    item { NeonCard(Modifier.fillMaxWidth(),if(backendConnected) Green else Red){
                        Text("اتصال امن به پایگاه مشترک",color=Cyan,fontWeight=FontWeight.Bold)
                        Text(backendStatus,color=if(backendConnected) Green else Muted)
                        Text("این وضعیت فقط ارتباط HTTPS با سرویس را نشان می‌دهد؛ VPN یا ناشناس‌سازی اینترنت نیست.",color=Muted,style=MaterialTheme.typography.labelSmall)
                        TextButton(onClick={
                            backendStatus="در حال آزمایش اتصال…"
                            CommunityCallerLookup.checkBackend(context) { connected, message ->
                                backendConnected=connected
                                backendStatus=message
                            }
                        }) { Text("آزمایش دوباره اتصال") }
                    } }
                    item { NeonCard(Modifier.fillMaxWidth(),Cyan){
                        Text("QUANTUM SHIELD",color=Cyan,fontWeight=FontWeight.Black,style=MaterialTheme.typography.titleLarge)
                        Box(Modifier.fillMaxWidth().height(170.dp),contentAlignment=Alignment.Center){
                            Box(Modifier.size(148.dp).border(2.dp,Cyan,RoundedCornerShape(34.dp)).background(Brush.radialGradient(listOf(Color(0xFF0B4E9A),Color(0xFF06152F))),RoundedCornerShape(34.dp)),contentAlignment=Alignment.Center){
                                Icon(Icons.Default.Security,null,tint=Cyan,modifier=Modifier.size(96.dp))
                            }
                            Text("◌  ◌  ◌",color=Violet,modifier=Modifier.align(Alignment.BottomCenter))
                        }
                        Text(if(screeningEnabled)"غربالگری تماس فعال است" else "غربالگری تماس هنوز فعال نشده",color=if(screeningEnabled)Green else Muted)
                        Button(onClick=enableScreening,modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.buttonColors(containerColor=Color(0xFF0756A7))){Text(if(screeningEnabled)"مدیریت مجوز تماس" else "فعال‌سازی شناسه تماس")}
                    } }
                    item { NeonCard(Modifier.fillMaxWidth(),Red){
                        Text("مرکز تماس مشکوک",color=Color.White,fontWeight=FontWeight.Bold,style=MaterialTheme.typography.titleLarge)
                        Text("گزارش‌های محلی: ${reports.size}",color=Red)
                        Text("شماره را جست‌وجو کنید تا سابقه مخاطب و گزارش‌های ثبت‌شده بررسی شود.",color=Muted)
                        Text("جست‌وجو در پایگاه مشترک Quantum Caller انجام می‌شود. شماره خام در پایگاه ذخیره نمی‌شود؛ برای گزارش‌دهی یک شناسه تصادفی همین دستگاه استفاده می‌شود.",color=Muted,style=MaterialTheme.typography.labelSmall)
                        OutlinedTextField(query,{query=it},modifier=Modifier.fillMaxWidth(),label={Text("شماره همراه، ثابت یا بین‌المللی")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Phone),singleLine=true)
                        Button(onClick={
                            val n=normalizeNumber(query)
                            mapResult=analyzePhoneNumber(query)
                            publicLookup=null
                            publicLookupError=""
                            publicLookupLoading=false
                            publicBusinesses=emptyList()
                            publicBusinessesError=""
                            publicBusinessesLoading=false
                            if(n!=null){
                                publicLookupLoading=true
                                CommunityCallerLookup.lookup(context,mapResult?.formatted ?: n){ result,error ->
                                    publicLookup=result
                                    publicLookupError=error.orEmpty()
                                    publicLookupLoading=false
                                }
                                publicBusinessesLoading=true
                                CommunityCallerLookup.lookupPublicBusinesses(context,mapResult?.formatted ?: n){ matches,error ->
                                    publicBusinesses=matches
                                    publicBusinessesError=error.orEmpty()
                                    publicBusinessesLoading=false
                                }
                            }
                            lookup=if(n==null) "فرمت شماره قابل تشخیص نیست. شماره را با کد کشور یا به شکل محلی وارد کنید."
                            else {
                                val contact=if(hasContactsPermission) findContact(context,n) else null
                                val saved=LocalData.entries(context).firstOrNull{sameNumber(it.number,n)}
                                val count=LocalData.reports(context).count{sameNumber(it.number,n)}
                                (if(saved!=null) "نام ذخیره‌شده در Quantum Caller: ${saved.name}" else if(contact!=null) "مخاطب دفترچه: $contact" else if(hasContactsPermission) "این شماره در مخاطبان ذخیره‌شده پیدا نشد." else "برای جست‌وجوی مخاطبان، مجوز مخاطبان را در تنظیمات فعال کنید.")+
                                "\\nگزارش‌های محلی: $count مورد"+if(count>0) " (گزارش کاربران همین دستگاه؛ تأیید مستقل نشده)" else ""
                            }
                        },modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.buttonColors(containerColor=Color(0xFF0756A7))){Text("تحلیل شماره")}
                        Text(lookup,color=Color.White,style=MaterialTheme.typography.bodyMedium)
                        mapResult?.let { Text(it.summary,color=Cyan,style=MaterialTheme.typography.bodySmall) }
                        Button(onClick={
                            val publicNumber = mapResult?.formatted ?: query.trim()
                            if(normalizeNumber(publicNumber)==null) {
                                lookup = "ابتدا یک شماره معتبر را تحلیل کنید."
                            } else {
                                val searchText = "\"$publicNumber\" کسب‌وکار"
                                val url = "https://www.google.com/search?q=" + Uri.encode(searchText)
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            }
                        },modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.buttonColors(containerColor=Color(0xFF124A77))){Text("جست‌وجوی شماره در فهرست عمومی کسب‌وکارها")}
                        Text("این جست‌وجو فقط نتایج عمومی وب را نشان می‌دهد و نام مالک را اثبات نمی‌کند؛ با لمس دکمه، شماره برای موتور جست‌وجو ارسال می‌شود.",color=Muted,style=MaterialTheme.typography.labelSmall)
                        Divider(color=Violet.copy(alpha=.35f))
                        Text("شناسه تماس عمومی",color=Cyan,fontWeight=FontWeight.Bold)
                        when {
                            publicLookupLoading -> Text("در حال جست‌وجو در پایگاه عمومی شناسه تماس…",color=Muted)
                            publicLookupError.isNotBlank() -> Text(publicLookupError,color=Red)
                            publicLookup != null -> {
                                val result=publicLookup!!
                                if(result.publicName!=null && result.verifiedOwner) Text(result.publicName,color=Green,fontWeight=FontWeight.Bold,style=MaterialTheme.typography.titleMedium)
                                else Text("نام عمومیِ تأییدشده ثبت نشده",color=Muted,fontWeight=FontWeight.Bold,style=MaterialTheme.typography.titleMedium)
                                Text(if(result.verifiedOwner) "نام با تأیید مالکیت شماره ثبت شده است." else "نام افراد عادی بدون رضایت و تأیید مالکیت منتشر نمی‌شود.",color=Color.White)
                                val riskLabel=when(result.risk){"reported_risk"->"گزارش ریسک بالا";"mostly_safe_reports"->"بیشتر گزارش‌ها عادی";"mixed_reports"->"گزارش‌های متناقض";else->"اطلاعات کافی نیست"}
                                Text("وضعیت جامعه: $riskLabel",color=if(result.risk=="reported_risk") Red else Cyan,fontWeight=FontWeight.Bold)
                                Text("گزارش‌های ۹۰ روز اخیر: ${result.reports90d}  |  اسپم: ${result.spamReports}  |  کلاهبرداری: ${result.scamReports}",color=Muted,style=MaterialTheme.typography.bodySmall)
                                Text("تبلیغاتی: ${result.telemarketingReports}  |  عادی: ${result.safeReports}",color=Muted,style=MaterialTheme.typography.bodySmall)
                                Text(result.attribution,color=Muted,style=MaterialTheme.typography.labelSmall)
                                if (result.communityLabels.isNotEmpty()) {
                                    Text("نام‌ها و برچسب‌های پرتکرار جامعه:", color=Cyan, fontWeight=FontWeight.Bold)
                                    result.communityLabels.forEach { (label, votes) ->
                                        Text("$label  •  $votes گزارش مستقل", color=Color.White)
                                    }
                                }
                                OutlinedTextField(
                                    value=communityLabelInput,
                                    onValueChange={ communityLabelInput=it.take(48) },
                                    modifier=Modifier.fillMaxWidth(),
                                    label={ Text("نام یا برچسبی که می‌شناسی") },
                                    singleLine=true
                                )
                                Button(onClick={
                                    val target = mapResult?.formatted ?: query.trim()
                                    if (normalizeNumber(target)==null) communityLabelStatus="ابتدا شماره معتبر وارد کنید."
                                    else if (communityLabelInput.trim().length !in 2..48) communityLabelStatus="برچسب باید بین ۲ تا ۴۸ نویسه باشد."
                                    else {
                                        communityLabelStatus="در حال ثبت مشارکت…"
                                        CommunityCallerLookup.submitCommunityLabel(context, target, communityLabelInput) { resultLabel, error ->
                                            communityLabelStatus = error ?: "برچسب ثبت شد. پس از تأیید چند مشارکت مستقل، در نتایج عمومی دیده می‌شود."
                                            if (resultLabel != null) communityLabelResults=resultLabel.communityLabels
                                            communityLabelInput=""
                                            refresh++
                                        }
                                    }
                                }, modifier=Modifier.fillMaxWidth()) { Text("ثبت نام/برچسب در بانک جامعه") }
                                if (communityLabelStatus.isNotBlank()) Text(communityLabelStatus, color=Muted, style=MaterialTheme.typography.labelSmall)
                                communityLabelResults.forEach { (label, votes) -> Text("$label • $votes رأی", color=Cyan) }
                                Divider(color=Violet.copy(alpha=.35f))
                                Text("نام مالک شماره بدون منبع مستقل و رضایت صاحب خط تأیید نمی‌شود.",color=Muted,style=MaterialTheme.typography.labelSmall)
                            }
                            else -> Text("پس از تحلیل شماره، نتیجه جست‌وجوی عمومی اینجا نمایش داده می‌شود.",color=Muted)
                        }
                        Text("نام عمومی فقط در صورت ثبت داوطلبانه و تأیید مالکیت شماره نمایش داده می‌شود. گزارش‌های جامعه نشانهٔ قطعی هویت یا رفتار نیستند.",color=Muted,style=MaterialTheme.typography.labelSmall)
                        Divider(color=Cyan.copy(alpha=.35f))
                        Text("دفترچه شناسه تماس",color=Cyan,fontWeight=FontWeight.Bold)
                        OutlinedTextField(saveNumber,{saveNumber=it},modifier=Modifier.fillMaxWidth(),label={Text("شماره برای ذخیره")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Phone),singleLine=true)
                        OutlinedTextField(saveName,{saveName=it},modifier=Modifier.fillMaxWidth(),label={Text("نام یا عنوان")},singleLine=true)
                        Button(onClick={
                            val n=normalizeNumber(saveNumber)
                            if(n==null || saveName.isBlank()) lookup="شماره یا نام معتبر وارد کنید."
                            else { LocalData.addEntry(context,CallerEntry(n,saveName.trim(),"محلی")); saveNumber="";saveName="";refresh++;lookup="شناسه به‌صورت محلی ذخیره شد." }
                        },modifier=Modifier.fillMaxWidth()){Text("ذخیره شناسه روی دستگاه")}
                        Divider(color=Red.copy(alpha=.35f))
                        Text("گزارش شماره مزاحم",color=Red,fontWeight=FontWeight.Bold)
                        OutlinedTextField(reportNumber,{reportNumber=it},modifier=Modifier.fillMaxWidth(),label={Text("شماره گزارش‌شده")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Phone),singleLine=true)
                        OutlinedTextField(reportDetails,{reportDetails=it},modifier=Modifier.fillMaxWidth(),label={Text("توضیح اختیاری")},minLines=2)
                        Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                            FilterChip(selected=reportKind=="spam",onClick={reportKind="spam"},label={Text("اسپم")})
                            FilterChip(selected=reportKind=="scam",onClick={reportKind="scam"},label={Text("کلاهبرداری")})
                            FilterChip(selected=reportKind=="telemarketing",onClick={reportKind="telemarketing"},label={Text("تبلیغاتی")})
                        }
                        Button(onClick={
                            val n=normalizeNumber(reportNumber)
                            if(n==null) reportMessage="شماره معتبر وارد کنید."
                            else {val publicNumber=analyzePhoneNumber(reportNumber)?.formatted ?: n;LocalData.addReport(context,CallerReport(n,reportKind,reportDetails.trim()));reportNumber="";reportDetails="";refresh++;reportMessage="گزارش محلی ذخیره شد؛ در حال ارسال گزارش ناشناس به جامعه…";CommunityCallerLookup.report(context,publicNumber,reportKind){communityResult,error->reportMessage=if(error==null) "گزارش در پایگاه مشترک ثبت شد. مجموع گزارش‌های ۹۰ روزه: ${communityResult?.reports90d ?: 0}" else "گزارش محلی ذخیره شد؛ ارسال آنلاین ناموفق بود: $error";refresh++}}
                        },modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.buttonColors(containerColor=Red)){Text("ثبت گزارش مزاحمت")}
                        if(reportMessage.isNotBlank()) Text(reportMessage,color=Muted)
                        Text("نام اشخاص فقط با ثبت داوطلبانه و تأیید شمارهٔ خودشان نمایش داده می‌شود؛ در غیر این صورت فقط سابقهٔ عمومی اسپم/کلاهبرداری ارائه می‌شود.",color=Muted,style=MaterialTheme.typography.labelSmall)
                    } }
                    item { PublicBusinessDirectoryCard(publicBusinesses, publicBusinessesLoading, publicBusinessesError) }
                    item { NeonCard(Modifier.fillMaxWidth(),Blue){
                        Text("نقشه محدوده شماره",color=Cyan,fontWeight=FontWeight.Bold)
                        Text("این نقشه منطقه تقریبی طرح شماره‌گذاری را نشان می‌دهد، نه موقعیت زنده یا نشانی صاحب شماره. برای بیشتر شماره‌های همراه ممکن است فقط کشور مشخص شود.",color=Muted)
                        if(mapResult!=null) PhoneAreaMap(mapResult!!) else Text("ابتدا شماره را تحلیل کنید تا محدوده قابل‌تشخیص نمایش داده شود.",color=Muted)
                    } }
                    item { NeonCard(Modifier.fillMaxWidth(),Violet){
                        Text("تحلیل پیشرفته تهدید",color=Color.White,fontWeight=FontWeight.Bold)
                        Text("شناسه عمومی از پایگاه مشترک جامعه و گزارش‌های داوطلبانه کاربران استفاده می‌کند؛ تحلیل امنیتی پیامک و لینک همچنان روی دستگاه انجام می‌شود.",color=Muted)
                    } }
                }
                if(tab==3){
                    item { NeonCard(Modifier.fillMaxWidth(),Cyan){
                        Text("تاریخچه تماس‌های دستگاه",color=Cyan,fontWeight=FontWeight.Bold,style=MaterialTheme.typography.titleLarge)
                        Text(permissionText,color=Muted)
                        Button(onClick={permissionLauncher.launch(arrayOf(Manifest.permission.READ_CALL_LOG,Manifest.permission.READ_CONTACTS))},modifier=Modifier.fillMaxWidth()){Text("اجازه دسترسی به تاریخچه و مخاطبان")}
                    } }
                    if(hasCallPermission){
                        items(calls){ c -> NeonCard(Modifier.fillMaxWidth(),Blue){Text(c.type,color=Cyan,fontWeight=FontWeight.Bold);Text(c.number,color=Color.White);Text(c.date,color=Muted)} }
                        if(calls.isEmpty()) item { Text("تماسی در تاریخچه دستگاه پیدا نشد.",color=Muted) }
                    }
                }
                if(tab==0){
                    item { NeonCard(Modifier.fillMaxWidth(),Violet){
                        Text("تنظیمات و مجوزها",color=Cyan,fontWeight=FontWeight.Bold)
                        Text("غربالگری تماس: ${if(screeningEnabled)"فعال" else "غیرفعال"}",color=Muted)
                        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
                            Column(Modifier.weight(1f)){Text("مسدودسازی خودکار شماره‌های گزارش‌شده",color=Color.White);Text("فقط گزارش‌های محلی همین گوشی؛ با امکان خاموش‌کردن",color=Muted,style=MaterialTheme.typography.labelSmall)}
                            Switch(checked=autoBlock,onCheckedChange={autoBlock=it;LocalData.setAutoBlock(context,it)})
                        }
                        Button(onClick=enableScreening,modifier=Modifier.fillMaxWidth()){Text("تنظیم شناسه تماس")}
                        Button(onClick={permissionLauncher.launch(arrayOf(Manifest.permission.READ_CALL_LOG,Manifest.permission.READ_CONTACTS))},modifier=Modifier.fillMaxWidth()){Text("مجوز تماس‌ها و مخاطبان")}
                        Text("وضعیت پیامک: ${if(isSmsDefault) "نقش پیش‌فرض فعال" else "برای پیامک به آزمایشگاه بروید و نقش پیامک را فعال کنید."}",color=if(isSmsDefault) Green else Muted)
                        Text("وضعیت مجوز مخاطبان: ${if(hasContactsPermission) "فعال" else "غیرفعال"}  |  تاریخچه تماس: ${if(hasCallPermission) "فعال" else "غیرفعال"}",color=Muted)
                        Text("تغییر نقش‌ها و مجوزها با پنجره تأیید خود اندروید انجام می‌شود.",color=Muted,style=MaterialTheme.typography.labelSmall)
                    } }
                }
                if(tab==1){
                    item { NeonCard(Modifier.fillMaxWidth(),Violet){
                        Text("مرکز پیامک",color=Cyan,fontWeight=FontWeight.Bold,style=MaterialTheme.typography.titleLarge)
                        Text(if(isSmsDefault) "نقش پیش‌فرض پیامک فعال است؛ صندوق ورودی و پیامک‌های ارسال‌شده قابل مشاهده‌اند." else "برای خواندن پیامک‌ها باید با تأیید خودتان Quantum Caller را برنامه پیش‌فرض پیامک کنید.",color=Muted)
                        Button(onClick=enableSmsRole,modifier=Modifier.fillMaxWidth()){Text(if(isSmsDefault)"نقش پیامک فعال است" else "درخواست نقش برنامه پیامک")}
                    } }
                    if(isSmsDefault){
                        items(smsMessages){m ->
                            val scan=SmsRiskAnalyzer.analyze(m.body)
                            NeonCard(Modifier.fillMaxWidth(),if(scan.level>=2) Red else if(scan.level==1) Blue else Violet){
                                Text(m.kind,color=Cyan,fontWeight=FontWeight.Bold)
                                Text(m.address,color=Color.White)
                                Text(m.body,color=Muted)
                                Text("ارزیابی پیام: " + scan.label,color=if(scan.level>=2) Red else if(scan.level==1) Cyan else Green,fontWeight=FontWeight.Bold)
                                Text(scan.explanation,color=Muted,style=MaterialTheme.typography.bodySmall)
                                Text(m.date,color=Muted,style=MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                    item { NeonCard(Modifier.fillMaxWidth(),Blue){
                        Text("ارسال پیامک",color=Cyan,fontWeight=FontWeight.Bold)
                        OutlinedTextField(smsTo,{smsTo=it},modifier=Modifier.fillMaxWidth(),label={Text("شماره گیرنده")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Phone),singleLine=true)
                        OutlinedTextField(smsBody,{smsBody=it},modifier=Modifier.fillMaxWidth(),label={Text("متن پیام")},minLines=3)
                        Button(onClick={
                            val n=normalizeNumber(smsTo)
                            smsStatus=when{
                                !isSmsDefault -> "برای ارسال پیامک، ابتدا نقش برنامه پیش‌فرض پیامک را فعال کنید."
                                n==null || smsBody.isBlank() -> "شماره و متن پیام را وارد کنید."
                                else -> sendSmsNow(context,n,smsBody)
                            }
                            if(smsStatus.startsWith("پیامک ارسال شد")){smsTo="";smsBody="";refresh++}
                        },modifier=Modifier.fillMaxWidth()){Text("ارسال پیامک")}
                        if(smsStatus.isNotBlank()) Text(smsStatus,color=if(smsStatus.startsWith("پیامک ارسال شد"))Green else Red)
                        Text("ارسال فقط با اقدام مستقیم شما انجام می‌شود؛ پیامک گروهی یا پنهانی وجود ندارد.",color=Muted,style=MaterialTheme.typography.labelSmall)
                    } }
                    item { NeonCard(Modifier.fillMaxWidth(),Cyan){
                        Text("آزمایشگاه مخابرات",color=Cyan,fontWeight=FontWeight.Bold)
                        Text("آزمون‌های شبکه و DNS در مرحله توسعه بعدی تکمیل می‌شوند.",color=Muted)
                    } }
                    item { NeonCard(Modifier.fillMaxWidth(),Violet){ MessengerDirectoryCard() } }
                }
            }
        }
    }
}

@Composable
private fun NeonCard(modifier:Modifier=Modifier,accent:Color=Cyan,content:@Composable ColumnScope.()->Unit){
    Card(modifier=modifier.border(1.dp,accent.copy(alpha=.75f),RoundedCornerShape(18.dp)),shape=RoundedCornerShape(18.dp),colors=CardDefaults.cardColors(containerColor=Color(0xE906142B)),elevation=CardDefaults.cardElevation(defaultElevation=8.dp)){
        Column(Modifier.fillMaxWidth().padding(14.dp),verticalArrangement=Arrangement.spacedBy(9.dp),content=content)
    }
}
private fun readCalls(context:Context):List<DeviceCall>{
    if(androidx.core.content.ContextCompat.checkSelfPermission(context,Manifest.permission.READ_CALL_LOG)!=PackageManager.PERMISSION_GRANTED)return emptyList()
    val out=mutableListOf<DeviceCall>()
    val projection=arrayOf(CallLog.Calls.NUMBER,CallLog.Calls.TYPE,CallLog.Calls.DATE)
    try{
        context.contentResolver.query(CallLog.Calls.CONTENT_URI,projection,null,null,CallLog.Calls.DATE+" DESC")?.use { c ->
            val ni=c.getColumnIndex(CallLog.Calls.NUMBER);val ti=c.getColumnIndex(CallLog.Calls.TYPE);val di=c.getColumnIndex(CallLog.Calls.DATE)
            while(c.moveToNext()&&out.size<100){
                val type=when(c.getInt(ti)){CallLog.Calls.INCOMING_TYPE->"تماس ورودی";CallLog.Calls.OUTGOING_TYPE->"تماس خروجی";CallLog.Calls.MISSED_TYPE->"تماس ازدست‌رفته";CallLog.Calls.REJECTED_TYPE->"تماس ردشده";else->"تماس"}
                out.add(DeviceCall(c.getString(ni).orEmpty(),type,SimpleDateFormat("yyyy/MM/dd  HH:mm",Locale.getDefault()).format(Date(c.getLong(di)))))
            }
        }
    }catch(_:SecurityException){}
    return out
}
private fun findContact(context:Context,number:String):String?{
    if(androidx.core.content.ContextCompat.checkSelfPermission(context,Manifest.permission.READ_CONTACTS)!=PackageManager.PERMISSION_GRANTED)return null
    return try{
        val uri=Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI,Uri.encode(number))
        context.contentResolver.query(uri,arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME),null,null,null)?.use{c->if(c.moveToFirst())c.getString(0) else null}
    }catch(_:Exception){null}
}
data class CallerEntry(val number:String,val name:String,val kind:String)
data class CallerReport(val number:String,val kind:String,val details:String)
object LocalData{
    private fun prefs(c:Context)=c.getSharedPreferences("qc_local",Context.MODE_PRIVATE)
    fun entries(c:Context):List<CallerEntry> = try{val a=JSONArray(prefs(c).getString("entries","[]"));(0 until a.length()).map{val o=a.getJSONObject(it);CallerEntry(o.getString("number"),o.getString("name"),o.optString("kind"))}}catch(_:Exception){emptyList()}
    fun reports(c:Context):List<CallerReport> = try{val a=JSONArray(prefs(c).getString("reports","[]"));(0 until a.length()).map{val o=a.getJSONObject(it);CallerReport(o.getString("number"),o.getString("kind"),o.optString("details"))}}catch(_:Exception){emptyList()}
    fun addEntry(c:Context,e:CallerEntry){val a=JSONArray();(entries(c).filterNot{it.number==e.number}+e).takeLast(500).forEach{a.put(JSONObject().put("number",it.number).put("name",it.name).put("kind",it.kind))};prefs(c).edit().putString("entries",a.toString()).apply()}
    fun addReport(c:Context,r:CallerReport){val a=JSONArray();(reports(c)+r).takeLast(500).forEach{a.put(JSONObject().put("number",it.number).put("kind",it.kind).put("details",it.details))};prefs(c).edit().putString("reports",a.toString()).apply()}
    fun autoBlock(c:Context)=prefs(c).getBoolean("auto_block_reported",false)
    fun setAutoBlock(c:Context,enabled:Boolean){prefs(c).edit().putBoolean("auto_block_reported",enabled).apply()}
}
fun normalizeNumber(raw:String):String?{
    val cleaned=PhoneNumberUtils.normalizeNumber(raw).filter{it.isDigit()||it=='+'}
    val digits=cleaned.filter{it.isDigit()}
    return if(digits.length in 7..15) (if(cleaned.startsWith("+")) "+" else "")+digits else null
}
fun sameNumber(a:String,b:String):Boolean{
    fun canonical(raw:String):String? = try {
        val util = com.google.i18n.phonenumbers.PhoneNumberUtil.getInstance()
        val region = Locale.getDefault().country.takeIf { it.isNotBlank() } ?: "DE"
        val parsed = util.parse(raw, region)
        if (util.isValidNumber(parsed)) util.format(parsed, com.google.i18n.phonenumbers.PhoneNumberUtil.PhoneNumberFormat.E164) else null
    } catch (_:Exception) { null }
    val left = canonical(a)
    val right = canonical(b)
    if (left != null && right != null) return left == right
    val x=a.filter{it.isDigit()};val y=b.filter{it.isDigit()}
    return x.isNotBlank() && x==y
}

private data class DeviceSms(val address:String,val body:String,val kind:String,val date:String)
private fun readSms(context:Context):List<DeviceSms>{
    val out=mutableListOf<DeviceSms>()
    try{context.contentResolver.query(Uri.parse("content://sms"),arrayOf("address","body","date","type"),null,null,"date DESC")?.use{cur->
        val ai=cur.getColumnIndex("address");val bi=cur.getColumnIndex("body");val di=cur.getColumnIndex("date");val ti=cur.getColumnIndex("type")
        while(cur.moveToNext()&&out.size<100){val type=cur.getInt(ti);val label=if(type==android.provider.Telephony.Sms.MESSAGE_TYPE_SENT)"ارسالی" else "دریافتی";out.add(DeviceSms(cur.getString(ai).orEmpty(),cur.getString(bi).orEmpty().take(500),label,SimpleDateFormat("yyyy/MM/dd HH:mm",Locale.getDefault()).format(Date(cur.getLong(di)))))}
    }}catch(_:Exception){}
    return out
}

private fun sendSmsNow(context:Context,number:String,body:String):String{
    if(androidx.core.content.ContextCompat.checkSelfPermission(context,Manifest.permission.SEND_SMS)!=PackageManager.PERMISSION_GRANTED)return "مجوز ارسال پیامک در دسترس نیست؛ نقش پیش‌فرض پیامک را دوباره بررسی کنید."
    return try{
        SmsManager.getDefault().sendTextMessage(number,null,body,null,null)
        val values=android.content.ContentValues().apply{
            put(android.provider.Telephony.Sms.ADDRESS,number)
            put(android.provider.Telephony.Sms.BODY,body)
            put(android.provider.Telephony.Sms.DATE,System.currentTimeMillis())
            put(android.provider.Telephony.Sms.READ,1)
            put(android.provider.Telephony.Sms.TYPE,android.provider.Telephony.Sms.MESSAGE_TYPE_SENT)
        }
        try{context.contentResolver.insert(android.provider.Telephony.Sms.Sent.CONTENT_URI,values)}catch(_:Exception){}
        "پیامک ارسال شد."
    }catch(e:Exception){"ارسال انجام نشد: ${e.message ?: "خطای نامشخص"}"}
}
