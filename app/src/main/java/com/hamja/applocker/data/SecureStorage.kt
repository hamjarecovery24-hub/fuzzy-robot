package com.hamja.applocker.data

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Persists locked package selections and salted PIN hashes encrypted with an
 * Android Keystore AES-256-GCM key in private SharedPreferences.
 */
class SecureStorage(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Synchronized
    fun getLockedPackages(): Set<String> {
        val encrypted = prefs.getString(KEY_LOCKED_PACKAGES, null) ?: return emptySet()
        val plaintext = decryptString(encrypted) ?: return emptySet()
        return try {
            val array = JSONArray(plaintext)
            buildSet(array.length()) {
                for (i in 0 until array.length()) {
                    val pkg = array.optString(i)
                    if (pkg.isNotBlank()) add(pkg)
                }
            }
        } catch (_: Exception) {
            emptySet()
        }
    }

    @Synchronized
    fun saveLockedPackages(packages: Set<String>) {
        val array = JSONArray()
        packages.sorted().forEach { array.put(it) }
        val encrypted = encryptString(array.toString())
        prefs.edit().putString(KEY_LOCKED_PACKAGES, encrypted).apply()
    }

    @Synchronized
    fun hasPin(): Boolean {
        return prefs.contains(KEY_PIN_SALT) && prefs.contains(KEY_PIN_HASH)
    }

    @Synchronized
    fun savePin(pin: String) {
        require(PinCrypto.isValidPinFormat(pin)) { "PIN must be 4 to 6 digits." }
        val salt = PinCrypto.generateSalt()
        val hash = PinCrypto.hashPin(pin, salt)
        val encryptedSalt = encryptBytes(salt)
        val encryptedHash = encryptBytes(hash)
        prefs.edit()
            .putString(KEY_PIN_SALT, encryptedSalt)
            .putString(KEY_PIN_HASH, encryptedHash)
            .apply()
    }

    @Synchronized
    fun verifyPin(pin: String): Boolean {
        val encSalt = prefs.getString(KEY_PIN_SALT, null) ?: return false
        val encHash = prefs.getString(KEY_PIN_HASH, null) ?: return false
        val salt = decryptBytes(encSalt) ?: return false
        val expectedHash = decryptBytes(encHash) ?: return false
        return PinCrypto.verifyPin(pin, salt, expectedHash)
    }

    @Synchronized
    fun isBiometricEnabled(): Boolean {
        return prefs.getBoolean(KEY_BIOMETRIC_ENABLED, true)
    }

    @Synchronized
    fun setBiometricEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BIOMETRIC_ENABLED, enabled).apply()
    }

    private fun getOrCreateAesKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existingKey = (keyStore.getEntry(KEYSTORE_ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey
        if (existingKey != null) return existingKey

        val keyGenerator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE
        )
        val spec = KeyGenParameterSpec.Builder(
            KEYSTORE_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private fun encryptString(value: String): String {
        return encryptBytes(value.toByteArray(StandardCharsets.UTF_8))
    }

    private fun decryptString(payload: String): String? {
        val bytes = decryptBytes(payload) ?: return null
        return String(bytes, StandardCharsets.UTF_8)
    }

    private fun encryptBytes(plainBytes: ByteArray): String {
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateAesKey())
        val iv = cipher.iv
        val cipherBytes = cipher.doFinal(plainBytes)
        val combined = ByteArray(1 + iv.size + cipherBytes.size)
        combined[0] = iv.size.toByte()
        System.arraycopy(iv, 0, combined, 1, iv.size)
        System.arraycopy(cipherBytes, 0, combined, 1 + iv.size, cipherBytes.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decryptBytes(encoded: String): ByteArray? {
        return try {
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            if (combined.size < 2) return null
            val ivLength = combined[0].toInt() and 0xFF
            if (ivLength <= 0 || combined.size <= 1 + ivLength) return null
            val iv = combined.copyOfRange(1, 1 + ivLength)
            val cipherBytes = combined.copyOfRange(1 + ivLength, combined.size)
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateAesKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.doFinal(cipherBytes)
        } catch (_: Exception) {
            null
        }
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEYSTORE_ALIAS = "hamja_applocker_aes_v1"
        const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
        const val GCM_TAG_BITS = 128
        const val PREFS_NAME = "hamja_applocker_secure_prefs"
        const val KEY_LOCKED_PACKAGES = "locked_packages_enc"
        const val KEY_PIN_SALT = "pin_salt_enc"
        const val KEY_PIN_HASH = "pin_hash_enc"
        const val KEY_BIOMETRIC_ENABLED = "biometric_enabled"
    }
}
