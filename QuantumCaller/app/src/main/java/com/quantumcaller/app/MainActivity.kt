package com.quantumcaller.app

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.role.RoleManager
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.ContactsContract
import android.view.Gravity
import android.widget.*

class MainActivity:Activity(){
 private lateinit var body:LinearLayout
 private var page="home"
 override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState);show("home")}
 private fun show(p:String){
  page=p
  val root=LinearLayout(this).apply{orientation=1;setPadding(18,18,18,18);setBackgroundColor(0xff06152b.toInt())}
  val header=LinearLayout(this).apply{gravity=Gravity.CENTER_VERTICAL}
  val menu=Button(this).apply{text="☰";setOnClickListener{AlertDialog.Builder(this@MainActivity).setTitle("Quantum Caller").setItems(arrayOf("خانه","شناسایی شماره","مخاطبان","امنیت","تنظیمات")){_,i->show(arrayOf("home","lookup","contacts","security","settings")[i])}.show()}}
  header.addView(menu);header.addView(TextView(this).apply{text="◇ QUANTUM CALLER ◇";textSize=20f;setTextColor(0xff25dff4.toInt());gravity=Gravity.CENTER})
  root.addView(header)
  body=LinearLayout(this).apply{orientation=1;setPadding(0,22,0,12)}
  root.addView(body,LinearLayout.LayoutParams(-1,0,1f))
  val nav=LinearLayout(this).apply{gravity=Gravity.CENTER}
  listOf("امنیت" to "security","تماس‌ها" to "lookup","خانه" to "home","مخاطبان" to "contacts","تنظیمات" to "settings").forEach{(label,key)->nav.addView(Button(this).apply{text=label;setOnClickListener{show(key)}},LinearLayout.LayoutParams(0,-2,1f))}
  root.addView(ScrollView(this).apply{addView(nav)})
  setContentView(root)
  when(p){
   "home"->{title("مرکز مدیریت تماس");info("شماره‌های مسدود: ${BlockStore.all(this).size}");info("وضعیت غربال تماس: ${if(roleHeld())"فعال" else "نیازمند فعال‌سازی"}");button("شناسایی شماره") {show("lookup")};button("مدیریت امنیت") {show("security")}}
   "lookup","contacts"->{title(if(p=="lookup")"شناسایی شماره" else "مخاطبان");val input=EditText(this).apply{hint="نام یا شماره";setSingleLine()};body.addView(input);val result=TextView(this).apply{setTextColor(-1);textSize=16f};body.addView(result);button("جست‌وجو در مخاطبان"){if(checkSelfPermission(Manifest.permission.READ_CONTACTS)!=PackageManager.PERMISSION_GRANTED){requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS),10);result.text="مجوز مخاطبین را فعال کنید."}else{result.text=lookup(input.text.toString()).ifBlank{"مخاطبی پیدا نشد."}}};button("فعال‌سازی شناسایی تماس ورودی"){requestRole()}}
   "security"->{title("امنیت و فهرست مسدودها");val input=EditText(this).apply{hint="شماره برای مسدودسازی"};body.addView(input);button("افزودن شماره"){val n=input.text.toString();if(BlockStore.normalize(n).length>=5){BlockStore.add(this,n);show("security")}else toast("شماره معتبر وارد کنید")};BlockStore.all(this).sorted().forEach{n->val row=LinearLayout(this);row.addView(TextView(this).apply{text=n;setTextColor(-1)},LinearLayout.LayoutParams(0,-2,1f));row.addView(Button(this).apply{text="حذف";setOnClickListener{BlockStore.remove(this@MainActivity,n);show("security")}});body.addView(row)};button(if(BlockStore.enabled(this))"خاموش‌کردن مسدودسازی" else "روشن‌کردن مسدودسازی"){BlockStore.setEnabled(this,!BlockStore.enabled(this));show("security")};button("فعال‌سازی نقش غربال تماس"){requestRole()}}
   else->{title("تنظیمات و مجوزها");info("غربال تماس: ${if(roleHeld())"فعال" else "غیرفعال"}");button("فعال‌سازی شناسایی و مسدودسازی تماس"){requestRole()};button("اجازه دسترسی به مخاطبین"){requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS),10)}}
  }
 }
 private fun title(s:String){body.addView(TextView(this).apply{text=s;textSize=23f;setTextColor(0xff25dff4.toInt());setPadding(0,8,0,18)})}
 private fun info(s:String){body.addView(TextView(this).apply{text=s;textSize=16f;setTextColor(0xffaac0d8.toInt());setPadding(0,8,0,8)})}
 private fun button(s:String,a:()->Unit){body.addView(Button(this).apply{text=s;isAllCaps=false;setOnClickListener{a()}})}
 private fun lookup(q:String):String{if(q.isBlank())return "نام یا شماره وارد کنید";val uri=if(q.any{it.isDigit()})android.net.Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI,android.net.Uri.encode(q)) else android.net.Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_FILTER_URI,android.net.Uri.encode(q));val c=contentResolver.query(uri,arrayOf(ContactsContract.Contacts.DISPLAY_NAME),null,null,null);return c?.use{if(it.moveToFirst())it.getString(0) else ""} ?: ""}
 private fun requestRole(){if(Build.VERSION.SDK_INT>=29){val r=getSystemService(RoleManager::class.java);if(r.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)&&!r.isRoleHeld(RoleManager.ROLE_CALL_SCREENING))startActivityForResult(r.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING),20)else toast("نقش غربال تماس فعال است یا پشتیبانی نمی‌شود")}else toast("به Android 10 یا بالاتر نیاز است")}
 private fun roleHeld()=Build.VERSION.SDK_INT>=29&&getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_CALL_SCREENING)
 private fun toast(s:String)=Toast.makeText(this,s,Toast.LENGTH_LONG).show()
}