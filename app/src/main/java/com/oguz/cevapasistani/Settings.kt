package com.oguz.cevapasistani

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** Android Keystore'daki bir anahtarla şifrelenerek saklanır. */
    var apiKey: String?
        get() = prefs.getString("api_key", null)?.let { stored ->
            try {
                val (iv, data) = stored.split(":").map { Base64.decode(it, Base64.NO_WRAP) }
                val cipher = Cipher.getInstance(CIPHER)
                cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, iv))
                String(cipher.doFinal(data))
            } catch (e: GeneralSecurityException) {
                null // Keystore sıfırlanmış; kullanıcı anahtarı yeniden girer.
            }
        }
        set(value) {
            val cipher = Cipher.getInstance(CIPHER)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey())
            val data = cipher.doFinal(requireNotNull(value).toByteArray())
            val stored = listOf(cipher.iv, data).joinToString(":") { Base64.encodeToString(it, Base64.NO_WRAP) }
            prefs.edit().putString("api_key", stored).apply()
        }

    var notes: String
        get() = prefs.getString("notes", "").orEmpty()
        set(value) = prefs.edit().putString("notes", value).apply()

    fun isAuto(contact: String): Boolean = contact in autoContacts()

    fun setAuto(contact: String, enabled: Boolean) {
        val updated = if (enabled) autoContacts() + contact else autoContacts() - contact
        prefs.edit().putStringSet("auto_contacts", updated).apply()
    }

    private fun autoContacts(): Set<String> = prefs.getStringSet("auto_contacts", emptySet()).orEmpty()

    private fun secretKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build(),
            )
            generateKey()
        }
    }

    private companion object {
        const val ALIAS = "api_key"
        const val CIPHER = "AES/GCM/NoPadding"
    }
}
