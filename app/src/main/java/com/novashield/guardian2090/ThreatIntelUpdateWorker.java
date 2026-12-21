package com.novashield.guardian2090;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import java.nio.charset.StandardCharsets;
import java.security.KeyStore;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Periodic threat-feed refresh; success requires both independent feeds to update. */
public final class ThreatIntelUpdateWorker extends Worker {
    public ThreatIntelUpdateWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        Context context = getApplicationContext();
        try {
            SharedPreferences prefs = context.getSharedPreferences(
                    "novashield_intel_credentials", Context.MODE_PRIVATE);
            String iv = prefs.getString("key_iv", null);
            String encrypted = prefs.getString("key_data", null);
            if (iv == null && encrypted == null) return Result.success();
            if (iv == null || encrypted == null) return Result.failure();

            KeyStore keyStore = KeyStore.getInstance("AndroidKeyStore");
            keyStore.load(null);
            java.security.Key storedKey = keyStore.getKey("NovaShieldLocalVaultKey", null);
            if (!(storedKey instanceof SecretKey)) return Result.failure();

            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, (SecretKey) storedKey,
                    new GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)));
            String authKey = new String(
                    cipher.doFinal(Base64.decode(encrypted, Base64.NO_WRAP)),
                    StandardCharsets.UTF_8);
            if (authKey.isEmpty()) return Result.failure();

            boolean hashesUpdated = false;
            boolean domainsUpdated = false;
            try {
                ThreatIntel.refreshMalwareBazaar(context, authKey);
                hashesUpdated = true;
            } catch (Exception ignored) {
                // Preserve the previous timestamp; stale indicators expire naturally.
            }

            if (isStopped()) return Result.retry();

            try {
                ThreatIntel.refreshUrlhaus(context, authKey);
                domainsUpdated = true;
            } catch (Exception ignored) {
                // Do not mark the refresh successful when only one feed worked.
            }

            return hashesUpdated && domainsUpdated ? Result.success() : Result.retry();
        } catch (Exception ignored) {
            return Result.retry();
        }
    }
}
