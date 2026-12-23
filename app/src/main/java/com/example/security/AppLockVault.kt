package com.example.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.data.remote.AccountType
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec

data class AppLockStatus(
    val hasPassword: Boolean = false,
    val rememberCredentials: Boolean = false,
    val biometricEnabled: Boolean = false,
    val savedEmail: String = "",
    val savedAccountType: AccountType = AccountType.CLIENTE
)

/**
 * Hardware-backed Android Keystore vault storing:
 * - Encrypted contact/login email & preferences (AES-256-GCM)
 * - Salted PBKDF2WithHmacSHA256 hash of the user's app access password (never plaintext)
 */
class AppLockVault(context: Context) {

    private val prefs by lazy {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun getStatus(): AppLockStatus = runCatching {
        AppLockStatus(
            hasPassword = !prefs.getString(KEY_PWD_HASH, null).isNullOrBlank(),
            rememberCredentials = prefs.getBoolean(KEY_REMEMBER, false),
            biometricEnabled = prefs.getBoolean(KEY_BIOMETRIC_ENABLED, false),
            savedEmail = decryptString(prefs.getString(KEY_EMAIL_ENC, null)).orEmpty(),
            savedAccountType = AccountType.fromString(prefs.getString(KEY_ACCOUNT_TYPE, null))
        )
    }.getOrDefault(AppLockStatus())

    fun savePassword(
        email: String,
        password: String,
        remember: Boolean,
        enableBiometric: Boolean,
        accountType: AccountType
    ) {
        val salt = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }
        val hash = pbkdf2(password, salt)
        val encryptedHash = encryptString(Base64.encodeToString(hash, Base64.NO_WRAP))
        val encryptedSalt = encryptString(Base64.encodeToString(salt, Base64.NO_WRAP))
        val encryptedEmail = if (remember && email.isNotBlank()) encryptString(email.trim()) else null

        prefs.edit()
            .putString(KEY_PWD_HASH, encryptedHash)
            .putString(KEY_PWD_SALT, encryptedSalt)
            .putString(KEY_EMAIL_ENC, encryptedEmail)
            .putBoolean(KEY_REMEMBER, remember)
            .putBoolean(KEY_BIOMETRIC_ENABLED, enableBiometric)
            .putString(KEY_ACCOUNT_TYPE, accountType.name)
            .apply()
    }

    fun updateEmailAndType(email: String, accountType: AccountType, remember: Boolean) {
        val editor = prefs.edit()
            .putBoolean(KEY_REMEMBER, remember)
            .putString(KEY_ACCOUNT_TYPE, accountType.name)
        if (remember && email.isNotBlank()) {
            editor.putString(KEY_EMAIL_ENC, encryptString(email.trim()))
        } else if (!remember) {
            editor.remove(KEY_EMAIL_ENC)
        }
        editor.apply()
    }

    fun verifyPassword(password: String): Boolean = runCatching {
        val storedHashB64 = decryptString(prefs.getString(KEY_PWD_HASH, null)) ?: return false
        val storedSaltB64 = decryptString(prefs.getString(KEY_PWD_SALT, null)) ?: return false
        val expectedHash = Base64.decode(storedHashB64, Base64.NO_WRAP)
        val salt = Base64.decode(storedSaltB64, Base64.NO_WRAP)
        val candidateHash = pbkdf2(password, salt)
        MessageDigest.isEqual(expectedHash, candidateHash)
    }.getOrDefault(false)

    fun resetPassword(newPassword: String) {
        val salt = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }
        val hash = pbkdf2(newPassword, salt)
        val encryptedHash = encryptString(Base64.encodeToString(hash, Base64.NO_WRAP))
        val encryptedSalt = encryptString(Base64.encodeToString(salt, Base64.NO_WRAP))
        prefs.edit()
            .putString(KEY_PWD_HASH, encryptedHash)
            .putString(KEY_PWD_SALT, encryptedSalt)
            .apply()
    }

    fun setBiometricEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BIOMETRIC_ENABLED, enabled).apply()
    }

    fun setRememberCredentials(remember: Boolean) {
        val editor = prefs.edit().putBoolean(KEY_REMEMBER, remember)
        if (!remember) {
            editor.remove(KEY_EMAIL_ENC)
        }
        editor.apply()
    }

    fun clearSavedPassword() {
        prefs.edit()
            .remove(KEY_PWD_HASH)
            .remove(KEY_PWD_SALT)
            .putBoolean(KEY_BIOMETRIC_ENABLED, false)
            .apply()
    }

    private fun pbkdf2(password: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, PBKDF2_ITERATIONS, HASH_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null)
        if (existing is SecretKey) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun encryptString(plain: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(iv.size + ciphertext.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(ciphertext, 0, combined, iv.size, ciphertext.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decryptString(encoded: String?): String? {
        if (encoded.isNullOrBlank()) return null
        return runCatching {
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            if (combined.size <= GCM_IV_BYTES) return null
            val iv = combined.copyOfRange(0, GCM_IV_BYTES)
            val ciphertext = combined.copyOfRange(GCM_IV_BYTES, combined.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        }.getOrNull()
    }

    companion object {
        private const val PREFS_NAME = "cm_secure_vault"
        private const val KEY_ALIAS = "cm_app_lock_aes_key"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_BYTES = 12
        private const val GCM_TAG_BITS = 128
        private const val SALT_BYTES = 16
        private const val HASH_BITS = 256
        private const val PBKDF2_ITERATIONS = 120_000

        private const val KEY_PWD_HASH = "pwd_hash_enc"
        private const val KEY_PWD_SALT = "pwd_salt_enc"
        private const val KEY_EMAIL_ENC = "email_enc"
        private const val KEY_REMEMBER = "remember_creds"
        private const val KEY_BIOMETRIC_ENABLED = "biometric_enabled"
        private const val KEY_ACCOUNT_TYPE = "saved_account_type"
    }
}
