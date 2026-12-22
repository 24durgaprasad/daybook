package com.daybook.app.platform

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Secrets, encrypted with a key that never leaves the phone's Keystore. */
object Keys {
    private const val ALIAS = "daybook.keys"

    private fun secret(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as SecretKey?)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build()
            )
            generateKey()
        }
    }

    private fun prefs(c: Context) = c.getSharedPreferences("keys", Context.MODE_PRIVATE)

    /** Encrypted text that only this phone can read back. */
    fun seal(value: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, secret()) }
        return Base64.encodeToString(cipher.iv + cipher.doFinal(value.trim().toByteArray()), Base64.NO_WRAP)
    }

    /** Null when it was sealed on another phone, or is not sealed text. */
    fun unseal(sealed: String): String? = runCatching {
        val data = Base64.decode(sealed, Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secret(), GCMParameterSpec(128, data, 0, 12))
        String(cipher.doFinal(data, 12, data.size - 12))
    }.getOrNull()

    fun set(c: Context, name: String, value: String) {
        if (value.isBlank()) {
            prefs(c).edit().remove(name).apply()
            return
        }
        prefs(c).edit().putString(name, seal(value)).apply()
    }

    fun get(c: Context, name: String): String? = prefs(c).getString(name, null)?.let(::unseal)
}
