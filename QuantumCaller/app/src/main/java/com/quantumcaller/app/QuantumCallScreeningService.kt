package com.quantumcaller.app
import android.telecom.Call
import android.telecom.CallScreeningService
class QuantumCallScreeningService:CallScreeningService(){
 override fun onScreenCall(details:Call.Details){
  val n=BlockStore.normalize(details.handle?.schemeSpecificPart.orEmpty())
  val blocked=BlockStore.enabled(this) && n.isNotBlank() && BlockStore.all(this).any{n==it || (n.length>=7 && it.length>=7 && (n.endsWith(it)||it.endsWith(n)))}
  val response=CallResponse.Builder().setDisallowCall(blocked).setRejectCall(blocked).build()
  respondToCall(details,response)
 }
}