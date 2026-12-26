package com.fanzhh.screenport.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Tiny wrapper around an AES-GCM key held by the Android Keystore. Secrets are
 * encrypted at rest and bound to this device; if the key is lost the app simply
 * treats the stored secret as empty.
 */
class SecretVault {
    private val keyAlias = "screenport.secret.v1"
    private val transformation = "AES/GCM/NoPadding"

    @Synchronized
    private fun secretKey(): SecretKey? {
        return try {
            val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            val existing = keyStore.getKey(keyAlias, null) as? SecretKey
            if (existing != null) return existing

            val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            generator.init(
                KeyGenParameterSpec.Builder(
                    keyAlias,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build(),
            )
            generator.generateKey()
        } catch (_: Exception) {
            null
        }
    }

    @Synchronized
    fun encrypt(plain: String): String {
        if (plain.isEmpty()) return ""
        return try {
            val cipher = Cipher.getInstance(transformation)
            val key = secretKey() ?: throw IllegalStateException("Android Keystore key unavailable")
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val cipherText = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
            val payload = cipher.iv + cipherText
            Base64.encodeToString(payload, Base64.NO_WRAP)
        } catch (e: Exception) {
            throw IllegalStateException("Unable to encrypt credential with Android Keystore", e)
        }
    }

    @Synchronized
    fun decrypt(encoded: String): String {
        if (encoded.isEmpty()) return ""
        return try {
            val payload = Base64.decode(encoded, Base64.NO_WRAP)
            if (payload.size <= 12) return ""
            val iv = payload.copyOfRange(0, 12)
            val cipherText = payload.copyOfRange(12, payload.size)
            val cipher = Cipher.getInstance(transformation)
            cipher.init(Cipher.DECRYPT_MODE, secretKey() ?: return "", GCMParameterSpec(128, iv))
            String(cipher.doFinal(cipherText), Charsets.UTF_8)
        } catch (_: Exception) {
            ""
        }
    }
}
