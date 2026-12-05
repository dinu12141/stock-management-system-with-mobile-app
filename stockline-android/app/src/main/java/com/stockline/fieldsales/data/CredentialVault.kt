package com.stockline.fieldsales.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class SavedCredentials(
    val username: String,
    val password: String,
)

object CredentialVault {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "stockline_officer_credentials_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val KEY_SAVED_USERNAME = "saved_login_username"
    private const val KEY_SAVED_PASSWORD_CIPHER = "saved_login_password_enc"

    fun save(database: StocklineDatabase, username: String, password: String) {
        val cleanUser = username.trim()
        if (cleanUser.isEmpty() || password.isEmpty()) return
        val encrypted = runCatching { encrypt(password) }.getOrNull() ?: return
        database.setVaultValue(KEY_SAVED_USERNAME, cleanUser)
        database.setVaultValue(KEY_SAVED_PASSWORD_CIPHER, encrypted)
    }

    fun load(database: StocklineDatabase): SavedCredentials? {
        val username = database.getVaultValue(KEY_SAVED_USERNAME)?.takeIf { it.isNotBlank() } ?: return null
        val cipher = database.getVaultValue(KEY_SAVED_PASSWORD_CIPHER)?.takeIf { it.isNotBlank() } ?: return null
        val password = runCatching { decrypt(cipher) }.getOrNull() ?: return null
        return SavedCredentials(username = username, password = password)
    }

    fun clear(database: StocklineDatabase) {
        database.setVaultValue(KEY_SAVED_USERNAME, null)
        database.setVaultValue(KEY_SAVED_PASSWORD_CIPHER, null)
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun encrypt(plainText: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(1 + iv.size + ciphertext.size)
        combined[0] = iv.size.toByte()
        System.arraycopy(iv, 0, combined, 1, iv.size)
        System.arraycopy(ciphertext, 0, combined, 1 + iv.size, ciphertext.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decrypt(encoded: String): String {
        val combined = Base64.decode(encoded, Base64.NO_WRAP)
        val ivLength = combined[0].toInt() and 0xFF
        val iv = combined.copyOfRange(1, 1 + ivLength)
        val ciphertext = combined.copyOfRange(1 + ivLength, combined.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
        return String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }
}
