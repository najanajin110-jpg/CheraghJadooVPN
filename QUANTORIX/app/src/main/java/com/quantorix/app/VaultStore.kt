package com.quantorix.app

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Single-record local encrypted note store.
 * AES-256-GCM key material is generated and retained by Android Keystore.
 */
object VaultStore {
    private const val KEY_ALIAS = "quantorix_vault_aes_key"
    private const val FILE_NAME = "quantorix_vault.bin"
    private const val IV_LENGTH = 12
    private const val TAG_LENGTH_BITS = 128

    @Synchronized
    fun save(context: Context, plainText: String) {
        require(plainText.isNotBlank()) { "متن خالی قابل ذخیره نیست." }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val iv = cipher.iv
        require(iv.size == IV_LENGTH) { "طول بردار اولیهٔ رمزنگاری نامعتبر است." }
        val output = iv + encrypted
        val target = File(context.filesDir, FILE_NAME)
        val temporary = File(context.filesDir, "$FILE_NAME.tmp")
        temporary.writeBytes(output)
        if (target.exists() && !target.delete()) {
            temporary.delete()
            throw IllegalStateException("جایگزینی فایل قبلی ممکن نشد.")
        }
        if (!temporary.renameTo(target)) {
            temporary.delete()
            throw IllegalStateException("ثبت فایل رمزگذاری‌شده ناموفق بود.")
        }
    }

    @Synchronized
    fun load(context: Context): String? {
        val file = File(context.filesDir, FILE_NAME)
        if (!file.exists()) return null
        val stored = file.readBytes()
        require(stored.size > IV_LENGTH) { "دادهٔ صندوق ناقص است." }
        val iv = stored.copyOfRange(0, IV_LENGTH)
        val encrypted = stored.copyOfRange(IV_LENGTH, stored.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, getExistingKey(), GCMParameterSpec(TAG_LENGTH_BITS, iv))
        return String(cipher.doFinal(encrypted), Charsets.UTF_8)
    }

    @Synchronized
    fun delete(context: Context) {
        val file = File(context.filesDir, FILE_NAME)
        if (file.exists() && !file.delete()) {
            throw IllegalStateException("حذف فایل صندوق ممکن نشد.")
        }
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (keyStore.containsAlias(KEY_ALIAS)) keyStore.deleteEntry(KEY_ALIAS)
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setKeySize(256)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    private fun getExistingKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        return keyStore.getKey(KEY_ALIAS, null) as? SecretKey
            ?: throw IllegalStateException("کلید صندوق در Android Keystore موجود نیست.")
    }
}
