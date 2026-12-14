package com.novashield.guardian2090;
import android.content.Context;import android.content.SharedPreferences;import android.util.Base64;
import androidx.annotation.NonNull;import androidx.work.Worker;import androidx.work.WorkerParameters;
import java.security.KeyStore;import javax.crypto.Cipher;import javax.crypto.SecretKey;import javax.crypto.spec.GCMParameterSpec;
/** Periodic online feed refresh; only runs when WorkManager has network connectivity. */
public final class ThreatIntelUpdateWorker extends Worker {
 public ThreatIntelUpdateWorker(@NonNull Context c,@NonNull WorkerParameters p){super(c,p);}
 @NonNull @Override public Result doWork(){Context c=getApplicationContext();try{
 SharedPreferences p=c.getSharedPreferences("novashield_intel_credentials",Context.MODE_PRIVATE);
 String iv=p.getString("key_iv",null),data=p.getString("key_data",null);if(iv==null||data==null)return Result.success();
 KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);java.security.Key k=ks.getKey("NovaShieldLocalVaultKey",null);if(!(k instanceof SecretKey))return Result.retry();
 Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.DECRYPT_MODE,(SecretKey)k,new GCMParameterSpec(128,Base64.decode(iv,Base64.NO_WRAP)));
 String auth=new String(cipher.doFinal(Base64.decode(data,Base64.NO_WRAP)),java.nio.charset.StandardCharsets.UTF_8);if(auth.isEmpty())return Result.success();
 boolean ok=false;try{ThreatIntel.refreshMalwareBazaar(c,auth);ok=true;}catch(Exception ignored){}try{ThreatIntel.refreshUrlhaus(c,auth);ok=true;}catch(Exception ignored){}
 return ok?Result.success():Result.retry();}catch(Exception e){return Result.retry();}}
}