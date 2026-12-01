package com.gestionfinanzas.mobile

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class SessionTokenStore(context: Context) {
    private val preferences = context.getSharedPreferences("secure-session", Context.MODE_PRIVATE)

    fun read(): String? {
        val encoded = preferences.getString(TOKEN_KEY, null) ?: return null
        val stored = Base64.decode(encoded, Base64.NO_WRAP)
        if (stored.size <= IV_LENGTH) throw GeneralSecurityException("El token guardado no es válido")

        val buffer = ByteBuffer.wrap(stored)
        val iv = ByteArray(IV_LENGTH)
        buffer.get(iv)
        val encryptedToken = ByteArray(buffer.remaining())
        buffer.get(encryptedToken)

        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(TAG_LENGTH_BITS, iv))
        return String(cipher.doFinal(encryptedToken), StandardCharsets.UTF_8)
    }

    fun write(token: String) {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encryptedToken = cipher.doFinal(token.toByteArray(StandardCharsets.UTF_8))
        val stored = ByteBuffer.allocate(cipher.iv.size + encryptedToken.size)
                .put(cipher.iv)
                .put(encryptedToken)
                .array()
        preferences.edit().putString(TOKEN_KEY, Base64.encodeToString(stored, Base64.NO_WRAP)).apply()
    }

    fun clear() {
        preferences.edit().remove(TOKEN_KEY).apply()
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEY_STORE)
        keyStore.load(null)
        val existingKey = keyStore.getKey(KEY_ALIAS, null)
        if (existingKey is SecretKey) return existingKey

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEY_STORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    private companion object {
        const val TOKEN_KEY = "access-token"
        const val KEY_ALIAS = "gestion-finanzas-session"
        const val ANDROID_KEY_STORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_LENGTH = 12
        const val TAG_LENGTH_BITS = 128
    }
}
