package com.quantumcaller.nexus
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.telecom.Call
import android.telecom.CallScreeningService

class CallerScreeningService : CallScreeningService() {
    override fun onScreenCall(details: Call.Details) {
        val number=normalizeNumber(details.handle?.schemeSpecificPart.orEmpty())
        val label=if(number==null)null else LocalData.entries(this).firstOrNull{it.number==number}?.name
        val reports=if(number==null)0 else LocalData.reports(this).count{sameNumber(it.number,number)}
        val shouldBlock=number!=null && reports>0 && LocalData.autoBlock(this)
        val response=CallResponse.Builder().setDisallowCall(shouldBlock).setRejectCall(shouldBlock).setSkipCallLog(false).setSkipNotification(false).build()
        respondToCall(details,response)
        if(number!=null) {
            val manager=getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if(Build.VERSION.SDK_INT>=26)manager.createNotificationChannel(NotificationChannel("caller_id","شناسه تماس",NotificationManager.IMPORTANCE_DEFAULT))
            val builder=if(Build.VERSION.SDK_INT>=26)Notification.Builder(this,"caller_id") else Notification.Builder(this)
            builder.setSmallIcon(android.R.drawable.sym_call_incoming).setContentTitle(label ?: "شماره ناشناس").setContentText("$number · گزارش محلی: $reports (تأییدنشده)"+if(shouldBlock) " · مسدود شد" else "").setAutoCancel(true)
            manager.notify(number.hashCode(),builder.build())
        }
    }
}
